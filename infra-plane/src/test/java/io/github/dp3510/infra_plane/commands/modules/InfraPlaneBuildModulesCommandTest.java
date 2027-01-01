package io.github.dp3510.infra_plane.commands.modules;
// java
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.setters.MongoDBSetter.MongoCollectionFactory;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-level tests for the [$ rb-modules] overlay: the missing-holder
// error path, the rebuildConfigurationModules delegation (observed
// through the recording L2 data load controller) and the
// performance-config cache invalidation that must run on EVERY rebuild
// attempt — including failure paths. The core BuildModulesCommand
// delegation itself is core-owned and not re-tested here; the
// envData -> clear -> reseed -> clear ordering inside
// rebuildConfigurationModules is module-internal and covered by
// tests-runtime-hardening
public class InfraPlaneBuildModulesCommandTest {

    // VARIABLES
    private RecordingDataLoadController coreDataLoadController;
    private RecordingDataLoadController l2DataLoadController;
    private SpringRuntimeModule springRuntimeModule;

    // CONSTRUCTORS
    public InfraPlaneBuildModulesCommandTest(

    ) {
    }

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();
        resetSavedEntitiesCaches();

        // see SpringRestartCommandTest: the seeded system environment
        // would make the holder's env-identity refresh replace the
        // injected fakes, so the environment module is removed for the
        // "no env registered -> injected fakes preserved" path
        ModuleManager.removeModule(LxEnvironmentInt.class);

        this.coreDataLoadController = new RecordingDataLoadController("core");
        this.l2DataLoadController = new RecordingDataLoadController("l2");
        this.springRuntimeModule = new SpringRuntimeModule(
            this.coreDataLoadController,
            this.l2DataLoadController,
            null
        );
    }

    @AfterEach
    public void tearDown() {
        resetSavedEntitiesCaches();
        ModuleManager.resetForTests();
    }

    // NULL HOLDER
    @Test
    public void buildModulesCommandWithoutRegisteredHolderDoesNotThrow() {
        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));

        // the core [$ rb-modules] delegation runs first (it prints its
        // own section), then the missing holder is logged as ERROR and
        // processing() returns without throwing
        new InfraPlaneBuildModulesCommand().processing();

        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));
        assertEquals(0, this.l2DataLoadController.getCallCount("envData"));
    }

    // HAPPY PATH
    @Test
    public void buildModulesCommandInvokesHolderRebuildAndInvalidatesPerformanceCaches() {
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // prime the SavedConfigs performance-config cache under a
        // maxSize=1 module, then swap in a maxSize=10 module: only a
        // real cache invalidation lets the new instance take effect.
        // sweepIntervalMs=0 selects the sweep-every-access seam so the
        // amortized-sweep st-06 semantics cannot skip the bound between
        // the two rapid adds
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            performanceModule(1));

        SavedConfigs.add("cfg-a", new Config_Model());
        SavedConfigs.add("cfg-b", new Config_Model());
        assertEquals(1, SavedConfigs.keySet().size());

        ModuleManager.replaceModule(InfraPlanePerformanceModule.class,
            performanceModule(10));

        new InfraPlaneBuildModulesCommand().processing();

        // rebuildConfigurationModules ran: its first observable step is
        // the L2 env data reload
        assertEquals(1, this.l2DataLoadController.getCallCount("envData"));

        // the stale maxSize=1 cache was dropped: the next access
        // re-resolves the maxSize=10 module and both entries survive
        SavedConfigs.add("cfg-c", new Config_Model());
        assertEquals(2, SavedConfigs.keySet().size());
    }

    // FAILURE PATH — caches still invalidated, secrets untouched
    @Test
    public void buildModulesCommandOnEnvDataFailureStillInvalidatesCachesAndKeepsSecrets() {
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // a seeded secret proves the rebuild aborted BEFORE the first
        // clearSecrets: envData failure leaves the store untouched
        ModuleManager.getSecretManager().put("KEY_STORE_PWD", "keep-me".toCharArray());

        this.l2DataLoadController.setFailEnvData(true);

        // same cache-invalidation probe as the happy path; sweep
        // interval 0 keeps the size bound deterministic under the
        // amortized sweep
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            performanceModule(1));

        SavedConfigs.add("cfg-a", new Config_Model());
        SavedConfigs.add("cfg-b", new Config_Model());
        assertEquals(1, SavedConfigs.keySet().size());

        ModuleManager.replaceModule(InfraPlanePerformanceModule.class,
            performanceModule(10));

        new InfraPlaneBuildModulesCommand().processing();

        assertEquals(1, this.l2DataLoadController.getCallCount("envData"),
            "l2 calls: " + this.l2DataLoadController.getCalls());
        assertTrue(ModuleManager.getSecretManager().exist("KEY_STORE_PWD"));

        SavedConfigs.add("cfg-c", new Config_Model());
        assertEquals(2, SavedConfigs.keySet().size());
    }

    // RUNNING CONTEXT — the MongoCollectionFactory namespace cache is
    // per-bean like the repository cache: a running holder whose
    // getBean serves a reset-tracking factory must see
    // resetPerformanceConfig() invoked on every rebuild attempt. The
    // absent Universal_RepositoryImpl bean exercises the WARNING path
    // and must NOT skip the factory reset
    @Test
    public void buildModulesCommandResetsTheMongoCollectionFactoryNamespaceCache() {
        final boolean[] factoryReset = { false };
        MongoCollectionFactory factory = new MongoCollectionFactory(null) {
            @Override
            public void resetPerformanceConfig() {
                factoryReset[0] = true;
                super.resetPerformanceConfig();
            }
        };

        ConfigurableApplicationContext context = fakeContext(factory, null);
        SpringRuntimeModule runningHolder = new SpringRuntimeModule(
            this.coreDataLoadController,
            this.l2DataLoadController,
            args -> context
        );

        assertTrue(ModuleManager.addAdditionalModule(
            SpringRuntimeModule.ADDITIONAL_MODULE_KEY, runningHolder));
        assertTrue(runningHolder.start().getSuccess());

        new InfraPlaneBuildModulesCommand().processing();

        assertTrue(factoryReset[0],
            "[$ rb-modules] must reset the MongoCollectionFactory namespace cache through getBean");
    }

    // RUNNING CONTEXT — the Universal_Service bean caches the resolved
    // InfraPlanePerformanceModule for the st-12 request-size caps the
    // same way the repository does: a running holder whose getBean
    // serves a reset-tracking service must see resetPerformanceConfig()
    // invoked on every rebuild attempt. The absent
    // Universal_RepositoryImpl bean exercises the WARNING path and must
    // NOT skip the service reset
    @Test
    public void buildModulesCommandResetsTheUniversalServicePerformanceConfig() {
        final boolean[] serviceReset = { false };
        Universal_Service service = new Universal_Service(new Universal_RepositoryImpl(null)) {
            @Override
            public void resetPerformanceConfig() {
                serviceReset[0] = true;
                super.resetPerformanceConfig();
            }
        };

        ConfigurableApplicationContext context = fakeContext(null, service);
        SpringRuntimeModule runningHolder = new SpringRuntimeModule(
            this.coreDataLoadController,
            this.l2DataLoadController,
            args -> context
        );

        assertTrue(ModuleManager.addAdditionalModule(
            SpringRuntimeModule.ADDITIONAL_MODULE_KEY, runningHolder));
        assertTrue(runningHolder.start().getSuccess());

        new InfraPlaneBuildModulesCommand().processing();

        assertTrue(serviceReset[0],
            "[$ rb-modules] must reset the Universal_Service performance config cache through getBean");
    }

    // TOOLS
    // the Saved* performanceConfig fields are process-static and survive
    // deleteAll()/ModuleManager.resetForTests(), so they must be dropped
    // explicitly or a cached InfraPlanePerformanceModule leaks into the
    // next test in the same JVM
    private static void resetSavedEntitiesCaches() {
        SavedConfigs.deleteAll();
        SavedConfigs.resetPerformanceConfig();
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        SavedServiceReports.deleteAll();
        SavedServiceReports.resetPerformanceConfig();
        SavedTokens.deleteAll();
        SavedTokens.resetPerformanceConfig();
    }

    // builds an InfraPlanePerformanceModule with the given
    // SAVED_ENTITIES_MAX_SIZE and sweepIntervalMs=0 — the documented
    // test seam that restores sweep-every-access so the size bound is
    // enforced on each add regardless of the amortized-sweep interval
    private static InfraPlanePerformanceModule performanceModule(
        int savedEntitiesMaxSize
    ) {
        return new InfraPlanePerformanceModule(600000L, savedEntitiesMaxSize, 1000,
            1000, 536870912L, 300000L, 4096, 0L, 10000, 1000, 64, 1024, null);
    }

    // minimal running-context fake: isActive() reports true so
    // isRunning()/getBean() proceed, getBean(Class) serves only the
    // supplied MongoCollectionFactory/Universal_Service beans (every
    // other type resolves to null, exercising the WARNING paths),
    // everything else degrades to a typed default
    private static ConfigurableApplicationContext fakeContext(
        MongoCollectionFactory factory,
        Universal_Service service
    ) {
        return (ConfigurableApplicationContext) Proxy.newProxyInstance(
            InfraPlaneBuildModulesCommandTest.class.getClassLoader(),
            new Class<?>[] { ConfigurableApplicationContext.class },
            (proxy, method, args) -> {
                if ("isActive".equals(method.getName()))
                    return true;
                if ("getBean".equals(method.getName()) && args != null &&
                    args.length == 1 && args[0] instanceof Class) {
                    if (((Class<?>) args[0]) == MongoCollectionFactory.class)
                        return factory;
                    if (((Class<?>) args[0]) == Universal_Service.class)
                        return service;
                    return null;
                }
                if ("close".equals(method.getName()))
                    return null;
                return defaultValue(method.getReturnType());
            });
    }

    private static Object defaultValue(
        Class<?> returnType
    ) {
        if (returnType == boolean.class) return false;
        if (returnType == int.class) return 0;
        if (returnType == long.class) return 0L;
        if (List.class.isAssignableFrom(returnType) || java.util.Collection.class.isAssignableFrom(returnType))
            return new ArrayList<>();
        return null;
    }

    private static class RecordingDataLoadController implements LxDataLoadControllerInt {

        private final String layer;
        private final List<String> calls = new ArrayList<>();
        private boolean failEnvData;

        public RecordingDataLoadController(
            String layer
        ) {
            this.layer = layer;
        }

        @Override
        public ProcessingResult<Boolean> loadEnvData() {
            this.calls.add(this.layer + ":envData");

            if (this.failEnvData)
                return ProcessingResult.error(LogStatus.ERROR, "Environment data failed to load.");

            return ProcessingResult.success(LogStatus.INFO, "Environment data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteData() {
            this.calls.add(this.layer + ":remoteData");
            return ProcessingResult.success(LogStatus.INFO, "Remote data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadEnvSecrets() {
            this.calls.add(this.layer + ":envSecrets");
            return ProcessingResult.success(LogStatus.INFO, "Environment secrets loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteSecrets() {
            this.calls.add(this.layer + ":remoteSecrets");
            return ProcessingResult.success(LogStatus.INFO, "Remote secrets loaded.", true);
        }

        public int getCallCount(
            String callSuffix
        ) {
            int count = 0;
            String expected = this.layer + ":" + callSuffix;

            for (int i = 0; i < this.calls.size(); i++) {
                if (expected.equals(this.calls.get(i)))
                    count++;
            }

            return count;
        }

        public List<String> getCalls() {
            return new ArrayList<>(this.calls);
        }

        public void setFailEnvData(
            boolean failEnvData
        ) {
            this.failEnvData = failEnvData;
        }
    }
}
