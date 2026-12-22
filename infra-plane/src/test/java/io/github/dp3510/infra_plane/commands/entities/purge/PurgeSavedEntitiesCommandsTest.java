package io.github.dp3510.infra_plane.commands.entities.purge;
// java
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.execution.ExecutionManagerModule;
import io.github.dp3510.core.execution.ExecutionWorkerPoolModule;
import io.github.dp3510.core.execution.CycleControllerModule;
import io.github.dp3510.core.execution.ExecutionSchedulerModule;
import io.github.dp3510.core.execution.ExecutionCancellationTokenModule;
import io.github.dp3510.core.execution.ExecutionMetricsRegistryModule;
import io.github.dp3510.core.execution.ExecutionProfileResolverModule;
import io.github.dp3510.core.execution.spi.ConfigurationResolverInt;
import io.github.dp3510.core.execution.spi.CycleControllerInt;
import io.github.dp3510.core.execution.spi.ExecutionSchedulerInt;
import io.github.dp3510.core.execution.spi.WorkerPoolInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationTokenInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionManagerInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionMetricsInt;
import io.github.dp3510.core.modules.ExecutionModule;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-wrapper tests for commands/entities/purge/* (st-36): each
// per-type purge command delegates to SavedEntitiesExecutor.purge on
// its own store adapter. The commands never return a result — the
// contract is (a) no exception escapes processing(), (b) without an
// execution engine the error path leaves the cache INTACT, and (c)
// with the real engine assembled the purge wipes exactly that store.
// The composite PurgeSavedEntitiesCommand must purge all four stores.
public class PurgeSavedEntitiesCommandsTest {

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        shutdownEngineQuietly();
        clearAllSavedStores();
    }

    @AfterEach
    public void tearDown(
    ) {
        shutdownEngineQuietly();
        clearAllSavedStores();
        ModuleManager.resetForTests();
    }

    // LAZY ENGINE — ModuleManager.getExecutionManager() assembles the
    // real engine on demand even without an explicit ExecutionModule
    // registration, so the purge commands succeed out of the box; this
    // pins that contract (the executor's "engine unavailable" error
    // branch is unreachable through the public command surface)
    @Test
    public void purgeCommandsAssembleEngineLazilyAndPurge(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        new PurgeSavedServicesCommand().processing();
        new PurgeSavedConfigsCommand().processing();
        new PurgeSavedReportsCommand().processing();
        new PurgeSavedTokensCommand().processing();

        assertTrue(SavedServices.keySet().isEmpty());
        assertTrue(SavedConfigs.keySet().isEmpty());
        assertTrue(SavedServiceReports.keySet().isEmpty());
        assertTrue(SavedTokens.keySet().isEmpty());
    }

    // HAPPY PATH — real engine: each command purges exactly its store
    @Test
    public void purgeServicesCommandPurgesOnlyServicesStore(
    ) {
        startEngine();
        seedAllStores();

        new PurgeSavedServicesCommand().processing();

        assertTrue(SavedServices.keySet().isEmpty(), "services store must be purged");
        assertEquals(1, SavedConfigs.keySet().size());
        assertEquals(1, SavedServiceReports.keySet().size());
        assertEquals(1, SavedTokens.keySet().size());
    }

    @Test
    public void purgeConfigsCommandPurgesOnlyConfigsStore(
    ) {
        startEngine();
        seedAllStores();

        new PurgeSavedConfigsCommand().processing();

        assertTrue(SavedConfigs.keySet().isEmpty(), "configs store must be purged");
        assertEquals(1, SavedServices.keySet().size());
        assertEquals(1, SavedServiceReports.keySet().size());
        assertEquals(1, SavedTokens.keySet().size());
    }

    @Test
    public void purgeReportsCommandPurgesOnlyReportsStore(
    ) {
        startEngine();
        seedAllStores();

        new PurgeSavedReportsCommand().processing();

        assertTrue(SavedServiceReports.keySet().isEmpty(), "reports store must be purged");
        assertEquals(1, SavedServices.keySet().size());
        assertEquals(1, SavedConfigs.keySet().size());
        assertEquals(1, SavedTokens.keySet().size());
    }

    @Test
    public void purgeTokensCommandPurgesOnlyTokensStore(
    ) {
        startEngine();
        seedAllStores();

        new PurgeSavedTokensCommand().processing();

        assertTrue(SavedTokens.keySet().isEmpty(), "tokens store must be purged");
        assertEquals(1, SavedServices.keySet().size());
        assertEquals(1, SavedConfigs.keySet().size());
        assertEquals(1, SavedServiceReports.keySet().size());
    }

    @Test
    public void compositeCommandPurgesAllFourStores(
    ) {
        startEngine();
        seedAllStores();

        new PurgeSavedEntitiesCommand().processing();

        assertTrue(SavedServices.keySet().isEmpty());
        assertTrue(SavedConfigs.keySet().isEmpty());
        assertTrue(SavedServiceReports.keySet().isEmpty());
        assertTrue(SavedTokens.keySet().isEmpty());
    }

    @Test
    public void purgeOfEmptyStoreCompletesWithoutThrowing(
    ) {
        startEngine();

        new PurgeSavedServicesCommand().processing();
        new PurgeSavedConfigsCommand().processing();
        new PurgeSavedReportsCommand().processing();
        new PurgeSavedTokensCommand().processing();

        assertTrue(SavedServices.keySet().isEmpty());
        assertTrue(SavedConfigs.keySet().isEmpty());
        assertTrue(SavedServiceReports.keySet().isEmpty());
        assertTrue(SavedTokens.keySet().isEmpty());
    }

    // HELPERS
    private void seedAllStores(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());
    }

    private void startEngine(
    ) {
        ModuleManager.setExecutionModule(new ExecutionModule());
        assertNotNullExecutionManager();
    }

    private void assertNotNullExecutionManager(
    ) {
        assertTrue(ModuleManager.getExecutionManager() != null,
            "ModuleManager.getExecutionManager() must assemble the real engine.");
    }

    private void shutdownEngineQuietly(
    ) {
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

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();
        SavedTokens.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
        SavedTokens.deleteAll();
    }
}
