# Section — API & security design (infra-plane side)

Scope owned by this section: endpoint design, request/response contracts, permission
mapping, repository/query design, index strategy, error semantics, and the exact
consumer contract the other planner's MDC/FE steps must implement. Evidence base:
`research/infra-plane-api.md`, `research/sdk-surface.md`, `research/qrenet-consumer-needs.md`.

## 1. Endpoint inventory (decided)

Two new endpoints, both `POST`, both under the existing universal root
`/infra-plane/universal` (`EndPointModule.ROOT_END_POINT + UNIVERSAL_ROOT_ENDPOINT`),
both carrying the standard headers `Request-Maker-Id` + `Auth-Clear-Key` and query
params `dataBaseName` + `collectionName`. Read semantics → `Permissions_Model.READ`.

| HTTP | Path | Constant (new) | Request body | Response `data` |
|---|---|---|---|---|
| POST | `/fetch-ids-by-time-range` | `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT` | `TimeRangeScanRequest` JSON | `TimeRangeIdsPage` |
| POST | `/fetch-docs-by-time-range` | `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT` | `TimeRangeScanRequest` JSON | `TimeRangeDocumentsPage` |

### Decision: both variants, not one

- `fetch-ids-by-time-range` is the variant FE needs: returned ids feed verbatim into
  the existing chunked `fetchDocsById` pipeline (`AbstractSeriesDataLoader`,
  `FEATURE_ENGINE_MAX_IDS_PER_REQUEST` ceiling 10000). Minimal server change, maximal
  consumer reuse (research §1c, §5).
- `fetch-docs-by-time-range` costs one extra projection flag on the same repository
  core and serves any consumer that wants documents directly without a second
  round-trip. It is the more natural "universal" primitive and prevents a future
  second endpoint for the same query.
- Both share ONE repository implementation parameterized by projection; the
  marginal cost of the second endpoint is a constant + controller method + service
  method + SDK method. Justified; rejected alternative was ids-only (would force a
  later BC-safe but redundant second scan endpoint for doc consumers).

## 2. Request contract — `TimeRangeScanRequest`

New model `io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest`,
deserialized by Spring from the JSON body. JSON field names are the contract:

```json
{
  "timeField": "timestampUs",
  "fromInclusive": 1735689600000000,
  "toExclusive": 1735776000000000,
  "limit": 1000,
  "cursor": "<opaque string, absent on first page>"
}
```

| Field | Type | Required | Semantics |
|---|---|---|---|
| `timeField` | string | yes | Dot-free-or-dotted **top-level numeric field path** holding the event time in microseconds (long). Contract requires the stored field to be BSON numeric (int/long); string timestamps are NOT supported. Validated against `^[A-Za-z_][A-Za-z0-9_.]*$` (which already excludes `$` and all operator characters — no BSON field-path/operator injection is possible since `Filters.gte(fieldName, value)` treats the string purely as a path) PLUS explicit rejection of `_id`, paths containing `..`, and paths starting or ending with `.` (regex-permitted but meaningless or Mongo-erroring; see §9 edge-case tests). |
| `fromInclusive` | long | yes | `timeField >= fromInclusive`. Declared as boxed `Long` (NOT primitive) so an absent field is `null` → `LogStatus.ERROR` "required" validation — a silently-defaulted `0` epoch bound is NOT accepted. |
| `toExclusive` | long | yes | `timeField < toExclusive`. Same boxed-`Long` required semantics. Must satisfy `fromInclusive <= toExclusive` (equality yields an empty page, not an error). |
| `limit` | integer | no | Page size request. Absent → server default knob. Present → must be `>= 1`; values above the hard ceiling `10000` are clamped to `10000` (documented ceiling matching the FE residency rule; do NOT error — clamping is friendlier and bounded). |
| `cursor` | string | no | Opaque continuation token from a previous page's `nextCursor`. Absent/null/empty → first page. Malformed → `LogStatus.ERROR` result (never throw). |

Rationale for `timeField` as a parameter instead of a fixed `timestampUs`: keeps the
endpoint truly universal (bookDepth `snapshotTime`-style fields, future series) while
the consumer contract fixes `timestampUs` as THE field MDC writes. The server does not
hardcode a field name; it only requires the field to be numeric.

## 3. Response contract — page models

Two new models under `io.github.dp3510.infra_plane.models.universal`:

- `TimeRangeIdsPage`: `List<String> ids`, `String nextCursor` (null when no more),
  `boolean hasMore`.
- `TimeRangeDocumentsPage`: `List<Document> documents`, `String nextCursor`,
  `boolean hasMore`.

Jackson serializes the getters; JSON shape is `{"ids":[...],"nextCursor":"...","hasMore":true}`
(resp. `documents`). `ProcessingResult<T>` wraps it exactly like existing endpoints —
errors are HTTP 200 with `success=false` payload (no HTTP status mapping exists;
`research/infra-plane-api.md` §4).

`nextCursor` is **opaque**: consumers MUST treat it as an unparseable token and pass it
back verbatim. Decided encoding (final, no alternatives):
`Base64.getUrlEncoder().encodeToString((lastTimeUs + ":" + lastId).getBytes(UTF_8))`
where `lastTimeUs` is the decimal long of the timeField of the LAST RETURNED document
and `lastId` its `_id` string. `:` cannot appear inside a long; `_id` is contractually
a string that MAY contain `:` — decoding splits on the FIRST `:` only (everything
after it is the id verbatim). Cursor codec lives in a package-private helper
`UniversalScanCursor` with unit tests (round-trip incl. `:`-containing `_id`,
malformed input → clean rejection).

## 4. Cursor & paging semantics (mandatory — residency rules)

- Sort order: `(timeField ASC, _id ASC)` — deterministic total order; `_id` tiebreak is
  REQUIRED because multiple events can share a µs timestamp.
- Filter: `timeField >= fromInclusive AND timeField < toExclusive` plus, when `cursor`
  present, the resume predicate
  `(timeField > lastTime) OR (timeField == lastTime AND _id > lastId)` — i.e. strictly
  after the last returned document. No document is ever returned twice across pages.
- Page fetch: `limit = effectivePageSize + 1` documents; return the first
  `effectivePageSize`; `hasMore = (fetched == effectivePageSize + 1)`; `nextCursor`
  encodes the last RETURNED document (null when `!hasMore`). The +1 probe bounds
  memory to one extra doc and avoids a separate count query.
- `effectivePageSize = min(requestedLimitOrDefault, 10000)` where
  `requestedLimitOrDefault` = `limit` if present else
  `performanceConfig().getUniversalScanPageSize()` (new knob, default 1000).
- Consumers MUST page until `hasMore == false`; a single call NEVER materializes a
  whole window (trades volume is 10–100× aggTrades — research §4).

## 5. Repository / query design

`Universal_RepositoryInt` gains two methods for interface consistency (note: the
service injects the CONCRETE `Universal_RepositoryImpl` —
`Universal_Service.java:19,23` — the interface addition keeps the contract uniform
but is not what the service codes against):

```java
ProcessingResult<TimeRangeIdsPage> fetchIdsByTimeRange(
    String dataBaseName, String collectionName, TimeRangeScanRequest request);
ProcessingResult<TimeRangeDocumentsPage> fetchDocsByTimeRange(
    String dataBaseName, String collectionName, TimeRangeScanRequest request);
```

`Universal_RepositoryImpl` implements ONE private core
`scanByTimeRange(db, col, request, boolean idsOnly)`:

1. `FACTORY.getCollection(db, col)` — same lazy-resolution path as existing ops.
2. Validate request (null request, blank timeField, regex, range bounds, cursor decode)
   → `LogStatus.ERROR` results, mirroring existing "Variable X is null or empty" style.
3. Ensure index (see §6).
4. Build filter: `Filters.and(gte(timeField, from), lt(timeField, to), cursorPredicate)`
   using `com.mongodb.client.model.Filters`; sort `Sorts.compoundSort(ascending(timeField), ascending("_id"))`;
   `limit(effectivePageSize + 1)`; projection `Projections.include("_id")` for the ids
   variant (`_id` is always projected anyway — for ids variant use
   `find(filter).projection(include("_id")).sort(...).limit(...)` and map
   `doc.getString("_id")`; for docs variant no projection).
5. Iterate `FindIterable` into an `ArrayList` capped at pageSize+1 — the iterable is
   already limit-bounded; no chunking needed (unlike `in("_id", ...)` ops, this is a
   single bounded query, NOT a chunked loop — the design note at
   `Universal_RepositoryImpl.java:31-48` stays accurate; add a comment noting the scan
   is a single indexed range query, deliberately not a workload).
6. Build page object per §3.

Keep the synchronous request-scoped pattern: the scan returns a bounded page, so it
fits the existing "many" ops contract (no execution-engine workload, no payload side
channels needed).

## 6. Index strategy (decision recorded)

**Decision: infra-plane lazily ensures a compound index per (db, collection, timeField).**

- Index spec: `Indexes.compoundIndex(Indexes.ascending(timeField), Indexes.ascending("_id"))`
  — serves the range predicate, the total-order sort, and the cursor resume predicate
  without in-memory sort.
- Mechanism: `Universal_RepositoryImpl` holds a
  `ConcurrentHashMap<String, Boolean> ensuredScanIndexes` keyed
  `dataBaseName + "." + collectionName + "." + timeField`; on miss, call
  `collection.createIndex(spec)` once and record success. `createIndex` is idempotent —
  repeat calls with the same spec are cheap no-ops server-side; the local cache avoids
  even that round-trip per request. Cache invalidation is NOT required (index specs are
  immutable; a dropped index is re-created on next miss only if cache is cleared —
  acceptable, documented).
- Why server-side ensure rather than MDC/ops provisioning: the universal endpoint
  serves arbitrary namespaces; requiring out-of-band index provisioning would make the
  primitive fragile and untestable. Series DBs were just provisioned EMPTY (no
  backfill), so the first index build is trivial.
- Failure handling: if `createIndex` throws, return `ProcessingResult.error(EXCEPTION)`
  — do NOT silently run an unindexed scan (COLLSCAN at trades volume is unacceptable).
  **Failures are NEVER cached**: only successful index ensures are recorded in
  `ensuredScanIndexes`; a transient Mongo error must not permanently disable scans
  for that key — the next request retries `createIndex`.
- Documented limitations (record in code comment + docs):
  - The cache is unbounded and keyed by caller-controlled
    `(dataBaseName, collectionName, timeField)`; any READ-authorized service can mint
    arbitrary keys and trigger `createIndex` on arbitrary field paths. Mongo caps
    ~64 indexes per collection — index-count exhaustion surfaces as `EXCEPTION` on
    every subsequent scan of that collection (acceptable: READ already implies bulk
    read privilege; index creation is idempotent and field-scoped).
  - First-hit index build is SYNCHRONOUS and bounded by collection size — trivial on
    the empty series DBs this initiative targets; on large pre-existing collections a
    first scan pays the build cost once per key.
- Concurrency: `ConcurrentHashMap` alone does NOT make check-then-act atomic — two
  racing first-accesses may both call `createIndex`. That is SAFE (idempotent same-spec
  create) but the implementation MUST pin its semantics: use
  `computeIfAbsent`-style atomic ensure OR accept benign duplicate `createIndex`
  calls; either way a dedicated concurrency test (ip-07) proves N racing threads
  produce correct results and failures are never cached.
- Alternative rejected: positional-path query on `trade.3`/`bookTicker.4` — the values
  are Strings of non-fixed-width µs; lexicographic compare is wrong and `$expr` numeric
  coercion forces a full collection scan. Rejected for the contract reason below.

## 7. THE contract field decision — `timestampUs` (handed to consumer planner)

**Decision (a): add a top-level numeric `timestampUs` field, written by MDC.**

- trades doc becomes `{ "_id": "<tradeId>", "timestampUs": <long µs>, "trade": [...] }`;
  bookTicker doc becomes `{ "_id": "<updateId>", "timestampUs": <long µs>, "bookTicker": [...] }`.
- `timestampUs` MUST be BSON numeric (Java `long`), NOT a String — the range filter and
  index depend on numeric type. Writers: `TradesJsonParser` (~line 85-93 area, add
  `documentNode.put("timestampUs", trade.getTradeTime())` as long) and
  `BookTickerJsonParser` (~line 77-85, `bookTicker.getTransactionTime()`). Exact MDC
  edits are owned by the consumer-side planner; this section fixes the contract only.
- Why not (b) positional string path: non-fixed-width µs strings break lexicographic
  range; numeric coercion via `$expr` scans the whole collection — unacceptable at
  trades volume (research §1a).
- Why not (c) hybrid: adds a second query mode, doubles test surface, and the empty-DB
  window makes the contract change nearly free NOW; a hybrid would only pay off if a
  backfill were needed, which it is not.
- Backfill: NONE required — series DBs were just provisioned empty; any docs written
  before this change either don't exist or are re-collectable. If the consumer planner
  finds pre-existing docs lacking `timestampUs`, they are simply invisible to range
  scans (documented limitation, acceptable for empty series DBs).
- Indexes are created lazily by infra-plane (§6), so MDC needs NO index work — only the
  field.

## 8. Security mapping (user requirement)

- Both endpoints call
  `SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey,
  dataBaseName, collectionName, Permissions_Model.READ)` in `Universal_Service` —
  identical gate to `fetchById`/`fetchManyById` (`Universal_Service.java:72,90`).
- Mapping decision: **READ**. These are read-only fetches; no new `Permissions_Model`
  value (enum is {READ, WRITE, DELETE} — `Permissions_Model.java:7-11`); adding a
  QUERY/LIST value would be a security-model BC change requiring service-doc
  re-provisioning — explicitly rejected.
- Auth flow unchanged: controller hashes `Auth-Clear-Key` via
  `AuthHashSupport.hashAuthClearKey` before calling the service; hash failure returns
  the error result directly (`Universal_Controller.java:40-44` pattern).
- Consequence to document: any service granted READ on a collection can now enumerate
  it by time range — same privilege class as fetch-many-by-id, which already allows
  bulk reads of known ids. No privilege expansion beyond what READ already implies.

## 9. Error semantics (mirror existing conventions)

| Condition | LogStatus | Where |
|---|---|---|
| Hash failure on `Auth-Clear-Key` | propagated from `AuthHashSupport` | controller |
| Permission denied | `SECURITY` "Access denied." | service |
| null request, null/blank `timeField`, bad regex, `_id`/`..`/edge-dot `timeField`, null `fromInclusive`/`toExclusive`, `from > to` | `ERROR` | repo validation |
| malformed `cursor` | `ERROR` | repo (cursor decode) |
| `limit` absent → knob default; `limit < 1` → `ERROR`; `limit > 10000` → clamp | — | repo |
| `fromInclusive`/`toExclusive` absent (null after boxed-`Long` binding) → `ERROR` required | `ERROR` | repo validation |
| `timeField` = `_id`, containing `..`, or leading/trailing `.` → `ERROR` | `ERROR` | repo validation |
| empty result page | `INFO` success with empty list, `hasMore=false` | repo |
| any unexpected exception | `EXCEPTION` with db/collection context | repo catch-all (existing pattern) |

No new HTTP status codes for APPLICATION errors; `ProcessingResult` payload only.
**Boundary caveat (must be documented for consumers):** `@RequestBody
TimeRangeScanRequest` is deserialized by Spring BEFORE the controller runs —
malformed JSON or wrong JSON types (e.g. `"fromInclusive": "abc"`) throw
`HttpMessageNotReadableException` → an HTTP 4xx/5xx transport error, NOT the
HTTP-200 `ProcessingResult` envelope. This is the ONLY error class outside the
envelope; consumers MUST tolerate HTTP-level failures in addition to
`success=false` payloads. (Quoted numerics like `"123"` are Jackson-coerced to
`long` — acceptable.)

## 10. Performance knob

New env var **`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`**, default **1000**, must be `>= 1`
(out-of-range fails the whole build, same all-or-nothing rule as the existing knobs).
Wired exactly like `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`:

- `InfraPlanePerformanceModule`: new public final field `UNIVERSAL_SCAN_PAGE_SIZE` +
  getter `getUniversalScanPageSize()`. **Full constructor matrix (BC-exact — the
  module already has THREE public ctors; the existing 4-arg one is the
  policy-injection overload, `InfraPlanePerformanceModule.java:50-91`):**
  - `()` — all defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE = 1000`, open policy (unchanged).
  - `(long savedEntitiesIdleTtlMs, int savedEntitiesMaxSize, int universalBatchSize)` —
    delegates with scan default `1000` (unchanged signature).
  - `(long, int, int, LxSecurityPolicyInt)` — EXISTING policy-injection overload;
    must be preserved and delegate with scan default `1000` (used by
    `InfraPlanePerformanceModuleSecurityTest`).
  - NEW `(long, int, int, int universalScanPageSize)` — delegates to the 5-arg form,
    policy null.
  - NEW `(long, int, int, int, LxSecurityPolicyInt)` — the single full ctor all
    others delegate to; preserves `ARE_SET` semantics (builder-produced instances
    only) and policy injection under a strict policy WITH the new knob set.
  - The `performanceConfig()` fallback `new InfraPlanePerformanceModule()`
    (`Universal_RepositoryImpl.java:403`) yields the default — no change needed.
- `InfraPlanePerformanceModuleBuilder.tryToBuild()`: add
  `environment.parseInt("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", 1000)` to the
  all-or-nothing parse chain and the `<= 0` range check.
- Repository reads it via the existing `performanceConfig()` lazy-cache +
  `resetPerformanceConfig()` pattern (`Universal_RepositoryImpl.java:383-405`) — never
  `resolve()` per request.
- `InfraPlanePerformanceStatsCommand` (`commands/status/InfraPlanePerformanceStatsCommand.java:31-33`)
  enumerates every knob — add
  `outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize())`
  (code change, not docs; update its test expectations).
- Docs surfaces to update: `docs/guides/configuration.md`,
  `docs/reference/configuration/README.md`, `docs/api/components/performance-module.md`,
  `docs/api/components/universal-repository.md`, `expl/README.md`,
  `docker/README.md`, and optionally env examples/presets (commented line is enough —
  knob is optional).

## 11. Consumer contract hand-off (for the other planner — do NOT implement here)

MDC must:
- Add top-level `long timestampUs` (µs) to every trades and bookTicker document at
  write time (`TradesJsonParser`, `BookTickerJsonParser`). No index work needed.

FE must:
- Call `fetchIdsByTimeRange` (SDK) in a cursor loop: first request without `cursor`,
  subsequent requests pass `nextCursor` verbatim until `hasMore == false`; each page's
  `ids` feed the existing `fetchDocsById` chunk loop unchanged (ids ≤ pageSize ≤ 10000
  already satisfy `FEATURE_ENGINE_MAX_IDS_PER_REQUEST`).
- Implement `candidateDocumentIds` in `TradesDataLoader`/`BookTickerDataLoader` to
  drive the scan; per-day windows map to `[rangeStartMicros, rangeEndMicros)`.
- Parse the page JSON: fields `ids`, `nextCursor`, `hasMore` (or `documents` for the
  docs variant). SDK returns `ProcessingResult<JsonNode>` — consumer extracts fields.

QRE: no changes (research §3 — all needs already id-keyed).
