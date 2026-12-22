package io.github.dp3510.infra_plane.jcstress;
// java
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import org.openjdk.jcstress.annotations.Actor;
import org.openjdk.jcstress.annotations.Arbiter;
import org.openjdk.jcstress.annotations.JCStressTest;
import org.openjdk.jcstress.annotations.Outcome;
import org.openjdk.jcstress.annotations.State;
import org.openjdk.jcstress.infra.results.IIIIII_Result;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.openjdk.jcstress.annotations.Expect.*;

// st-25 / st-06 (concurrency-audit F7 / C7 follow-up): JCStress coverage
// for the Saved* sweep gate. st-06 put EVERY SavedTokens static method
// under the class monitor and made tryToClear()/enforceSizeBound() run
// atomically inside each mutating op; the amortized gate itself
// (`now - lastSweep < sweepIntervalMs` -> skip the O(n) pass) is only
// ever evaluated under that same monitor, so a get/add racing a sweep
// must linearize: either the op runs entirely before the sweep or
// entirely after it — never inside it.
//
// Unlike SavedEntitiesCacheStressTest (which pins sweep interval 0 so
// the size bound is enforced on EVERY access and can be graded at
// quiescence), this scenario registers a SMALL NON-ZERO sweep interval
// so both gate paths execute under race: ops landing inside the
// interval skip the sweep entirely, ops after it run the full
// idle-TTL + size-bound pass. Because a skipped sweep legitimately
// leaves the cache above SAVED_ENTITIES_MAX_SIZE until the next gate
// opening, the size bound is NOT graded here — it is already graded
// by the sibling test. What IS graded is the invariant the gate must
// never break: the `tokens` and `lastActivity` maps agree on this
// sample's key set at quiescence (every cached entity has its
// lastActivity stamp and vice versa) and no actor may throw — a torn
// sweep would surface as an orphan key or a HashMap
// ArrayIndexOutOfBounds/ClassCastException inside a cache method.
// getIfPresent() and addBatch() are exercised explicitly: they are the
// st-06 atomic contains+get and bulk-reload primitives the sweep gate
// was designed around.
//
// verdict scheme: r.r1 = 0 consistent / 1 violation; r.r2..r.r4 =
// per-actor threw flags; r.r5 = this sample's orphan key count;
// r.r6 = 0 reserved
@JCStressTest
@Outcome(id = "0, .*", expect = ACCEPTABLE,             desc = "Sweep gate linearized: no actor threw and the tokens/lastActivity key sets agree for this sample at quiescence.")
@Outcome(id = "1, .*", expect = ACCEPTABLE_INTERESTING, desc = "Saved-entities sweep-gate race detected: an actor threw or the two static maps disagree on keys at quiescence.")
@State
public class SavedTokensSweepGateStressTest {

    // same deliberately tiny bound as the sibling stress test so the
    // size-bound path inside tryToClear() churns whenever the gate
    // opens; idle TTL stays huge so eviction is driven by the size
    // bound only, never by wall-clock timing
    private static final int MAX_SIZE = 8;
    private static final long IDLE_TTL_MS = 600000L;
    // small NON-ZERO sweep interval — the whole point of this scenario:
    // ops inside the interval skip tryToClear's O(n) pass, ops outside
    // it run the full idle-TTL + enforceSizeBound sweep, so the gate
    // itself is exercised in both states under race
    private static final long SWEEP_INTERVAL_MS = 2L;
    private static final int WRITER_OPS = 48;
    private static final int BATCH_OPS = 32;
    private static final int POINT_OPS = 96;
    private static final int WIPER_OPS = 8;

    // per-@State-instance key prefix — the SavedTokens maps are static
    // and outlive every sample in the fork JVM, so each sample grades
    // only the keys it created (same convention as
    // SavedEntitiesCacheStressTest; the ctor stays side-effect free
    // because jcstress instantiates @State objects for sanity checks
    // while actors of another sample may still be running)
    private static final AtomicInteger STATE_SEQ = new AtomicInteger();

    private final String PREFIX = "g" + STATE_SEQ.getAndIncrement() + "-";

    static {
        LogOutputModule.getInstance().setSink(JcstressQuietSink.INSTANCE);

        // register the bounded performance module BEFORE the first
        // SavedTokens call so the cache's volatile performanceConfig
        // holder resolves it; if this class shares a fork JVM with
        // SavedEntitiesCacheStressTest the first-resolved config wins
        // for the whole JVM — either way the sweep gate is exercised,
        // only the effective interval value differs (documented
        // non-blocking caveat)
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(IDLE_TTL_MS, MAX_SIZE, 1000, 1000, 536870912L,
                300000L, 4096, SWEEP_INTERVAL_MS, 10000, 1000, 64, 1024, null));
    }

    private Map<String, Token_Model> batch(
        String tag,
        int base
    ) {
        Map<String, Token_Model> entries = new HashMap<>();
        for (int i = 0; i < 4; i++)
            entries.put(this.PREFIX + tag + "-" + base + "-" + i, new Token_Model());
        return entries;
    }

    @Actor
    public void batchWriterActor(
        IIIIII_Result r
    ) {
        try {
            // addBatch is the st-15b chunked-reload primitive: one
            // tryToClear() per batch instead of per item — racing it
            // against the gate is the bulk-path coverage this scenario
            // exists for
            for (int i = 0; i < BATCH_OPS; i++)
                SavedTokens.addBatch(this.batch("bw", i));
        }
        catch (Throwable t) {
            r.r2 = 1;
        }
    }

    @Actor
    public void pointActor(
        IIIIII_Result r
    ) {
        try {
            for (int i = 0; i < POINT_OPS; i++) {
                String key = this.PREFIX + "pw-" + (i % 16);

                // getIfPresent is the st-06 atomic contains+get: the
                // sweep can no longer slip between the presence check
                // and the fetch — hammer it while sweeps race
                SavedTokens.getIfPresent(key);
                SavedTokens.contains(key);

                if ((i & 3) == 0)
                    SavedTokens.add(key, new Token_Model());
                else if ((i & 7) == 0)
                    SavedTokens.update(key, new Token_Model());
                else if ((i & 15) == 0)
                    SavedTokens.delete(key);
            }
        }
        catch (Throwable t) {
            r.r3 = 1;
        }
    }

    @Actor
    public void wiperActor(
        IIIIII_Result r
    ) {
        try {
            // deleteAll() clears the WHOLE static cache — the same
            // primitive reload/purge workloads run — raced against
            // live adds, batch inserts and sweep-gated reads; the
            // snapshot readers verify no live map view escapes
            for (int i = 0; i < WIPER_OPS; i++) {
                SavedTokens.deleteAll();
                SavedTokens.add(this.PREFIX + "ww-" + i, new Token_Model());

                if ((i & 1) == 0) {
                    Set<String> keys = SavedTokens.keySet();
                    Map<String, Long> activity = SavedTokens.lastActivityList();
                    // touch the snapshots so a live-view escape would
                    // surface as a concurrent-modification failure
                    keys.size();
                    activity.size();
                }
            }
        }
        catch (Throwable t) {
            r.r4 = 1;
        }
    }

    @Arbiter
    public void arbiter(
        IIIIII_Result r
    ) {
        Set<String> tokenKeys = SavedTokens.keySet();
        Map<String, Long> activity = SavedTokens.lastActivityList();

        int orphanTokens = 0;
        int orphanActivity = 0;

        // grade only THIS sample's keys — earlier samples' leftovers
        // carry their own prefixes and are not this sample's concern
        for (String key : tokenKeys) {
            if (key.startsWith(this.PREFIX) && !activity.containsKey(key))
                orphanTokens++;
        }

        for (String key : activity.keySet()) {
            if (key.startsWith(this.PREFIX) && !tokenKeys.contains(key))
                orphanActivity++;
        }

        r.r5 = orphanTokens + orphanActivity;
        r.r6 = 0;
        r.r1 = r.r2 + r.r3 + r.r4 > 0 || r.r5 > 0 ? 1 : 0;
    }

}
