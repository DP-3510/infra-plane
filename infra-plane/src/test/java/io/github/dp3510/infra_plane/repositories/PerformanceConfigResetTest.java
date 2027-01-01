package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;

// covers the resetPerformanceConfig hooks added for the [$ rb-modules]
// overlay (feat: rb-modules-app): the four Saved* caches and
// Universal_RepositoryImpl each cache the resolved
// InfraPlanePerformanceModule once, and the public reset drops the
// cached instance so the next call re-resolves the module registered
// by the latest rebuild. Verified through the private holder fields —
// the cached instance must be null right after the reset and must be
// the NEWLY registered module after the next cache-touching call
public class PerformanceConfigResetTest {

    private MongoDBModuleState mongoState;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        clearMongoState();
        clearAllSavedStores();
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — Universal_RepositoryImpl instance holder
    @Test
    public void universalRepositoryResetDropsTheCachedPerformanceModule(
    ) throws Exception {
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null, "infra-db", null, null, null, null, true);

        InfraPlanePerformanceModule firstModule = registerPerformanceModule(1000L, 64);
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Universal_RepositoryImpl repository = new Universal_RepositoryImpl(factory);

        ProcessingResult<HashMap<String, Boolean>> firstCall =
            repository.checkExistanceManyById("infra-db", "any-collection", ids("id-1", "id-2"));
        assertTrue(firstCall.getSuccess());
        assertSame(firstModule, readPerformanceConfig(repository));

        repository.resetPerformanceConfig();
        assertNull(readPerformanceConfig(repository), "resetPerformanceConfig must drop the cached module.");

        InfraPlanePerformanceModule secondModule = registerPerformanceModule(2000L, 128);

        ProcessingResult<HashMap<String, Boolean>> secondCall =
            repository.checkExistanceManyById("infra-db", "any-collection", ids("id-1", "id-2"));
        assertTrue(secondCall.getSuccess());
        assertSame(secondModule, readPerformanceConfig(repository),
            "The next call must re-resolve the newly registered module.");
    }

    // TESTS — the four Saved* static holders
    @Test
    public void savedCachesResetDropsTheCachedPerformanceModule(
    ) throws Exception {
        InfraPlanePerformanceModule firstModule = registerPerformanceModule(1000L, 64);

        SavedTokens.add("token-1", new Token_Model());
        assertSame(firstModule, readPerformanceConfig(SavedTokens.class));

        SavedTokens.resetPerformanceConfig();
        assertNull(readPerformanceConfig(SavedTokens.class));

        InfraPlanePerformanceModule secondModule = registerPerformanceModule(2000L, 128);
        SavedTokens.add("token-2", new Token_Model());
        assertSame(secondModule, readPerformanceConfig(SavedTokens.class));

        // SavedServices
        SavedServices.add("service-1", new Service_Model());
        assertSame(secondModule, readPerformanceConfig(SavedServices.class));
        SavedServices.resetPerformanceConfig();
        assertNull(readPerformanceConfig(SavedServices.class));
        SavedServices.add("service-2", new Service_Model());
        assertSame(secondModule, readPerformanceConfig(SavedServices.class));

        // SavedConfigs
        SavedConfigs.add("config-1", new Config_Model());
        assertSame(secondModule, readPerformanceConfig(SavedConfigs.class));
        SavedConfigs.resetPerformanceConfig();
        assertNull(readPerformanceConfig(SavedConfigs.class));
        SavedConfigs.add("config-2", new Config_Model());
        assertSame(secondModule, readPerformanceConfig(SavedConfigs.class));

        // SavedServiceReports
        SavedServiceReports.add("report-1", new ServiceReport_Model());
        assertSame(secondModule, readPerformanceConfig(SavedServiceReports.class));
        SavedServiceReports.resetPerformanceConfig();
        assertNull(readPerformanceConfig(SavedServiceReports.class));
        SavedServiceReports.add("report-2", new ServiceReport_Model());
        assertSame(secondModule, readPerformanceConfig(SavedServiceReports.class));
    }

    // TOOLS
    private static InfraPlanePerformanceModule registerPerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);

        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(
            savedEntitiesIdleTtlMs, savedEntitiesMaxSize, 1000);
        ModuleManager.addModule(InfraPlanePerformanceModule.class, module);
        return module;
    }

    private static Object readPerformanceConfig(
        Object holder
    ) throws Exception {
        Field field = holder instanceof Class<?>
            ? ((Class<?>) holder).getDeclaredField("performanceConfig")
            : holder.getClass().getDeclaredField("performanceConfig");
        field.setAccessible(true);
        return field.get(holder instanceof Class<?> ? null : holder);
    }

    private static List<String> ids(
        String... values
    ) {
        return new ArrayList<String>(Arrays.asList(values));
    }

    private static void clearMongoState(
    ) {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    private static void clearAllSavedStores(
    ) {
        // resetPerformanceConfig is part of the production API under
        // test — the public reset is the cleanup path now, no reflection
        // needed for the holders themselves
        SavedTokens.resetPerformanceConfig();
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedTokens.deleteAll();
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
