package io.github.dp3510.infra_plane.execution;
// java
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.execution.models.WorkloadStateSnapshot;
import io.github.dp3510.core.interfaces.execution.LxExecutionListenerInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionManagerInt;
import io.github.dp3510.core.interfaces.execution.LxWorkloadInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.MongoStaticsSnapshot;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBStatics;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBStatics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the reload precondition added by the saved-entities-guards
// step: SavedEntitiesExecutor.reload must reject BEFORE registering
// any workload when (a) no SpringRuntimeModule is registered, (b) the
// registered module's context is not running (never launched or
// stopped), or (c) mongo is effectively unavailable —
// MONGO_DB_USE=false even though WERE_LOADED=true (the
// MongoDBModule_EnvLoader early-true validate() case) or
// WERE_LOADED=false. purge() is deliberately NOT guarded: it is a
// RAM-only operation and must keep working while spring is stopped —
// proven here by a purge that reaches workload registration with every
// guard condition violated. A recording fake execution manager
// replaces the real engine so "before registering workloads" is
// asserted by counters, not inferred
public class SavedEntitiesReloadGuardTest {

    private MongoStaticsSnapshot mongoStatics;
    private RecordingExecutionManager executionManager;
    private SpringRuntimeModule springRuntimeModule;
    private ExecutionTestFakes.FakeSpringApplicationRunner springRunner;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoStatics = captureMongoDBStatics();
        clearMongoStatics();

        this.executionManager = new RecordingExecutionManager();
        ModuleManager.addModule(LxExecutionManagerInt.class, this.executionManager);
    }

    @AfterEach
    public void tearDown(
    ) {
        if (this.springRuntimeModule != null)
            this.springRuntimeModule.stop();

        ModuleManager.removeAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY);
        restoreMongoDBStatics(this.mongoStatics);
        ModuleManager.resetForTests();

        this.springRuntimeModule = null;
        this.springRunner = null;
    }

    // TESTS — spring runtime guard
    @Test
    public void reloadRejectsWhenNoSpringRuntimeModuleIsRegistered(
    ) {
        setMongoAvailable();

        ProcessingResult<String> result = SavedEntitiesExecutor.reload(new FakeSavedEntityStore("kind", "Saved kind"));

        assertGuardRejected(result, "spring application context is not running");
        assertNoEngineCalls();
    }

    @Test
    public void reloadRejectsWhenTheSpringContextWasNeverLaunched(
    ) {
        setMongoAvailable();
        registerSpringRuntime(false);

        ProcessingResult<String> result = SavedEntitiesExecutor.reload(new FakeSavedEntityStore("kind", "Saved kind"));

        assertGuardRejected(result, "spring application context is not running");
        assertNoEngineCalls();
    }

    @Test
    public void reloadRejectsAfterTheSpringContextWasStopped(
    ) {
        setMongoAvailable();
        registerSpringRuntime(true);

        ProcessingResult<Boolean> stopResult = this.springRuntimeModule.stop();
        assertTrue(stopResult.getSuccess());
        assertFalse(this.springRuntimeModule.isRunning());

        ProcessingResult<String> result = SavedEntitiesExecutor.reload(new FakeSavedEntityStore("kind", "Saved kind"));

        assertGuardRejected(result, "spring application context is not running");
        assertNoEngineCalls();
    }

    // TESTS — effective mongo availability guard
    @Test
    public void reloadRejectsWhenMongoDbUseIsDisabledEvenThoughConfigurationsLoaded(
    ) {
        // WERE_LOADED=true with MONGO_DB_USE=false is exactly what
        // MongoDBModule_EnvLoader.validate() produces — the guard must
        // check the EFFECTIVE availability, not WERE_LOADED alone
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_USE = false;
        registerSpringRuntime(true);

        ProcessingResult<String> result = SavedEntitiesExecutor.reload(new FakeSavedEntityStore("kind", "Saved kind"));

        assertGuardRejected(result, "MongoDB is not available");
        assertNoEngineCalls();
    }

    @Test
    public void reloadRejectsWhenMongoConfigurationsWereNotLoaded(
    ) {
        MongoDBModule.WERE_LOADED = false;
        MongoDBModule.MONGO_DB_USE = true;
        registerSpringRuntime(true);

        ProcessingResult<String> result = SavedEntitiesExecutor.reload(new FakeSavedEntityStore("kind", "Saved kind"));

        assertGuardRejected(result, "MongoDB is not available");
        assertNoEngineCalls();
    }

    // TESTS — input validation still precedes every guard
    @Test
    public void reloadRejectsANullStoreBeforeTouchingTheGuards(
    ) {
        ProcessingResult<String> result = SavedEntitiesExecutor.reload(null);

        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertNoEngineCalls();
    }

    // TESTS — purge is deliberately unguarded: with NO spring runtime,
    // mongo disabled AND a failing engine run, purge still reaches
    // workload registration — the guard must not leak into the RAM-only
    // path
    @Test
    public void purgeBypassesEveryReloadGuardAndReachesTheEngine(
    ) {
        // mongo fully unavailable + no spring module registered
        MongoDBModule.WERE_LOADED = false;
        MongoDBModule.MONGO_DB_USE = false;
        this.executionManager.failRunWorkloadSync = true;

        ProcessingResult<SavedEntitiesPurgeResult> result = SavedEntitiesExecutor.purge(new FakeSavedEntityStore("kind", "Saved kind"));

        assertNotNull(result);
        assertFalse(result.getSuccess(), "The fake engine run fails, but only AFTER registration — the purge guard must not fire.");
        assertEquals(1, this.executionManager.registerWorkloadCalls, "purge must register its workload even with every reload guard violated.");
        assertEquals(1, this.executionManager.addRunListenerCalls);
        assertEquals(1, this.executionManager.runWorkloadSyncCalls);
    }

    // TOOLS
    private void setMongoAvailable(
    ) {
        MongoDBModule.MONGO_DB_USE = true;
        MongoDBModule.WERE_LOADED = true;
    }

    private void registerSpringRuntime(
        boolean launch
    ) {
        this.springRunner = new ExecutionTestFakes.FakeSpringApplicationRunner();
        this.springRuntimeModule = new SpringRuntimeModule(
            new ExecutionTestFakes.FakeDataLoadController(),
            new ExecutionTestFakes.FakeDataLoadController(),
            this.springRunner
        );

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        if (launch) {
            ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
            assertTrue(launchResult.getSuccess());
            assertTrue(this.springRuntimeModule.isRunning());
        }
    }

    private static void assertGuardRejected(
        ProcessingResult<String> result,
        String expectedMessagePart
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertTrue(result.getMessage().contains(expectedMessagePart),
            "Expected the guard error [" + expectedMessagePart + "], got: " + result.getMessage());
    }

    private void assertNoEngineCalls(
    ) {
        assertEquals(0, this.executionManager.registerWorkloadCalls, "The guard must fire before workload registration.");
        assertEquals(0, this.executionManager.addRunListenerCalls);
        assertEquals(0, this.executionManager.runWorkloadCalls);
        assertEquals(0, this.executionManager.runWorkloadSyncCalls);
    }

    private static void clearMongoStatics(
    ) {
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
        MongoDBModule.WERE_LOADED = false;
    }

    // nested recording manager — every engine entry point is counted;
    // registerWorkload/addRunListener succeed so a guard bypass would be
    // observable, runWorkloadSync fails fast so the purge test does not
    // wait on the run-result drain budget
    private static class RecordingExecutionManager implements LxExecutionManagerInt {

        private int registerWorkloadCalls;
        private int unregisterWorkloadCalls;
        private int addRunListenerCalls;
        private int runWorkloadCalls;
        private int runWorkloadSyncCalls;
        private boolean failRunWorkloadSync;

        @Override
        public ProcessingResult<String> registerWorkload(
            LxWorkloadInt workload
        ) {
            this.registerWorkloadCalls++;
            return ProcessingResult.success(LogStatus.INFO, "Workload registered.", workload.getWorkloadId());
        }

        @Override
        public ProcessingResult<Boolean> unregisterWorkload(
            String workloadId
        ) {
            this.unregisterWorkloadCalls++;
            return ProcessingResult.success(LogStatus.INFO, "Workload unregistered.", true);
        }

        @Override
        public ProcessingResult<String> runWorkload(
            String workloadId
        ) {
            this.runWorkloadCalls++;
            return ProcessingResult.error(LogStatus.ERROR, "Not supported by the recording manager.");
        }

        @Override
        public ProcessingResult<String> runWorkloadSync(
            String workloadId
        ) {
            this.runWorkloadSyncCalls++;

            if (this.failRunWorkloadSync)
                return ProcessingResult.error(LogStatus.ERROR, "Recording manager run failure.");

            return ProcessingResult.success(LogStatus.INFO, "Run finished.", "run-1");
        }

        @Override
        public ProcessingResult<Boolean> requestWorkloadCancellation(
            String workloadRunId,
            String reason
        ) {
            return ProcessingResult.error(LogStatus.ERROR, "Not supported by the recording manager.");
        }

        @Override
        public ProcessingResult<Boolean> requestGlobalShutdown(
            long drainTimeoutMillis
        ) {
            return ProcessingResult.error(LogStatus.ERROR, "Not supported by the recording manager.");
        }

        @Override
        public ProcessingResult<List<WorkloadStateSnapshot>> fetchWorkloadStates() {
            return ProcessingResult.success(LogStatus.INFO, "No workload states.", new java.util.ArrayList<WorkloadStateSnapshot>());
        }

        @Override
        public ProcessingResult<Boolean> awaitTermination(
            long timeoutMillis
        ) {
            return ProcessingResult.error(LogStatus.ERROR, "Not supported by the recording manager.");
        }

        @Override
        public ProcessingResult<String> addRunListener(
            String workloadRunId,
            LxExecutionListenerInt listener
        ) {
            this.addRunListenerCalls++;
            return ProcessingResult.success(LogStatus.INFO, "Listener attached.", workloadRunId);
        }
    }
}
