# Consumer-side contract — document shape + FE loader/gateway requirements

Scope: `market-data-collector` (MDC, stored-document writer + normative contract)
and `feature-engine` (FE, series loaders + documents gateway). Provider-side
(REST endpoint, SDK adapter method, index) is owned by the parallel planner;
this document is aligned to the DECIDED provider contract in
`sections/api-and-security.md` + `sections/sdk-surface.md` (written
2026-12-21): `timestampUs` field name CONFIRMED, endpoint
`POST /infra-plane/universal/fetch-ids-by-time-range` CONFIRMED, SDK adapter
method `fetchIdsByTimeRange` CONFIRMED. Remaining open questions are listed in
§6.

## 1. THE central contract decision — top-level numeric `timestampUs` — CONFIRMED

**DECIDED (provider planner, api-and-security.md §7):** add a top-level
**BSON numeric `long`** field named `timestampUs` to the stored documents of
the two event-keyed series — exactly as recommended here; provider explicitly
requires numeric type (string timestamps are NOT supported by the scan).

- `trades` — `notes/binance-archive-series-contract.md` §4.2 (lines 164-178)
- `book_ticker` — same file §4.6 (lines 244-260)

```json
{ "_id": "<tradeId>",
  "timestampUs": 1498793709153000,
  "trade": ["<price>","<quantity>","<quoteQuantity>","<timestampUs>","<isBuyerMaker>"] }

{ "_id": "<updateId>",
  "timestampUs": 1750000000123456,
  "bookTicker": ["<bidPrice>","<bidQty>","<askPrice>","<askQty>","<transactionTimeUs>"] }
```

- `timestampUs` = the same event time already stored as a String inside the
  positional array (`trade[3]` trade time µs; `bookTicker[4]` transaction time
  µs). Writers have it as a `long` (`Trade.tradeTime`,
  `BookTicker.transactionTime` — `models/Trade.java:21`, `models/BookTicker.java:24`).
- JSON number (BSON `long`/`int64`), **not** a String — the whole point is a
  numeric, indexable range field. µs values (~1.7e15) fit int64 comfortably.
- The positional payload arrays are **unchanged** — FE parsers
  (`TradeParser.java:53-58`, `BookTickerParser.java:54-60`) keep reading
  `trade[3]`/`bookTicker[4]`; the new field is additive and ignored by them.
- Contract §4 preamble global rule (line 150: "JSON numbers appear only for
  counts and the funding interval") must be amended to carve out `timestampUs`.
- **Why no migration:** the series databases were provisioned empty — zero
  production documents exist (initiative premise, confirmed by provider
  api-and-security.md §6/§7). Docs lacking `timestampUs` are simply invisible
  to range scans — acceptable, documented limitation.
- **Naming:** `timestampUs` CONFIRMED — it matches the trades payload element
  name (`<timestampUs>`, §4.2) and gives ONE field name across both
  collections; the scan request still carries `timeField` explicitly so the
  consumer sends `"timestampUs"` verbatim.

**Rejected alternative (recorded):** range-matching the positional string
elements `trade.3`/`bookTicker.4`. µs timestamps are not fixed-width, so
lexicographic range is broken, and `$expr` numeric coercion forces collection
scans at 10–100× aggTrades volume (contract §6, line 351). Not viable.

## 2. Scan primitive — DECIDED contract (api-and-security.md §1-§5)

Provider ships TWO endpoints sharing one repository core; FE uses the
**id-projection variant only** (`fetch-docs-by-time-range` exists for future
document consumers — FE deliberately does NOT use it, because ids feed the
existing `fetchDocsById` chunk pipeline verbatim: parse → `[start,end)` filter
→ global sort already live in `AbstractSeriesDataLoader.loadSeries` lines
262-313).

- Endpoint: `POST /infra-plane/universal/fetch-ids-by-time-range?dataBaseName=&collectionName=`
  with headers `Request-Maker-Id` + `Auth-Clear-Key` (standard universal
  pattern); READ permission gate.
- Request body (`TimeRangeScanRequest` JSON):

```json
{ "timeField": "timestampUs",
  "fromInclusive": <long µs>,
  "toExclusive":   <long µs>,
  "limit":         <int>,
  "cursor":        "<opaque string, absent on first page>" }
```

- `fromInclusive <= toExclusive` (equality → empty page, not error);
  `timeField` regex-validated server-side; FE always sends `"timestampUs"`.
- `limit`: absent → server default `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`
  (default 1000, new infra-plane knob, api-and-security.md §10); `> 10000` is
  CLAMPED to 10000 (not an error). FE sends `limit = maxIdsPerRequest`
  explicitly — always ≤ the 10000 ceiling.
- Response (`TimeRangeIdsPage` JSON inside `ProcessingResult`):
  `{"ids": [...], "nextCursor": "<opaque|null>", "hasMore": <bool>}`.
  Consumer MUST page until `hasMore == false`; `nextCursor` is opaque
  Base64-url of `"<lastTimeUs>:<lastId>"` — pass back verbatim, never parse.
- Server sort `(timeField ASC, _id ASC)`; cursor resume predicate guarantees
  no document is returned twice across pages.
- Errors are HTTP 200 with `success=false` `ProcessingResult` payload —
  consumer propagates `LogStatus` unchanged (ERROR/SECURITY/EXCEPTION).
- Single bounded indexed query per page (compound index
  `(timeField,_id)` lazily ensured by infra-plane — MDC needs NO index work).

## 3MDC — stored-document contract change (requirements)

Only TWO files build these documents; every write/repair path funnels through
them (`TradesSeriesCollector.java:46`, `BinanceSeriesCollectorRegistry.java:86`;
integrity repair reuses the same `SeriesDocumentsMapperInt`/
`ClusterDocumentMapperInt` mappers).

1. `tools/parsers/TradesJsonParser.java` `toDocument` (lines 76-99): after
   `documentNode.put("_id", ...)`, add
   `documentNode.put("timestampUs", trade.getTradeTime());` — Jackson
   `ObjectNode.put(String, long)` emits a JSON integer.
2. `tools/parsers/BookTickerJsonParser.java` `buildDocument` (lines 72-88):
   add `documentNode.put("timestampUs", bookTicker.getTransactionTime());`.
3. No other MDC production code asserts or consumes the stored shape for these
   series: `trades`/`book_ticker` run COUNT-level integrity
   (`StreamingSeriesIntegrityValidator` header comment lines 35-42 — "COUNT
   level never fetches or compares stored document content"), so adding a
   field cannot break validation or repair.
4. Normative contract first (change control §10, lines 448-455): amend
   `notes/binance-archive-series-contract.md` BEFORE/with the code change —
   §4 preamble JSON-number rule, §4.2 and §4.6 JSON examples + element
   descriptions, and a change-control note recording the amendment.

## 4. FE — loader/gateway changes (requirements)

### 4.1 Gateway seam — name CONFIRMED

`interfaces/UniversalDocumentsGatewayInt.java` gains ONE method — the name is
now fixed by the SDK contract (`sdk-surface.md` §1: adapter method
`InfraPlaneAdapter.fetchIdsByTimeRange`, same name as the builder):

```java
ProcessingResult<JsonNode> fetchIdsByTimeRange(
    JsonNode request,            // {timeField, fromInclusive, toExclusive, limit, cursor?}
    String dataBaseName,
    String collectionName
);
```

- Returns the raw page `ProcessingResult<JsonNode>` — `{"ids":[...],
  "nextCursor":..., "hasMore":...}` — matching the JsonNode-everywhere gateway
  convention (the SDK deliberately returns untyped `JsonNode`; no page DTO).
- `tools/gateways/InfraPlaneGateway.java` delegates 1:1 to
  `adapter.fetchIdsByTimeRange(request, dataBaseName, collectionName)` in
  step uapi-fe-04. **This delegation cannot compile until the SDK SNAPSHOT
  ships (`sdk-01` + `mvn install`)** — see step split in
  `consumer-steps.md`. Until then the interface carries a `default`
  implementation returning `ProcessingResult.error(WARNING, "...bounded scan
  unsupported by this gateway...")` so the module and all fakes compile and
  the loaders are fully fake-testable; InfraPlaneGateway overrides it in the
  SDK-gated step (OQ-3).

### 4.2 Loader pipeline — keep it verbatim

`AbstractSeriesDataLoader.loadSeries` (`AbstractSeriesDataLoader.java:216-320`)
must NOT change its fetch/parse/filter/sort core. The ONLY contract change is
internal: `candidateDocumentIds` (protected abstract, line 76) needs the
resolved storage to know `dataBaseName`/`collectionName` for the scan. Change
its signature to also receive `MarketDataStorage storage` (or the two resolved
names) — it is `protected`, all implementors are in-repo, `SeriesDataLoaderInt`
(the public boundary) is untouched. Every concrete loader's override is
updated mechanically; grid loaders keep calling `gridCandidateDocumentIds`.

Add ONE protected helper on `AbstractSeriesDataLoader` (e.g.
`scanCandidateDocumentIdsByTimeRange`) implementing the page loop:

```
cursor = absent
loop:
  request = {timeField="timestampUs", fromInclusive=rangeStartMicros,
             toExclusive=rangeEndMicros, limit=maxIdsPerRequest, cursor?}
  result = universalDocumentsGateway.fetchIdsByTimeRange(request, db, collection)
  validate result (null/error/non-object/missing "ids"/"hasMore" → propagate)
  accumulate page["ids"] into List<String>
  interruptionState.isInterrupted() → WARNING error (per-page check,
      mirrors lines 263-264 / 272-273 discipline)
  if page["hasMore"] != true → break
  cursor = page["nextCursor"]   // pass back verbatim; never parse
return accumulated ids
```

- Termination is `hasMore == false` (authoritative flag), NOT `nextCursor`
  nullness — `nextCursor` is null exactly when `hasMore` is false, but the
  boolean is the contract field to test (api-and-security.md §3-§4).
- Page `limit` = `maxIdsPerRequest` — already ≤ the 10000 hard ceiling the
  server enforces by clamping; no new FE env var needed.
- Accumulating ids into `List<String>` mirrors the existing
  `candidateDocumentIds` contract (grid series already materialize the full
  id list, line 256-262). Residency note: `loadSeries` returns
  `ProcessingResult<List<T>>` — the parsed window is materialized by contract
  anyway; the id list is strictly smaller. A streaming page-consumption
  refactor is explicitly OUT of scope (OQ-2).
- `TradesDataLoader.candidateDocumentIds` (lines 50-58) and
  `BookTickerDataLoader.candidateDocumentIds` (lines 51-59): replace the
  WARNING stub with `scanCandidateDocumentIdsByTimeRange(..., "timestampUs", ...)`.
  Update both class-header comments (the "no bounded scan" caveat, lines
  18-27 / 18-27) and `SeriesDataLoaderInt` javadoc (lines 26-34) +
  `AbstractSeriesDataLoader` header (lines 25-34) + `SeriesInputAssembler`
  comment (line ~447 "event-keyed series") to reflect the new reality.
- `MicrostructureSeriesExec.java:195` message "the event-keyed loader
  clean-skips until a bounded scan path exists" — update wording (the skip now
  only happens when the series is genuinely absent/disabled).

### 4.3 Test fakes (the e2e seam until SDK lands)

Three fakes implement `UniversalDocumentsGatewayInt` and must override the new
method for tests/dev-tests to exercise the scan:

- `src/test/.../fakes/InMemoryInfrastructureGateway.java`
- `src/test/.../dev_tests/fakes/PersistentFakeDocumentsGateway.java`
- `src/test/.../dev_tests/fakes/NonRetainingScaleGateway.java`

Fake semantics to implement (mirroring api-and-security.md §3-§4 exactly so
the fake validates the real contract): read `timeField`/`fromInclusive`/
`toExclusive`/`limit`/`cursor` from the request node; select stored docs whose
numeric `timeField` value ∈ `[from,to)`; order by `(timeField value, _id)`;
honor `limit` (clamp >10000); resume strictly after the cursor's
`(lastTime,lastId)`; respond `{"ids":[...], "nextCursor":<opaque|null>,
"hasMore":<bool>}` — fakes may use any opaque cursor encoding (e.g. the same
`lastTime:lastId` composite, base64 or plain) since consumers never parse it.

## 5. What does NOT change (verified)

- FE parsers (`TradeParser`, `BookTickerParser`) — positional arrays untouched.
- `SeriesDataLoaderInt` public signature — `loadSeries` unchanged.
- `SeriesInputAssembler.loadDeclaredSeries` — WARNING=clean-skip routing
  (lines ~483-495) already handles both empty-success and WARNING; real data
  flows into the existing `trades`/`bookTicker` buckets (switch lines ~505-520).
- MDC integrity validators — COUNT level never compares stored content.
- MDC remote-config keys, window policies, `_id` schemes — unchanged.
- QRE — needs nothing (research §3).
- `fetch-docs-by-time-range` — shipped by provider for other consumers; FE
  intentionally does not call it (ids variant preserves the chunked pipeline).

## 6. Open questions (consumer side)

- **OQ-1 — RESOLVED:** field name `timestampUs`, BSON numeric long — decided by
  provider (api-and-security.md §7). MDC writes it; no backfill (empty DBs).
- **OQ-2 — id-list accumulation vs streaming pages:** `candidateDocumentIds`
  returns `List<String>` and `loadSeries` returns `List<T>` — both materialize
  the window by existing contract. Accumulating scan-page ids is consistent
  (grid series already do this) and strictly smaller than the parsed result.
  A page-streaming refactor of `AbstractSeriesDataLoader` is out of scope;
  revisit only if measured residency demands it.
- **OQ-3 — transitional `default` method on `UniversalDocumentsGatewayInt`:**
  keeps the module compiling before `sdk-01` lands; InfraPlaneGateway silently
  inherits a WARNING "unsupported" result until uapi-fe-04 overrides it.
  Alternative (abstract method) would force the whole FE implementation to
  wait on the SDK SNAPSHOT — rejected for parallelism. All work lands
  uncommitted together, so the transitional state never ships alone.
- **OQ-4 — scan page size:** consumer sends `limit = maxIdsPerRequest`
  (FEATURE_ENGINE_MAX_IDS_PER_REQUEST, default 10000 ceiling). Server-side
  default (`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`, 1000) applies only if
  `limit` is omitted — FE always sends it explicitly. No new FE knob needed.
- **OQ-5 — `timestampUs` on other series:** only `trades`/`book_ticker` are
  event-keyed and need the field. `book_depth`/`liquidations` are not shipped
  or not needed; adding the field there later is an additive contract change
  if a future consumer needs range scans on them.
