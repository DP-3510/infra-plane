# Review — uapi-fe-02 (round 1)

- Step: uapi-fe-02 — Unit tests: scan paging, fakes, loader behavior
- Stage: tests
- Date: 2026-12-21
- Repo: `/home/main/Projects/Repositories/own/apps/feature-engine` (branch `main-dev`, uncommitted — verified via `git status`; `EventKeyedSeriesDataLoaderTest.java`, `SeriesDataLoaderTest.java`, loaders and most touched files are untracked `??`, so content inspection substitutes for diff review)

## Verdict: APPROVED

## Evidence inspected

### Fake — `feature-engine/src/test/java/io/github/dp3510/feature_engine/fakes/InMemoryInfrastructureGateway.java`

`fetchIdsByTimeRange` override at lines 416-546, verified line-by-line against
api-and-security.md §3-§4 and consumer-contract.md §4.3:

- Request validation: non-object request → ERROR; `timeField` must be textual
  non-blank, `fromInclusive`/`toExclusive` must be JSON numbers (lines 423-436);
  `fromInclusive > toExclusive` → ERROR, equality allowed (line 441).
- `limit`: absent → 1000; non-integral or `< 1` → ERROR; `> 10000` clamped via
  `Math.min(asLong, 10000)` before int cast — no overflow (lines 446-454).
- `cursor`: textual non-blank → decoded; split on FIRST `:` (ids may contain
  `:`); empty time part, empty id part, or non-numeric time → ERROR
  (lines 456-483). Plain `"<lastTimeUs>:<lastId>"` encoding — explicitly
  permitted by consumer-contract.md §4.3 ("fakes may use any opaque cursor
  encoding ... since consumers never parse it").
- Filtering: only docs with numeric `timeField` value inside
  `[fromInclusive, toExclusive)` — `documentTime < from || documentTime >= to`
  skips (lines 496-498); missing/non-numeric timeField skipped (line 493);
  string `timestampUs` excluded (test fixture proves it).
- Ordering: `(timeField value, _id)` ascending via comparator (lines 509-521).
- Resume: strictly-after predicate `time > cursorTime || (time == cursorTime &&
  id.compareTo(cursorId) > 0)` (lines 501-503) — no overlap/gap at page boundary
  including same-timeField ties broken by `_id`.
- Page semantics: `hasMore = matched.size() > limit` (equivalent to the
  server's limit+1 probe); `ids` = first `limit` (or all); `nextCursor` encodes
  `matchedDocuments.get(returnedCount - 1)` — the last RETURNED doc;
  `nextCursor` is JSON null iff `hasMore == false` (lines 523-539).
- `fetchIdsByTimeRangeFails` flag (line 77, setter line 137, check line 462)
  injects `ERROR "Injected fetchIdsByTimeRange failure."`; every call recorded
  via `recordCall` with timeField/limit/cursor detail (line 461) — the call log
  proves disabled-skip ordering.
- `pairExists` gate returns `missingLocationResult` for unprovisioned pairs —
  consistent with sibling methods; reads never provision.

### New test — `EventKeyedSeriesDataLoaderTest.java` (8 tests, all ran green)

1. `tradesCandidateIdsAccumulateAcrossMultipleScanPages` — 5 docs, `maxIdsPerRequest=2`
   → asserts 3 `fetchIdsByTimeRange` calls with `timeField [timestampUs]`,
   `limit [2]`; ids 1-5 returned chronologically; fetchDocsById chunked 2+2+1.
2. `bookTickerLoadsThroughTimeRangeScanInChronologicalOrder` — out-of-order seed,
   doc without `timestampUs` invisible to scan (contract exclusion), 3 docs
   returned in transaction-time order, `seriesKey == "bookTicker"`.
3. `emptyScanRangeReturnsCleanSuccessNotWarning` — docs exactly on `from`-1min
   and exactly on `toExclusive` excluded; success + INFO + empty list; 1 scan
   call, 0 fetchDocsById.
4. `scanGatewayErrorPropagatesAsLoaderError` — `setFetchIdsByTimeRangeFails(true)`
   → asserts `!success`, `LogStatus.ERROR`, message contains the injected text,
   0 fetchDocsById. Status+message propagation verified in loader code
   (`AbstractSeriesDataLoader.java:201` returns `pageResult.getLogStatus(),
   pageResult.getMessage()` verbatim).
5. `interruptionDuringScanPageReturnsWarning` — `InterruptingScanGateway`
   subclass flips `MutableInterruptionState` inside the first page fetch →
   loader's post-fetch check (`AbstractSeriesDataLoader.java:196-197`) returns
   WARNING containing "Interruption"; 0 fetchDocsById.
6. `disabledEventKeyedSeriesSkipsBeforeAnyScanCall` — remote config lacks
   `usdm_trades_db_name` → WARNING "disabled"; call log asserts
   `countCalls("fetchIdsByTimeRange") == 0` AND `countCalls("fetchDocsById") == 0`.
   Disabled check precedes `candidateDocumentIds` at `AbstractSeriesDataLoader.java:340-345`.
7. `scanPostFilterAndChronologicalSortStillApply` — `timestampUs` deliberately
   diverges from `trade[3]`; proves scan order ≠ parse order, `[start,end)`
   post-filter drops the out-of-range doc, global chronological sort applies
   (expected order 1,3,5,2 asserted element-wise).
8. `scanPageHonorsRangeBoundsLimitTiebreakAndCursorResume` — fake-level: boundary
   docs (on-start in, on-end out, before-start out, missing + string timestampUs
   out), same-timeField `_id` tiebreak (`a` before `b` at t=100), limit=2 page →
   `[a,b]` hasMore + textual nextCursor, verbatim cursor resume → `[c]`
   hasMore=false + `nextCursor` JSON null; clamp 20000→10000 asserted via call
   log `limit [10000]`; malformed request (missing bounds) → error result.

### Rewritten `SeriesDataLoaderTest.java`

`eventKeyedSeriesScanEmptyStoreSucceedsAndDisabledSkips` (lines 236-280):
provisioned empty stores → trades + bookTicker both succeed empty through one
scan call each (asserts `fetchIdsByTimeRange` count 1→2); then a re-published
snapshot disabling `usdm_book_ticker_db_name` → bookTicker WARNING "disabled"
with scan count still 2 (proves zero new gateway calls). File is untracked so
"rewrite" verified by content; the 8-test class ran green.

## Reviewer-produced verification

- `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine &&
  mvn -B -ntp clean verify` → **BUILD SUCCESS**, `Tests run: 698, Failures: 0,
  Errors: 0, Skipped: 0` (~15s). Surefire output confirms
  `EventKeyedSeriesDataLoaderTest` 8/8 and `SeriesDataLoaderTest` 8/8.
- `git status` — branch `main-dev`; all step changes uncommitted/untracked;
  pre-existing dirty state untouched; `git log` shows no new commits.

## Findings

None blocking. Acceptance criteria all satisfied:

- Fake mirrors api-and-security.md §3-§4 semantics exactly (bounds, ordering,
  strictly-after resume incl. `_id` tiebreak, limit+1-equivalent probe,
  nextCursor = last returned id, hasMore/nextCursor-null coupling).
- All 8 acceptance cases tested with real assertions, including negative paths
  (error propagation, interruption, disabled skip, malformed request).
- Error propagation preserves `LogStatus` + message verbatim; interruption
  mid-scan → WARNING.
- Disabled skip proven BEFORE any gateway call via the call log.
- Style conforms: 4-space indent, `// SECTION` banners, `ProcessingResult<T>`,
  try/catch → `EXCEPTION` at the method boundary, the repo's
  "detailed `ProcessingResult.error(...)` log-then-generic-return" idiom
  (constructor emits the log — verified in core `ProcessingResult`).

## Non-blocking observations

1. Fake cursor is plain `"<time>:<id>"`, not the server's Base64-url — permitted
   by consumer-contract.md §4.3; uapi-fe-03 dev-test fakes should reuse the same
   encoding or share a helper (noted for that step, not a defect here).
2. Fake does not validate `timeField` beyond textual non-blank (no server-side
   regex/`_id`/`..` rejection) and silently ignores a non-textual `cursor` node —
   acceptable fake simplification; consumers never send those shapes.
3. `hasMore` is computed over the full matched set rather than a literal
   limit+1 fetch — semantically identical (a (limit+1)th doc exists iff
   `size > limit`); nextCursor still encodes the last returned doc.
4. Several touched files are untracked `??` in git (pre-existing repo state), so
   "rewritten SeriesDataLoaderTest" could not be diff-verified — content review
   confirms the new test and no stale event-keyed-skip assertions remain in it.

## Re-review required?

No — APPROVED as-is.
