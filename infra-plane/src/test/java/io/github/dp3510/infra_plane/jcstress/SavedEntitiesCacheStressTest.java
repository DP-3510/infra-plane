package io.github.dp3510.infra_plane.jcstress;
// java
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

// feat-05: JCStress coverage for the Saved* entity caches — the
// highest-value infra-plane race surface. SavedTokens (and its three
// byte-similar siblings SavedServices/SavedConfigs/SavedServiceReports)
// keeps TWO plain static HashMaps — `tokens` and `lastActivity` — with
// NO synchronization: every public method is a check-then-act sequence
// (containsKey -> get/put/remove) followed by tryToClear(), which
// iterates lastActivity while removing from both maps, and
// enforceSizeBound(), which scans lastActivity for the oldest entry.
// Worse, tryToClear()/deleteAll()/enforceSizeBound() all snapshot the
// live keySet via `new ArrayList<>(map.keySet())` — HashMap's
// keysToArray is NOT thread-safe, so a concurrent structural mutation
// surfaces as ArrayIndexOutOfBoundsException inside the cache methods,
// which have no try/catch of their own.
//
// Invariants graded per sample (all actors finished before the arbiter
// reads the maps, so the reads themselves are race-free):
//   1. no actor may throw — a torn HashMap surfaces as
//      AIOOBE/NPE/ClassCastException inside the cache methods
//   2. the two maps must agree on THIS sample's key set — every cached
//      entity needs its lastActivity stamp and vice versa; a permanent
//      orphan (e.g. delete's lastActivity.remove landing after a racing
//      add's puts) is a real torn-state finding. Keys are prefixed per
//      @State instance because the maps are static and shared by every
//      sample of the fork JVM — leftovers from earlier samples are
//      graded by their own sample, not this one
//   3. SAVED_ENTITIES_MAX_SIZE must hold at quiescence — every mutating
//      path ends in tryToClear()->enforceSizeBound(), so a residual
//      oversize means the bound check itself raced
// verdict scheme: r.r1 = 0 consistent / 1 violation; r.r2..r.r4 =
// per-actor threw flags; r.r5 = this sample's orphan key count;
// r.r6 = final global cache size
@JCStressTest
@Outcome(id = "0, .*", expect = ACCEPTABLE,             desc = "Cache stayed consistent: no actor threw, the tokens/lastActivity key sets agree for this sample and the size bound held.")
@Outcome(id = "1, .*", expect = ACCEPTABLE_INTERESTING, desc = "Saved-entities cache race detected: an actor threw, the two static maps disagree on keys, or the size bound was exceeded at quiescence.")
@State
public class SavedEntitiesCacheStressTest {

    // scenario constants — the bound is deliberately tiny so every
    // batch of adds forces enforceSizeBound() eviction churn; the idle
    // TTL stays huge so eviction is driven by the size bound only and
    // never by wall-clock timing
    private static final int MAX_SIZE = 8;
    private static final long IDLE_TTL_MS = 600000L;
    private static final int WRITER_OPS = 64;
    private static final int READER_OPS = 96;
    private static final int WIPER_OPS = 8;

    // per-@State-instance key prefix — the SavedTokens maps are static
    // and outlive every sample in the fork JVM, so each sample grades
    // only the keys it created; the counter also keeps the constructor
    // side-effect free (jcstress instantiates @State objects for
    // sanity/resource checks WHILE actors of another sample may still
    // be running — wiping the shared maps there raced live actors and
    // produced harness hard-errors instead of graded outcomes)
    private static final AtomicInteger STATE_SEQ = new AtomicInteger();

    private final String PREFIX = "s" + STATE_SEQ.getAndIncrement() + "-";

    // silence expected-rejection/eviction log spam inside the stress
    // fork — see JcstressQuietSink; the bounded performance module must
    // be registered BEFORE the first SavedTokens call so the cache's
    // volatile performanceConfig holder resolves it (resolve() caches
    // the first result for the whole fork JVM)
    static {
        LogOutputModule.getInstance().setSink(JcstressQuietSink.INSTANCE);
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            // sweep interval 0 = sweep on every access (st-06 test seam):
            // the arbiter grades SAVED_ENTITIES_MAX_SIZE at quiescence,
            // which requires the bound to be enforced on every mutating
            // op rather than amortized over an interval
            new InfraPlanePerformanceModule(IDLE_TTL_MS, MAX_SIZE, 1000, 1000, 536870912L,
                300000L, 4096, 0L, 10000, 1000, 64, 1024, null));
    }

    @Actor
    public void writerActor(
        IIIIII_Result r
    ) {
        try {
            for (int i = 0; i < WRITER_OPS; i++) {
                SavedTokens.add(this.PREFIX + "wa-" + i, new Token_Model());

                if ((i & 7) == 0)
                    SavedTokens.add(this.PREFIX + "shared", new Token_Model());
            }
        }
        catch (Throwable t) {
            r.r2 = 1;
        }
    }

    @Actor
    public void readerActor(
        IIIIII_Result r
    ) {
        try {
            for (int i = 0; i < READER_OPS; i++) {
                String key = this.PREFIX + "wa-" + (i % WRITER_OPS);

                SavedTokens.contains(key);
                SavedTokens.get(key);

                if ((i & 15) == 0)
                    SavedTokens.delete(this.PREFIX + "shared");

                if ((i & 31) == 0)
                    SavedTokens.update(key, new Token_Model());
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
            // deleteAll() is the cache's wipe primitive — the same
            // operation the reload/purge workloads run through the
            // store adapters — raced against live adds and reads; it
            // clears the WHOLE static cache including other samples'
            // leftovers, which is exactly what a real reload does
            for (int i = 0; i < WIPER_OPS; i++) {
                SavedTokens.deleteAll();
                SavedTokens.add(this.PREFIX + "wc-" + i, new Token_Model());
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

        int finalSize = tokenKeys.size();
        int orphans = orphanTokens + orphanActivity;

        r.r5 = orphans;
        r.r6 = finalSize;
        r.r1 = r.r2 + r.r3 + r.r4 > 0 || orphans > 0 || finalSize > MAX_SIZE ? 1 : 0;
    }

}
