package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// exercises the configurable idle TTL and the SAVED_ENTITIES_MAX_SIZE oldest-first
// bound of all four Saved* caches; each class keeps its own static state and its own
// cached performanceConfig holder, so every scenario resets holders via reflection
// and re-registers the typed infra-plane performance module before running
public class SavedEntitiesBoundsTest {

    private static final long DEFAULT_TTL_MS = 600000L;
    private static final int DEFAULT_MAX_SIZE = 10000;

    @BeforeEach
    public void setUp(
    ) throws Exception {
        resetAllSavedEntities();
    }

    @AfterEach
    public void tearDown(
    ) throws Exception {
        resetAllSavedEntities();
    }

    @Test
    public void sizeBoundEvictsOldestFirstAtDefaultMaxSize(
    ) throws Exception {
        // SavedTokens
        registerPerformanceConfig(DEFAULT_TTL_MS, DEFAULT_MAX_SIZE);
        for (int i = 0; i <= DEFAULT_MAX_SIZE; i++)
            SavedTokens.add("token-" + i, new Token_Model());
        String oldestTokenKey = assignDistinctTimestamps(SavedTokens.keySet(), liveLastActivity(SavedTokens.class));
        SavedTokens.add("token-probe", new Token_Model());
        assertEquals(DEFAULT_MAX_SIZE, SavedTokens.keySet().size());
        assertFalse(SavedTokens.keySet().contains(oldestTokenKey));
        assertTrue(SavedTokens.keySet().contains("token-probe"));

        resetAllSavedEntities();

        // SavedServices
        registerPerformanceConfig(DEFAULT_TTL_MS, DEFAULT_MAX_SIZE);
        for (int i = 0; i <= DEFAULT_MAX_SIZE; i++)
            SavedServices.add("service-" + i, new Service_Model());
        String oldestServiceKey = assignDistinctTimestamps(SavedServices.keySet(), liveLastActivity(SavedServices.class));
        SavedServices.add("service-probe", new Service_Model());
        assertEquals(DEFAULT_MAX_SIZE, SavedServices.keySet().size());
        assertFalse(SavedServices.keySet().contains(oldestServiceKey));
        assertTrue(SavedServices.keySet().contains("service-probe"));

        resetAllSavedEntities();

        // SavedConfigs
        registerPerformanceConfig(DEFAULT_TTL_MS, DEFAULT_MAX_SIZE);
        for (int i = 0; i <= DEFAULT_MAX_SIZE; i++)
            SavedConfigs.add("config-" + i, new Config_Model());
        String oldestConfigKey = assignDistinctTimestamps(SavedConfigs.keySet(), liveLastActivity(SavedConfigs.class));
        SavedConfigs.add("config-probe", new Config_Model());
        assertEquals(DEFAULT_MAX_SIZE, SavedConfigs.keySet().size());
        assertFalse(SavedConfigs.keySet().contains(oldestConfigKey));
        assertTrue(SavedConfigs.keySet().contains("config-probe"));

        resetAllSavedEntities();

        // SavedServiceReports
        registerPerformanceConfig(DEFAULT_TTL_MS, DEFAULT_MAX_SIZE);
        for (int i = 0; i <= DEFAULT_MAX_SIZE; i++)
            SavedServiceReports.add("report-" + i, new ServiceReport_Model());
        String oldestReportKey = assignDistinctTimestamps(SavedServiceReports.keySet(), liveLastActivity(SavedServiceReports.class));
        SavedServiceReports.add("report-probe", new ServiceReport_Model());
        assertEquals(DEFAULT_MAX_SIZE, SavedServiceReports.keySet().size());
        assertFalse(SavedServiceReports.keySet().contains(oldestReportKey));
        assertTrue(SavedServiceReports.keySet().contains("report-probe"));
    }

    @Test
    public void negativeMaxSizeDisablesSizeBound(
    ) throws Exception {
        registerPerformanceConfig(DEFAULT_TTL_MS, -1);

        for (int i = 0; i < 50; i++)
            SavedTokens.add("token-" + i, new Token_Model());
        assertEquals(50, SavedTokens.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(DEFAULT_TTL_MS, -1);
        for (int i = 0; i < 50; i++)
            SavedServices.add("service-" + i, new Service_Model());
        assertEquals(50, SavedServices.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(DEFAULT_TTL_MS, -1);
        for (int i = 0; i < 50; i++)
            SavedConfigs.add("config-" + i, new Config_Model());
        assertEquals(50, SavedConfigs.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(DEFAULT_TTL_MS, -1);
        for (int i = 0; i < 50; i++)
            SavedServiceReports.add("report-" + i, new ServiceReport_Model());
        assertEquals(50, SavedServiceReports.keySet().size());
    }

    @Test
    public void idleTtlEvictsExpiredEntriesAtBoundary(
    ) throws Exception {
        long idleTtlMs = 10000L;
        registerPerformanceConfig(idleTtlMs, -1);

        SavedTokens.add("token-expired", new Token_Model());
        SavedTokens.add("token-at-boundary", new Token_Model());
        SavedTokens.add("token-fresh", new Token_Model());
        SavedTokens.add("token-future", new Token_Model());
        long now = System.currentTimeMillis();
        liveLastActivity(SavedTokens.class).put("token-expired", now - 2 * idleTtlMs);
        liveLastActivity(SavedTokens.class).put("token-at-boundary", now - idleTtlMs);
        liveLastActivity(SavedTokens.class).put("token-fresh", now);
        liveLastActivity(SavedTokens.class).put("token-future", now + 60000L);
        SavedTokens.add("token-probe", new Token_Model());

        assertFalse(SavedTokens.keySet().contains("token-expired"));
        assertFalse(SavedTokens.keySet().contains("token-at-boundary"));
        assertTrue(SavedTokens.keySet().contains("token-fresh"));
        assertTrue(SavedTokens.keySet().contains("token-future"));
        assertTrue(SavedTokens.keySet().contains("token-probe"));
        assertEquals(3, SavedTokens.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(idleTtlMs, -1);
        SavedServices.add("service-expired", new Service_Model());
        SavedServices.add("service-at-boundary", new Service_Model());
        SavedServices.add("service-fresh", new Service_Model());
        SavedServices.add("service-future", new Service_Model());
        now = System.currentTimeMillis();
        liveLastActivity(SavedServices.class).put("service-expired", now - 2 * idleTtlMs);
        liveLastActivity(SavedServices.class).put("service-at-boundary", now - idleTtlMs);
        liveLastActivity(SavedServices.class).put("service-fresh", now);
        liveLastActivity(SavedServices.class).put("service-future", now + 60000L);
        SavedServices.add("service-probe", new Service_Model());

        assertFalse(SavedServices.keySet().contains("service-expired"));
        assertFalse(SavedServices.keySet().contains("service-at-boundary"));
        assertTrue(SavedServices.keySet().contains("service-fresh"));
        assertTrue(SavedServices.keySet().contains("service-future"));
        assertTrue(SavedServices.keySet().contains("service-probe"));
        assertEquals(3, SavedServices.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(idleTtlMs, -1);
        SavedConfigs.add("config-expired", new Config_Model());
        SavedConfigs.add("config-at-boundary", new Config_Model());
        SavedConfigs.add("config-fresh", new Config_Model());
        SavedConfigs.add("config-future", new Config_Model());
        now = System.currentTimeMillis();
        liveLastActivity(SavedConfigs.class).put("config-expired", now - 2 * idleTtlMs);
        liveLastActivity(SavedConfigs.class).put("config-at-boundary", now - idleTtlMs);
        liveLastActivity(SavedConfigs.class).put("config-fresh", now);
        liveLastActivity(SavedConfigs.class).put("config-future", now + 60000L);
        SavedConfigs.add("config-probe", new Config_Model());

        assertFalse(SavedConfigs.keySet().contains("config-expired"));
        assertFalse(SavedConfigs.keySet().contains("config-at-boundary"));
        assertTrue(SavedConfigs.keySet().contains("config-fresh"));
        assertTrue(SavedConfigs.keySet().contains("config-future"));
        assertTrue(SavedConfigs.keySet().contains("config-probe"));
        assertEquals(3, SavedConfigs.keySet().size());

        resetAllSavedEntities();

        registerPerformanceConfig(idleTtlMs, -1);
        SavedServiceReports.add("report-expired", new ServiceReport_Model());
        SavedServiceReports.add("report-at-boundary", new ServiceReport_Model());
        SavedServiceReports.add("report-fresh", new ServiceReport_Model());
        SavedServiceReports.add("report-future", new ServiceReport_Model());
        now = System.currentTimeMillis();
        liveLastActivity(SavedServiceReports.class).put("report-expired", now - 2 * idleTtlMs);
        liveLastActivity(SavedServiceReports.class).put("report-at-boundary", now - idleTtlMs);
        liveLastActivity(SavedServiceReports.class).put("report-fresh", now);
        liveLastActivity(SavedServiceReports.class).put("report-future", now + 60000L);
        SavedServiceReports.add("report-probe", new ServiceReport_Model());

        assertFalse(SavedServiceReports.keySet().contains("report-expired"));
        assertFalse(SavedServiceReports.keySet().contains("report-at-boundary"));
        assertTrue(SavedServiceReports.keySet().contains("report-fresh"));
        assertTrue(SavedServiceReports.keySet().contains("report-future"));
        assertTrue(SavedServiceReports.keySet().contains("report-probe"));
        assertEquals(3, SavedServiceReports.keySet().size());
    }

    // TOOLS
    private static void registerPerformanceConfig(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            // sweep interval 0 = sweep on every access (st-06 test seam):
            // these scenarios assert per-access TTL/size-bound eviction,
            // which the amortized default interval would defer
            new InfraPlanePerformanceModule(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, 1000, 1000, 536870912L,
                300000L, 4096, 0L, 10000, 1000, 64, 1024, null));
    }

    private static void resetAllSavedEntities(
    ) throws Exception {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);

        resetPerformanceConfigHolder(SavedServices.class);
        resetPerformanceConfigHolder(SavedConfigs.class);
        resetPerformanceConfigHolder(SavedServiceReports.class);
        resetPerformanceConfigHolder(SavedTokens.class);

        SavedServices.deleteAll();
        liveLastActivity(SavedServices.class).clear();
        SavedConfigs.deleteAll();
        liveLastActivity(SavedConfigs.class).clear();
        SavedServiceReports.deleteAll();
        liveLastActivity(SavedServiceReports.class).clear();
        SavedTokens.deleteAll();
        liveLastActivity(SavedTokens.class).clear();
    }

    private static void resetPerformanceConfigHolder(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("performanceConfig");
        field.setAccessible(true);
        field.set(null, null);
    }

    // test seam: since fix-01 lastActivityList() returns a defensive snapshot,
    // so tests that inject or wipe lastActivity timestamps go through the
    // live private map via reflection — same pattern as the holder reset above
    @SuppressWarnings("unchecked")
    private static Map<String, Long> liveLastActivity(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("lastActivity");
        field.setAccessible(true);
        return (Map<String, Long>) field.get(null);
    }

    // assigns strictly increasing lastActivity timestamps so the first iterated key
    // is the deterministic eviction candidate; all values stay inside the default
    // idle TTL window, returns the key that must be evicted first
    private static String assignDistinctTimestamps(
        Set<String> keys,
        Map<String, Long> lastActivity
    ) {
        List<String> orderedKeys = new ArrayList<>(keys);
        long base = System.currentTimeMillis() - orderedKeys.size() - 1000L;

        for (int i = 0; i < orderedKeys.size(); i++)
            lastActivity.put(orderedKeys.get(i), base + i);

        return orderedKeys.get(0);
    }
}
