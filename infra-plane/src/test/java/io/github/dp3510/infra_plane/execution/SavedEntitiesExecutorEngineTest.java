package io.github.dp3510.infra_plane.execution;
// java
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.execution.CycleControllerModule;
import io.github.dp3510.core.execution.ExecutionCancellationTokenModule;
import io.github.dp3510.core.execution.ExecutionManagerModule;
import io.github.dp3510.core.execution.ExecutionMetricsRegistryModule;
import io.github.dp3510.core.execution.ExecutionProfileResolverModule;
import io.github.dp3510.core.execution.ExecutionSchedulerModule;
import io.github.dp3510.core.execution.ExecutionWorkerPoolModule;
import io.github.dp3510.core.execution.models.WorkloadOutcome;
import io.github.dp3510.core.execution.models.WorkloadRunResult;
import io.github.dp3510.core.execution.spi.ConfigurationResolverInt;
import io.github.dp3510.core.execution.spi.CycleControllerInt;
import io.github.dp3510.core.execution.spi.ExecutionSchedulerInt;
import io.github.dp3510.core.execution.spi.WorkerPoolInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationTokenInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionManagerInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionMetricsInt;
import io.github.dp3510.core.modules.ExecutionModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// end-to-end proof that the saved-entity reload/purge workloads run on
// the REAL core execution engine — the production composition root is
// assembled via ModuleManager.getExecutionManager() exactly like core's
// own ExecutionEngineIntegrationTest, never a hand-built manager
public class SavedEntitiesExecutorEngineTest {

    private FakeTokensRepository repository;
    private MongoDBModuleState mongoState;
    private SpringRuntimeModule springRuntimeModule;
    private ExecutionTestFakes.FakeSpringApplicationRunner springRunner;

    @BeforeEach
    public void setUp(
    ) {
        clearAllSavedStores();
        this.mongoState = captureMongoDBModuleState();

        this.repository = new FakeTokensRepository();
        ModuleManager.addModule(Tokens_RepositoryInt.class, this.repository);
    }

    @AfterEach
    public void tearDown(
    ) {
        // the worker pool shutdown must run BEFORE the registry reset —
        // resetForTests clears the module entries but does not stop threads
        shutdownEngineQuietly();
        clearReloadPreconditions();
        ModuleManager.resetForTests();

        clearAllSavedStores();
    }

    // TESTS — reload through the real SavedTokens store adapter
    @Test
    public void executorRunsReloadWorkloadThroughTheEngine(
    ) {
        Token_Model reloadedA = new Token_Model();
        reloadedA.setId("token-a");
        Token_Model reloadedB = new Token_Model();
        reloadedB.setId("token-b");
        this.repository.place(reloadedA);
        this.repository.place(reloadedB);

        // stale cache entries — the reload must replace them with the
        // repository instances, proving the task actually re-fetched
        SavedTokens.add("token-a", new Token_Model());
        SavedTokens.add("token-b", new Token_Model());

        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(SavedTokensStoreAdapter.INSTANCE);

        assertTrue(reloadResult.getSuccess());
        assertNotNull(reloadResult.getData());
        assertEquals(2, SavedTokens.keySet().size());
        assertSame(reloadedA, SavedTokens.get("token-a"));
        assertSame(reloadedB, SavedTokens.get("token-b"));
    }

    @Test
    public void executorHandlesEmptyCache(
    ) {
        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(SavedTokensStoreAdapter.INSTANCE);

        assertTrue(reloadResult.getSuccess());
        assertEquals(0, SavedTokens.keySet().size());
    }

    @Test
    public void executorReturnsErrorOnFailedRunOutcome(
    ) {
        // a repository exception escapes fetchToken -> processTask ->
        // task FAILED -> workload FAILED; runWorkloadSync still returns
        // success+runId, so only the listener-captured outcome can tell
        this.repository.throwFetchFor("token-bad");
        this.repository.putToken("token-good");

        SavedTokens.add("token-bad", new Token_Model());
        SavedTokens.add("token-good", new Token_Model());

        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(SavedTokensStoreAdapter.INSTANCE);

        assertFalse(reloadResult.getSuccess());
        assertNotNull(reloadResult.getData());
    }

    @Test
    public void executorReturnsErrorOnCancelledRunOutcome(
    ) throws Exception {
        this.repository.putToken("token-slow-a");
        this.repository.putToken("token-slow-b");

        SavedTokens.add("token-slow-a", new Token_Model());
        SavedTokens.add("token-slow-b", new Token_Model());

        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        // park every repository fetch so the run is still active when
        // the cancellation arrives
        CountDownLatch fetchEntered = new CountDownLatch(1);
        CountDownLatch fetchRelease = new CountDownLatch(1);
        this.repository.blockFetches(fetchEntered, fetchRelease);

        AtomicReference<ProcessingResult<String>> reloadResultReference = new AtomicReference<>();
        Thread reloadThread = new Thread(new Runnable() {
            @Override
            public void run() {
                reloadResultReference.set(SavedEntitiesExecutor.reload(SavedTokensStoreAdapter.INSTANCE));
            }
        });
        reloadThread.start();

        assertTrue(fetchEntered.await(10L, TimeUnit.SECONDS), "the reload run never reached the repository fetch.");

        ProcessingResult<Boolean> cancelResult = manager.requestWorkloadCancellation("saved-tokens-reload", "test-cancel");
        assertTrue(cancelResult.getSuccess());

        fetchRelease.countDown();
        reloadThread.join(20000L);

        ProcessingResult<String> reloadResult = reloadResultReference.get();

        assertNotNull(reloadResult, "the reload thread did not finish.");
        assertFalse(reloadResult.getSuccess());
        assertNotNull(reloadResult.getData());
    }

    // TESTS — purge through the real engine
    @Test
    public void executorRunsPurgeWorkloadThroughTheEngine(
    ) {
        SavedTokens.add("token-a", new Token_Model());
        SavedTokens.add("token-b", new Token_Model());
        SavedTokens.add("token-c", new Token_Model());

        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<SavedEntitiesPurgeResult> purgeResult = SavedEntitiesExecutor.purge(SavedTokensStoreAdapter.INSTANCE);

        assertTrue(purgeResult.getSuccess());
        assertNotNull(purgeResult.getData());
        assertEquals(3L, purgeResult.getData().getPurgedElements());
        assertNotNull(purgeResult.getData().getWorkloadRunId());
        assertEquals(0, SavedTokens.keySet().size());
    }

    @Test
    public void executorHandlesPurgeOfEmptyCache(
    ) {
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<SavedEntitiesPurgeResult> purgeResult = SavedEntitiesExecutor.purge(SavedTokensStoreAdapter.INSTANCE);

        assertTrue(purgeResult.getSuccess());
        assertEquals(0L, purgeResult.getData().getPurgedElements());
    }

    // TESTS — genericity: a non-token store runs the same engine path
    // without any repository module (the fake store is the whole
    // backend), proving the workload/task/executor are entity-agnostic
    @Test
    public void executorRunsReloadAndPurgeForAFakeStore(
    ) {
        FakeSavedEntityStore store = new FakeSavedEntityStore("fakekind", "Saved fake kind");
        store.put("fake-a");
        store.put("fake-b");

        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(store);

        assertTrue(reloadResult.getSuccess());
        assertEquals(2, store.size());
        assertEquals("refetched:fake-a", store.cachedValue("fake-a"));

        ProcessingResult<SavedEntitiesPurgeResult> purgeResult = SavedEntitiesExecutor.purge(store);

        assertTrue(purgeResult.getSuccess());
        assertEquals(2L, purgeResult.getData().getPurgedElements());
        assertEquals(0, store.size());
    }

    @Test
    public void executorSerializesConcurrentRunsAcrossStores(
    ) throws Exception {
        // ENGINE_LOCK must serialize reload+purge submissions — two
        // concurrent calls on DIFFERENT stores both complete with their
        // own honest outcome and never mix run ids or counts
        FakeSavedEntityStore reloadStore = new FakeSavedEntityStore("alpha", "Saved alpha");
        FakeSavedEntityStore purgeStore = new FakeSavedEntityStore("beta", "Saved beta");
        reloadStore.put("item-1");
        purgeStore.put("item-x");
        purgeStore.put("item-y");

        prepareReloadPreconditions();
        LxExecutionManagerInt manager = freshEngine(new ExecutionModule());
        assertNotNull(manager);

        AtomicReference<ProcessingResult<String>> reloadReference = new AtomicReference<>();
        AtomicReference<ProcessingResult<SavedEntitiesPurgeResult>> purgeReference = new AtomicReference<>();

        Thread reloadThread = new Thread(new Runnable() {
            @Override
            public void run() {
                reloadReference.set(SavedEntitiesExecutor.reload(reloadStore));
            }
        });
        Thread purgeThread = new Thread(new Runnable() {
            @Override
            public void run() {
                purgeReference.set(SavedEntitiesExecutor.purge(purgeStore));
            }
        });

        reloadThread.start();
        purgeThread.start();
        reloadThread.join(20000L);
        purgeThread.join(20000L);

        ProcessingResult<String> reloadResult = reloadReference.get();
        ProcessingResult<SavedEntitiesPurgeResult> purgeResult = purgeReference.get();

        assertNotNull(reloadResult, "the reload thread did not finish.");
        assertNotNull(purgeResult, "the purge thread did not finish.");
        assertTrue(reloadResult.getSuccess());
        assertTrue(purgeResult.getSuccess());
        assertEquals(1, reloadStore.size());
        assertEquals("refetched:item-1", reloadStore.cachedValue("item-1"));
        assertEquals(0, purgeStore.size());
        assertEquals(2L, purgeResult.getData().getPurgedElements());
    }

    // TESTS — st-10: bounded FIFO eviction in the run-result collector
    // (C8/F8) and per-engine collector isolation (F9)
    @Test
    public void runResultCollectorEvictsOldestBeyondBound(
    ) {
        SavedEntitiesExecutor.RunResultCollector collector = new SavedEntitiesExecutor.RunResultCollector();
        int bound = SavedEntitiesExecutor.RUN_RESULT_MAP_BOUND;
        int totalResults = bound + 40;

        for (int i = 0; i < totalResults; i++)
            collector.onWorkloadFinished(runResult("run-" + i));

        // keeps the newest `bound` entries: run-(totalResults-bound)
        // is the eldest survivor, everything older was evicted
        int eldestSurvivor = totalResults - bound;

        assertNull(collector.awaitResult("run-" + (eldestSurvivor - 1), 50L), "the eldest straggler must be evicted first.");
        assertNotNull(collector.awaitResult("run-" + eldestSurvivor, 50L), "the eldest survivor must still be captured.");
        assertNotNull(collector.awaitResult("run-" + (totalResults - 1), 50L), "the newest result must always survive.");
    }

    @Test
    public void runResultCollectorKeepsNewestResultsOnOverflow(
    ) {
        // regression for the old clear(): a burst of stragglers must
        // evict oldest-only — recent outcomes awaiting their poll, and
        // the just-captured result itself, survive
        SavedEntitiesExecutor.RunResultCollector collector = new SavedEntitiesExecutor.RunResultCollector();
        int bound = SavedEntitiesExecutor.RUN_RESULT_MAP_BOUND;

        for (int i = 0; i < bound; i++)
            collector.onWorkloadFinished(runResult("straggler-" + i));

        collector.onWorkloadFinished(runResult("awaited-run"));

        assertNotNull(collector.awaitResult("awaited-run", 50L), "the just-captured result must survive the overflow.");
        assertNotNull(collector.awaitResult("straggler-" + (bound - 1), 50L), "recent stragglers must survive — no clear-all.");
        assertNull(collector.awaitResult("straggler-0", 50L), "the eldest entry is the eviction candidate.");
    }

    @Test
    public void executorIsolatesRunResultsAcrossEngineRecreation(
    ) {
        // engine re-creation restarts run ids at 1; the per-engine
        // collector swap (st-10/F9) means a stale callback from the
        // dead engine can never satisfy — or corrupt — a new-engine
        // run's outcome resolution
        SavedTokens.add("token-old", new Token_Model());

        LxExecutionManagerInt firstManager = freshEngine(new ExecutionModule());
        assertNotNull(firstManager);

        ProcessingResult<SavedEntitiesPurgeResult> firstPurge = SavedEntitiesExecutor.purge(SavedTokensStoreAdapter.INSTANCE);
        assertTrue(firstPurge.getSuccess());
        assertEquals(1L, firstPurge.getData().getPurgedElements());

        LxExecutionManagerInt secondManager = freshEngine(new ExecutionModule());
        assertNotNull(secondManager);

        SavedTokens.add("token-new", new Token_Model());

        ProcessingResult<SavedEntitiesPurgeResult> secondPurge = SavedEntitiesExecutor.purge(SavedTokensStoreAdapter.INSTANCE);
        assertTrue(secondPurge.getSuccess());
        assertEquals(1L, secondPurge.getData().getPurgedElements());
        assertEquals(0, SavedTokens.keySet().size());
    }

    // TOOLS
    private WorkloadRunResult runResult(
        String runId
    ) {
        return new WorkloadRunResult(runId, "test-workload", WorkloadOutcome.COMPLETED, 0L, 1, 1, 0, 0, 0L, "");
    }

    // the reload guard (saved-entities-guards step) requires BOTH a
    // running SpringRuntimeModule AND effective mongo availability
    // (MONGO_DB_USE && wereLoaded) before any workload is registered;
    // the 3-arg test constructor plus launchInitial() satisfies the
    // running check without a secret reseed or env refresh, so the
    // injected fakes stay in place
    private void prepareReloadPreconditions(
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(true, null, null, null,
                null, null, null, null, null),
            true));

        this.springRunner = new ExecutionTestFakes.FakeSpringApplicationRunner();
        this.springRuntimeModule = new SpringRuntimeModule(
            new ExecutionTestFakes.FakeDataLoadController(),
            new ExecutionTestFakes.FakeDataLoadController(),
            this.springRunner
        );

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());
    }

    private void clearReloadPreconditions(
    ) {
        if (this.springRuntimeModule != null)
            this.springRuntimeModule.stop();

        ModuleManager.removeAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY);

        restoreMongoDBModuleState(this.mongoState);

        this.springRuntimeModule = null;
        this.springRunner = null;
    }

    private LxExecutionManagerInt freshEngine(
        ExecutionModule executionModule
    ) {
        shutdownEngineQuietly();
        ModuleManager.setExecutionModule(executionModule);

        LxExecutionManagerInt manager = ModuleManager.getExecutionManager();

        assertNotNull(manager, "ModuleManager.getExecutionManager() must assemble the real engine.");

        return manager;
    }

    private void clearAllSavedStores() {
        // deleteAll() wipes both maps (entities + lastActivity) under the
        // class monitor — lastActivityList() returns a snapshot since fix-01
        // so it can no longer be cleared through the public accessor;
        // resetPerformanceConfig drops the cached InfraPlanePerformanceModule
        // holder so no stale instance leaks across tests
        SavedTokens.resetPerformanceConfig();
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedTokens.deleteAll();
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
    }

    private void shutdownEngineQuietly() {
        WorkerPoolInt workerPool = ModuleManager.getModule(WorkerPoolInt.class);

        if (workerPool != null)
            workerPool.shutdown(1500L);

        ModuleManager.removeModule(LxExecutionManagerInt.class);
        ModuleManager.removeModule(ExecutionManagerModule.class);
        ModuleManager.removeModule(WorkerPoolInt.class);
        ModuleManager.removeModule(ExecutionWorkerPoolModule.class);
        ModuleManager.removeModule(ExecutionSchedulerInt.class);
        ModuleManager.removeModule(ExecutionSchedulerModule.class);
        ModuleManager.removeModule(CycleControllerInt.class);
        ModuleManager.removeModule(CycleControllerModule.class);
        ModuleManager.removeModule(ConfigurationResolverInt.class);
        ModuleManager.removeModule(ExecutionProfileResolverModule.class);
        ModuleManager.removeModule(LxExecutionMetricsInt.class);
        ModuleManager.removeModule(ExecutionMetricsRegistryModule.class);
        ModuleManager.removeModule(LxCancellationTokenInt.class);
        ModuleManager.removeModule(ExecutionCancellationTokenModule.class);
    }
}
