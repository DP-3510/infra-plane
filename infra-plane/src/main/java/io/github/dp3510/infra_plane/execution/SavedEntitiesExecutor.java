package io.github.dp3510.infra_plane.execution;
// java
import java.util.LinkedHashMap;
import java.util.concurrent.ConcurrentHashMap;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.execution.models.TaskRunResult;
import io.github.dp3510.core.execution.models.WorkloadOutcome;
import io.github.dp3510.core.execution.models.WorkloadRunResult;
import io.github.dp3510.core.interfaces.execution.LxExecutionListenerInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionManagerInt;
import io.github.dp3510.core.interfaces.execution.LxWorkloadInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;

// submits the saved-entity reload/purge workloads to the core execution
// engine — the generalized form of the feat-02a spike executor, shared
// by every SavedEntityStoreInt module (tokens, services, configs,
// reports). Each workload is registered ONCE per engine instance
// (identity-checked so an engine re-creation re-registers cleanly) and
// a per-engine run-result collector listener stays attached for that
// engine's lifetime — per-run outcomes are correlated by workload run
// id, so concurrent or repeated calls never mix results and no
// listener state accumulates per call. Run ids are per-engine
// sequences that restart at 1 on re-creation, so each engine instance
// gets its OWN collector (engineBinding): a late callback from a dead
// engine deposits into an orphaned collector no awaitResult reads,
// which closes the stale-result window a shared clear() could not
// (st-10 / concurrency-audit F9).
//
// Outcome honesty: runWorkloadSync returns success+runId after a
// bounded drain wait REGARDLESS of the WorkloadOutcome (FAILED/
// CANCELLED/TERMINATED all still return success), and terminal runs
// leave the active-run table so fetchWorkloadStates cannot recover the
// outcome afterwards. The only outcome channel is
// LxExecutionListenerInt — the collector captures it here and reload()/
// purge() report success ONLY on WorkloadOutcome.COMPLETED.
//
// Concurrency: ENGINE_LOCK serializes every engine submission (one
// saved-entity run in flight at a time keeps the run-id -> outcome
// correlation trivially correct); registeredWorkloads is a
// ConcurrentHashMap because it is read on every call, and the whole
// check-register-run sequence runs under the lock anyway.
public final class SavedEntitiesExecutor {

    // CONSTANTS
    private static final long RUN_RESULT_AWAIT_MILLIS = 2000L;
    private static final long RUN_RESULT_POLL_MILLIS = 10L;
    // package-private for the collector bound test (st-10)
    static final int RUN_RESULT_MAP_BOUND = 128;
    private static final long NO_COUNT_RECORDED = -1L;

    // VARIABLES
    private static final Object ENGINE_LOCK = new Object();
    // guarded by ENGINE_LOCK — every read/write happens inside a
    // reload()/purge() synchronized block
    private static EngineBinding engineBinding;
    private static final ConcurrentHashMap<String, RegisteredWorkload> REGISTERED_WORKLOADS = new ConcurrentHashMap<>();

    // CONSTRUCTORS
    private SavedEntitiesExecutor(

    ) {
    }

    // OTHER — reload
    public static ProcessingResult<String> reload(
        SavedEntityStoreInt store
    ) {
        synchronized (ENGINE_LOCK) {
            try {
                if (store == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Variable [store] is null.");
                    return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
                }

                LxExecutionManagerInt executionManager = ModuleManager.getExecutionManager();

                if (executionManager == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Execution manager is not available.");

                // reload precondition: the reload task wipes the RAM cache
                // BEFORE re-fetching each id through the repository beans,
                // which only exist while the spring application context is
                // running — without this guard a stopped context would
                // leave every cache silently EMPTY (the wipe is not healed
                // by a later $ spring-start). Declared residual
                // limitation: with MONGO_DB_USE=true but the client build
                // failed (missing auth secrets / SSL), the statics check
                // still passes — the factory bean lives in the spring
                // context and a client-availability probe cannot be wired
                // here without a circular dependency on the spring runtime
                SpringRuntimeModule springRuntime = SpringRuntimeModule.get();

                if (springRuntime == null || !springRuntime.isRunning())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, the spring application context is not running.");

                // effective mongo availability, NOT wereLoaded alone:
                // MongoDBModule_EnvLoader.validate() returns true early on
                // MONGO_DB_USE=false, leaving wereLoaded=true with a null
                // config — the reload refetch would then fail per item.
                // ONE volatile state read keeps the flag and the config
                // from the same published snapshot
                MongoDBModuleState mongoState = MongoDBModule.state();
                if (!Boolean.TRUE.equals(mongoState.getConfig().getMongoDbUse()) || !mongoState.getWereLoaded())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, MongoDB is not available (MONGO_DB_USE=false or configurations not loaded).");

                SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(store);

                ProcessingResult<Boolean> registerResult = ensureWorkloadRegistered(executionManager, workload, store);

                if (!registerResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register the " + store.getStoreName().toLowerCase() + " reload workload.");

                ProcessingResult<String> runResult = executionManager.runWorkloadSync(workload.getWorkloadId());

                if (!runResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to run the " + store.getStoreName().toLowerCase() + " reload workload.");

                String runId = runResult.getData();

                if (runId == null)
                    return ProcessingResult.error(LogStatus.ERROR, store.getStoreName() + " reload run returned no run id.");

                return resolveRunOutcome(runId, store.getStoreName() + " reload");
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reloading saved entities through the execution engine.", e);
            }
        }
    }

    // OTHER — purge
    public static ProcessingResult<SavedEntitiesPurgeResult> purge(
        SavedEntityStoreInt store
    ) {
        synchronized (ENGINE_LOCK) {
            try {
                if (store == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Variable [store] is null.");
                    return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
                }

                LxExecutionManagerInt executionManager = ModuleManager.getExecutionManager();

                if (executionManager == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Execution manager is not available.");

                SavedEntitiesPurgeWorkload workload = new SavedEntitiesPurgeWorkload(store);

                ProcessingResult<Boolean> registerResult = ensureWorkloadRegistered(executionManager, workload, store);

                if (!registerResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register the " + store.getStoreName().toLowerCase() + " purge workload.");

                ProcessingResult<String> runResult = executionManager.runWorkloadSync(workload.getWorkloadId());

                if (!runResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to run the " + store.getStoreName().toLowerCase() + " purge workload.");

                String runId = runResult.getData();

                if (runId == null)
                    return ProcessingResult.error(LogStatus.ERROR, store.getStoreName() + " purge run returned no run id.");

                ProcessingResult<String> outcomeResult = resolveRunOutcome(runId, store.getStoreName() + " purge");

                if (!outcomeResult.getSuccess())
                    return ProcessingResult.error(outcomeResult.getLogStatus(), outcomeResult.getMessage());

                // the purged count travels through the registered
                // workload's per-run channel — COMPLETED guarantees the
                // task ran to the end, but a missing count is still
                // reported honestly instead of guessed
                LxWorkloadInt registeredWorkload = fetchRegisteredWorkload(workload.getWorkloadId());
                long purgedElements = registeredWorkload instanceof SavedEntitiesPurgeWorkload
                    ? ((SavedEntitiesPurgeWorkload) registeredWorkload).fetchLastPurgedCount()
                    : NO_COUNT_RECORDED;

                if (purgedElements < 0L)
                    return ProcessingResult.error(LogStatus.ERROR, store.getStoreName() + " purge run [" + runId + "] completed without a recorded purged count.");

                return ProcessingResult.success(LogStatus.INFO, store.getStoreName() + " purge workload run finished.", new SavedEntitiesPurgeResult(runId, purgedElements));
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while purging saved entities through the execution engine.", e);
            }
        }
    }

    // VALIDATORS
    private static ProcessingResult<Boolean> ensureWorkloadRegistered(
        LxExecutionManagerInt executionManager,
        LxWorkloadInt workload,
        SavedEntityStoreInt store
    ) {
        try {
            String workloadId = workload.getWorkloadId();
            RegisteredWorkload existing = REGISTERED_WORKLOADS.get(workloadId);

            // identity check covers engine re-creation (tests,
            // resetForTests): a new manager instance means the old
            // registration died with the old engine; a different store
            // instance under the same workload id means the registered
            // workload would snapshot/purge the wrong cache
            if (existing != null && existing.manager == executionManager && existing.store == store)
                return ProcessingResult.success(LogStatus.INFO, "Workload [" + workloadId + "] already registered.", true);

            if (existing != null && existing.manager == executionManager) {
                // same engine, different store instance — swap the
                // registration; ENGINE_LOCK guarantees no run is in
                // flight, so unregister+register cannot race a run.
                // The map entry is dropped FIRST so a failed re-register
                // cannot leave a stale "already registered" record for a
                // workload that is no longer attached to the engine
                REGISTERED_WORKLOADS.remove(workloadId);
                executionManager.unregisterWorkload(workloadId);
            }

            // one collector per engine instance — swapped here when
            // the engine changed so stale callbacks from a dead engine
            // can never satisfy a new-engine run (run ids restart at 1
            // per engine). Called on EVERY registration, not only on
            // engine change, so the first registration binds too.
            EngineBinding binding = engineBindingFor(executionManager);

            ProcessingResult<String> registerResult = executionManager.registerWorkload(workload);

            if (!registerResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot register the workload [" + workloadId + "]: " + registerResult.getMessage());

            ProcessingResult<String> listenerResult = executionManager.addRunListener(workloadId, binding.collector);

            if (!listenerResult.getSuccess()) {
                executionManager.unregisterWorkload(workloadId);
                return ProcessingResult.error(LogStatus.ERROR, "Cannot attach the run listener for workload [" + workloadId + "].");
            }

            REGISTERED_WORKLOADS.put(workloadId, new RegisteredWorkload(executionManager, workload, store));

            return ProcessingResult.success(LogStatus.INFO, "Workload [" + workloadId + "] registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering workload [" + workload.getWorkloadId() + "].", e);
        }
    }

    private static LxWorkloadInt fetchRegisteredWorkload(
        String workloadId
    ) {
        RegisteredWorkload registered = REGISTERED_WORKLOADS.get(workloadId);
        return registered == null ? null : registered.workload;
    }

    // returns the collector binding for the given engine instance,
    // swapping in a fresh collector when the engine changed —
    // ENGINE_LOCK serializes every caller, so the swap cannot race a
    // submission or an awaitResult poll
    private static EngineBinding engineBindingFor(
        LxExecutionManagerInt executionManager
    ) {
        if (engineBinding == null || engineBinding.manager != executionManager)
            engineBinding = new EngineBinding(executionManager);

        return engineBinding;
    }

    // TOOLS — outcome resolution
    private static ProcessingResult<String> resolveRunOutcome(
        String runId,
        String runDescription
    ) {
        try {
            EngineBinding binding = engineBinding;

            if (binding == null)
                return ProcessingResult.error(LogStatus.ERROR, runDescription + " run [" + runId + "] has no result collector — the engine binding was never established.");

            WorkloadRunResult workloadResult = binding.collector.awaitResult(runId, RUN_RESULT_AWAIT_MILLIS);

            if (workloadResult == null)
                return ProcessingResult.error(LogStatus.WARNING, runDescription + " run [" + runId + "] did not reach a terminal state within the sync drain budget; the run may still be active — outcome unknown, check [$ exe-status].", runId);

            if (workloadResult.getOutcome() != WorkloadOutcome.COMPLETED)
                return ProcessingResult.error(LogStatus.ERROR, runDescription + " run [" + runId + "] finished with outcome [" + workloadResult.getOutcome() + "]: " + workloadResult.getErrorMessage(), runId);

            return ProcessingResult.success(LogStatus.INFO, runDescription + " workload run finished.", runId);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving the " + runDescription + " run outcome.", e);
        }
    }

    // nested registration record — manager identity + workload + store
    // are all needed: the manager for the re-creation check, the
    // workload for the purge count channel, the store for the
    // same-engine-different-store swap check
    private static final class RegisteredWorkload {

        private final LxExecutionManagerInt manager;
        private final LxWorkloadInt workload;
        private final SavedEntityStoreInt store;

        private RegisteredWorkload(
            LxExecutionManagerInt manager,
            LxWorkloadInt workload,
            SavedEntityStoreInt store
        ) {
            this.manager = manager;
            this.workload = workload;
            this.store = store;
        }
    }

    // nested engine binding — ONE collector per engine instance.
    // Run ids are per-engine sequences that restart at 1 on engine
    // re-creation, so a collector captured on a dead engine must never
    // satisfy a new-engine run: engineBindingFor swaps the binding and
    // a late old-engine callback deposits into the orphaned collector,
    // which no awaitResult ever reads again (st-10 / audit F9)
    private static final class EngineBinding {

        private final LxExecutionManagerInt manager;
        private final RunResultCollector collector;

        private EngineBinding(
            LxExecutionManagerInt manager
        ) {
            this.manager = manager;
            this.collector = new RunResultCollector();
        }
    }

    // nested listener — captures every finished workload run into a
    // run-id-keyed bounded FIFO map; onWorkloadFinished may fire before
    // OR after the sync latch counts down (core notifies listeners
    // around the aggregation listener's countDown), so awaitResult
    // polls briefly instead of assuming the result is already visible.
    // Package-private (not private) so the same-package engine test can
    // exercise the bound eviction directly.
    //
    // Bounded eviction (st-10 / C8+F8): the map is a LinkedHashMap in
    // insertion order under collectorLock; a capture that would exceed
    // RUN_RESULT_MAP_BOUND evicts the ELDEST entries only — the
    // just-captured newest result always survives, where the old
    // clear() wiped every outcome including results still awaited by
    // in-flight runs. Entries are removed on read, so only timed-out
    // runs leave stragglers; a straggler evicted before its next poll
    // degrades to the honest "outcome unknown" WARNING, never a wrong
    // result.
    static final class RunResultCollector implements LxExecutionListenerInt {

        private final Object collectorLock = new Object();
        private final LinkedHashMap<String, WorkloadRunResult> results = new LinkedHashMap<>();

        @Override
        public void onTaskRunFinished(
            TaskRunResult result
        ) {
        }

        @Override
        public void onWorkloadFinished(
            WorkloadRunResult result
        ) {
            try {
                if (result == null || result.getWorkloadRunId() == null)
                    return;

                synchronized (this.collectorLock) {
                    this.results.put(result.getWorkloadRunId(), result);

                    // bounded FIFO — evict eldest until back under the
                    // bound; the lock makes the check-then-evict atomic
                    // even if the engine ever calls listeners on
                    // multiple threads
                    while (this.results.size() > RUN_RESULT_MAP_BOUND) {
                        String eldestRunId = this.results.keySet().iterator().next();
                        this.results.remove(eldestRunId);
                    }
                }
            }
            catch (Exception e) {
                ProcessingResult.error(LogStatus.EXCEPTION, "Exception while collecting the saved entities run result.", e);
            }
        }

        WorkloadRunResult awaitResult(
            String runId,
            long timeoutMillis
        ) {
            try {
                long deadlineNanos = System.nanoTime() + timeoutMillis * 1000000L;

                while (System.nanoTime() < deadlineNanos) {
                    WorkloadRunResult result = removeResult(runId);

                    if (result != null)
                        return result;

                    try {
                        Thread.sleep(RUN_RESULT_POLL_MILLIS);
                    }
                    catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return null;
                    }
                }

                return removeResult(runId);
            }
            catch (Exception e) {
                ProcessingResult.error(LogStatus.EXCEPTION, "Exception while awaiting the saved entities run result.", e);
                return null;
            }
        }

        private WorkloadRunResult removeResult(
            String runId
        ) {
            synchronized (this.collectorLock) {
                return this.results.remove(runId);
            }
        }
    }
}
