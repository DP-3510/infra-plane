package io.github.dp3510.infra_plane.modules;
// java
import java.util.LinkedHashSet;
import java.util.Set;
// mvn
// core
import io.github.dp3510.core.interfaces.security.LxModuleSecInt;
import io.github.dp3510.core.interfaces.security.LxSecurityPolicyInt;
import io.github.dp3510.core.interfaces.security.ModuleProtectionState;
import io.github.dp3510.core.interfaces.security.SecurityOperationKind;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// feat-03 security-contract tests: permit/deny paths of the
// LxModuleSecInt surface adopted by InfraPlanePerformanceModule —
// default open policy is behavior-neutral, transitions are gated by
// checkPermission, and a stricter injected policy can deny them
public class InfraPlanePerformanceModuleSecurityTest {

    @Test
    public void defaultInstanceIsUnprotectedWithOpenPolicy() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();

        assertEquals(InfraPlanePerformanceModule.SECURITY_ID, module.getSecurityId());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());
        assertNotNull(module.getSecurityPolicy());
        assertEquals("open", module.getSecurityPolicy().getPolicyId());
    }

    @Test
    public void openPolicyPermitsEveryOperationKind() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();

        SecurityOperationKind[] operations = SecurityOperationKind.values();
        for (int i = 0; i < operations.length; i++) {
            ProcessingResult<Boolean> permission = module.checkPermission(operations[i], null);

            assertTrue(permission.getSuccess());
            assertEquals(Boolean.TRUE, permission.getData());
        }
    }

    @Test
    public void requestLockTransitionsToLockedAndIsIdempotent() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();

        ProcessingResult<ModuleProtectionState> first = module.requestLock();
        assertTrue(first.getSuccess());
        assertEquals(ModuleProtectionState.LOCKED, first.getData());
        assertEquals(ModuleProtectionState.LOCKED, module.getProtectionState());

        ProcessingResult<ModuleProtectionState> second = module.requestLock();
        assertTrue(second.getSuccess());
        assertEquals(ModuleProtectionState.LOCKED, second.getData());
    }

    @Test
    public void requestUnlockTransitionsToUnlocked() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();
        module.requestLock();

        ProcessingResult<ModuleProtectionState> result = module.requestUnlock(null);

        assertTrue(result.getSuccess());
        assertEquals(ModuleProtectionState.UNLOCKED, result.getData());
        assertEquals(ModuleProtectionState.UNLOCKED, module.getProtectionState());
    }

    @Test
    public void requestProtectMapsToLockedAndUnprotectReturnsToUnprotected() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();

        ProcessingResult<ModuleProtectionState> protect = module.requestProtect(null);
        assertTrue(protect.getSuccess());
        assertEquals(ModuleProtectionState.LOCKED, protect.getData());
        assertEquals(ModuleProtectionState.LOCKED, module.getProtectionState());

        ProcessingResult<ModuleProtectionState> unprotect = module.requestUnprotect(null);
        assertTrue(unprotect.getSuccess());
        assertEquals(ModuleProtectionState.UNPROTECTED, unprotect.getData());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());
    }

    @Test
    public void denyingPolicyRejectsTransitionsAndKeepsState() {
        StubSecurityPolicy policy = new StubSecurityPolicy(new LinkedHashSet<SecurityOperationKind>());
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(1L, 1, 1, policy);

        ProcessingResult<ModuleProtectionState> lock = module.requestLock();
        assertFalse(lock.getSuccess());
        assertEquals(LogStatus.SECURITY, lock.getLogStatus());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());

        ProcessingResult<ModuleProtectionState> unlock = module.requestUnlock("credential");
        assertFalse(unlock.getSuccess());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());

        ProcessingResult<ModuleProtectionState> protect = module.requestProtect("credential");
        assertFalse(protect.getSuccess());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());

        ProcessingResult<ModuleProtectionState> unprotect = module.requestUnprotect("credential");
        assertFalse(unprotect.getSuccess());
        assertEquals(ModuleProtectionState.UNPROTECTED, module.getProtectionState());
    }

    @Test
    public void selectivePolicyPermitsOnlyGrantedOperations() {
        Set<SecurityOperationKind> permitted = new LinkedHashSet<>();
        permitted.add(SecurityOperationKind.LOCK);
        permitted.add(SecurityOperationKind.UNLOCK);
        StubSecurityPolicy policy = new StubSecurityPolicy(permitted);
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(1L, 1, 1, policy);

        assertTrue(module.requestLock().getSuccess());
        assertEquals(ModuleProtectionState.LOCKED, module.getProtectionState());
        assertTrue(module.requestUnlock("token-credential").getSuccess());
        assertEquals(ModuleProtectionState.UNLOCKED, module.getProtectionState());

        // PROTECT/UNPROTECT are not in the permitted set — denied, state kept
        assertFalse(module.requestProtect("token-credential").getSuccess());
        assertEquals(ModuleProtectionState.UNLOCKED, module.getProtectionState());
        assertFalse(module.requestUnprotect("token-credential").getSuccess());
        assertEquals(ModuleProtectionState.UNLOCKED, module.getProtectionState());
    }

    @Test
    public void policyReceivesOperationTargetAndCredential() {
        StubSecurityPolicy policy = new StubSecurityPolicy(new LinkedHashSet<SecurityOperationKind>());
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(1L, 1, 1, policy);
        Object credential = new Object();

        module.checkPermission(SecurityOperationKind.WRITE, credential);

        assertEquals(SecurityOperationKind.WRITE, policy.lastOperation);
        assertSame(module, policy.lastTarget);
        assertSame(credential, policy.lastAuthorization);
        assertEquals(InfraPlanePerformanceModule.SECURITY_ID, policy.lastTarget.getSecurityId());
    }

    @Test
    public void checkPermissionRejectsNullOperation() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule();

        ProcessingResult<Boolean> permission = module.checkPermission(null, null);

        assertFalse(permission.getSuccess());
        assertEquals(LogStatus.ERROR, permission.getLogStatus());
    }

    @Test
    public void injectedPolicyIsExposedThroughGetSecurityPolicy() {
        StubSecurityPolicy policy = new StubSecurityPolicy(new LinkedHashSet<SecurityOperationKind>());
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(1L, 1, 1, policy);

        assertSame(policy, module.getSecurityPolicy());
        assertEquals("stub-security", module.getSecurityPolicy().getPolicyId());
    }

    @Test
    public void nullPolicyFallsBackToOpenDefault() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(1L, 1, 1, null);

        assertNotNull(module.getSecurityPolicy());
        assertEquals("open", module.getSecurityPolicy().getPolicyId());
        assertTrue(module.checkPermission(SecurityOperationKind.WRITE, null).getSuccess());
    }

    // INTERNAL TYPES
    // configurable test policy: permits exactly the operation kinds in
    // PERMITTED and records the last authorize() arguments for
    // delegation assertions; denials report LogStatus.SECURITY like the
    // core token-authorization policies
    private static final class StubSecurityPolicy implements LxSecurityPolicyInt {

        private final Set<SecurityOperationKind> PERMITTED;

        private SecurityOperationKind lastOperation;
        private LxModuleSecInt lastTarget;
        private Object lastAuthorization;

        public StubSecurityPolicy(
            Set<SecurityOperationKind> permitted
        ) {
            this.PERMITTED = permitted;
        }

        @Override
        public String getPolicyId() { return "stub-security"; }

        @Override
        public ProcessingResult<Boolean> authorize(
            SecurityOperationKind operation,
            LxModuleSecInt target,
            Object authorization
        ) {
            this.lastOperation = operation;
            this.lastTarget = target;
            this.lastAuthorization = authorization;

            if (this.PERMITTED.contains(operation))
                return ProcessingResult.successWithoutOutput(LogStatus.INFO, "The stub security policy authorized the operation [" + operation + "].", Boolean.TRUE);

            ProcessingResult.error(LogStatus.SECURITY, "Access denied: the stub security policy rejected the operation [" + operation + "].");
            return ProcessingResult.errorWithoutOutput(LogStatus.SECURITY, "Access denied: the stub security policy rejected the operation [" + operation + "].");
        }

    }
}
