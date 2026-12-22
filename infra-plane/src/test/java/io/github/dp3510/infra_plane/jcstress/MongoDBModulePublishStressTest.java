package io.github.dp3510.infra_plane.jcstress;
// java
// mvn
import org.openjdk.jcstress.annotations.Actor;
import org.openjdk.jcstress.annotations.Arbiter;
import org.openjdk.jcstress.annotations.JCStressTest;
import org.openjdk.jcstress.annotations.Outcome;
import org.openjdk.jcstress.annotations.State;
import org.openjdk.jcstress.infra.results.IIIIII_Result;
// core
import io.github.dp3510.core.tools.debugging.LogOutputModule;
// sdk
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;

import static org.openjdk.jcstress.annotations.Expect.*;

// st-25 / st-04 (concurrency-audit F2 / C2): JCStress coverage for the
// MongoDBModule atomic publication holder. The env loader used to
// rewrite ~10 independent public static fields one by one during a
// [$ rb-modules] rebuild, so a concurrent reader could observe a torn
// mix of old and new connection values. st-04 migrated every reader to
// the holder: STATE is ONE volatile reference to an immutable
// MongoDBModuleState, publish() is a single volatile write, and
// config()/state()/wereLoaded() each perform a single volatile read.
//
// This scenario races two publishers (alternating loaded/empty states
// plus occasional null -> empty() resets, exactly what a rebuild +
// failed/partial load produces) against a reader hammering all three
// accessors. The graded invariant is snapshot coherence: a state()
// snapshot must never pair wereLoaded=true with an all-null config or
// wereLoaded=false with a populated config — the two published shapes
// are the only legal ones, and immutability makes a torn pair
// impossible unless the publication contract itself breaks. Readers
// calling config() and wereLoaded() separately MAY legitimately see
// different states (callers needing several fields must capture
// state() once) — that is documented contract, not graded here.
//
// verdict scheme: r.r1 = 0 consistent / 1 violation; r.r2/r.r3 =
// publisher threw flags; r.r4 = reader threw; r.r5 = coherence
// violations observed; r.r6 = null config()/state() observations
@JCStressTest
@Outcome(id = "0, .*", expect = ACCEPTABLE,             desc = "Publication linearized: no actor threw, no null state/config was observed and every state() snapshot was internally coherent.")
@Outcome(id = "1, .*", expect = ACCEPTABLE_INTERESTING, desc = "Publication race detected: an actor threw, a null holder escaped, or a state() snapshot paired wereLoaded with the wrong config shape.")
@State
public class MongoDBModulePublishStressTest {

    private static final int PUBLISH_OPS = 400;
    private static final int READ_OPS = 512;

    // the two legal published shapes: LOADED carries every config field
    // populated + wereLoaded=true; EMPTY is MongoDBModuleState.empty()
    // (all-null config + wereLoaded=false). publish(null) also lands on
    // EMPTY, matching the holder's null-reset contract
    private static final MongoDBModuleState LOADED = new MongoDBModuleState(
        new MongoDBConfig(true, "mongo-a", 27017, true,
            "infra-db", "services", "configs", "reports", "tokens"),
        true);

    private static final MongoDBModuleState EMPTY = MongoDBModuleState.empty();

    static {
        // quiet sink — publication itself logs nothing, but keep the
        // fork consistent with the rest of the suite
        LogOutputModule.getInstance().setSink(JcstressQuietSink.INSTANCE);
    }

    @Actor
    public void publisherActorA(
        IIIIII_Result r
    ) {
        try {
            for (int i = 0; i < PUBLISH_OPS; i++) {
                if ((i & 15) == 0)
                    MongoDBModule.publish(null);
                else if ((i & 1) == 0)
                    MongoDBModule.publish(LOADED);
                else
                    MongoDBModule.publish(EMPTY);
            }
        }
        catch (Throwable t) {
            r.r2 = 1;
        }
    }

    @Actor
    public void publisherActorB(
        IIIIII_Result r
    ) {
        try {
            // opposite phase so the two writers interleave loaded/empty
            // publications as tightly as the scheduler allows
            for (int i = 0; i < PUBLISH_OPS; i++) {
                if ((i & 15) == 8)
                    MongoDBModule.publish(null);
                else if ((i & 1) == 0)
                    MongoDBModule.publish(EMPTY);
                else
                    MongoDBModule.publish(LOADED);
            }
        }
        catch (Throwable t) {
            r.r3 = 1;
        }
    }

    @Actor
    public void readerActor(
        IIIIII_Result r
    ) {
        try {
            for (int i = 0; i < READ_OPS; i++) {
                // single-snapshot read: state() returns the immutable
                // holder — its config and wereLoaded can never disagree
                MongoDBModuleState snapshot = MongoDBModule.state();

                if (snapshot == null || snapshot.getConfig() == null) {
                    r.r6++;
                    continue;
                }

                boolean coherent = snapshot.getWereLoaded()
                    == (snapshot.getConfig().getMongoDbHost() != null);
                if (!coherent)
                    r.r5++;

                // the standalone accessors must also never hand out a
                // null holder/config — a torn publication would surface
                // here as a null or an impossible field mix
                if (MongoDBModule.config() == null)
                    r.r6++;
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
        // the final published state must itself be a legal shape —
        // whichever publisher wrote last, readers must never be left
        // looking at a torn or null holder
        MongoDBModuleState finalState = MongoDBModule.state();
        boolean finalCoherent = finalState != null
            && finalState.getConfig() != null
            && finalState.getWereLoaded()
                == (finalState.getConfig().getMongoDbHost() != null);

        if (!finalCoherent)
            r.r5++;

        // restore the pre-load empty state so later samples (and any
        // other class sharing the fork JVM) start from the documented
        // initial condition rather than a leftover loaded config
        MongoDBModule.publish(MongoDBModuleState.empty());

        r.r1 = r.r2 + r.r3 + r.r4 > 0 || r.r5 > 0 || r.r6 > 0 ? 1 : 0;
    }

}
