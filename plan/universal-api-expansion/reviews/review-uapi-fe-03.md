# Review — uapi-fe-03 (round 1)

- Step: uapi-fe-03 — Dev-tests: fake scan + expectation updates
- Stage: tests
- Date: 2026-12-22
- Repo: `/home/main/Projects/Repositories/own/apps/feature-engine` (branch `main-dev`, uncommitted — `git status` confirms; the dev-test files are untracked `??` in the repo's pre-existing dirty state, so content inspection + `git diff` on tracked fakes substitutes for full diff review)

## Verdict: APPROVED

## Evidence inspected

### New shared helper — `dev_tests/fakes/TimeRangeIdScanSupport.java` (164 lines)

Diffed line-by-line against the approved `InMemoryInfrastructureGateway.fetchIdsByTimeRange`
(`fakes/InMemoryInfrastructureGateway.java:416-546`, contract reference per
review-uapi-fe-02.md). Semantics are verbatim-identical:

- Request must be a JSON object; `timeField` textual non-blank;
  `fromInclusive`/`toExclusive` JSON numbers; `from > to` → ERROR
  (equality allowed → natural empty page) — helper lines 48-69 vs fake 423-444.
- `limit`: absent → 1000; non-integral or `< 1` → ERROR; `> 10000` clamped via
  `Math.min(asLong, 10000L)` before int cast — helper 71-79 vs fake 446-454.
- `cursor`: only a textual non-blank node is honored (non-textual silently
  ignored = first page, same as fake); first-`:` split (`indexOf`), empty
  time part / empty id part / non-numeric time → ERROR — helper 81-102 vs
  fake 456-483.
- Filter: doc skipped when `_id` or `timeField` node absent or timeField not
  `isNumber()`; `[fromInclusive, toExclusive)` bounds (`< from || >= to`
  skip) — helper 104-124 vs fake 485-507.
- Cursor resume: strictly-after `(time > cursorTime || (time == cursorTime &&
  id.compareTo(cursorId) > 0)` — helper 117-120 vs fake 501-503.
- Ordering: `(timeField value, _id)` ascending comparator — helper 126-138 vs
  fake 509-521.
- Page: `hasMore = matched.size() > limit` (limit+1-probe equivalent);
  `returnedCount = hasMore ? limit : size`; ids = first `returnedCount`
  `_id`s; `nextCursor` = `"<lastReturnedTime>:<lastReturnedId>"` textual when
  `hasMore`, JSON null iff `!hasMore` — helper 140-156 vs fake 523-539.
- `catch (Exception)` → `ProcessingResult.error(EXCEPTION, ...)` boundary —
  helper 160-162 vs fake 543-545.

Structural (non-semantic) differences, all documented in the helper header
(lines 18-31): iterates a `List<JsonNode>` snapshot instead of the fake's
`LinkedHashMap.values()`; `documents != null` guard; pair-presence check,
call recording and failure injection are caller-owned — matching how the
dev-test gateways are structured (they own `pairExists`/`missingLocationResult`
and call logs; no scan failure-injection flag exists or is required by the
step acceptance — error propagation is covered by the fe-02 surefire tests).

### `PersistentDocumentStore.documents(db, collection)` (lines 190-202)

`synchronized`, returns `new ArrayList<>(collection.values())` — a shallow
snapshot of store-owned `JsonNode`s; empty list for absent collection.
Safe as a read-only scan view: every store write path (`put`, `putIfAbsent`,
`replace`) stores `document.deepCopy()`, so stored instances are never mutated
in place; the helper only reads. Diff vs HEAD is purely additive (+14 lines).

### Gateway overrides

- `PersistentFakeDocumentsGateway.fetchIdsByTimeRange` (lines 269-283):
  `recordCall("fetchIdsByTimeRange dataBase [...] collection [...] request [...]")`
  → `store.pairExists` → `missingLocationResult` → delegates to
  `TimeRangeIdScanSupport` with `store.documents(...)`. Identical missing-pair
  semantics to every sibling method in the class.
- `NonRetainingScaleGateway.fetchIdsByTimeRange` (lines 430-447): same shape
  via `recordUniversalEvent` + `storedDocuments.pairExists` → helper.
  Header comment correctly notes lazily synthesized aggTrade docs and id-only
  feature markers stay invisible to the scan (they are not retained store
  documents) — consistent with fetchDocsById's synthesis semantics.
- `git diff` on both gateway files + `PersistentDocumentStore.java` confirms
  purely additive hunks; no existing method touched.

### `SeriesDataLoaderDevTest.java` (untracked; full read)

Real end-to-end load, not vacuous:

- Seeds 4 contract-shape trade docs in `spot-trades-db/btc_usdt`: `{_id:
  "<tradeId>", timestampUs: <long>, trade: [5 String elements]}` —
  `buildTradeDocument` lines 232-250 matches amended contract §4.2 (numeric
  `timestampUs` duplicating `trade[3]`).
- Range `[base, base+MINUTE_MICROS)`; docs at +1s/+30s/+59s in-range, doc 104
  at exactly `base + MINUTE_MICROS` = `toExclusive` → boundary-excluded.
- Chunk ceiling 2 (`SeriesLoaderRegistry.build(gateway, resolver, 2)`) → scan
  `limit=2` → 3 matched ids ⇒ exactly 2 scan pages; asserted via
  `countCalls("fetchIdsByTimeRange") == before + 2` (lines 108-115) and
  `tradesResult.getData().size() == 3` (line 113) — the size assertion
  simultaneously proves boundary exclusion.
- `timestampUs` in the request asserted by scanning the gateway call log for
  `fetchIdsByTimeRange` entries containing `timestampUs` (lines 116-122).
- Success path asserted (line 112); measurement `fetch_batches_total=5`
  observed in the run output is consistent (2 kline + 1 depth + 2 trade fetch
  chunks).

### `MicrostructureStrategyDevTest.java` (untracked; full read)

- Part two: `usdm-trades-db` provisioned but EMPTY (line 253) → bounded scan
  answers one clean empty page; asserted `countCalls("fetchIdsByTimeRange")
  == 1` (line 182) — verified in run output `e2e_scan_pages=1`.
- `bookTicker` stays disabled: `usdm_book_ticker_db_name` absent from the
  published `seriesDataBasesMap` (lines 215-218) → WARNING "disabled" clean
  skip before any scan call (visible in run output line: "Series [bookTicker]
  is disabled ... the remote configuration does not enable it").
- Absent-series PARSE coverage preserved: `failureStage == PARSE` asserted
  (line 176) and `operatorMessage` must contain both `trades` and `bookTicker`
  (lines 178-181); zero persisted feature documents asserted (line 184).
  Run output confirms: `e2e_failure_stage=PARSE`, `e2e_persisted_documents=0`.
- Grep over `dev_tests/` (excluding fakes + the two edited tests) finds NO
  remaining `event-keyed`/`bounded scan` skip assertions — no other dev test
  needed updating.

## Reviewer-produced verification

- `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine
  && ./scripts/run-dev-tests.sh` → exit 0, ends
  `ALL_DEV_TESTS_OK count=13`; `SERIES_DATA_LOADER_DEV_TEST_OK` and
  `MICROSTRUCTURE_STRATEGY_DEV_TEST_OK` markers present with the expected
  measurements (`e2e_scan_pages=1`).
- `cd feature-engine && mvn -B -ntp clean verify` → first run: BUILD FAILURE
  with ONE failure — `ProcessingParallelDispatchTest.
  requestProcessingInterruptionCancelsActiveWorkloadRun:414 expected: <false>
  but was: <true>` (698 run, 1 failure). This test is a committed, untouched,
  timing-sensitive interruption-bridge test unrelated to this step (fe-03
  touches only `dev_tests/`, which surefire excludes). Isolated rerun
  `mvn -B -ntp test -Dtest='ProcessingParallelDispatchTest'` → 14/14 green;
  full `mvn -B -ntp clean verify` rerun → **BUILD SUCCESS, Tests run: 698,
  Failures: 0, Errors: 0, Skipped: 0**. Judged a pre-existing flake, not a
  defect of this step.
- `git log --oneline -3` — no new commits; branch `main-dev`; all step changes
  uncommitted; the ~96-file pre-existing dirty state untouched.

## Findings

None blocking. All acceptance criteria satisfied:

- Both dev-test fakes implement the same scan semantics as the approved
  `InMemoryInfrastructureGateway` via the shared `TimeRangeIdScanSupport`
  helper — explicitly permitted by the step ("or share a helper").
- `SeriesDataLoaderDevTest` no longer asserts the event-keyed skip; it seeds
  `timestampUs`-bearing docs and asserts a real paged load (2 scan pages,
  boundary exclusion, request field check, 3 documents).
- `MicrostructureStrategyDevTest` updated only where needed; absent/disabled
  semantics (empty trades → clean empty scan page → PARSE absent-series
  failure; disabled bookTicker → WARNING skip) remain covered with real
  assertions.
- `./scripts/run-dev-tests.sh` ends `ALL_DEV_TESTS_OK` (count=13, reviewer-run).

## Non-blocking observations

1. Ordering nuance: the dev-test gateways check `pairExists`/missing-pair
   BEFORE request validation, while `InMemoryInfrastructureGateway` validates
   request fields first and checks the pair after limit/cursor extraction
   (before cursor decode). consumer-contract.md §4.3 does not pin this
   ordering; both return the same results for every valid request shape, and
   the pair-first order matches each gateway's own sibling-method convention.
2. The dev-test fakes have no `fetchIdsByTimeRange` failure-injection flag
   (the InMemory fake has `fetchIdsByTimeRangeFails`). Not required by this
   step's acceptance; scan error propagation is already proven by the fe-02
   surefire tests.
3. `RunAllDevTests.java` diff registers 5 dev-test executors
   (RemoteSeriesDataBase/SeriesDataLoader/SeriesPipeline/Microstructure/
   Derivatives). The dev-test classes are untracked so precise attribution to
   this step vs earlier uncommitted work is impossible; all registrations are
   consistent with the suite and everything is green.
4. One flaky failure observed in `ProcessingParallelDispatchTest` during the
   first full-verify run (passed in isolation and on rerun) — pre-existing
   timing sensitivity in committed code, unrelated to this step; flagged for
   the orchestrator's awareness only.
5. The helper reuses the fake's `ProcessingResult.error(...)` bare-call-then-
   return idiom (log-then-generic-return), consistent with repo convention.

## Re-review required?

No — APPROVED as-is.
