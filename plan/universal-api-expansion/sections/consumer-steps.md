# Consumer-side steps — market-data-collector + feature-engine

Decomposition for the CONSUMER half of `universal-api-expansion` only. All
requirements trace to `sections/consumer-contract.md`; provider-side steps
(infra-plane endpoint, SDK adapter/builder, index) are owned by the parallel
planner — cross-repo dependency points are marked `<provider>` / `<sdk>`.

**Global gate — RESOLVED:** the central contract decision is CONFIRMED by the
provider planner (`sections/api-and-security.md` §7): top-level BSON-numeric
`long timestampUs` on `trades` + `book_ticker` documents. Endpoint
`POST /infra-plane/universal/fetch-ids-by-time-range`, SDK adapter method
`InfraPlaneAdapter.fetchIdsByTimeRange`, page fields `ids`/`nextCursor`/
`hasMore`, opaque cursor, `limit` clamped at 10000 — all fixed
(`sections/sdk-surface.md`). Consumer code implements this contract verbatim;
only OQ-2/OQ-3/OQ-5 in consumer-contract.md §6 remain open (none block steps).

**Repo hygiene:** both repos carry uncommitted dev work (~130/~86 files).
Steps add NEW uncommitted changes only; no commits, no branch ops, no
disturbance of existing dirty state. All work stays on the current checkout.

**Verification commands (from repo AGENTS.md):**

- MDC: `cd market-data-collector && mvn -B -ntp clean verify` (surefire) then
  dev-tests classpath runner:
  `mvn -q clean compile && mvn -q dependency:build-classpath -Dmdep.outputFile=/tmp/mdc-cp.txt && java -cp "target/classes:$(cat /tmp/mdc-cp.txt)" io.github.dp3510.market_data_collector.dev_tests.RunAllDevTests`
  then `bash tools/docs/check-docs.sh`.
- FE: `cd feature-engine && mvn -B -ntp clean verify` then
  `./scripts/run-dev-tests.sh` then `bash tools/docs/check-docs.sh`.

Prerequisite for both builds: core + SDK SNAPSHOTs installed locally
(`sdks/core`, `sdks/infra-plane-integration-sdk`,
`sdks/market-data-sdk`, `sdks/custom-strategy-parser-01-sdk` per each repo's
AGENTS.md) — already satisfied on this machine per initiative premise.

---

## market-data-collector steps

### Step uapi-mdc-01 — Contract amendment: `timestampUs` on trades + book_ticker
- id: uapi-mdc-01
- stage: docs
- title: Amend binance-archive-series-contract for the timestampUs field
- goal: The normative contract records the new top-level numeric `timestampUs`
  field on `trades` (§4.2) and `book_ticker` (§4.6) documents before any code
  lands (change control §10 requires doc-first).
- depends_on: []
- touches: [market-data-collector/market-data-collector/notes/binance-archive-series-contract.md]
- inputs: [sections/consumer-contract.md §1-§3, research/qrenet-consumer-needs.md §1a, the contract file itself]
- outputs: [amended contract doc]
- acceptance:
  - §4.2 trades JSON example shows `"timestampUs": <integer>` and prose states it duplicates `trade[3]` as a JSON number for indexed range scans.
  - §4.6 book_ticker JSON example shows `"timestampUs": <integer>` duplicating `bookTicker[4]`.
  - §4 preamble JSON-number rule amended to carve out `timestampUs` (no longer "only counts and the funding interval").
  - §10 change-control area (or an amendment note) records this contract change and its rationale (empty series DBs → no migration; enables the bounded scan primitive).
  - `bash tools/docs/check-docs.sh` green (notes/ is committable markdown — lint applies).
- size: one document, three sections

### Step uapi-mdc-02 — Write `timestampUs` in the two stored-document parsers
- id: uapi-mdc-02
- stage: implementation
- title: TradesJsonParser + BookTickerJsonParser emit numeric timestampUs
- goal: Every newly written `trades`/`book_ticker` document carries the
  top-level numeric `timestampUs` field.
- depends_on: [uapi-mdc-01]
- touches: [market-data-collector/src/main/java/io/github/dp3510/market_data_collector/tools/parsers/TradesJsonParser.java, market-data-collector/src/main/java/io/github/dp3510/market_data_collector/tools/parsers/BookTickerJsonParser.java]
- inputs: [consumer-contract.md §3, uapi-mdc-01 output]
- outputs: [both parsers emit `"timestampUs": <long>` via `documentNode.put("timestampUs", <long>)`; class-header comments updated to mention the field]
- acceptance:
  - `TradesJsonParser.toDocument` adds `documentNode.put("timestampUs", trade.getTradeTime())` — JSON integer, not String.
  - `BookTickerJsonParser.buildDocument` adds `documentNode.put("timestampUs", bookTicker.getTransactionTime())`.
  - Positional payload arrays byte-identical to before (5 String elements, same order).
  - `mvn -B -ntp -f market-data-collector/pom.xml clean compile` (or repo-root `mvn -B -ntp -f market-data-collector/pom.xml clean verify -DskipTests`) compiles.
- size: two methods in two classes, one concern

### Step uapi-mdc-03 — Parser test updates + full MDC verification
- id: uapi-mdc-03
- stage: tests
- title: Assert timestampUs in parser tests; run surefire + dev-tests
- goal: Stored-shape contract is pinned by tests and the whole MDC suite stays green.
- depends_on: [uapi-mdc-02]
- touches: [market-data-collector/src/test/java/io/github/dp3510/market_data_collector/tools/parsers/TradesJsonParserTest.java, market-data-collector/src/test/java/io/github/dp3510/market_data_collector/tools/parsers/BookTickerJsonParserTest.java, (inspect-only) market-data-collector/src/test/java/io/github/dp3510/market_data_collector/processing/series/integrity/SeriesIntegrityValidatorsTest.java, dev_tests under src/main/java/io/github/dp3510/market_data_collector/dev_tests/]
- inputs: [uapi-mdc-02 output, consumer-contract.md §5 "what does NOT change"]
- outputs: [updated parser tests; verification evidence]
- acceptance:
  - `TradesJsonParserTest.toDocumentBuildsContractShape` asserts `document.get("timestampUs").isIntegralNumber()` (or `asLong()==1498793709153000L`) and that the `trade` payload still has exactly 5 String elements.
  - `BookTickerJsonParserTest` asserts the same for `timestampUs` == transactionTime.
  - `SeriesIntegrityValidatorsTest` and dev tests still pass UNCHANGED (COUNT-level integrity never compares stored content — if any test does assert doc shape, update it to expect the new field and record why in the step notes).
  - `cd market-data-collector && mvn -B -ntp clean verify` green.
  - Dev-tests classpath runner green ending `ALL_MDC_DEV_TESTS_OK`.
- size: two test classes + verification run

### Step uapi-mdc-04 — Docs sync: stored-document shapes
- id: uapi-mdc-04
- stage: docs
- title: Update data-models.md + freshness footers for the new field
- goal: Evergreen docs describe the landed document shape exactly.
- depends_on: [uapi-mdc-03]
- touches: [docs/service/data-models.md, any other evergreen docs page showing the trades/bookTicker stored-document JSON (grep `"trade":` / `"bookTicker":` under docs/), README.md if it shows the shapes]
- inputs: [uapi-mdc-02/03 landed state — docs describe what code IS]
- outputs: [updated doc pages with accurate `**Last verified:**` footers]
- acceptance:
  - `docs/service/data-models.md` "Stored trade document" (~line 103-120) and "Stored bookTicker document" (~line 176-198) JSON examples include `"timestampUs"` and prose explains it is the numeric query field duplicating the positional timestamp.
  - `bash tools/docs/check-docs.sh` green.
- size: one docs page family

---

## feature-engine steps

### Step uapi-fe-01 — Scan seam in the loader pipeline (no SDK dependency)
- id: uapi-fe-01
- stage: implementation
- title: Gateway interface method + paged-scan helper + event-keyed loaders
- goal: `TradesDataLoader`/`BookTickerDataLoader` enumerate candidate ids via
  the new bounded scan through `UniversalDocumentsGatewayInt`, reusing the
  existing chunked fetch/parse/filter/sort pipeline untouched.
- depends_on: [] (compiles and is fully fake-testable WITHOUT the SDK — the
  interface carries a transitional default; OQ-3)
- touches:
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/interfaces/UniversalDocumentsGatewayInt.java
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/additional_modules/loaders/raw_market_data/AbstractSeriesDataLoader.java
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/additional_modules/loaders/raw_market_data/{KlineVariantDataLoader,DerivativesMetricsDataLoader,FundingRateDataLoader,BookDepthDataLoader,TradesDataLoader,BookTickerDataLoader}.java (signature mechanical updates on the four grid loaders + the two event-keyed loaders; KlinesDataLoader and AggTradesDataLoader do NOT extend AbstractSeriesDataLoader and are untouched)
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/interfaces/SeriesDataLoaderInt.java (javadoc only)
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/processing/strategies/microstructure/MicrostructureSeriesExec.java (stale message ~line 195)
  - feature-engine/src/main/java/io/github/dp3510/feature_engine/processing/handlers/SeriesInputAssembler.java (comment ~line 447 only)
- inputs: [consumer-contract.md §4, research/qrenet-consumer-needs.md §1b-1c, AbstractSeriesDataLoader.java:216-320]
- outputs:
  - `UniversalDocumentsGatewayInt.fetchIdsByTimeRange(JsonNode request, String dataBaseName, String collectionName)` — name/signature fixed by sdk-surface.md §1; `default` method returning `ProcessingResult.error(WARNING, "...bounded scan unsupported by this gateway...")` until uapi-fe-04 overrides it in InfraPlaneGateway (OQ-3).
  - `AbstractSeriesDataLoader.candidateDocumentIds` signature gains the resolved storage (`MarketDataStorage` or `(dataBaseName, collectionName)` — implementer picks the narrower option consistent with style); `loadSeries` passes the already-resolved `storage` (line ~243-248).
  - New protected helper `scanCandidateDocumentIdsByTimeRange(...)` on `AbstractSeriesDataLoader`: page loop per consumer-contract §4.2 — request `{timeField:"timestampUs", fromInclusive:rangeStartMicros, toExclusive:rangeEndMicros, limit:maxIdsPerRequest, cursor?}`, accumulate `ids`, per-page interruption check, propagate gateway `ProcessingResult` errors, terminate on `hasMore == false`, pass `nextCursor` back verbatim.
  - `TradesDataLoader` + `BookTickerDataLoader` `candidateDocumentIds` call the helper with `timeField="timestampUs"`; class-header comments and `SeriesDataLoaderInt`/`AbstractSeriesDataLoader`/`SeriesInputAssembler` comments updated to describe the scan path.
  - `MicrostructureSeriesExec` absent-series message no longer claims "no bounded scan path exists".
- acceptance:
  - `cd feature-engine && mvn -B -ntp clean verify` compiles and all existing tests pass (default method keeps InfraPlaneGateway + all fakes source-compatible).
  - No change to `SeriesDataLoaderInt.loadSeries` signature; fetch chunk loop (lines 262-303), `[start,end)` filter and global sort untouched.
  - Scan page `limit` never exceeds `maxIdsPerRequest`; interruption checked once per scan page AND the existing per-chunk checks remain.
  - Request/response field names (`timeField`, `fromInclusive`, `toExclusive`, `limit`, `cursor` → `ids`, `nextCursor`, `hasMore`) match api-and-security.md §2-§3 verbatim; `hasMore==false` is the termination condition.
- size: one pipeline seam + two loader bodies + mechanical signature updates

### Step uapi-fe-02 — Unit tests: scan paging, fakes, loader behavior
- id: uapi-fe-02
- stage: tests
- title: InMemoryInfrastructureGateway scan + loader unit tests
- goal: The scan path is proven at gateway/fake level without the SDK:
  paging, cursor termination, interruption, error propagation, disabled skip.
- depends_on: [uapi-fe-01]
- touches:
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/fakes/InMemoryInfrastructureGateway.java
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/ (new or extended loader/gateway tests, e.g. TradesDataLoaderTest / BookTickerDataLoaderTest / SeriesDataLoaderTest)
- inputs: [uapi-fe-01 output, consumer-contract.md §4.3 fake semantics]
- outputs: [fake scan implementation; new JUnit tests]
- acceptance:
  - `InMemoryInfrastructureGateway.fetchIdsByTimeRange` filters stored docs by numeric `timeField` ∈ `[from,to)`, orders by `(timeField,_id)`, honors `limit`/`cursor` resume semantics, returns `{ids,nextCursor,hasMore}` per api-and-security.md §3-§4.
  - Tests cover: multi-page scan accumulation into `candidateDocumentIds`; empty range → success empty (NOT the old WARNING); gateway error propagates as `ProcessingResult` error; interruption mid-scan → WARNING; disabled series (absent db key) still clean-skips BEFORE any scan call (verify via fake call log); `[start,end)` post-filter and chronological sort still applied to fetched docs.
  - `cd feature-engine && mvn -B -ntp clean verify` green.
- size: one fake + one test class group

### Step uapi-fe-03 — Dev-tests: fake scan + expectation updates
- id: uapi-fe-03
- stage: tests
- title: Dev-test fakes implement scan; SeriesDataLoader/Microstructure dev tests updated
- goal: The infrastructure-free dev-test suite exercises the real scan path
  end-to-end through fakes and no longer asserts the event-keyed skip.
- depends_on: [uapi-fe-02]
- touches:
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/fakes/PersistentFakeDocumentsGateway.java
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/fakes/NonRetainingScaleGateway.java
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/SeriesDataLoaderDevTest.java
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/MicrostructureStrategyDevTest.java
  - feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/ (any other dev test asserting the event-keyed skip — grep `event-keyed|bounded scan`)
- inputs: [uapi-fe-02 fake semantics, SeriesDataLoaderDevTest.java:97-103 current skip assertion, MicrostructureStrategyDevTest.java:108-188]
- outputs: [both dev-test fakes override `fetchIdsByTimeRange`; updated dev-test expectations; `ALL_DEV_TESTS_OK` evidence]
- acceptance:
  - Both dev-test fakes implement the same scan semantics as InMemoryInfrastructureGateway (or share a helper — implementer's choice consistent with existing fake structure).
  - `SeriesDataLoaderDevTest` no longer requires the trades WARNING skip; it either seeds `timestampUs`-bearing docs and asserts a real load, or asserts the clean empty-success path — matching whatever the fake store contains.
  - `MicrostructureStrategyDevTest` updated only where its assertions depended on unloadable event-keyed series; absent/disabled semantics (empty list → WARNING absent-series skip in `MicrostructureSeriesExec`) remain covered.
  - `cd feature-engine && ./scripts/run-dev-tests.sh` ends `ALL_DEV_TESTS_OK`.
- size: two fakes + expectation updates in dev tests

### Step uapi-fe-04 — SDK-gated: InfraPlaneGateway delegation + live e2e
- id: uapi-fe-04
- stage: implementation
- title: Override fetchIdsByTimeRange in InfraPlaneGateway; verify against real infra-plane
- goal: The production gateway delegates to the shipped SDK adapter method;
  the full path is exercised against a live infra-plane + MongoDB.
- depends_on: [uapi-fe-01, sdk-01] — requires `mvn -B -ntp -f infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean install` of the SDK SNAPSHOT containing `InfraPlaneAdapter.fetchIdsByTimeRange` (sdk-01 output; install may happen as part of that step's verification or manually before this step)
- touches: [feature-engine/src/main/java/io/github/dp3510/feature_engine/tools/gateways/InfraPlaneGateway.java]
- inputs: [sdk-surface.md §1 adapter signature `fetchIdsByTimeRange(JsonNode, String, String)`, consumer-contract.md §2 decided shape, live infra-plane deployment]
- outputs: [InfraPlaneGateway override delegating to `adapter.<sdkScanMethod>`; possible one-place request/response field-name alignment in the fe-01 helper]
- acceptance:
  - Override follows the existing gateway pattern: `checkBeforeProcessing("fetchIdsByTimeRange")` → arg validation → `adapter.fetchIdsByTimeRange(request, dataBaseName, collectionName)` → try/catch `ProcessingResult.error(EXCEPTION,...)`.
  - `cd feature-engine && mvn -B -ntp clean verify` green against the new SDK SNAPSHOT.
  - Live check (manual, evidence in STATUS.md): `$ prs-bn-md`-collected `trades`/`book_ticker` docs for one symbol/day load through `SeriesDataLoaderInt.loadSeries` with ids arriving in bounded pages — OR an equivalent curl-level verification of the endpoint plus a loader run if infra is available; if live infra is unavailable, record the deferral explicitly.
- size: one method + verification

### Step uapi-fe-05 — Docs sync: loader contract + strategy docs
- id: uapi-fe-05
- stage: docs
- title: Rewrite the KNOWN GAP sections; refresh Last verified footers
- goal: Evergreen docs describe the landed scan-based loading exactly.
- depends_on: [uapi-fe-04]
- touches:
  - docs/api/components/market-data-loading.md (KNOWN GAP section ~lines 96-125)
  - docs/service/strategies.md (~lines 83, 128 event-keyed wording)
  - docs/api/interfaces/strategies.md if it mentions the skip
  - expl/downstream/integration-expectations.md if it references the gap
- inputs: [landed code state from uapi-fe-01..04 — docs describe what IS]
- outputs: [updated pages, accurate `**Last verified:**` footers]
- acceptance:
  - `market-data-loading.md` loader table no longer marks trades/bookTicker "event-keyed — see gap"; the gap section is replaced by a description of the `timestampUs` bounded-scan path (paged, ≤ FEATURE_ENGINE_MAX_IDS_PER_REQUEST ids per page) or removed if fully superseded.
  - `bash tools/docs/check-docs.sh` green.
- size: docs page family

---

## Step graph summary

```
uapi-mdc-01 → uapi-mdc-02 → uapi-mdc-03 → uapi-mdc-04        (MDC: 4 steps)
uapi-fe-01 → uapi-fe-02 → uapi-fe-03 → uapi-fe-05           (FE impl+tests+devtests+docs)
                └→ uapi-fe-04 (SDK-gated) → uapi-fe-05
```

Cross-plan edges (owned by provider planner): `sdk-01` must land and the SDK
SNAPSHOT must be `mvn install`ed before uapi-fe-04; MDC's `timestampUs` field
matches the scan's `timeField` value the FE sends (confirmed, OQ-1 resolved).
MDC and FE step chains uapi-mdc-*/uapi-fe-01..03 are independent of provider
steps — only uapi-fe-04 waits on the SDK.
