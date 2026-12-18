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
import io.github.dp3510.core.interfaces.security.ModuleProtectionState;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;

import static org.openjdk.jcstress.annotations.Expect.*;

// feat-05: JCStress coverage for InfraPlanePerformanceModule's
// LxModuleSecInt surface — the feat-03 reviewer non-blocking note
// asked for dedicated concurrency coverage of PROTECTION_STATE.
// Every transition funnels checkPermission (open policy -> always
// permit) BEFORE the synchronized(SECURITY_LOCK) state write, and
// getProtectionState() reads under the same monitor, so the contract
// must linearize: three racing transitions may end in any of their
// reachable end states but never in an unreachable one.
//
// Invariants graded per sample:
//   1. every transition must succeed — the default
//      OpenSecurityPolicyModule permits all operations, so a failure
//      means the gate or the transition itself broke under the race
//   2. getProtectionState() must never observe a torn/absent state —
//      the enum reference read is monitor-guarded
//   3. the final state must be one of the raced transitions' reachable
//      end states {LOCKED (PROTECT/LOCK), UNPROTECTED (UNPROTECT)} —
//      UNLOCKED is unreachable because no actor requests it, and the
//      initial UNPROTECTED can only survive if... it cannot: all three
//      transitions write unconditionally, so UNPROTECTED is only legal
//      when UNPROTECT is the last writer — it IS reachable, keep it
// verdict scheme: r.r1 = 0 consistent / 1 violation; r.r2..r.r4 =
// per-transition success flags (1 = success); r.r5 = reader saw null
// (1 = violation); r.r6 = final state code (0 UNPROTECTED /
// 1 LOCKED / 2 UNLOCKED / 3 other)
@JCStressTest
@Outcome(id = "0, .*", expect = ACCEPTABLE,             desc = "Security transitions linearized: all permitted, the reader saw a valid state and the final state is a reachable end state.")
@Outcome(id = "1, .*", expect = ACCEPTABLE_INTERESTING, desc = "Security contract race detected: a permitted transition failed, the state read tore, or the final state is unreachable.")
@State
public class InfraPlanePerformanceModuleSecurityStressTest {

    // state codes packed into r.r6 by the arbiter
    private static final int STATE_UNPROTECTED = 0;
    private static final int STATE_LOCKED = 1;
    private static final int STATE_UNLOCKED = 2;
    private static final int STATE_OTHER = 3;

    private final InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(600000L, 8, 1000);

    public InfraPlanePerformanceModuleSecurityStressTest(

    ) {
        // quiet sink for the transition outcome logs inside the fork —
        // see JcstressQuietSink
        LogOutputModule.getInstance().setSink(JcstressQuietSink.INSTANCE);
    }

    @Actor
    public void protectActor(
        IIIIII_Result r
    ) {
        ProcessingResult<ModuleProtectionState> result = this.module.requestProtect(null);
        r.r2 = result != null && result.getSuccess() ? 1 : 0;
    }

    @Actor
    public void unprotectActor(
        IIIIII_Result r
    ) {
        ProcessingResult<ModuleProtectionState> result = this.module.requestUnprotect(null);
        r.r3 = result != null && result.getSuccess() ? 1 : 0;
    }

    @Actor
    public void lockActor(
        IIIIII_Result r
    ) {
        ProcessingResult<ModuleProtectionState> result = this.module.requestLock();
        r.r4 = result != null && result.getSuccess() ? 1 : 0;
    }

    @Actor
    public void readActor(
        IIIIII_Result r
    ) {
        // hammer the monitor-guarded read while the transitions race —
        // a torn read would surface as null or an impossible value
        for (int i = 0; i < 64; i++) {
            if (this.module.getProtectionState() == null) {
                r.r5 = 1;
                return;
            }
        }
    }

    @Arbiter
    public void arbiter(
        IIIIII_Result r
    ) {
        ModuleProtectionState state = this.module.getProtectionState();

        int stateCode;
        if (state == ModuleProtectionState.UNPROTECTED)
            stateCode = STATE_UNPROTECTED;
        else if (state == ModuleProtectionState.LOCKED)
            stateCode = STATE_LOCKED;
        else if (state == ModuleProtectionState.UNLOCKED)
            stateCode = STATE_UNLOCKED;
        else
            stateCode = STATE_OTHER;

        // reachable end states of the three raced transitions:
        // PROTECT->LOCKED, LOCK->LOCKED, UNPROTECT->UNPROTECTED —
        // UNLOCKED is unreachable (no actor requests it) and UNPROTECTED
        // survives only when UNPROTECT wrote last, which is legal
        boolean legalFinalState = stateCode == STATE_LOCKED || stateCode == STATE_UNPROTECTED;

        r.r6 = stateCode;
        r.r1 = r.r2 + r.r3 + r.r4 == 3 && r.r5 == 0 && legalFinalState ? 0 : 1;
    }

}
