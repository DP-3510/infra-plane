# feat-02b review — all Saved* rl-*/pg-* commands on the execution engine

- **Step:** feat-02b (N2, core 2.0 resync — execution engine adoption)
- **Stage:** implementation review, round 1
- **Date:** 2026-12-18
- **Reviewer:** independent reviewer subagent
- **Verdict: APPROVED**

## Evidence inspected

**Implementation (all read in full):**
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/` — 11 files, 1249 LOC:
  `SavedEntityStoreInt` (45 LOC contract), `SavedEntitiesExecutor` (338), `SavedEntitiesReloadWorkload` (94), `SavedEntitiesReloadTask` (267), `SavedEntitiesPurgeWorkload` (104), `SavedEntitiesPurgeTask` (113), `SavedEntitiesPurgeResult` (28), 4 store adapters (65 each).
- All 8 entity commands + 2 fan-out commands under `commands/entities/{reload,purge}/`.
- `setters/L1CommandSetter.java:120-179` — all `$ rl-*`/`$ pg-*` registrations intact.
- Core contracts (read-only, `/home/main/Projects/Repositories/own/sdks/core`): `interfaces/execution/LxWorkloadInt.java`, `LxTaskInt.java`, `LxTaskProcessorInt.java`, `LxExecutionListenerInt.java`, `LxCancellationTokenInt.java`, `LxExecutionManagerInt.java`, `tools/debugging/ProcessingResult.java`.

**Semantics vs `git show HEAD:` (pre-migration, `additional_modules/command/additional/entities/**`):**
- Old `Saved{Tokens,Services,Configs,ServiceReports}.reloadAll()` (HEAD `tools/saved_entities/*.java:142-152`): snapshot `keySet()` → `deleteAll()` → per-id `QuickEntitiesAccess.fetchX` + redundant `add`. New path: `snapshotIds()` → `wipe()` (`deleteAll()`) → per-id `refetchItem` = `QuickEntitiesAccess.fetchX(id) != null`. Verified `QuickEntitiesAccess.fetchToken/fetchService/fetchConfig/fetchServiceReport` (`tools/QuickEntitiesAccess.java:28-95`) re-populates the matching `Saved*` cache on repository success — the dropped trailing `add()` was a no-op overwrite. Loop order, wipe-before-refetch, and per-item continue-on-failure semantics preserved; ids now sorted for deterministic progress (harmless improvement).
- Old purge commands: `keySet().size()` → `deleteAll()` → `PURGED_ELEMENTS` row. New `SavedEntityStoreInt.purge()` adapters do the identical count-then-`deleteAll()`; count travels via per-run `AtomicLong` channel → `SavedEntitiesPurgeResult` payload. Exact-count semantics preserved.
- Output contracts: every reload command keeps `TOTAL_ELEMENTS` + `MESSAGE` + `Output.printSection("Reload saved X", ...)`; every purge keeps `PURGED_ELEMENTS` + `MESSAGE` + `printSection("Purge saved X", ...)`; all add `WORKLOAD_RUN_ID` (feat-02a-approved precedent). Command interfaces unchanged (`LxCommandInt` for rl-*, `LxNonInteractiveCommandInt` for pg-* — verified per-command against HEAD). Fan-out `rl-entities`/`pg-entities` unchanged — still delegate to the four sub-commands sequentially.
- Failure honesty: old commands printed success unconditionally (void `reloadAll`); new commands log ERROR and print no success section on failed/cancelled/unknown-outcome runs — spec-aligned improvement, not a contract break.

**Executor correctness (`SavedEntitiesExecutor.java`):**
- `ENGINE_LOCK` (static Object) wraps the whole register→run→resolve sequence for both `reload()` and `purge()` — one saved-entity run in flight, making run-id→outcome correlation trivially correct. Check-then-act on `REGISTERED_WORKLOADS` happens inside the lock; `ConcurrentHashMap` is belt-and-suspenders for the read in `fetchRegisteredWorkload`.
- Registration lifecycle: `RegisteredWorkload{manager, workload, store}` keyed by workloadId; identity check `existing.manager == executionManager && existing.store == store` → skip; same-engine/different-store → map entry removed BEFORE `unregisterWorkload` (failed re-register cannot leave a stale "already registered" record); different-manager → `RUN_LISTENER.clearResults()` before re-register — the feat-02a r2 non-blocking note is implemented. Listeners attach once per workload id; `addRunListener` failure unregisters cleanly.
- Outcome contract: `resolveRunOutcome` polls the collector up to 2000 ms; `COMPLETED`→success only; FAILED/CANCELLED/TERMINATED→ERROR with outcome+engine message; drain-timeout→honest WARNING "outcome unknown, check [$ exe-status]". Identical to the approved feat-02a contract.
- Purge count channel: `SavedEntitiesPurgeWorkload.fetchTasks()` swaps in a fresh `AtomicLong(-1)` per run (volatile field — visibility correct); task writes after `store.purge()`; executor reads via the *registered* workload instance after COMPLETED. Reset-in-fetchTasks cannot leak a stale count (verified by `fetchTasksReturnsFreshTaskAndResetsCountChannel` test). `-1` → honest ERROR, never guessed.
- Run ids/task ids/metric names preserved exactly for tokens (`saved-tokens-reload`, `reload-saved-tokens`, `saved-tokens-reload.*`); generalized pattern `saved-<key>-{reload,purge}` for the rest.

**Adapters:** all four are stateless singletons (`INSTANCE`, private ctor) delegating to the correct `Saved*` cache + `QuickEntitiesAccess.fetchX`; `snapshotIds` returns detached `ArrayList`; `purge()` = `keySet().size()` + `deleteAll()`. No nested-collection special-casing needed — all four `Saved*` caches have identical `HashMap+lastActivity` shape (verified HEAD sources; services have no nested wipe semantics beyond `deleteAll`).

**Concurrency:** new shared state = static `ENGINE_LOCK`, static `REGISTERED_WORKLOADS`/`RUN_LISTENER`/`results` ConcurrentHashMaps, volatile `AtomicLong` channel. All mutation under lock or via concurrent collections; no check-then-act outside the lock. `executorSerializesConcurrentRunsAcrossStores` E2E exercises reload+purge on two different stores concurrently on the real engine — meaningful coverage of the shared collector/lock/registration map (deeper jcstress correctly deferred to feat-05). One residual theoretical exposure (non-blocking): the registered workload is reachable engine-wide, so an external `runWorkload` (not via this executor) could reset the purge count channel mid-read; unreachable through any current caller.

**Tests:** 22 new execution tests + shared fakes (`ExecutionTestFakes`, `FakeSavedEntityStore`, 4 repo fakes). Coverage: per-item failure continue, cancel-before-wipe (cache preserved), cancel-mid-loop, empty cache, null/missing inputs, snapshot isolation, FAILED/CANCELLED real-engine outcomes, purge count channel, genericity via fake store, concurrent cross-store serialization. Adapters tested against real `Saved*` caches.

**Style:** `ProcessingResult<T>` discipline throughout (validators log then return false-path errors; every method try/catch→`ProcessingResult.error(EXCEPTION,...)`); no streams/`var`/lambdas/Optional/enhanced-for in main code (tests use anonymous `Runnable`); import sections ordered java/mvn/core/own; UPPER_SNAKE constants; kebab workload/task/metric ids; English messages with periods and bracketed values.

**Missed-path check:** `grep -rn "reloadAll\|purgeAll\|deleteAll" src/main` — `reloadAll()` retained in all four `Saved*.java` (unused by commands; same precedent as post-feat-02a `SavedTokens.reloadAll`, documented in STATUS); `deleteAll()` called only inside the four adapters' `purge()`; no reload/purge path bypasses the engine. Repository impls' `Saved*` usage is the pre-existing update/delete cache-coherence path, not a reload/purge command path.

**Spike cleanup:** no `SavedTokensReload{Workload,Task,Executor}` remnants (`execution/` contains only the 11 generic files; grep clean).

## Verification produced by this reviewer

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS, Tests run: 98, Failures: 0, Errors: 0** (independently reproduced, ~12.5 s).
- `git diff --check` clean.
- Interface/implementation parity of all 10 commands vs `git show HEAD:` — verified individually.

## Findings

**Blocking:** none.

**Non-blocking observations:**
1. `Saved*.reloadAll()` methods remain as dead public API (no callers). Consistent with the feat-02a precedent and explicitly documented; a future cleanup step may remove them.
2. The purge count channel is technically reachable by any engine consumer calling `runWorkload("saved-<key>-purge")` directly, bypassing `SavedEntitiesExecutor`'s serialization — no such caller exists today; noted for feat-05/concurrency hardening awareness.
3. `rl-entities`/`pg-entities` fan-out now issues 4 sequential engine runs (one per entity) — correct and honest, slightly more verbose run-id output than before; acceptable.

## Re-review requirement

None — step approved as implemented.
