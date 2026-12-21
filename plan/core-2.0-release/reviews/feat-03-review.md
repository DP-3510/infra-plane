# Review — feat-03 (round 1)

- Step: feat-03 — `LxModuleSecInt` on `InfraPlanePerformanceModule` + evaluations
- Stage: N2 features; Review round: r1; Date: 2026-12-18
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `plan/core-2.0-release/sections/03-core-resync-features-license.md` feat-03 (lines 60-70) + addition (lines 176-179).
- Implementation: `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` (full file, 271 lines).
- Tests: `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModuleSecurityTest.java` (218 lines, 11 tests) + `InfraPlanePerformanceModuleTest.java` (ARE_SET assertions at :36/:47/:57).
- Core contracts (read-only, core worktree @646502d line): `core/interfaces/security/{LxModuleSecInt,LxSecurityPolicyInt,ModuleProtectionState,SecurityOperationKind}.java`, `core/security/OpenSecurityPolicyModule.java`, `core/core/{ModuleManagerModule,ModuleManager}.java`, `core/registry/RegistryModule.java`.
- Boundary check: `git status --porcelain` on `security/`, `models/token/` → clean; `SecurityController.java`, `ValidateAction.java`, `Token_Model.java` untouched (last commit 35df687, package migration only).
- Rejected-module check: `modules/MongoDBModule.java` (static env fields + `WERE_LOADED`) and `modules/EndPointModule.java` (compile-time endpoint constants) — confirmed static holders, no instances/registration.
- Evaluations vs core APIs: `ModuleManager.registerConsumerRegistryStore(LxRegistryInt)` at `ModuleManager.java:125`; `LxWorkloadPerformanceProfileInt` exists at `core/interfaces/performance/`; `registerTokenType` lives on `LxTokenManagerInt:43`/`TokenManagerModule:117`.
- Saved* caches: `tools/saved_entities/SavedServices.java:19-20` — plain `static HashMap`s, not `LxRegistryInt` (spot-checked; same shape across Saved* family per feat-02b notes).
- Reviewer-run verification: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 109, Failures: 0, Errors: 0` (was 98; +11 new security tests confirmed in surefire output).

## Contract conformance (verified independently)

1. **Signatures**: all 8 `LxModuleSecInt` members implemented with exact interface signatures (`LxModuleSecInt.java:51-131`), including `requestLock()` with no authorization param and `requestUnlock/requestProtect/requestUnprotect(Object)`.
2. **State model**: default `UNPROTECTED` in both constructors (:60, :89); `PROTECT`→`LOCKED`, `UNLOCK`→`UNLOCKED`, `UNPROTECT`→`UNPROTECTED` — identical mapping to core's `SecurityContractView` (`ModuleManagerModule.java:819-895`, `RegistryModule.java:1564-1640`). `UNLOCKED`-on-unprotected-module semantics match core (same transition shape).
3. **Gate**: every transition calls `checkPermission` BEFORE the state change (:136-141 etc.); denied → `toTransitionError` → `ProcessingResult.errorWithoutOutput` (:263-270), preserving the policy's log status/message without double-logging — mirrors core's `toSecurityResultError` (`ModuleManagerModule.java:925-931`). `checkPermission` delegates `SECURITY_POLICY.authorize(operation, this, authorization)` (:229) — `this` is correct because the module IS the `LxModuleSecInt` target (core passes its inner view `SECURITY_CONTRACT` for the same reason).
4. **Policy injection**: null policy → `OpenSecurityPolicyModule` fallback (:90) — same injection-point shape as `ModuleManagerModule.java:156`. `getSecurityPolicy()` never returns null, consistent with core.
5. **Thread-safety**: `PROTECTION_STATE` reads/writes linearized under dedicated `SECURITY_LOCK` monitor (:45-46, :113, :140-142, :160-162, :180-182, :200-202); `SECURITY_POLICY`/`SECURITY_LOCK` final. Check-then-transition ordering matches core (policy decision is external; mutation is atomic).
6. **ARE_SET preserved**: no-arg ctor `ARE_SET=false` (:57), arg-ctors `ARE_SET=true` (:86); existing `InfraPlanePerformanceModuleTest` assertions (:36/:47/:57) still green.
7. **Idempotency**: requesting the already-active state re-sets the same state and returns success — verified by `requestLockTransitionsToLockedAndIsIdempotent` test.
8. **Shape vs core**: core wraps the contract in an inner `SecurityContractView` only because `RegistryModule`/`ModuleManagerModule` implement other interfaces with erasure-clashing signatures (`RegistryModule.java:1531-1546` comment). `InfraPlanePerformanceModule` has no such clash, so direct implementation is the correct simpler shape; semantics are equivalent.

## Evaluations — independently sanity-checked

- `registerConsumerRegistryStore`: signature takes `LxRegistryInt`; Saved* caches are static `HashMap`s → NO is correct (type-incompatible + semantically wrong).
- `LxWorkloadPerformanceProfileInt`/`WorkloadPerformanceProfile`: exists as a perf-metric hint value object (`WorkloadMetricSeries`, `PerfMetricsRegistryModule`, `LxPerfMetricsInt` consumers); no `ModuleManager` registration surface, no profile hook on `LxWorkloadInt`, infra-plane emits zero perf series → DEFER is correct.
- `registerTokenType`: exists on `LxTokenManagerInt`; no concrete privileged operation needs a custom credential type — transitions gate through the pluggable `LxSecurityPolicyInt` SPI → NOT NEEDED is correct.
- MongoDBModule/EndPointModule rejection: verified static holders — `LxModuleSecInt` is a per-instance contract; correct call.

## Boundary

`SecurityController`/`ValidateAction`/`Token_Model` untouched (git porcelain clean). Docs boundary recording is deferred to docs-08b/c per plan — consistent, not a gap in this step.

## Findings

None blocking.

## Non-blocking observations

- No dedicated concurrency test for `PROTECTION_STATE` transitions (single enum under one monitor — low risk). Recommend feat-05 jcstress scenarios cover the module's transition path when it lands.
- `checkPermission(null-op)` logs twice (validator + caller) — matches the house validator/caller convention, intentional.
- `requestUnlock` on an `UNPROTECTED` module yields `UNLOCKED` ("protected+unlocked") — identical to core's view behavior; policy SPI governs whether that transition is permitted.

## Re-review required?

No. Step is approved as implemented.
