# Review: feat-02a — execution-engine spike (round 1)

- **Step:** feat-02a (N2) — ONE workload end-to-end on the core execution engine (`$ rl-saved-tokens`)
- **Stage:** implementation review
- **Review round:** 1
- **Date:** 2026-12-18
- **Verdict:** CHANGES_REQUESTED

## Evidence inspected

Files read in full:

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/SavedTokensReloadWorkload.java` (new)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/SavedTokensReloadTask.java` (new)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/SavedTokensReloadExecutor.java` (new)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/entities/reload/ReloadSavedTokensCommand.java` (rewired)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/SavedTokens.java` (`reloadAll()` at :142-152, unchanged semantics)
- Old command via `git show HEAD:.../additional_modules/command/additional/entities/reload/ReloadSavedTokensCommand.java`
- Tests: `SavedTokensReloadTaskTest` (7), `SavedTokensReloadWorkloadTest` (4), `SavedTokensReloadEngineTest` (3), `FakeTokensRepository`
- Core contracts: `interfaces/execution/{LxWorkloadInt,LxTaskInt,LxTaskProcessorInt,LxExecutionContextInt,LxWorkloadContextInt,LxCancellationTokenInt,LxExecutionMetricsInt,LxExecutionManagerInt}.java`, `interfaces/progress/LxProgressControllerInt.java`
- Core engine behavior: `core/execution/ExecutionManagerModule.java` (`runWorkload` :400-470, `runWorkloadSync` :672-702, `fetchWorkloadStates` :807-822, activeRuns removal :1250/:2330), `core/execution/TaskRunExecutionSupport.java` (`executeTaskRun` outcome mapping :300-400), `core/execution/models/{WorkloadRunResult,WorkloadStateSnapshot}.java`, `core/modules/ExecutionModule.java` (defaults: `EXECUTION_MODULE_SHUTDOWN_DRAIN_MS=5000`, `FAILURE_POLICY=FAIL_FAST`)
- `tools/QuickEntitiesAccess.java` `fetchToken` (:82-98)

Commands run by reviewer:

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS, Tests run: 74, Failures: 0, Errors: 0** (reviewer-produced evidence)
- `git status`/`git show`/`git diff` for old-vs-new comparison; grep sweeps for style (`var`/lambdas/streams/enhanced-for → 0 hits in new files)

## What checks out (verified independently)

1. **Interface contracts honored.** `LxWorkloadInt.fetchTasks()` is called once per `runWorkload` and returns a fresh snapshot each run (core javadoc + `ExecutionManagerModule:419`); the workload snapshots `SavedTokens.keySet()` into a sorted `ArrayList` and builds ONE task — correct. `LxTaskInt`+`LxTaskProcessorInt` signature `processTask(LxExecutionContextInt)` matches; task implements both roles as the contract intends. `getConfiguration()` returning `null` is explicitly allowed ("resolver falls through to defaults"). `getTaskProgress()`/`getMetrics()`/`getTaskCancellationToken()` are all null-checked per their NULLABLE/optional contracts.
2. **Semantics preservation (loop body).** Old `reloadAll()` = snapshot ids → `deleteAll()` → per-id `fetchToken` → skip null → `add`. New task replicates exactly, including the subtlety that `fetchToken` itself calls `SavedTokens.add` on success (:96) making the task's `add` a harmless no-op second call — same as before. Per-item failure = skip + count; still returns success. Improvement: unresolved items now produce a WARNING summary + `saved-tokens-reload.unresolved` metric (old code was silent) — additive, not a regression.
3. **Cancellation checkpoints.** `checkpoint("saved-tokens-reload-start")` runs BEFORE `SavedTokens.deleteAll()` (:101-114) — a pre-cancelled run never wipes the cache (test `processTaskHonorsCancellationBeforeStart` proves cache untouched). Per-item `checkpoint("saved-tokens-reload-item")` inside the loop. Engine outcome mapping verified: `processTask` error + cancelled token → `TaskRunOutcome.CANCELLED` (`TaskRunExecutionSupport:348-362`); engine also re-checks `isCancelled` after a *successful* processTask. Correct.
4. **Progress.** Nested bar via `LxProgressControllerInt.startStepProgress(name, totalSteps, description, parentProgress)` — the 4-arg explicit-parent overload exists (`LxProgressControllerInt:107`) and is invoked with `context.getTaskProgress()` as parent, gated on non-null task session plus null controller/progressResult guards. `updateSteps` throttled to 250 ms (justified — every session call logs); `complete()`/`completeInterrupted()`/`completeFailed()` cover success, cancel, and exception exits — no leaked live session.
5. **Failure policy.** FAIL_FAST default is sound for a single-task workload; per-item failures are absorbed inside the task so the engine never sees them. Reasoning verified against `ExecutionFailurePolicy` default in `ExecutionModule:47`.
6. **Secrets/concurrency.** No secret material logged (only counts and the non-secret token id via the pre-existing `QuickEntitiesAccess` message). No new shared mutable state — workload/task instances are per-run, executor is stateless; `SavedTokens` static-map thread-safety is pre-existing and explicitly deferred to feat-05 jcstress (recorded in STATUS).
7. **Command contract.** `processing()` still prints the same `Output.printSection("Reload saved tokens", …)` shape; `WORKLOAD_RUN_ID` row addition is acceptable per the assignment; failure path logs ERROR and returns without printing the section — same as old catch behavior.
8. **Style.** ProcessingResult discipline throughout, try/catch wrappers, validators after getters, no `var`/streams/lambdas/enhanced-for, import-section comments, house naming. Conforms.

## Findings

### BLOCKING — B1: executor reports success for FAILED/CANCELLED/timed-out runs; `$ rl-saved-tokens` can print "Saved tokens were reloaded from the database." when the run did not complete

`SavedTokensReloadExecutor.reload()` (`execution/SavedTokensReloadExecutor.java:37-50`) treats `runWorkloadSync` success as run success. Verified against core:

- `ExecutionManagerModule.runWorkloadSync` (:672-702) returns `ProcessingResult.success(..., runId)` after the bounded latch wait (`EXECUTION_MODULE_SHUTDOWN_DRAIN_MS`, default **5000 ms**) **regardless of the workload outcome** — the javadoc on `LxExecutionManagerInt.runWorkloadSync` states this explicitly ("the method still returns success with the run id").
- A task that returns an error `ProcessingResult` (exception escape → `TaskRunOutcome.FAILED`; cancellation → `CANCELLED`) still lets `runWorkloadSync` return success. Terminal runs are then removed from `activeRuns` (:1250/:2330), so `fetchWorkloadStates()` cannot recover the outcome post-hoc.
- Consequence: `ReloadSavedTokensCommand` prints the unconditional success section for a FAILED or CANCELLED run. Old code surfaced failures (exception → ERROR log, no success section). Reachable paths: (a) `processTask` catch-branch EXCEPTION result (any `RuntimeException`/`Error` inside the task body — e.g. repository throwing, concurrent `HashMap` mutation), (b) cooperative cancellation via `requestWorkloadCancellation`/`requestGlobalShutdown` from another thread, (c) bounded-wait timeout — a reload exceeding 5 s keeps running in the background while the command already printed "reloaded", `unregisterWorkload` fails (only a WARNING log), and the *next* `$ rl-saved-tokens` fails on duplicate registration.

This matters beyond this one command: feat-02b/c will replicate this executor pattern across all remaining `rl-*`/`pg-*` workloads, so the proven pattern must propagate the terminal outcome.

**Required change (precise):** in `SavedTokensReloadExecutor.reload()`, capture the terminal `WorkloadRunResult` — the mechanism is already demonstrated inside this step's own `SavedTokensReloadEngineTest.workloadRunReachesCompletedOutcomeWithListener` (`addRunListener(WORKLOAD_ID, listener)` → `onWorkloadFinished` → `WorkloadRunResult.getOutcome()`). Attach a listener before `runWorkloadSync`, and after the sync wait return an error `ProcessingResult` when `outcome != WorkloadOutcome.COMPLETED` (CANCELLED → WARNING-appropriate message; FAILED → ERROR with the recorded error message). Also handle the still-active-on-timeout case honestly (the run id is returned but the run is not terminal — do not claim "reloaded"; at minimum return a WARNING-level result or document the chosen semantics). Add a test covering a failed/cancelled run through `SavedTokensReloadExecutor.reload()` asserting the error result.

## Non-blocking observations

- Item ordering changed from `HashMap.keySet()` iteration order to sorted order — deterministic and arguably better; `reloadAll()` never guaranteed order. No action.
- `SavedTokensReloadExecutor.reload()` register→run→unregister is not atomic; two concurrent invocations could interleave (second `registerWorkload` fails as duplicate — fails honestly). Terminal commands are effectively single-threaded; note for feat-02b if commands ever run concurrently.
- `METRIC_ITEMS` is incremented per item inside the loop; a single `incrementCounter(METRIC_ITEMS, tokenIds.size())` after the loop would be equivalent and cheaper — trivial, implementer's choice.
- `SavedTokens.reloadAll()` is retained (now unused by the command) — explicitly deferred to feat-02b scope; fine.
- `ITEM_PROGRESS_UPDATE_INTERVAL_NANOS` throttling means the bar may sit at an older step count near completion, but `updateSteps(tokenIds.size())` runs before `complete()` — final state is exact.

## Verification evidence produced by this reviewer

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS, 74 tests, 0 failures (reused: implementer's claim independently reproduced).
- Core-source verification of every contract and outcome-mapping claim cited above (file:line references included).

## Re-review required?

Yes — after B1 is fixed (outcome propagation + covering test), a focused re-review of `SavedTokensReloadExecutor` and its test is sufficient; the rest of the step is approved-quality work.

---

# Re-review: feat-02a — B1 fix verification (round 2)

- **Step:** feat-02a (N2)
- **Stage:** focused re-review of blocking finding B1 only
- **Review round:** 2
- **Date:** 2026-12-18
- **Verdict:** APPROVED

## Evidence inspected (round 2)

- Rewritten `execution/SavedTokensReloadExecutor.java` (197 lines — register-once-per-engine + static `RunResultCollector` + `RELOAD_LOCK` + `resolveRunOutcome`)
- `SavedTokensReloadEngineTest.java` — 2 new tests (`executorReturnsErrorOnFailedRunOutcome` :152-170, `executorReturnsErrorOnCancelledRunOutcome` :173-212) + updated `FakeTokensRepository` (`throwFetchFor`/`blockFetches`/`awaitFetchBlock`)
- Core re-verified: `ExecutionManagerModule` run-id generation (:118 `runSequence` instance AtomicLong, :376 `"wrun-"+workloadId+"-"+seq`), listener fan-out `attachRegisteredListeners` (:540, :987) and `notifyWorkloadFinishedListeners` (:1495) ordering vs `completionLatch.countDown()` (:1252), `LxExecutionManagerInt.addRunListener` workload-id alias semantics, `WorkloadOutcome` enum (COMPLETED/FAILED/CANCELLED/TERMINATED), `WorkloadRunResult.getErrorMessage()/getWorkloadRunId()`, `$ exe-status` existence (core `ExecutionStatusCommand`, registered in `CommandSetterModule`; `TerminalModuleTest:77`).

Commands run by reviewer:

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS, Tests run: 76, Failures: 0, Errors: 0** (reviewer-produced; `SavedTokensReloadEngineTest` now 5 tests)

## B1 closure verification

1. **Outcome propagation — CLOSED.** `resolveRunOutcome` (:114-131) returns success ONLY on `WorkloadOutcome.COMPLETED`; FAILED/CANCELLED/TERMINATED → ERROR with outcome + engine `getErrorMessage()`; null-after-await → WARNING ERROR "outcome unknown, check [$ exe-status]" (the referenced command exists in core's terminal). `runWorkloadSync` acceptance errors and null runId are also handled. The false-success path from r1 is eliminated.
2. **Listener attach timing — SAFE.** `ensureWorkloadRegistered` (:82-111) performs `registerWorkload` → `addRunListener(WORKLOAD_ID, RUN_LISTENER)` strictly before any `runWorkloadSync`; the listener attaches to the workload id and `attachRegisteredListeners` resolves it into every run at dispatch (:540). No run can exist before submission, so a fast run cannot finish before listener registration. On listener-attach failure the workload is unregistered (compensation) and `registeredManager` is not set, so the next call retries cleanly.
3. **Correlation races — SOUND.** `RELOAD_LOCK` serializes whole `reload()` invocations; outcomes keyed by unique `workloadRunId` in `ConcurrentHashMap` with remove-on-read (`awaitResult` :167-195); bounded at 128 with `clear()` — worst case a straggler is dropped and the caller gets the honest WARNING, never a wrong answer within one engine instance.
4. **Honest timeout/interrupt paths.** Sync-drain timeout or interrupt during the 2s outcome poll → `awaitResult` null → WARNING error (not success); interrupt flag restored. `$ exe-status` hint is real.
5. **Tests cover the fix.** FAILED path driven by a real `RuntimeException` escaping `fetchById`→`fetchToken`→`processTask` (fake deliberately rethrows, `FakeTokensRepository:73-77`); CANCELLED path uses the real engine's `requestWorkloadCancellation` with latch-blocked fetches — genuine end-to-end cancellation, not a mock. Both assert `getSuccess()==false` with runId as data.

## Non-blocking observations (r2)

- **Run-id reuse across engine re-creation:** `runSequence` is a per-`ExecutionManagerModule` instance counter (:118), so runIds (`wrun-saved-tokens-reload-N`) restart at 1 on engine recreation, while the static `RUN_LISTENER.results` map survives. A >7s straggler from a previous engine instance plus a same-sequence run on the new engine could theoretically report a stale outcome. Reachable only via engine recreation (test/resetForTests paths — feat-04) AND an outlier-duration run; production engine is app-lifetime. Cheap hardening for a later pass: clear `RUN_LISTENER` results inside `ensureWorkloadRegistered` when the identity check detects a new manager.
- **Comment nit:** the collector comment claims `onWorkloadFinished` fires AFTER the sync latch counts down; core finalization paths call `notifyWorkloadFinishedListeners` BEFORE `countDown()` (:1244→:1252). The claim is inverted but harmless — the 2000ms poll covers either ordering.
- Registration is now once-per-engine (workload definition persists for engine lifetime) — consistent with the `LxWorkloadInt` contract (`fetchTasks` still snapshots fresh per run); no per-call listener/state accumulation remains.

## Re-review required?

No — B1 is closed with test coverage; step is APPROVED. Non-blocking observations may be picked up by feat-02b when the pattern is generalized.
