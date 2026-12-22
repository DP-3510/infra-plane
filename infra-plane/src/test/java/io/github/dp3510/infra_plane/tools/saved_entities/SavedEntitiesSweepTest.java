package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// st-06 coverage for the amortized Saved* eviction sweep
// (INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS), the atomic
// getIfPresent probe (concurrency F7/C7) and the bulk addBatch insert
// used by the st-15b reload path. Sweep gating is observed through the
// private static lastSweep stamp via reflection — deterministic, no
// wall-clock sleeps: lastSweep = 0 forces the next access to sweep,
// and a large interval proves accesses in between do not
public class SavedEntitiesSweepTest {

    private static final long IDLE_TTL_MS = 600000L;
    private static final int MAX_SIZE = -1;
    private static final long SWEEP_INTERVAL_MS = 60000L;

    @BeforeEach
    public void setUp(
    ) throws Exception {
        resetAllSavedEntities();
        registerPerformanceConfig(SWEEP_INTERVAL_MS);
    }

    @AfterEach
    public void tearDown(
    ) throws Exception {
        resetAllSavedEntities();
    }

    @Test
    public void rapidAccessesTriggerAtMostOneSweepPerInterval(
    ) throws Exception {
        // first access after reset sweeps once (lastSweep starts at 0)
        // and stamps the sweep clock
        forceNextSweep(SavedTokens.class);
        SavedTokens.add("sweep-seed", new Token_Model());
        long firstSweep = readLastSweep(SavedTokens.class);
        assertTrue(firstSweep > 0);

        for (int i = 0; i < 200; i++) {
            SavedTokens.get("sweep-seed");
            SavedTokens.contains("sweep-seed");
            SavedTokens.getIfPresent("sweep-missing-" + (i % 7));
            SavedTokens.get("sweep-missing-" + (i % 7));

            if ((i & 15) == 0)
                SavedTokens.add("sweep-extra-" + i, new Token_Model());

            if ((i & 31) == 0)
                SavedTokens.update("sweep-seed", new Token_Model());
        }

        assertEquals(firstSweep, readLastSweep(SavedTokens.class),
            "the O(n) sweep ran more than once inside one sweep interval.");

        // same guarantee on a second cache class
        forceNextSweep(SavedServices.class);
        SavedServices.add("sweep-svc", new Service_Model());
        long serviceSweep = readLastSweep(SavedServices.class);
        for (int i = 0; i < 100; i++)
            SavedServices.getIfPresent("sweep-svc");
        assertEquals(serviceSweep, readLastSweep(SavedServices.class));
    }

    @Test
    public void sweepStillEvictsOnceTheIntervalElapses(
    ) throws Exception {
        SavedTokens.add("ttl-expired", new Token_Model());
        SavedTokens.add("ttl-fresh", new Token_Model());
        liveLastActivity(SavedTokens.class).put("ttl-expired", System.currentTimeMillis() - 2 * IDLE_TTL_MS);

        // still inside the sweep interval: the expired entry survives —
        // TTL eviction now lags at most one interval by design
        SavedTokens.get("ttl-fresh");
        assertTrue(SavedTokens.keySet().contains("ttl-expired"));

        // simulate the interval elapsing, then the next access sweeps
        forceNextSweep(SavedTokens.class);
        SavedTokens.get("ttl-fresh");
        assertFalse(SavedTokens.keySet().contains("ttl-expired"));
        assertTrue(SavedTokens.keySet().contains("ttl-fresh"));
    }

    @Test
    public void getIfPresentReturnsAtomicallyAndRefreshesActivity(
    ) throws Exception {
        // SavedTokens
        Token_Model token = new Token_Model();
        SavedTokens.add("present-token", token);
        long before = System.currentTimeMillis();
        assertSame(token, SavedTokens.getIfPresent("present-token"));
        assertTrue(liveLastActivity(SavedTokens.class).get("present-token") >= before);
        assertNull(SavedTokens.getIfPresent("absent-token"));
        assertNull(SavedTokens.getIfPresent(null));
        SavedTokens.delete("present-token");
        assertNull(SavedTokens.getIfPresent("present-token"));

        // SavedServices
        Service_Model service = new Service_Model();
        SavedServices.add("present-service", service);
        assertSame(service, SavedServices.getIfPresent("present-service"));
        assertSame(service, SavedServices.get("present-service"));
        assertNull(SavedServices.getIfPresent("absent-service"));
        assertNull(SavedServices.getIfPresent(null));

        // SavedConfigs
        Config_Model config = new Config_Model();
        SavedConfigs.add("present-config", config);
        assertSame(config, SavedConfigs.getIfPresent("present-config"));
        assertSame(config, SavedConfigs.get("present-config"));
        assertNull(SavedConfigs.getIfPresent("absent-config"));
        assertNull(SavedConfigs.getIfPresent(null));

        // SavedServiceReports
        ServiceReport_Model report = new ServiceReport_Model();
        SavedServiceReports.add("present-report", report);
        assertSame(report, SavedServiceReports.getIfPresent("present-report"));
        assertSame(report, SavedServiceReports.get("present-report"));
        assertNull(SavedServiceReports.getIfPresent("absent-report"));
        assertNull(SavedServiceReports.getIfPresent(null));
    }

    @Test
    public void addBatchInsertsAllSkipsExistingAndNullsWithoutExtraSweep(
    ) throws Exception {
        // SavedTokens — full scenario
        Token_Model seedToken = new Token_Model();
        SavedTokens.add("batch-seed", seedToken);
        long stamped = readLastSweep(SavedTokens.class);

        Map<String, Token_Model> tokenBatch = new HashMap<>();
        for (int i = 0; i < 50; i++)
            tokenBatch.put("batch-token-" + i, new Token_Model());
        tokenBatch.put("batch-seed", new Token_Model()); // existing id — must not overwrite
        tokenBatch.put("batch-null-value", null);
        tokenBatch.put(null, new Token_Model());          // null id — must be skipped

        SavedTokens.addBatch(tokenBatch);

        assertEquals(51, SavedTokens.keySet().size());
        assertTrue(SavedTokens.keySet().contains("batch-token-0"));
        assertTrue(SavedTokens.keySet().contains("batch-token-49"));
        assertTrue(SavedTokens.keySet().contains("batch-seed"));
        assertFalse(SavedTokens.keySet().contains("batch-null-value"));
        assertSame(seedToken, SavedTokens.getIfPresent("batch-seed"),
            "addBatch overwrote an existing entry — add() semantics are skip-existing.");
        assertEquals(stamped, readLastSweep(SavedTokens.class),
            "addBatch triggered an extra sweep inside the interval.");

        // null/empty batches are no-ops
        SavedTokens.addBatch(null);
        SavedTokens.addBatch(new HashMap<String, Token_Model>());
        assertEquals(51, SavedTokens.keySet().size());

        // SavedServices — compact scenario
        Service_Model seedService = new Service_Model();
        SavedServices.add("batch-svc-seed", seedService);
        Map<String, Service_Model> serviceBatch = new HashMap<>();
        for (int i = 0; i < 10; i++)
            serviceBatch.put("batch-svc-" + i, new Service_Model());
        serviceBatch.put("batch-svc-seed", new Service_Model());
        SavedServices.addBatch(serviceBatch);
        assertEquals(11, SavedServices.keySet().size());
        assertSame(seedService, SavedServices.getIfPresent("batch-svc-seed"));

        // SavedConfigs
        Config_Model seedConfig = new Config_Model();
        SavedConfigs.add("batch-cfg-seed", seedConfig);
        Map<String, Config_Model> configBatch = new HashMap<>();
        for (int i = 0; i < 10; i++)
            configBatch.put("batch-cfg-" + i, new Config_Model());
        SavedConfigs.addBatch(configBatch);
        assertEquals(11, SavedConfigs.keySet().size());
        assertSame(seedConfig, SavedConfigs.getIfPresent("batch-cfg-seed"));

        // SavedServiceReports
        ServiceReport_Model seedReport = new ServiceReport_Model();
        SavedServiceReports.add("batch-rpt-seed", seedReport);
        Map<String, ServiceReport_Model> reportBatch = new HashMap<>();
        for (int i = 0; i < 10; i++)
            reportBatch.put("batch-rpt-" + i, new ServiceReport_Model());
        SavedServiceReports.addBatch(reportBatch);
        assertEquals(11, SavedServiceReports.keySet().size());
        assertSame(seedReport, SavedServiceReports.getIfPresent("batch-rpt-seed"));
    }

    // TOOLS
    private static void registerPerformanceConfig(
        long savedEntitiesSweepIntervalMs
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(IDLE_TTL_MS, MAX_SIZE, 1000, 1000, 536870912L,
                300000L, 4096, savedEntitiesSweepIntervalMs, 10000, 1000, 64, 1024, null));
    }

    private static void resetAllSavedEntities(
    ) throws Exception {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);

        resetSavedEntitiesClass(SavedServices.class);
        resetSavedEntitiesClass(SavedConfigs.class);
        resetSavedEntitiesClass(SavedServiceReports.class);
        resetSavedEntitiesClass(SavedTokens.class);
    }

    private static void resetSavedEntitiesClass(
        Class<?> savedEntitiesClass
    ) throws Exception {
        resetPerformanceConfigHolder(savedEntitiesClass);
        writeLastSweep(savedEntitiesClass, 0L);

        // deleteAll() wipes both maps (entities + lastActivity) under the
        // class monitor — liveLastActivity() reaches the live map because
        // lastActivityList() returns a defensive snapshot
        if (savedEntitiesClass == SavedServices.class) {
            SavedServices.deleteAll();
            liveLastActivity(savedEntitiesClass).clear();
        }
        else if (savedEntitiesClass == SavedConfigs.class) {
            SavedConfigs.deleteAll();
            liveLastActivity(savedEntitiesClass).clear();
        }
        else if (savedEntitiesClass == SavedServiceReports.class) {
            SavedServiceReports.deleteAll();
            liveLastActivity(savedEntitiesClass).clear();
        }
        else {
            SavedTokens.deleteAll();
            liveLastActivity(savedEntitiesClass).clear();
        }
    }

    private static void resetPerformanceConfigHolder(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("performanceConfig");
        field.setAccessible(true);
        field.set(null, null);
    }

    // test seam: lastActivityList() returns a defensive snapshot, so tests
    // that inject or wipe lastActivity timestamps go through the live
    // private map via reflection — same pattern as the holder reset above
    @SuppressWarnings("unchecked")
    private static Map<String, Long> liveLastActivity(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("lastActivity");
        field.setAccessible(true);
        return (Map<String, Long>) field.get(null);
    }

    private static long readLastSweep(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("lastSweep");
        field.setAccessible(true);
        return field.getLong(null);
    }

    private static void writeLastSweep(
        Class<?> savedEntitiesClass,
        long value
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("lastSweep");
        field.setAccessible(true);
        field.setLong(null, value);
    }

    // lastSweep = 0 makes the next cache access sweep immediately
    // (now - 0 always exceeds the interval) — deterministic stand-in for
    // "the sweep interval elapsed" without wall-clock sleeps
    private static void forceNextSweep(
        Class<?> savedEntitiesClass
    ) throws Exception {
        writeLastSweep(savedEntitiesClass, 0L);
    }
}
