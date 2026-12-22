package io.github.dp3510.infra_plane.commands.entities.reload;
// java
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
import io.github.dp3510.infra_plane.execution.ExecutionTestFakes;
import io.github.dp3510.infra_plane.execution.FakeConfigsRepository;
import io.github.dp3510.infra_plane.execution.FakeServiceReportsRepository;
import io.github.dp3510.infra_plane.execution.FakeServicesRepository;
import io.github.dp3510.infra_plane.execution.FakeTokensRepository;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-wrapper tests for commands/entities/reload/* (st-36): each
// per-type reload command delegates to SavedEntitiesExecutor.reload on
// its own store adapter. The commands never return a result — the
// contract is (a) no exception escapes processing(), (b) without the
// engine + reload preconditions (mongo state, running spring context,
// repository module) the error path leaves the cache untouched, and
// (c) with the full precondition stack the reload wipes the cache and
// re-fetches each id through the repository — the cached instance is
// REPLACED by the repository instance. The composite
// ReloadSavedEntitiesCommand must reload all four stores.
public class ReloadSavedEntitiesCommandsTest {

    private MongoDBModuleState mongoState;
    private SpringRuntimeModule springRuntimeModule;
    private ExecutionTestFakes.FakeSpringApplicationRunner springRunner;

    private FakeServicesRepository servicesRepository;
    private FakeConfigsRepository configsRepository;
    private FakeServiceReportsRepository reportsRepository;
    private FakeTokensRepository tokensRepository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        shutdownEngineQuietly();
        clearAllSavedStores();
        this.mongoState = captureMongoDBModuleState();

        this.servicesRepository = new FakeServicesRepository();
        this.configsRepository = new FakeConfigsRepository();
        this.reportsRepository = new FakeServiceReportsRepository();
        this.tokensRepository = new FakeTokensRepository();

        ModuleManager.addModule(Services_RepositoryInt.class, this.servicesRepository);
        ModuleManager.addModule(Configs_RepositoryInt.class, this.configsRepository);
        ModuleManager.addModule(ServiceReports_RepositoryInt.class, this.reportsRepository);
        ModuleManager.addModule(Tokens_RepositoryInt.class, this.tokensRepository);
    }

    @AfterEach
    public void tearDown(
    ) {
        clearReloadPreconditions();
        shutdownEngineQuietly();
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // ERROR PATH — the engine lazily assembles, but the reload
    // preconditions (running spring context + mongo state) are absent,
    // so SavedEntitiesExecutor.reload fails BEFORE wiping the cache;
    // the command logs the failure and the stores must stay untouched
    @Test
    public void reloadCommandsWithoutPreconditionsLeaveStoresIntact(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        new ReloadSavedServicesCommand().processing();
        new ReloadSavedConfigsCommand().processing();
        new ReloadSavedReportsCommand().processing();
        new ReloadSavedTokensCommand().processing();
        new ReloadSavedEntitiesCommand().processing();

        assertEquals(1, SavedServices.keySet().size());
        assertEquals(1, SavedConfigs.keySet().size());
        assertEquals(1, SavedServiceReports.keySet().size());
        assertEquals(1, SavedTokens.keySet().size());
    }

    // HAPPY PATHS — engine + preconditions: the reload re-fetches through
    // the repository and the cached instance is replaced by the repo one
    @Test
    public void reloadServicesCommandRefetchesThroughRepository(
    ) {
        this.servicesRepository.putService("svc-1");
        Service_Model repoInstance = this.servicesRepository.fetchById("svc-1").getData();
        assertNotNull(repoInstance);

        // a STALE cache entry — reload must replace it with the repo instance
        SavedServices.add("svc-1", new Service_Model());

        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedServicesCommand().processing();

        assertTrue(SavedServices.contains("svc-1"));
        assertSame(repoInstance, SavedServices.get("svc-1"),
            "the cached instance must be the repository-fetched one");
    }

    @Test
    public void reloadConfigsCommandRefetchesThroughRepository(
    ) {
        this.configsRepository.putConfig("cfg-1");
        Config_Model repoInstance = this.configsRepository.fetchById("cfg-1").getData();
        assertNotNull(repoInstance);

        SavedConfigs.add("cfg-1", new Config_Model());

        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedConfigsCommand().processing();

        assertTrue(SavedConfigs.contains("cfg-1"));
        assertSame(repoInstance, SavedConfigs.get("cfg-1"));
    }

    @Test
    public void reloadReportsCommandRefetchesThroughRepository(
    ) {
        this.reportsRepository.putServiceReport("rep-1");
        ServiceReport_Model repoInstance = this.reportsRepository.fetchById("rep-1").getData();
        assertNotNull(repoInstance);

        SavedServiceReports.add("rep-1", new ServiceReport_Model());

        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedReportsCommand().processing();

        assertTrue(SavedServiceReports.contains("rep-1"));
        assertSame(repoInstance, SavedServiceReports.get("rep-1"));
    }

    @Test
    public void reloadTokensCommandRefetchesThroughRepository(
    ) {
        this.tokensRepository.putToken("tok-1");
        Token_Model repoInstance = this.tokensRepository.fetchById("tok-1").getData();
        assertNotNull(repoInstance);

        SavedTokens.add("tok-1", new Token_Model());

        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedTokensCommand().processing();

        assertTrue(SavedTokens.contains("tok-1"));
        assertSame(repoInstance, SavedTokens.get("tok-1"));
    }

    @Test
    public void compositeCommandReloadsAllFourStores(
    ) {
        this.servicesRepository.putService("svc-1");
        this.configsRepository.putConfig("cfg-1");
        this.reportsRepository.putServiceReport("rep-1");
        this.tokensRepository.putToken("tok-1");

        Service_Model svcInstance = this.servicesRepository.fetchById("svc-1").getData();
        Config_Model cfgInstance = this.configsRepository.fetchById("cfg-1").getData();
        ServiceReport_Model repInstance = this.reportsRepository.fetchById("rep-1").getData();
        Token_Model tokInstance = this.tokensRepository.fetchById("tok-1").getData();

        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedEntitiesCommand().processing();

        assertSame(svcInstance, SavedServices.get("svc-1"));
        assertSame(cfgInstance, SavedConfigs.get("cfg-1"));
        assertSame(repInstance, SavedServiceReports.get("rep-1"));
        assertSame(tokInstance, SavedTokens.get("tok-1"));
    }

    @Test
    public void reloadOfEmptyStoreCompletesWithoutThrowing(
    ) {
        prepareReloadPreconditions();
        startEngine();

        new ReloadSavedServicesCommand().processing();
        new ReloadSavedConfigsCommand().processing();
        new ReloadSavedReportsCommand().processing();
        new ReloadSavedTokensCommand().processing();

        assertTrue(SavedServices.keySet().isEmpty());
        assertTrue(SavedConfigs.keySet().isEmpty());
        assertTrue(SavedServiceReports.keySet().isEmpty());
        assertTrue(SavedTokens.keySet().isEmpty());
    }

    // HELPERS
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

    private void startEngine(
    ) {
        ModuleManager.setExecutionModule(new ExecutionModule());
        assertNotNull(ModuleManager.getExecutionManager(),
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
