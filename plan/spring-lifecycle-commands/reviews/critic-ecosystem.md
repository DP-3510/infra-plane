# Critic verdict — ecosystem correctness lens

- Initiative: `spring-lifecycle-commands`
- Plan reviewed: `plan/spring-lifecycle-commands/PLAN.md` (STATUS: DRAFT, last
  updated 2026-12-19) + `sections/{architecture-lifecycle,commands,verification}.md`
  + `research/{target-repo,ecosystem}.md`
- Lens: ecosystem correctness — plan design claims verified against actual code
  in `infra-plane` and the authorized read-only roots (`sdks/core`,
  `apps/quant-research-engine`).
- Verdict: **CHANGES_REQUESTED**

## Findings (ordered by severity)

### 1. BLOCKING — secret reseed on `$ spring-start` does not restore
`KEY_STORE_PWD` / `TRUST_STORE_PWD`; SSL silently breaks on restart

Plan location: `sections/architecture-lifecycle.md:63-67` (`start()` step 3:
"Re-seed secrets: `dataLoadController.loadEnvSecrets()` then
`loadRemoteSecrets()`"), PLAN.md §3 scope bullet "re-seeding secrets first",
step `holder-module` outputs.

Evidence:

- `Main.clearSecrets()` wipes five keys including `KEY_STORE_PWD` and
  `TRUST_STORE_PWD` (`infra-plane/.../Main.java:85-94`).
- Those two keys are loaded **only by core loaders**, orchestrated by core
  `DataLoadControllerModule`:
  - env: `NetworkSecretsEnvLoaderModule` puts `KEY_STORE_PWD`/`TRUST_STORE_PWD`
    (`sdks/core/.../loaders/env/secrets/NetworkSecretsEnvLoaderModule.java:47-60`)
  - remote: `NetworkSecretsLoaderModule` puts the same keys from Vault
    (`sdks/core/.../loaders/remote/secrets/NetworkSecretsLoaderModule.java:128-143`)
  - invoked during core bootstrap at `CoreStarterModule.java:192-243` via
    `new DataLoadControllerModule(currentEnvironment).loadEnvSecrets()` /
    `.loadRemoteSecrets()` (`sdks/core/.../loaders/DataLoadControllerModule.java:40-66`).
- The plan's reseed uses **only** `L2DataLoadController`, whose
  `loadEnvSecrets()` delegates to `MongoDBSecrets_EnvLoader` (MONGO_DB_AUTH_*
  only — `L2DataLoadController.java:78-85`,
  `loaders/env/MongoDBSecrets_EnvLoader.java:32-62`) and whose
  `loadRemoteSecrets()` delegates to `AdditionalVaultSecrets_EnvLoader` +
  `AdditionalSecrets_Loader` (MONGO_DB_AUTH_* only —
  `L2DataLoadController.java:88-99`,
  `loaders/remote/AdditionalSecrets_Loader.java:54-64`).

Consequence: after the first `clearSecrets()`, every `$ spring-start` rebuilds
the Spring context with `SSL_ENABLED` but no store passwords. `SslSetterModule`
reads them via `secretManager.use(...)` which no-ops on missing keys
(`sdks/core/.../setters/SslSetterModule.java:39-51`), and
`MongoDBSetter.buildMongoSSLContext` gets a null `TRUST_STORE_PWD`
(`setters/MongoDBSetter.java:106-108`). This is exactly the "broken SSL
silently" hazard the research itself documented
(`research/target-repo.md:51-52`) — the proposed mitigation does not cover it.

Required change: the holder must reseed **both** secret layers, mirroring boot
order (core secrets first, then L2 secrets — `CoreStarterModule.java:192-243`
preceded `L2AppStarterImpl.java:54-72`). Concretely: give
`SpringRuntimeModule` a second `LxDataLoadControllerInt` —
`new DataLoadControllerModule(environment)` (public class,
`sdks/core/.../loaders/DataLoadControllerModule.java:15-24`, no core change
needed) — and call its `loadEnvSecrets()` + `loadRemoteSecrets()` before the
L2 controller calls inside `start()`. Update `architecture-lifecycle.md`
(start() steps, constructor/fields, hazard-table row 3), PLAN.md §3/§11
`holder-module` outputs+acceptance, and the test plan (assert both controllers
are invoked, in order, before `runner.run`).

### 2. MEDIUM — failed `$ spring-start` can leave stale typed repository
modules that nothing cleans up

Plan location: `architecture-lifecycle.md:75-93` (`stop()` early-returns when
`applicationContext == null`/inactive; `removeModule`×4 only runs after a
successful `close()`), hazard-table row 2.

Evidence:

- The four repository beans self-register via putIfAbsent
  `ModuleManager.addModule(X_RepositoryInt.class, this)` (e.g.
  `repositories/implementations/Services_RepositoryImpl.java:33`; same pattern
  in the other three impls). `addModule` silently rejects when an entry exists
  (`sdks/core/.../ModuleManagerModule.java:294-313`).
- If `runner.run()` throws **after** singleton instantiation (a late bean
  failure — e.g. a controller/service bean error; note the embedded server
  starts in `onRefresh()` *before* `finishBeanFactoryInitialization`, so a
  port-bind failure is safe, but other refresh failures are not), the
  repository beans may already be registered and bound to a `MongoClient` that
  Spring Boot's failure handling then closes. The holder stores no context on
  failure (plan: "context stays null"), so:
  - a retry `start()` creates new beans whose `addModule` is silently
    rejected → dead-client routing persists forever;
  - `stop()` cannot repair it because it early-returns WARNING when the
    context field is null — `removeModule`×4 never executes.

Required change: specify idempotent cleanup on the failure path. Either (a)
`start()`'s `run()`-failure branch runs the same `removeModule`×4 cleanup, or
(b) `stop()` runs `removeModule`×4 unconditionally — it is idempotent
(`removeModule` returns false when the entry is absent,
`ModuleManagerModule.java:390-393`). Doing both is cheap and safest. Update
`architecture-lifecycle.md` pseudocode + hazard table, and add a test: runner
fails after fake repository modules were registered → subsequent `start()`
re-registers fresh instances.

### 3. MEDIUM — boot-path failure semantics of `launchInitial` unspecified

Plan location: PLAN.md step `main-wiring` (Main.java changes),
`architecture-lifecycle.md:68-74` (`launchInitial` returns
`ProcessingResult`).

Evidence: today `springBootStart` lets `app.run(args)` throw; the exception
propagates to `main`'s catch → `ShutdownControllerModule.shutdown(1)`
(`Main.java:65-68`) — fail-fast boot. Once `launchInitial` returns a
`ProcessingResult` instead of throwing, `Main` must explicitly check it and
call `shutdown(1)` on failure, or a failed boot leaves a degraded JVM (terminal
alive via the new non-daemon thread, no Spring, no HTTP) instead of exiting —
a behavior change the plan does not mention. Also decide and document whether
`clearSecrets()` still runs on boot failure (today it does not — the exception
skips `Main.java:54`).

Required change: state in `architecture-lifecycle.md`/step `main-wiring` that
`Main` checks the `launchInitial` result and invokes
`ShutdownControllerModule.shutdown(1)` on failure, preserving current
fail-fast semantics; record the `clearSecrets()`-on-boot-failure choice.

### 4. MINOR (accuracy) — "default shutdown is immediate" is wrong for the
actual Spring Boot version

`infra-plane/pom.xml:9-11` uses `spring-boot-starter-parent` **4.2.0**. Verified
against the resolved artifacts in `~/.m2`: `ServerProperties.shutdown`
initializes to `Shutdown.GRACEFUL`
(`spring-boot-web-server-4.2.0.jar`, `ServerProperties` constructor bytecode)
and `spring.lifecycle.timeout-per-shutdown-phase` already defaults to `30s`
(`spring-boot-autoconfigure-4.2.0.jar` configuration metadata). So
`setDefaultProperties` with `server.shutdown=graceful` +
`timeout-per-shutdown-phase=30s` is redundant-but-harmless explicit pinning —
keep it (protects against upstream default drift), but correct
`research/target-repo.md:63-65` and PLAN.md §4 wording which claim the
defaults must be set because shutdown defaults to immediate.

## Verified-OK claims (evidence)

- **`initTerminal(false)` is real and sufficient.** Documented intent at
  `sdks/core/.../ModuleManager.java:1123-1143`; `initTerminal()` delegates
  with `true` (:1126-1128). `TerminalModule(daemonThread)` stores the flag and
  `terminal.start()` does `terminalThread.setDaemon(daemonThread)`
  (`TerminalModule.java:62-75,284-291`); command threads inherit it via
  `TerminalCommandControllerModule(daemonThreads)` →
  `commandThread.setDaemon(daemonThreads)`
  (`TerminalCommandControllerModule.java:32-36,112-119`). `initTerminal`
  no-ops only if the module already exists (:1133-1142); core bootstrap with
  `startTerminal(false)` does not create it
  (`CoreBootstrapModule.java:39-48`), and `Main` calls `initTerminal` before
  `terminal.start()` (`Main.java:42,63`). One non-daemon terminal thread keeps
  the JVM alive after Tomcat threads die — claim confirmed.
- **`removeModule` is the right API.** `ModuleManager.removeModule(Class)`
  exists (`ModuleManager.java:526`) → `ModuleManagerModule.removeModule`
  (:371-399) rejects only `FIXED_ROOT_PAIRS` types (:378, :85-100); the four
  repository interfaces are not fixed-root. Only those four impls self-register
  in infra-plane main code (grep: exactly four `addModule` call sites in
  `repositories/implementations/`; `InfraPlanePerformanceModule` registers via
  `L2DataLoadController.java:137` but is context-independent config). Services
  hold repository references but are per-context Spring beans destroyed on
  `close()` (e.g. `Services_Service.java:18,24-28`) — a new context builds new
  services+repositories, so `removeModule` on stop is indeed only needed for
  the `ModuleManager` registry lookups. `QuickEntitiesAccess` resolves via
  `ModuleManager.requireModule` at call time
  (`tools/QuickEntitiesAccess.java:18-26`), so removal yields clean nulls, not
  dead-client exceptions. `Universal_RepositoryImpl` does not self-register —
  confirmed.
- **Command contract matches.** `LxNonInteractiveCommandInt extends
  LxCommandInt` with `public void processing()`
  (`sdks/core/.../interfaces/commands/LxCommandInt.java`,
  `LxNonInteractiveCommandInt.java:17`); non-interactive commands bypass the
  input latch and run concurrently
  (`TerminalCommandControllerModule.java:97-128`). `L1CommandSetter` group
  pattern and `placeCommand`/`replaceCommand` usage match
  (`setters/L1CommandSetter.java:21-57,59-187`); `L1HelpCommand` uses
  `LinkedHashMap` groups (`commands/main/L1HelpCommand.java:22-46`). Existing
  commands already implement `LxNonInteractiveCommandInt`
  (`commands/entities/purge/PurgeSavedServicesCommand.java:15`).
- **`context.close()` graceful shutdown + property names.** Both properties
  exist in Spring Boot 4.2.0 metadata (verified in `~/.m2` jars, see finding
  4). `SpringApplication.setDefaultProperties` is the correct injection point
  given zero `application.*` resources.
- **Spring shutdown hook is removed on `close()`.** Verified in
  `spring-context-7.1.0.jar`: `AbstractApplicationContext.close()` calls
  `Runtime.removeShutdownHook(shutdownHook)` — repeated run/close cycles are
  safe, plan claim confirmed.
- **Secret-loader idempotency (for what they cover).**
  `MongoDBSecrets_EnvLoader` skips keys that `exist()`
  (`MongoDBSecrets_EnvLoader.java:32-57`); `AdditionalVaultSecrets_EnvLoader`
  re-puts unconditionally (:28-40) and `AdditionalSecrets_Loader` re-fetches
  Vault and re-removes the coordinate secrets each call
  (`AdditionalSecrets_Loader.java:86-109`) — safe to re-run; the gap is
  coverage (finding 1), not idempotency.
- **No additional missed hazards found.** `@ComponentScan` over
  `io.github.dp3510.core` picks up exactly one stereotype —
  `SslSetterModule` (`@Configuration`,
  `sdks/core/.../setters/SslSetterModule.java:15-16`) — a per-context
  `WebServerFactoryCustomizer` reading `ModuleManager` statics, safe on
  re-run. No static `ApplicationContext`/`MongoClient`/repository holders
  exist in infra-plane (grep clean). `SavedX` caches are plain statics;
  `MongoDBModule`/`NetworkModule` statics persist by design.
  `ShutdownControllerModule.shutdown` remains the only JVM-exit path and is
  unaffected by daemon flags.

## Threading check (mandate item 7)

`SpringApplication.run()` does **not** block for the application's lifetime —
it returns the `ConfigurableApplicationContext` after refresh; embedded Tomcat
keeps serving on its own threads (current `Main.java:82` discards the return
and proceeds to `terminal.start()`). Therefore running `runner.run()` inside
`$ spring-start`'s `terminal-command-*` thread returns once the context is
refreshed — it does **not** block for the app lifetime. Only `ctx.close()`
blocks, bounded by `spring.lifecycle.timeout-per-shutdown-phase` (30s). The
plan's threading model is sound; no defect.

## Open questions / unverified assumptions

- Whether ops wants the shutdown timeout env-tunable (already PLAN.md §14
  open question 1) — orthogonal to this verdict.
- `AnnotationConfigApplicationContext` as the test fake: exists in
  spring-context 7.1.0; implementer may prefer `GenericApplicationContext` —
  either satisfies `isActive()`/`close()`.

## Required before approval

1. Add core-secret reseeding (`DataLoadControllerModule` env+remote) to
   `SpringRuntimeModule.start()` before the L2 secret loads (finding 1).
2. Specify stale-module cleanup on `start()` failure and/or unconditional
   `removeModule`×4 in `stop()` (finding 2).
3. Specify `launchInitial` failure → `ShutdownControllerModule.shutdown(1)`
   in `Main` (finding 3).
4. Correct the "default shutdown is immediate" wording (finding 4, minor).
