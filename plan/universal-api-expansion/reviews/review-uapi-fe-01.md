# Review — uapi-fe-01 (round 1)

- Step: uapi-fe-01 — Scan seam in the loader pipeline (no SDK dependency)
- Stage: implementation
- Review round: 1
- Date: 2026-12-22
- Repo: `/home/main/Projects/Repositories/own/apps/feature-engine` (branch main-dev, uncommitted — loader stack is untracked `??`, verified by reading file contents, not git diff)

## Verdict: APPROVED

## Evidence inspected

Read in full:

- `feature-engine/src/main/java/io/github/dp3510/feature_engine/interfaces/UniversalDocumentsGatewayInt.java` (whole file, 85 lines)
- `feature-engine/src/main/java/io/github/dp3510/feature_engine/additional_modules/loaders/raw_market_data/AbstractSeriesDataLoader.java` (whole file, 417 lines)
- `.../raw_market_data/TradesDataLoader.java`, `.../BookTickerDataLoader.java` (whole files)
- `candidateDocumentIds` overrides in `KlineVariantDataLoader`, `DerivativesMetricsDataLoader`, `FundingRateDataLoader`, `BookDepthDataLoader` (signature + body)
- `interfaces/SeriesDataLoaderInt.java` (whole file — javadoc only, `loadSeries` signature unchanged)
- `processing/handlers/SeriesInputAssembler.java` header (~line 45) + `loadDeclaredSeries` comment (~line 447)
- `processing/strategies/microstructure/MicrostructureSeriesExec.java` (~lines 165-200)
- `KlinesDataLoader.java` / `AggTradesDataLoader.java` — confirmed plain classes, do not extend `AbstractSeriesDataLoader`, untouched
- `src/test/.../SeriesDataLoaderTest.java` — `eventKeyedSeriesReportCleanWarningSkips` (line 236) still asserts WARNING skips
- `git diff` on `UniversalDocumentsGatewayInt.java` (tracked `M`): +18 lines = the default method only
- Plan inputs: `PLAN.md`, `sections/consumer-steps.md` (uapi-fe-01), `sections/consumer-contract.md` §4, `sections/api-and-security.md` §2-§4, `sections/sdk-surface.md` §1

Commands run by reviewer:

- `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine && mvn -B -ntp clean verify`
  → **BUILD SUCCESS, Tests run: 690, Failures: 0, Errors: 0, Skipped: 0** (19.2s). Note: the repo root has no pom — the buildable module is the `feature-engine/` subdirectory; the implementer's "`cd feature-engine`" shorthand resolves there.
- `grep -rn "fetchIdsByTimeRange" src/` — only the interface default + the loader call site; no fake overrides yet (correctly deferred to uapi-fe-02/uapi-fe-03).

## Acceptance criteria check

1. **Compiles + all existing tests pass; default method keeps gateway/fakes source-compatible** — PASS. 690 tests green; `default` method added, no abstract-method break for `InfraPlaneGateway` or the three fakes.
2. **No change to `SeriesDataLoaderInt.loadSeries` signature; fetch chunk loop, `[start,end)` filter, global sort untouched** — PASS. Signature identical (asset, marketType, rangeStart/EndMicros, snapshot, interruptionState → `ProcessingResult<List<T>>`). Chunk loop at `AbstractSeriesDataLoader.java:358-399`, range filter at line 396 (`eventTime >= rangeStartMicros && eventTime < rangeEndMicros`), `Collections.sort` at line 401 — all present and unmodified in structure.
3. **Scan page `limit` never exceeds `maxIdsPerRequest`; interruption checked per scan page; existing per-chunk checks remain** — PASS. `scanRequest.put("limit", this.maxIdsPerRequest)` (line 191); `maxIdsPerRequest >= 1` enforced by `validateComposition` (line 255). Interruption checked before AND after every page fetch (lines 184, 196); per-chunk checks at lines 359, 368 retained.
4. **Contract field names verbatim; `hasMore==false` termination** — PASS. Request emits `timeField`/`fromInclusive`/`toExclusive`/`limit`/`cursor?` (lines 188-193); reads `ids` (array of textual strings), boolean `hasMore`, `nextCursor` (lines 206-225). Both event-keyed loaders pass `"timestampUs"` verbatim (`TradesDataLoader.java:57`, `BookTickerDataLoader.java:57`). Loop is `while (hasMore)` terminating on `hasMore == false` (line 219); `nextCursor` passed back verbatim (`cursor = nextCursorNode.asText()` line 225, never parsed); malformed/missing page shape → `ERROR` results, never throws; gateway `ProcessingResult` errors propagate with status+message (line 201).
5. **Gateway default signature matches sdk-surface.md §1** — PASS. `fetchIdsByTimeRange(JsonNode request, String dataBaseName, String collectionName)` → `ProcessingResult<JsonNode>`; default returns `ProcessingResult.error(LogStatus.WARNING, ...)` as the plan's transitional seam (consumer-contract.md §4.1, OQ-3).
6. **Grid loaders mechanical signature updates only** — PASS. All four new params are accepted and unused; bodies still `return gridCandidateDocumentIds(asset, rangeStartMicros, rangeEndMicros, this.idStepMicros)`.
7. **Comment/javadoc updates** — PASS. `SeriesDataLoaderInt` javadoc, `AbstractSeriesDataLoader` header, both loader headers, `SeriesInputAssembler` (class header ~line 45 AND `loadDeclaredSeries` ~line 447), `MicrostructureSeriesExec` coverage-gate comment + absent-series WARNING message (line 197) all describe the scan reality; no stale "no bounded scan path exists" claims remain (grep confirms).
8. **Style** — PASS. 4-space indent, `// SECTION`-style comments (`// SERIES CONTRACT`, `// VARIABLES`), `ProcessingResult<T>` everywhere, exceptions only at the method boundary converted to `EXCEPTION`, no secrets, no new shared mutable state.

## Findings

None blocking.

## Non-blocking observations

1. **Error propagation drops the exception object**: `ProcessingResult.error(pageResult.getLogStatus(), pageResult.getMessage())` (line 201) discards a possible attached `Throwable`. This mirrors the identical existing propagation idiom in `loadSeries` (lines 334-349), so it is consistent — not a defect of this step.
2. **Interruption checked twice per page** (before and after fetch) rather than the plan's "once per scan page" — exceeds the requirement harmlessly and matches the per-chunk before/after discipline already in `loadSeries`.
3. **`limit` sent is raw `maxIdsPerRequest`** — if an operator configured `FEATURE_ENGINE_MAX_IDS_PER_REQUEST > 10000` the server clamps anyway (api-and-security.md §2); no client-side ceiling needed.
4. **Deviations recorded by implementer, verified acceptable**: (a) `candidateDocumentIds` takes `(dataBaseName, collectionName)` — the plan's explicitly allowed narrower option; (b) `SeriesInputAssembler` class-header comment ~line 45 updated in addition to the sanctioned ~line 447 comment — same stale wording, same file, same concern; (c) default WARNING message names event-keyed series to keep `SeriesDataLoaderTest.eventKeyedSeriesReportCleanWarningSkips` truthful — verified the test exists and passes (690 green).
5. **Repo hygiene**: all touched files are untracked `??` (or the one tracked `M` interface diff = exactly +18 lines for the default method). No commits, no branch ops, pre-existing dirty state untouched.

## Follow-up

No further review pass required for this step. uapi-fe-02 (fake scan implementation + loader tests) and uapi-fe-03 (dev-test fakes) are the natural next steps; uapi-fe-04 remains SDK-gated.
