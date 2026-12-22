# Module Security Boundary

**Source:** `io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule`,
core `io.github.dp3510.core.interfaces.security.LxModuleSecInt` /
`LxSecurityPolicyInt` / `ModuleProtectionState` / `SecurityOperationKind`,
`io.github.dp3510.core.security.OpenSecurityPolicyModule`
**API surface:** [../api/components/performance-module.md](../api/components/performance-module.md)
(config knobs); the security contract itself is internal — reached through
core's module registry
**Audience:** contributors, composition-root integrators

## Purpose

infra-plane runs **two independent security layers** that must not be
conflated:

1. **HTTP authorization** — `SecurityController` + `ValidateAction` +
  `QuickEntitiesAccess` evaluating per-service MongoDB grants on every REST
  call. Owned by [security-model.md](security-model.md); principals are
  *calling services* authenticated by `authHashKey`.
2. **Module security contract** — core 2.0's opt-in `LxModuleSecInt`
  implemented BY a protected object, gating its own state transitions behind
  a pluggable `LxSecurityPolicyInt`. Adopted by infra-plane on exactly one
  module: `InfraPlanePerformanceModule` (feat-03).

This page records what the module contract protects, why HTTP authorization
stays in `SecurityController`'s domain, and the three adoption decisions that
were evaluated and rejected.

## `LxModuleSecInt` on `InfraPlanePerformanceModule`

`modules/InfraPlanePerformanceModule.java` now `implements LxModuleSecInt`
(core contract, `interfaces/security/LxModuleSecInt.java`). Surface:

| Contract member | Implementation |
|-----------------|----------------|
| `getSecurityId()` | stable `"infra-plane-performance-module"` (`SECURITY_ID` constant) |
| `getProtectionState()` | linearized read under the module's `SECURITY_LOCK` monitor; default `UNPROTECTED` (protection is strictly opt-in per core's D-SEC-3) |
| `getSecurityPolicy()` | the injected `LxSecurityPolicyInt`; defaults to core `OpenSecurityPolicyModule` (permits every operation) — a `null` policy falls back to the same open default |
| `requestLock()` / `requestUnlock(auth)` / `requestProtect(auth)` / `requestUnprotect(auth)` | each funnels through `checkPermission` **before** the state change, is idempotent on the already-active state, and mutates `PROTECTION_STATE` under `SECURITY_LOCK`. `PROTECT` maps to `LOCKED` (a protected module's safe state is locked); `UNPROTECT` returns to `UNPROTECTED` |
| `checkPermission(operation, authorization)` | delegates to `SECURITY_POLICY.authorize(operation, this, authorization)` so `target.getSecurityId()` resolves to `SECURITY_ID`; a `null` operation is rejected with `ERROR` |

Denied gate outcomes are re-wrapped via
`ProcessingResult.errorWithoutOutput(...)` — the policy already emitted its
own `SECURITY` denial/audit event, so the transition result must not log a
second one (mirrors core's `toSecurityResultError` pattern).

**Policy injection point:** the 4-arg constructor
`InfraPlanePerformanceModule(long savedEntitiesIdleTtlMs, int savedEntitiesMaxSize,
int universalBatchSize, LxSecurityPolicyInt securityPolicy)` is where a
composition root plugs a stricter policy (e.g. core's
`TokenAuthorizationPolicyModule` or `RootRegistrySecurityPolicyModule`). The
no-arg and 3-arg constructors are unchanged; `ARE_SET` semantics are
preserved (no-arg → `false`, arg constructors → `true`).

**What it actually protects:** only the module's own protection-state
transitions. The module is **immutable** — it exposes no mutating operations,
so there is no `WRITE` target to gate; the config getters
(`getSavedEntitiesIdleTtlMs`, `getSavedEntitiesMaxSize`,
`getUniversalBatchSize`, `getAreSet`) stay ungated, matching the core model
where `LOCK` gates mutations while reads remain open. With the default open
policy, adopting the contract changes **no observable behavior**.

**Runtime rebuild:** `$ rb-modules` (infra-plane overlay) rebuilds and
re-registers a fresh `InfraPlanePerformanceModule` instance via
`L2DataLoadController.loadEnvData()` → `upsertPerformanceModule`, then
invalidates every cached consumer (`Saved*.resetPerformanceConfig()` +
`Universal_RepositoryImpl.resetPerformanceConfig()`) so the new instance —
including its `PROTECTION_STATE` (default `UNPROTECTED`) — is what
`resolve()` returns next. A rebuild therefore resets any protection state a
composition root may have set on the previous instance.

## Why HTTP authorization stays `SecurityController`'s domain

The two layers answer different questions for different principals:

| | HTTP authorization (`SecurityController`) | Module security (`LxModuleSecInt`) |
|---|---|---|
| Question | "May *service X* read/write/delete *collection Y*?" | "May *credential Z* lock/protect *module M*?" |
| Principal | calling service (`requestMakerId` + `authHashKey`) | composition-root credential (`authorization` object evaluated by `LxSecurityPolicyInt`) |
| Grant store | MongoDB `Service_Model.dataBaseList` / ownership lists / `Token_Model.allowedServices` | core token infrastructure (`LxTokenManagerInt`) behind the policy SPI |
| Enforcement point | every `@Service` method before repository access | the module's own transition methods |
| Scope | all 47 REST endpoints | `InfraPlanePerformanceModule` state transitions only |

Routing HTTP calls through `LxModuleSecInt` would be wrong on both axes:
the module contract gates *object-internal* transitions, not request
principals, and `SecurityController` already owns the per-service grant
evaluation with its own storage. Conversely the module contract does not
replace `SecurityController` — it protects infra-plane's own module object
from unauthorized lifecycle transitions when a stricter policy is injected.

```mermaid
flowchart LR
    subgraph HTTP["HTTP authorization layer (SecurityController)"]
        REQ["REST request<br/>Request-Maker-Id + Auth-Clear-Key"] --> SVC["@Service method"]
        SVC --> SC["SecurityController guards<br/>isServiceAuthorized / hasPermittionForActionInCollection /<br/>hasAccessForConfig / hasAccessForServiceReport /<br/>isAuthorizedTokenUsage"]
        SC --> QE["QuickEntitiesAccess → Saved* caches → MongoDB<br/>Service_Model / Config / Report / Token"]
        SC -->|"denied"| ERR["ProcessingResult.error(SECURITY, 'Access denied.')"]
        SC -->|"allowed"| REPO["repository CRUD"]
    end
    subgraph MOD["Module security layer (LxModuleSecInt)"]
        TRANS["requestLock / requestUnlock /<br/>requestProtect / requestUnprotect"] --> GATE["checkPermission →<br/>LxSecurityPolicyInt.authorize"]
        GATE --> POLICY["OpenSecurityPolicyModule (default)<br/>or injected stricter policy"]
        POLICY -->|"allowed"| STATE["PROTECTION_STATE under SECURITY_LOCK"]
        POLICY -->|"denied"| ERR2["errorWithoutOutput<br/>(policy already logged SECURITY)"]
    end
    HTTP -.->|"independent — different principals,<br/>different stores, different enforcement points"| MOD
```

## Evaluated and rejected (feat-03 decisions)

Three core module-security surfaces were evaluated for adoption and
deliberately **not** taken:

1. **`ModuleManager.registerConsumerRegistryStore(LxRegistryInt)` — NO.**
   infra-plane's `Saved*` caches (`tools/saved_entities/SavedServices`,
   `SavedConfigs`, `SavedServiceReports`, `SavedTokens`) are plain bounded
   `static HashMap` stores, not `LxRegistryInt` implementations. They are
   in-memory read caches, not registry stores — the type is incompatible and
   the semantics are wrong (a consumer registry store is a managed,
   lockable registry domain; a TTL/size-bounded cache is not).
2. **`LxWorkloadPerformanceProfileInt` / `WorkloadPerformanceProfile` —
   DEFER.** The interface exists in core but is only a hint value object
   passed *into* perf-metrics calls; there is no `ModuleManager` registration
   surface and `LxWorkloadInt` has no profile hook. infra-plane's execution
   code emits zero perf-metric series today, so registering a profile would
   be dead code. Revisit when perf instrumentation lands.
3. **`TokenManagerModule.registerTokenType` — NOT NEEDED.** No concrete
   privileged operation in infra-plane requires a custom token type: the
   module transitions gate through the pluggable `LxSecurityPolicyInt` SPI
   (open by default; token-authorizing policies are pluggable by the
   composition root without infra-plane registering types), and HTTP
   authorization remains `SecurityController`'s domain. Core's built-in
   `registry-unlock` privileged channel is composition-root-only and
   irrelevant to this service. The `SECURITY_TOKEN_SECRET_LENGTH_CHARS` /
   `SECURITY_TOKEN_ID_GENERATION_ATTEMPTS` env vars only tune core's
   `TokenManagerModule` defaults used by that channel; infra-plane's own
   `Tokens_Service` (MongoDB-backed token entities) is unaffected.

Also evaluated and rejected at module granularity: `MongoDBModule` and
`EndPointModule` — both are static holders/constant classes (an immutable
`MongoDBModuleState` snapshot published by one volatile write +
compile-time endpoint path constants) with no instances,
no `ModuleManager` registration, and no operations to gate;
`LxModuleSecInt` is a per-object instance contract that does not fit them.

## Related

- [security-model.md](security-model.md) — the HTTP authorization model this
  boundary deliberately does not touch.
- [secrets-management.md](secrets-management.md) — core secret-store
  discipline adjacent to the token-credential machinery.
- [../api/components/performance-module.md](../api/components/performance-module.md)
  — the module's env-tunable knobs (`INFRA_PLANE_SAVED_ENTITIES_*`,
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`, `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`).
- [../architecture/module-orientation.md](../architecture/module-orientation.md)
  — package map and module registration.
- Core reference (read-only upstream): `core/docs/core/module-security.md`
  documents the `LxModuleSecInt`/token-infrastructure contract this page
  applies.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
