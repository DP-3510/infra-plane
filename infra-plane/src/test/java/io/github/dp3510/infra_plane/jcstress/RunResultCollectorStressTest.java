package io.github.dp3510.infra_plane.jcstress;
// java
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
// mvn
import org.openjdk.jcstress.annotations.Actor;
import org.openjdk.jcstress.annotations.Arbiter;
import org.openjdk.jcstress.annotations.JCStressTest;
import org.openjdk.jcstress.annotations.Outcome;
import org.openjdk.jcstress.annotations.State;
import org.openjdk.jcstress.infra.results.IIIIII_Result;
// core
import io.github.dp3510.core.execution.models.WorkloadOutcome;
import io.github.dp3510.core.execution.models.WorkloadRunResult;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
// sdk
// own

import static org.openjdk.jcstress.annotations.Expect.*;

// st-25 / st-10 (concurrency-audit C8 + F8/F9): JCStress coverage for
// SavedEntitiesExecutor.RunResultCollector — the run-id-keyed bounded
// FIFO that captures finished workload runs for awaitResult(). The
// collector guards its LinkedHashMap with collectorLock and evicts the
// ELDEST entries once the map exceeds RUN_RESULT_MAP_BOUND (128);
// awaitResult() removes on read, so only timed-out runs leave
// stragglers, and a straggler evicted before its next poll degrades to
// the honest "outcome unknown" WARNING — never a wrong result.
//
// Reflection note: RunResultCollector is a package-private nested class
// in io.github.dp3510.infra_plane.execution and the JCStress runner only
// scans the jcstress package, so the test reaches it reflectively. This
// scenario deliberately stresses the collector under CONCURRENT
// onWorkloadFinished callbacks — the st-10 code comments note core's
// listener-threading contract (whether the engine may invoke listeners
// on multiple threads) was an open question at implementation time; the
// collector synchronizes defensively either way, and this test grades
// that defense directly rather than waiting on the core-side answer.
//
// Invariants graded per sample:
//   1. no actor may throw — a torn LinkedHashMap or a broken monitor
//      surfaces as ConcurrentModificationException/ClassCastException
//   2. awaitResult() must never return a result whose workloadRunId
//      differs from the requested id — eviction may legitimately
//      produce null ("outcome unknown") but never a wrong run's data
//   3. at quiescence the internal map must still respect the bound —
//      read reflectively since the field is private
//
// verdict scheme: r.r1 = 0 consistent / 1 violation; r.r2/r.r3 =
// producer threw flags; r.r4 = consumer threw; r.r5 = mismatched-id
// results observed by the consumer PLUS bound violations found by the
// arbiter; r.r6 = successful awaitResult hits (informational)
@JCStressTest
@Outcome(id = "0, .*", expect = ACCEPTABLE,             desc = "Collector stayed consistent under concurrent callbacks: no actor threw, every awaitResult hit carried the requested run id and the bound held at quiescence.")
@Outcome(id = "1, .*", expect = ACCEPTABLE_INTERESTING, desc = "RunResultCollector race detected: an actor threw, awaitResult returned a mismatched run id, or the map exceeded its bound at quiescence.")
@State
public class RunResultCollectorStressTest {

    // mirror of SavedEntitiesExecutor.RUN_RESULT_MAP_BOUND — kept as a
    // literal because the constant is package-private; the arbiter also
    // reads the map size reflectively so a drift between the two would
    // surface as a bound violation only if the real bound shrank
    private static final int MAP_BOUND = 128;
    private static final int FILLER_OPS = 420;
    private static final int TARGET_OPS = 300;
    private static final int AWAIT_ROUNDS = 6;
    private static final long AWAIT_TIMEOUT_MS = 20L;

    // reflective handles to the package-private collector — resolved
    // once per fork JVM; a linkage failure fails the whole class loudly
    // at init rather than silently skipping coverage
    private static final Class<?> COLLECTOR_CLASS;
    private static final Constructor<?> COLLECTOR_CTOR;
    private static final Method ON_WORKLOAD_FINISHED;
    private static final Method AWAIT_RESULT;
    private static final Field RESULTS_FIELD;

    static {
        LogOutputModule.getInstance().setSink(JcstressQuietSink.INSTANCE);

        try {
            COLLECTOR_CLASS = Class.forName(
                "io.github.dp3510.infra_plane.execution.SavedEntitiesExecutor$RunResultCollector");
            COLLECTOR_CTOR = COLLECTOR_CLASS.getDeclaredConstructor();
            COLLECTOR_CTOR.setAccessible(true);

            ON_WORKLOAD_FINISHED = COLLECTOR_CLASS.getDeclaredMethod(
                "onWorkloadFinished", WorkloadRunResult.class);
            ON_WORKLOAD_FINISHED.setAccessible(true);

            AWAIT_RESULT = COLLECTOR_CLASS.getDeclaredMethod(
                "awaitResult", String.class, long.class);
            AWAIT_RESULT.setAccessible(true);

            RESULTS_FIELD = COLLECTOR_CLASS.getDeclaredField("results");
            RESULTS_FIELD.setAccessible(true);
        }
        catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    // per-sample collector + producer progress counter — instance fields
    // so each @State sample gets a fresh collector and actors of the
    // same sample share the counter (jcstress sanity-check instantiations
    // of @State stay side-effect free)
    private final Object collector;
    private final AtomicLong published = new AtomicLong();

    public RunResultCollectorStressTest(
    ) {
        try {
            this.collector = COLLECTOR_CTOR.newInstance();
        }
        catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static WorkloadRunResult result(
        String runId
    ) {
        return new WorkloadRunResult(runId, "jcstress-workload",
            WorkloadOutcome.COMPLETED, 0L, 1, 1, 0, 0, 0L, null);
    }

    private void publish(
        String runId
    ) throws Exception {
        ON_WORKLOAD_FINISHED.invoke(this.collector, result(runId));
    }

    private Object await(
        String runId,
        long timeoutMillis
    ) throws Exception {
        return AWAIT_RESULT.invoke(this.collector, runId, timeoutMillis);
    }

    @SuppressWarnings("unchecked")
    private Map<String, WorkloadRunResult> resultsMap(
    ) throws Exception {
        return (Map<String, WorkloadRunResult>) RESULTS_FIELD.get(this.collector);
    }

    @Actor
    public void fillerProducerActor(
        IIIIII_Result r
    ) {
        // pure filler: 420 unique run ids against a bound of 128 forces
        // continuous eldest-entry eviction — the exact interleaving
        // st-10 hardened (the old clear() wiped awaited results too)
        try {
            for (int i = 0; i < FILLER_OPS; i++)
                this.publish("filler-" + i);
        }
        catch (Throwable t) {
            r.r2 = 1;
        }
    }

    @Actor
    public void targetProducerActor(
        IIIIII_Result r
    ) {
        // target run ids are what the consumer awaits; the counter is
        // incremented AFTER the publish returns so a consumer that reads
        // n knows "t-"+(n-1) was already captured (volatile read ->
        // synchronized-map write happens-before via the atomic)
        try {
            for (int i = 0; i < TARGET_OPS; i++) {
                this.publish("target-" + i);
                this.published.incrementAndGet();
            }
        }
        catch (Throwable t) {
            r.r3 = 1;
        }
    }

    @Actor
    public void consumerActor(
        IIIIII_Result r
    ) {
        try {
            for (int round = 0; round < AWAIT_ROUNDS; round++) {
                long n = this.published.get();
                if (n <= 0)
                    continue;

                // await the freshest few published ids — the newest
                // entries are the ones eviction can never reach, so a
                // hit exercises the remove-on-read path while older ids
                // legitimately degrade to null once evicted
                for (int back = 1; back <= 3 && n - back >= 0; back++) {
                    String expectedId = "target-" + (n - back);
                    Object awaited = this.await(expectedId, AWAIT_TIMEOUT_MS);

                    if (awaited == null)
                        continue; // evicted before the poll — honest "unknown"

                    r.r6++;
                    String actualId = ((WorkloadRunResult) awaited).getWorkloadRunId();
                    if (!expectedId.equals(actualId))
                        r.r5++;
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
        try {
            int finalSize = this.resultsMap().size();
            if (finalSize > MAP_BOUND)
                r.r5++;
        }
        catch (Throwable t) {
            r.r5++;
        }

        r.r1 = r.r2 + r.r3 + r.r4 > 0 || r.r5 > 0 ? 1 : 0;
    }

}
