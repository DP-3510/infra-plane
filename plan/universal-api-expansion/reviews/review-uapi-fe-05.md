# Review — uapi-fe-05 (docs sync: loader contract + strategy docs)

- Step: uapi-fe-05 — stage: docs — review round: 1 — date: 2026-12-21
- Repo: `/home/main/Projects/Repositories/own/apps/feature-engine` (branch `main-dev`, uncommitted)
- Verdict: **APPROVED**

## Evidence inspected (all produced by this reviewer)

### Doc diffs / current state

- `docs/api/components/market-data-loading.md` — git diff vs HEAD shows the
  header `Source:` block extended, a new "Series data loaders" section
  (pipeline description, two-mode candidate-id enumeration, loader table,
  clean-skip semantics), the former KNOWN GAP replaced by "Event-keyed
  series — `timestampUs` bounded scan", footer → `2.0.0-beta-01 — 2026-12-21`.
- `docs/service/strategies.md` — series warm-up paragraph now reads
  "event-keyed series whose `timestampUs` bounded scan is unsupported by the
  gateway or interrupted"; operational-consequence paragraph now requires
  the event-keyed series "enabled and reachable through the infra-plane
  `fetch-ids-by-time-range` bounded scan" (no "cannot complete a day"
  claim). Footer → `2.0.0-beta-01 — 2026-12-21`.
- `docs/api/interfaces/strategies.md` — `SeriesDataLoaderInt<T>` table row
  names the `timestampUs` bounded scan for `trades`/`bookTicker`. Footer →
  `2.0.0-beta-01 — 2026-12-21`.
- `expl/downstream/integration-expectations.md` — new `fetchIdsByTimeRange`
  row in the SDK-call endpoint table
  (`POST /infra-plane/universal/fetch-ids-by-time-range?dataBaseName=&collectionName=`,
  body `{timeField, fromInclusive, toExclusive, limit?, cursor?}`, response
  `{ids, nextCursor, hasMore}`) and the exercising paragraph now names
  archive-series reads + the id scan. No `Last verified` footer — confirmed
  `expl/` carries no freshness-footer convention (zero hits repo-wide under
  `expl/`).

### Code verification (docs describe what IS)

- `AbstractSeriesDataLoader.scanCandidateDocumentIdsByTimeRange`
  (`additional_modules/loaders/raw_market_data/AbstractSeriesDataLoader.java:154-234`):
  page loop emits `{timeField, fromInclusive=rangeStartMicros,
  toExclusive=rangeEndMicros, limit=maxIdsPerRequest, cursor?}` (:187-193),
  accumulates `ids`, propagates gateway `ProcessingResult` errors verbatim
  (:200-201), interruption → WARNING checked before AND after each page
  (:184-185, :196-197), `hasMore` must be boolean (:216-219), `nextCursor`
  required textual only when `hasMore` and passed back verbatim (:221-226),
  terminates on `hasMore == false` (:182-227). Matches doc claims exactly.
- `TradesDataLoader.java:57` / `BookTickerDataLoader.java:57` — both delegate
  with `timeField="timestampUs"`.
- `maxIdsPerRequest` is `FEATURE_ENGINE_MAX_IDS_PER_REQUEST`:
  `FeatureEnginePerformanceConfigurations.java:23`
  (`ENV_MAX_IDS_PER_REQUEST`), wired via `SeriesLoaderRegistry.build(...,
  performanceConfig.MAX_IDS_PER_REQUEST)` at `L2ModuleSetter.java:313-316`.
- `UniversalDocumentsGatewayInt.java:78-83` — interface `default`
  `fetchIdsByTimeRange` returns `ProcessingResult.error(WARNING, "...bounded
  scan unsupported by this gateway...")` — the documented clean-skip
  fallback.
- `InfraPlaneGateway.java:241-258` — override delegates to
  `adapter.fetchIdsByTimeRange(request, dataBaseName, collectionName)` with
  the standard `checkBeforeProcessing`/`validateDocumentArgs`/EXCEPTION-wrap
  pattern.
- Endpoint path: SDK `EndPointModule.java:6,26,33`
  (`/infra-plane` + `/universal` + `/fetch-ids-by-time-range`) built as a
  JSON POST in `AnyDataRequestsBuilder.java:129-137` — matches the doc's
  `POST /infra-plane/universal/fetch-ids-by-time-range` claim.
- Absent-series consequence: `MicrostructureSeriesExec.java:85-88` declares
  `trades`+`bookTicker` in `getUsedSeries()`; `:196-197` returns
  `LogStatus.WARNING` when any declared series is absent — the doc's
  "fails its day computation" consequence is accurate.

### Stale-wording sweep (reviewer-run)

- `grep -rniE "event-keyed|bounded scan|KNOWN GAP|cannot.{0,30}(trade|bookTicker)|no bounded scan"`
  over `docs/`, `expl/`, `README.md` excluding frozen `docs/1.5.1/` and
  `docs/2.0.0/` → only the updated accurate descriptions (listed above);
  zero `KNOWN GAP` hits outside frozen snapshots.
- Second sweep for `gap|cannot load|unloadable|not (yet )?(loadable|fetchable)|unsupported...series|skipped...series`
  → zero hits outside frozen snapshots.

### Docs gate (reviewer-run)

- `cd /home/main/Projects/Repositories/own/apps/feature-engine && bash tools/docs/check-docs.sh`
  → `docs checks: OK` (markdownlint 0 issues / 112 files, links OK, mermaid
  OK, freshness OK 0 warnings).

### Scope / hygiene

- `find docs expl -newermt 2026-12-21` mtimes: the four claimed files are the
  only ones in the latest (19:13) batch; all other dirty doc files predate
  (17:23–17:25, earlier uncommitted work). Footers accurate vs system date
  2026-12-21. Branch `main-dev`; all changes uncommitted; no commits made.

## Findings

None blocking. Non-blocking observations:

1. `market-data-loading.md` says page `limit` is "bounded by
   `FEATURE_ENGINE_MAX_IDS_PER_REQUEST`" — accurate for the FE request; the
   server-side 10000 clamp is a provider detail correctly omitted here.
2. STATUS.md completion note is dated 2026-12-22 while the system date is
   2026-12-21 — cosmetic log-date drift shared by sibling entries; doc
   footers correctly use 2026-12-21 (freshness lint rejects future dates).
3. `integration-expectations.md` did not previously reference the gap; the
   implementer added the `fetchIdsByTimeRange` row anyway — within the
   step's declared touches and improves accuracy.

## Re-review requirement

None — APPROVED as-is.
