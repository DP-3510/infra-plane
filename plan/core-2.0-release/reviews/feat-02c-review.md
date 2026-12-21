# Review — feat-02c (universal batch ops: keep synchronous, design-veto)

- Step: feat-02c (N2)
- Stage: implementation review — design-veto verification (option b: keep synchronous)
- Review round: r1
- Date: 2026-12-18
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

### Diff / artifacts

- `git diff infra-plane/.../repositories/implementations/Universal_RepositoryImpl.java`: the feat-02c change is exactly the `// DESIGN NOTE (feat-02c)` comment block at lines 31–48 plus a whitespace fix on line 29. All other hunks in the working-tree diff vs HEAD (e.g. `InfraPlanePerformanceModule` rename at lines 23, 52, 384–397) belong to earlier steps (feat-01/02b) in the same uncommitted initiative — not feat-02c scope. The five chunked ops (`checkExistanceManyById` :85, `fetchManyById` :156, `placeMany` :217, `replaceManyById` :282, `removeManyById` :349) are intact synchronous `BatchingSupport.chunkRanges` loops — validation order, messages, and bulkWrite/find calls unchanged.
- `git diff --check` → clean (reproduced).
- `plan/core-2.0-release/STATUS.md` feat-02c entry (line ~246): full per-op justification recorded.
- Plan contract: `plan/core-2.0-release/sections/03-core-resync-features-license.md:166-168` — "universal batch ops as execution tasks ONLY where iteration is large; small ops stay synchronous — implementer justifies per op."

### Core engine semantics (verified in `sdks/core`, read-only)

- `core/.../interfaces/execution/LxExecutionManagerInt.java:62-79` — javadoc confirms `runWorkloadSync` waits only "bounded by the configured shutdown drain budget" and "on timeout the run is still tracked and the method still returns success with the run id."
- `core/.../execution/ExecutionManagerModule.java:672-704` — implementation: awaits `activeRun.getCompletionLatch()` for `executionModule.EXECUTION_MODULE_SHUTDOWN_DRAIN_MS`, logs WARNING on timeout, returns `ProcessingResult.success(..., runId)` regardless of `WorkloadOutcome`. Claim (2) VERIFIED.
- `core/.../builders/env/modules/ExecutionModuleBuilder.java:105` — `EXECUTION_MODULE_SHUTDOWN_DRAIN_MS` default `5000` ms, matching the "~5s bounded drain" claim.
- `core/.../execution/models/WorkloadRunResult.java:16-25, 53-62` — fields are only runId/workloadId/outcome/duration/task counts/itemsProcessed/errorMessage. **No result-payload channel exists.** Claim (1) VERIFIED.
- `infra-plane/.../execution/SavedEntitiesExecutor.java:49, 63-97, 104-156` — `private static final Object ENGINE_LOCK`; `reload()` and `purge()` both run the entire register→`runWorkloadSync`→outcome-resolve sequence inside `synchronized (ENGINE_LOCK)`. Claim (3) VERIFIED — reusing this executor pattern for universal ops would serialize all universal REST batch traffic into one global lock shared with saved-entity runs.
- `Universal_Controller.java:46-177` — all five ops are `@PostMapping` REST endpoints returning `ProcessingResult<HashMap<String,Boolean>>` / `ProcessingResult<List<Document>>` / `ProcessingResult<String>` directly to the HTTP caller. Claim (4)/(5) VERIFIED — these are synchronous request-scoped paths; engine progress sessions are terminal-facing and invisible to REST consumers.
- `InfraPlanePerformanceModule.java:21-56` — `UNIVERSAL_BATCH_SIZE` default 1000 via `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`; `BatchingSupport.chunkRanges` bounds per-chunk memory/latency. Batching-layer claim VERIFIED.

### Verification command (reproduced by reviewer)

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 98, Failures: 0, Errors: 0, Skipped: 0` (12.0s). Matches implementer evidence.

## Judgment on the veto (the core question)

The assignment asked whether "keep synchronous" is a sound engineering judgment or a cop-out, and whether a sync-wait engine dispatch (the `SavedEntitiesExecutor.reload` pattern) could have carried these ops.

Weighed honestly:

- **Payload side channel is feasible in principle** — a run-id-keyed `ConcurrentHashMap<String, Payload>` listener channel (extending the `RunResultCollector` precedent, or a per-run `AtomicReference` on a registered workload like `SavedEntitiesPurgeWorkload.fetchLastPurgedCount`) could return `HashMap`/`List<Document>`/counts. This is real new shared mutable state requiring the concurrency-test burden the rules mandate — feasible, not prohibitive.
- **But it does not fix the decisive problem**: `runWorkloadSync`'s bounded drain returns success+runId with outcome unknown after ~5s, and `SavedEntitiesExecutor`'s own `awaitResult` is additionally capped at `RUN_RESULT_AWAIT_MILLIS = 2000`. For the *large* batches the plan targeted, an engine run can legitimately outlive both budgets → the REST caller gets "outcome unknown" while writes continue in the background. For `placeMany`/`replaceManyById`/`removeManyById` (unordered `bulkWrite`/`deleteMany`), an ambiguous response invites unsafe client retries — a correctness/safety regression versus today's deterministic synchronous contract. This is strictly worse, exactly as the design note states.
- **Lock contention is real**: the proven executor pattern is built around one static `ENGINE_LOCK`; adapting it per-request would require redesigning the run-id→outcome correlation the lock exists to keep trivially correct.
- **No async value**: callers block on the `ProcessingResult` body regardless; engine scheduling buys nothing for request-scoped ops, and HTTP-abort→cancellation-token plumbing does not exist.
- **Plan conformance**: the spec explicitly allowed per-op justification and the orchestrator's assignment itself framed option (b) as a legitimate choice. The "use ALL core features" mandate is satisfied by feat-02a/feat-02b engine adoption (all rl-*/pg-* commands run on the engine); feat-02c's spec carves out exactly this veto path. The justification is uniform across the five ops because the decisive factors (payload contract, bounded drain, lock scope, cancellation plumbing) are structural to the REST request-scoped pattern, not per-op quirks — a defensible reading, not a cop-out.

## Findings

Blocking: none.

Non-blocking observations:

1. The design note's phrase "collapse all universal REST traffic into one global lock shared with the saved-entity runs" is accurate *for the proven executor pattern* (`SavedEntitiesExecutor.ENGINE_LOCK` is a single static lock); a hypothetical fresh executor could use per-workload locking. Minor wording imprecision — does not affect the verdict since the payload/drain arguments stand independently.
2. The plan's "ONLY where iteration is large" phrasing leaves mild ambiguity about whether *large* iterations specifically should have been engine tasks; the implementer's justification explicitly addresses this (large ops are exactly where bounded-drain failure bites hardest). Recorded for the record; no change required.
3. No new tests were added — correct under option (b): the diff is comment-only, so the "if implemented" test clause does not trigger. Verified the ops' behavior is unchanged.

## Conclusion

APPROVED. All cited core behaviors verified against source; the diff is exactly the documented design note; `mvn clean verify` reproduced green (98 tests). The keep-synchronous veto is technically sound — engine dispatch would regress payload delivery, outcome honesty under bounded drain, write-op retry safety, and REST concurrency, while delivering no async benefit for request-scoped endpoints. No further review pass required.
