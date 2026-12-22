package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// fix-01 smoke coverage for the Saved* class-monitor synchronization:
// concurrent writers/readers/wipers hammer SavedTokens while the test
// asserts at quiescence that (a) no actor threw inside the cache methods,
// (b) the entity map and lastActivity snapshots agree on the key set, and
// (c) SAVED_ENTITIES_MAX_SIZE still bounds the cache. The deep interleaving
// grading lives in jcstress/SavedEntitiesCacheStressTest — this test is the
// cheap always-on gate
public class SavedEntitiesCacheConcurrencyTest {

    private static final long IDLE_TTL_MS = 600000L;
    private static final int MAX_SIZE = 64;
    private static final int THREADS = 4;
    private static final int OPS_PER_THREAD = 400;

    @BeforeEach
    public void setUp(
    ) throws Exception {
        resetAllSavedEntities();
        registerPerformanceConfig(IDLE_TTL_MS, MAX_SIZE);
    }

    @AfterEach
    public void tearDown(
    ) throws Exception {
        resetAllSavedEntities();
    }

    @Test
    public void concurrentAccessKeepsCacheConsistentAndBounded(
    ) throws Exception {
        ConcurrentLinkedQueue<Throwable> errors = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();

        for (int t = 0; t < THREADS; t++) {
            final int threadIndex = t;
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run(
                ) {
                    try {
                        for (int i = 0; i < OPS_PER_THREAD; i++) {
                            SavedTokens.add("cc-" + threadIndex + "-" + i, new Token_Model());
                            SavedTokens.contains("cc-" + threadIndex + "-" + (i % OPS_PER_THREAD));
                            SavedTokens.get("cc-" + ((threadIndex + i) % THREADS) + "-" + (i % OPS_PER_THREAD));

                            if ((i & 15) == 0)
                                SavedTokens.delete("cc-" + threadIndex + "-" + Math.max(0, i - 1));

                            if ((i & 63) == 0)
                                SavedTokens.deleteAll();
                        }
                    }
                    catch (Throwable throwable) {
                        errors.add(throwable);
                    }
                }
            });
            threads.add(thread);
            thread.start();
        }

        for (int i = 0; i < threads.size(); i++)
            threads.get(i).join();

        assertTrue(errors.isEmpty(), "Saved* cache actors threw: " + errors);

        Set<String> keys = SavedTokens.keySet();
        Map<String, Long> activity = SavedTokens.lastActivityList();

        assertEquals(keys, activity.keySet(), "tokens/lastActivity key sets diverged.");
        assertTrue(keys.size() <= MAX_SIZE, "SAVED_ENTITIES_MAX_SIZE bound violated: " + keys.size());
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
            // the quiescence size-bound assertion needs the bound enforced
            // on every mutating op, not amortized over an interval
            new InfraPlanePerformanceModule(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, 1000, 1000, 536870912L,
                300000L, 4096, 0L, 10000, 1000, 64, 1024, null));
    }

    private static void resetAllSavedEntities(
    ) throws Exception {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);

        resetPerformanceConfigHolder(SavedTokens.class);

        // deleteAll() wipes both maps (entities + lastActivity) under the
        // class monitor — lastActivityList() returns a snapshot since fix-01
        SavedTokens.deleteAll();
    }

    private static void resetPerformanceConfigHolder(
        Class<?> savedEntitiesClass
    ) throws Exception {
        Field field = savedEntitiesClass.getDeclaredField("performanceConfig");
        field.setAccessible(true);
        field.set(null, null);
    }
}
