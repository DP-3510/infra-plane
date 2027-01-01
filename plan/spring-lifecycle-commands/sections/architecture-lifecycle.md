# Architecture & lifecycle — spring-lifecycle-commands

Detailed design for `SpringRuntimeModule` (holder), the runner seam, the
state machine, and every restart hazard with its mitigation. Evidence base:
`research/target-repo.md`, `research/ecosystem.md`.

## Component map

```
Main.main
  ├─ CoreBootstrapModule.start()          (unchanged)
  ├─ ModuleManager.initTerminal(false)    (CHANGED: was initTerminal())
  ├─ L2AppStarterImpl.processingWithResult()
  │    └─ L1CommandSetter → setSpringCommands → $ spring-start / $ spring-stop
  ├─ springBootStart(args)
  │    ├─ new SpringRuntimeModule(environment)          (new)
  │    ├─ ModuleManager.addAdditionalModule("spring-runtime", holder)
  │    ├─ holder.launchInitial(args)   → SpringBootApplicationRunner.run
  │    │                                 → ConfigurableApplicationContext
  │    └─ holder.clearSecrets()        (moved from Main.clearSecrets)
  └─ terminal.start()                   (unchanged; main thread exits)

$ spring-stop  → SpringStopCommand  → holder.stop()
$ spring-start → SpringStartCommand → holder.start()
```

## SpringRuntimeModule (`modules/SpringRuntimeModule.java`)

Registered in the additional-modules registry — NOT the typed registry —
because it is service runtime state, not a replaceable typed module
(ecosystem.md:54-61, QRE `"infra-plane-adapter"` precedent).

```java
public class SpringRuntimeModule {
    public static final String ADDITIONAL_MODULE_KEY = "spring-runtime";

    // VARIABLES
    private final LxEnvironmentInt environment;
    // core-level secrets (KEY_STORE_PWD, TRUST_STORE_PWD, Vault coordinates)
    // are loaded ONLY by core loaders — DataLoadControllerModule — NOT by
    // L2DataLoadController (MONGO_DB_AUTH_* only). Both layers must be
    // reseeded on restart, in boot order: core first, then L2
    // (CoreStarterModule.java:192-243 precedes L2AppStarterImpl.java:54-72).
    private final LxDataLoadControllerInt coreDataLoadController;  // DataLoadControllerModule
    private final LxDataLoadControllerInt l2DataLoadController;    // L2DataLoadController
    private final SpringApplicationRunnerInt runner;               // SpringBootApplicationRunner
    private final Object lifecycleLock = new Object();
    private volatile ConfigurableApplicationContext applicationContext;
    private volatile String[] launchArgs;
```

Member order per DP-3510 style: VARIABLES → CONSTRUCTORS → GETTERS & SETTERS
→ VALIDATORS → functions (`// START`, `// STOP`, `// OTHER` sections).

Constructors:

- Production: `SpringRuntimeModule(LxEnvironmentInt environment)` — builds
  `new DataLoadControllerModule(environment)` (core,
  `sdks/core/.../loaders/DataLoadControllerModule.java:13-24`, public, no core
  change needed), `new L2DataLoadController(environment)`, and
  `new SpringBootApplicationRunner()`.
- Test seam: package-private or public overload accepting both
  `LxDataLoadControllerInt`s + `SpringApplicationRunnerInt` so unit tests
  inject recording fakes (no Mockito in repo — hand-rolled fakes, JUnit 5
  only).

### Public API (all return `ProcessingResult<Boolean>`)

- `start()` — restart path used by `$ spring-start`:
  1. `synchronized (lifecycleLock)`.
  2. If `applicationContext != null && applicationContext.isActive()` →
     `ProcessingResult.error(LogStatus.WARNING, "Spring application context is already running.")`.
  3. Re-seed secrets in BOOT ORDER, BOTH layers (critic finding 1 —
     `KEY_STORE_PWD`/`TRUST_STORE_PWD` are loaded ONLY by core loaders, NOT by
     `L2DataLoadController` which covers `MONGO_DB_AUTH_*` only):
     a. `coreDataLoadController.loadEnvSecrets()` — core
        `DataLoadControllerModule` → `NetworkSecretsEnvLoaderModule` puts
        `KEY_STORE_PWD`/`TRUST_STORE_PWD`
        (`core/.../loaders/env/secrets/NetworkSecretsEnvLoaderModule.java:47-60`);
     b. `coreDataLoadController.loadRemoteSecrets()` — `VaultSecretsEnvLoaderModule`
        + `NetworkSecretsLoaderModule`
        (`core/.../loaders/remote/secrets/NetworkSecretsLoaderModule.java:128-143`);
     c. `l2DataLoadController.loadEnvSecrets()` — `MongoDBSecrets_EnvLoader`
        (`L2DataLoadController.java:78-85`);
     d. `l2DataLoadController.loadRemoteSecrets()` — `AdditionalVaultSecrets_
        EnvLoader` + `AdditionalSecrets_Loader` (`L2DataLoadController.java:88-99`).
     Mirrors boot order (`CoreStarterModule.java:192-243` core secrets precede
     `L2AppStarterImpl.java:54-72` L2 secrets). Each step's failure → ERROR
     return BEFORE `run()`; Spring stays down, retryable. All four loaders are
     idempotent/re-runnable (env loader skips existing keys; remote loader
     re-fetches Vault and re-removes coordinate secrets — critic verified).
  4. `runner.run(launchArgs)` → new context. On ANY failure the runner
     exception is converted inside `launch` to an error `ProcessingResult`;
     the failure branch then runs `removeStaleRepositoryModules()` BEFORE
     returning (critic finding 2): a late bean failure can leave the four
     repository beans putIfAbsent-registered against a `MongoClient` that
     Spring Boot then closes, and `applicationContext` stays null so
     `stop()` alone could not repair it on the next attempt.
  5. Store context volatile; `clearSecrets()`; success MESSAGE.
- `launchInitial(String[] args)` — boot path used by `Main.springBootStart`:
  launch → store context + args → return `ProcessingResult`. NO secret reseed
  (secrets are still loaded at boot — `clearSecrets` has not run yet) and NO
  `clearSecrets()` inside (Main calls it explicitly after success,
  preserving exact current boot ordering `Main.java:53-54`).
  Implementation: private `launch(args)` shared by both; `start()` wraps it
  with reseed-before + clearSecrets-after; `launchInitial` wraps with neither.
  BOOT-FAILURE CONTRACT (both critics, findings 2/3): `launch` catches runner
  exceptions into an error `ProcessingResult`; on `!getSuccess()` Main calls
  `ShutdownControllerModule.shutdown(1)` — preserving today's fail-fast
  (`Main.java:65-68` catch → shutdown(1)). On boot failure `clearSecrets()`
  is NOT called — same as today (an exception at `springBootStart` skipped
  `Main.java:54`); secrets remain in the store, matching pre-change exposure.
  `removeStaleRepositoryModules()` still runs on the boot-failure path inside
  `launch` (same cleanup as the restart-failure path).
- `stop()` — `$ spring-stop` path:
  1. `synchronized (lifecycleLock)`.
  2. Snapshot `ctx = applicationContext`; if non-null and active →
     `ctx.close()` — graceful because `server.shutdown=graceful` +
     `spring.lifecycle.timeout-per-shutdown-phase` are pinned default
     properties; blocks the calling `terminal-command-*` thread until
     in-flight requests drain or the phase timeout elapses. Close exception →
     EXCEPTION result, context field left for retry inspection (cleanup
     deferred to the retry — do NOT removeModule against a possibly-live
     context).
  3. `removeStaleRepositoryModules()` — UNCONDITIONAL once the close attempt
     resolves (or immediately when the context was already inactive):
     `ModuleManager.removeModule(...)` for the four self-registering
     repository interfaces — `Configs_RepositoryInt`,
     `Services_RepositoryInt`, `ServiceReports_RepositoryInt`,
     `Tokens_RepositoryInt` — so the next `app.run()` bean constructors
     re-register fresh instances via putIfAbsent instead of silently keeping
     repositories bound to the dead `MongoClient`
     (`ModuleManagerModule.java:294-313`; impl constructors at
     `repositories/implementations/*_RepositoryImpl.java:31-37`).
     `removeModule` is idempotent (returns false when absent,
     `ModuleManagerModule.java:390-393`), so running it when already stopped
     is a safe heal for the failed-`start()` residue case.
     `Universal_RepositoryImpl` does not self-register — untouched.
  4. `applicationContext = null`; WARNING-level result when the context was
     already inactive (see commands.md for the
     `ProcessingResult.success(LogStatus.WARNING, …)` convention), MESSAGE
     on a real stop.
- `clearSecrets()` — public; removes the five secret keys currently removed by
  `Main.clearSecrets()` (`Main.java:85-94`): `MONGO_DB_AUTH_DATA_BASE`,
  `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`, `KEY_STORE_PWD`,
  `TRUST_STORE_PWD` via `ModuleManager.getSecretManager().remove(...)`.
  Null-check the secret manager (defensive; core always provides one post-
  bootstrap). `char[]` discipline preserved — values never materialized.
- `isRunning()` — `applicationContext != null && applicationContext.isActive()`.
- Static fetch helper for commands:
  `public static SpringRuntimeModule get()` →
  `(SpringRuntimeModule) ModuleManager.getAdditionalModules(ADDITIONAL_MODULE_KEY)`
  wrapped in try/catch → null on failure. Commands call this; null → ERROR
  "Spring runtime module is not registered."

### State machine

```
            launchInitial(args) / start()
   STOPPED ───────────────────────────► RUNNING
     ▲                                   │
     │              stop()               │
     └───────────────────────────────────┘
```

- `STOPPED`: `applicationContext == null` or `!isActive()`.
- `RUNNING`: context active.
- Transitions are atomic under `lifecycleLock`; `applicationContext` is
  `volatile` so `isRunning()` is a safe unsynchronized read.
- No intermediate STARTING/STOPPING states: `ctx.close()` is synchronous
  (blocks until graceful shutdown completes or times out), and `run()` returns
  only after refresh — the lock is held for the whole transition, which also
  serializes a racing `$ spring-start`/`$ spring-stop` pair (second caller
  sees post-transition state and returns WARNING/ERROR).

## Runner seam

`modules/SpringApplicationRunnerInt.java`:

```java
public interface SpringApplicationRunnerInt {
    public ConfigurableApplicationContext run(String[] args);
}
```

`modules/SpringBootApplicationRunner.java` — production implementation,
absorbing the current `Main.springBootStart` body (`Main.java:71-83`):

```java
// exposed for the unit test asserting the pinned properties (completeness
// critic finding 4 — cheap regression safety)
static final Map<String, Object> DEFAULT_PROPERTIES = Map.of(
    "server.shutdown", "graceful",
    "spring.lifecycle.timeout-per-shutdown-phase", "30s");

SpringApplication app = new SpringApplication(Main.class);
app.setBannerMode(Banner.Mode.OFF);
app.setLogStartupInfo(false);
app.setDefaultProperties(DEFAULT_PROPERTIES);
return app.run(args);
```

Notes:

- `System.setProperty("logging.level.root", "WARN")` /
  `"logging.level.org.springframework", "WARN"` stay in `Main.springBootStart`
  (JVM-global, boot-time concern) OR move into the runner — implementer picks
  one place; runner is cleaner since restart re-enters the same path and the
  properties are idempotent. Plan recommendation: move into runner so ALL
  launch paths (boot + restart) share identical Spring config.
- `Map.of` is fine (not a stream/lambda/Optional). If style review prefers,
  `HashMap` + `put`.
- CORRECTED (ecosystem critic finding 4): the earlier claim "default shutdown
  is immediate" was WRONG for this repo — `infra-plane/pom.xml:9-11` uses
  `spring-boot-starter-parent` **4.2.0**, where `ServerProperties.shutdown`
  already initializes to `Shutdown.GRACEFUL` and
  `spring.lifecycle.timeout-per-shutdown-phase` already defaults to `30s`
  (verified in `~/.m2` artifacts). The explicit `setDefaultProperties` pin is
  therefore REDUNDANT-BUT-HARMLESS drift protection — kept deliberately so a
  future Boot upgrade cannot silently change drain semantics. `30s` matches
  the upstream default; open question 1 in PLAN.md §14 only asks the user to
  confirm the value.
- `server.shutdown=graceful` makes embedded Tomcat stop accepting new
  connections and drain in-flight requests on `context.close()`;
  `timeout-per-shutdown-phase` bounds the wait.
- `SpringApplication.run` registers a per-context JVM shutdown hook;
  `AbstractApplicationContext.close()` calls `Runtime.removeShutdownHook`
  (verified in spring-context 7.1.0) → repeated run/close cycles safe.
- Runner contract: `run(String[] args)` must NOT declare checked exceptions;
  `SpringApplication.run` failures are caught inside the holder's private
  `launch` and converted to error `ProcessingResult` (see `start()`/
  `launchInitial` contract above).

## JVM-exit trap — the critical fix

All core threads are daemon; Tomcat threads are the only non-daemon threads
(target-repo.md:13-17). After `spring-stop`, `context.close()` kills Tomcat
threads → if every remaining thread is daemon the JVM exits and the terminal
dies.

Fix: `Main.java:42` `ModuleManager.initTerminal()` →
`ModuleManager.initTerminal(false)`. Core documents this exact intent:
"hosts that need the terminal to keep the JVM alive call initTerminal(false)
explicitly" (`core/.../ModuleManager.java:1123-1125`). The terminal-thread
becomes non-daemon; terminal-command threads inherit the daemon flag from
terminal construction (ecosystem.md:27-29) so command threads also stay
non-daemon — they are short-lived anyway.

Side effect to verify in review: with Spring RUNNING, both Tomcat threads and
the terminal thread are non-daemon — no behavior change at boot. `$ quit` /
core shutdown paths still work because `ShutdownControllerModule.shutdown`
exits explicitly regardless of daemon flags.

## Restart hazard checklist (all mitigated)

| # | Hazard | Mitigation |
|---|--------|-----------|
| 1 | JVM exit after Tomcat threads die | `initTerminal(false)` — non-daemon terminal thread |
| 2 | Stale typed modules → dead MongoClient routing | `removeStaleRepositoryModules()` ×4 — unconditional in `stop()` after close resolves AND on every `launch` failure path (idempotent); fresh beans re-register on next run |
| 3 | Secrets wiped → silent auth/SSL loss | `start()` reseeds BOTH layers in boot order — core `DataLoadControllerModule` (env+remote: `KEY_STORE_PWD`/`TRUST_STORE_PWD`/Vault) THEN `L2DataLoadController` (env+remote: `MONGO_DB_AUTH_*`) — BEFORE `run()`, `clearSecrets()` after |
| 4 | SavedX RAM caches | context-independent statics; `reloadAll` heals; DB is truth |
| 5 | MongoDBModule statics / InfraPlanePerformanceModule | persist across restart by design; new `MongoClient` bean per context |
| 6 | Spring shutdown hooks | per-context hook removed on `close()`; safe re-run |
| 7 | Command race (separate terminal-command-* threads) | single `lifecycleLock` serializes start/stop |
| 8 | `$ spring-stop` while requests in flight | graceful shutdown drains; new connections refused |
| 9 | `$ spring-start` while running / `$ spring-stop` while stopped | state checks under lock → WARNING/ERROR, no-op |
| 10 | `Universal_RepositoryImpl` lazy getModule path | unaffected — resolves fresh module after re-registration |
| 11 | Boot-failure regression: `launchInitial` returns `ProcessingResult` instead of throwing — an unchecked failure would boot a degraded JVM (terminal alive, no Spring, no HTTP) | `Main` checks `getSuccess()` → `ShutdownControllerModule.shutdown(1)`; `clearSecrets()` skipped on failure (same as today) |

## What is deliberately NOT done

- No `ShutdownControllerModule.shutdown` anywhere — it latches
  `CoreLifecycleState.TERMINATED` and exits the JVM (ecosystem.md:15-16).
- No `@PreDestroy`/`@PostConstruct` additions — none exist; `close()` covers
  bean destruction.
- No changes to `Saved*` caches, `SecurityController`, controllers/services —
  rebuilt per context.
- No core repository changes.
