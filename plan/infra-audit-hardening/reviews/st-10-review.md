# st-10 review — RunResultCollector bounded eviction + per-engine isolation (C8/F8/F9)

- Step: st-10 (implementation)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` of `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/SavedEntitiesExecutor.java` and `infra-plane/src/test/java/io/github/dp3510/infra_plane/execution/SavedEntitiesExecutorEngineTest.java` (the only files in st-10's touch domain; the `MongoDBModule.state()` hunk in the executor diff is st-04's migration, verified consistent — `state()`/`getConfig()` are never-null per `MongoDBModuleState`, `MongoDBModule.java:27-45`).
- Full post-change read of `SavedEntitiesExecutor.java` (all 431 lines) for lock ordering and call-site verification.
- Spec: `sections/step-decomposition.md` `### Step st-10`; design: `sections/remediation-design.md` §C8 (lines 478-484); evidence: `research/concurrency-audit.md` E1/F9 (lines 63, 182-184) + `research/performance-audit.md` F8 (line 198).
- Self-produced verification: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=SavedEntitiesExecutorEngineTest` → **BUILD SUCCESS, Tests run: 11, Failures: 0, Errors: 0** (surefire report `target/surefire-reports/io.github.dp3510.infra_plane.execution.SavedEntitiesExecutorEngineTest.txt`).

## Acceptance-criteria verification

1. **Bound eviction preserves most-recent results** — `RunResultCollector` (`SavedEntitiesExecutor.java:356-430`) now holds an insertion-ordered `LinkedHashMap` guarded by `collectorLock`; `onWorkloadFinished` (`:375-386`) puts then evicts eldest via `keySet().iterator().next()` while `size > RUN_RESULT_MAP_BOUND` (128). The just-captured entry is always last in insertion order, so the newest result can never be the eviction victim — the old `clear()`-at-bound behavior (which wiped in-flight awaits' outcomes) is gone; `clearResults()` is deleted entirely. Verified against design C8 "evict oldest entries only … in-flight results survive".
2. **Lock discipline / no deadlock** — `collectorLock` is a leaf lock: acquired only inside `onWorkloadFinished` and `removeResult` (`:423-429`), never held while acquiring `ENGINE_LOCK`, and the listener callback never calls back into the executor. Lock order is strictly `ENGINE_LOCK → collectorLock` (awaitResult polls under ENGINE_LOCK via `reload()`/`purge()`); `awaitResult` sleeps WITHOUT holding `collectorLock`, so engine callback threads are never blocked. The check-then-evict is atomic — this also fixes the E1 check-then-act race the audit flagged (`concurrency-audit.md:63`).
3. **Engine-recreate isolation closes the stale-result window** — new `EngineBinding` (`:326-337`) holds one collector per `LxExecutionManagerInt` instance; `engineBindingFor` (`:264-271`) swaps under `ENGINE_LOCK` on every registration path (called unconditionally at `:230`, so first registration binds too). Since run ids restart at 1 per engine, a late callback from a dead engine deposits into the orphaned collector that no `awaitResult` reads — the F9 misattribution window (`concurrency-audit.md:184`) is closed structurally rather than by timed `clear()`. `engineBinding` is a plain static field, but every read/write is inside `synchronized (ENGINE_LOCK)` blocks — verified call sites: write at `:230` via `ensureWorkloadRegistered` (called only from `reload()` `:115` / `purge()` `:156`, both under ENGINE_LOCK), read at `:279` inside `resolveRunOutcome` (called only at `:130`/`:171`, same lock). The "guarded by ENGINE_LOCK" comment (`:60-62`) is accurate.
4. **awaitResult semantics unchanged** — same poll-until-deadline loop, remove-on-read, interrupt→null path (`:393-421`); a straggler evicted before its next poll returns null → the honest "outcome unknown" WARNING at `:287`. No wrong-result path introduced: eviction can only produce absence, never substitution.
5. **Tests prove the bound** — `runResultCollectorEvictsOldestBeyondBound` (168 results over bound 128: asserts `run-39` evicted, `run-40`/`run-167` survive — math re-derived: eldestSurvivor = 168-128 = 40, correct) and `runResultCollectorKeepsNewestResultsOnOverflow` (bound stragglers + "awaited-run" → newest survives, `straggler-0` evicted — direct regression proof against clear-all). `executorIsolatesRunResultsAcrossEngineRecreation` runs purge end-to-end on the real engine across `freshEngine` re-creation.
6. **Style/conventions** — section banners, brace-on-own-line, `ProcessingResult` discipline (exceptions converted at boundary, `LogStatus` honest), explanatory why-comments throughout; package-private `RunResultCollector`/`awaitResult`/`RUN_RESULT_MAP_BOUND` test seams are documented in-code (`:54`, `:344-345`).

## Findings

None blocking.

## Non-blocking observations

1. `LinkedHashMap.put` on an already-present run id does not refresh insertion order — a duplicate `onWorkloadFinished` for the same run keeps its original (older) slot and could be evicted while newer entries survive. Duplicate terminal callbacks for one run are not expected from the engine contract, and the deposited `WorkloadRunResult` would be identical anyway; harmless.
2. `executorIsolatesRunResultsAcrossEngineRecreation` proves purge works correctly across engine re-creation but does not inject a synthetic stale callback into the orphaned collector — the isolation argument rests on the structural binding swap (verified by code inspection) plus this end-to-end smoke. Adequate for the step; the deferred jcstress runresult scenario (st-25 note, concurrency-audit §5 open question on core listener threading) remains the right place to stress it. `collectorLock` already makes the map atomic under any callback threading the core engine uses.
3. All four saved-entity stores share ONE collector per engine (unchanged from the single `RUN_LISTENER` before); correctness relies on run ids being per-engine sequences, an assumption carried verbatim from the prior code and the audit — not a regression.

## Recommendation

Approve. No further review pass required for st-10. Carried open question (core-side listener callback threading) stays tracked under st-25/jcstress per the step note.
