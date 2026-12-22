# Boot sequence — L2 over core

How `io.github.dp3510.infra_plane.Main` starts the process: core L0 bootstrap
first, then the infra-plane L2 layer (`L2AppStarterImpl`), then the Spring Boot
web context, secret cleanup, and the interactive terminal. Loader steps return
`ProcessingResult<Boolean>` and the first loader failure aborts startup through
`ShutdownControllerModule.shutdown(1)`; command-registration failures are
logged but non-fatal (see Phase 1, step 4).

**Source:** `Main.java`, `main/L2AppStarterImpl.java`,
`loaders/L2DataLoadController.java`, `setters/L1CommandSetter.java`,
`setters/MongoDBSetter.java`, `modules/SpringRuntimeModule.java`,
`modules/SpringBootApplicationRunner.java`, `commands/lifecycle/`
**Audience:** operators, contributors

## Sequence

```mermaid
sequenceDiagram
    participant JVM as Main.main
    participant MM as ModuleManager (core)
    participant Core as CoreBootstrapModule (core)
    participant L2 as L2AppStarterImpl
    participant DLC as L2DataLoadController
    participant LD as loaders/env + loaders/remote
    participant CS as L1CommandSetter
    participant SRM as SpringRuntimeModule
    participant Runner as SpringBootApplicationRunner
    participant Spring as SpringApplication
    participant TS as TerminalModule (core)

    JVM->>MM: getEnvironment() → LxEnvironmentInt
    JVM->>Core: builder().appVersion(InfraPlaneVersion.get()).environment(env).startTerminal(false).build().start()
    Core-->>JVM: ProcessingResult success — core L0 up
    JVM->>MM: initTerminal(false) — non-daemon terminal thread
    JVM->>L2: processingWithResult()
    L2->>MM: initTerminalProgressController()
    L2->>DLC: new L2DataLoadController(environment)
    L2->>DLC: loadEnvData()
    DLC->>LD: MongoDBModule_EnvLoader.processing()
    LD-->>MM: MongoDBModule.publish(state) — atomic snapshot, wereLoaded = true
    DLC->>MM: BuilderRegistry.addBuilder("infra-plane-performance", InfraPlanePerformanceModuleBuilder)
    DLC->>MM: addModule / replaceModule(InfraPlanePerformanceModule.class, module)
    L2->>DLC: loadEnvSecrets()
    DLC->>LD: MongoDBSecrets_EnvLoader.processing() → MONGO_DB_AUTH_* into secret store
    L2->>DLC: loadRemoteSecrets()
    DLC->>LD: AdditionalVaultSecrets_EnvLoader.processing()
    DLC->>LD: AdditionalSecrets_Loader.processing() → VaultServerAdapterModule.fetchSecrets
    L2->>CS: processing()
    CS->>TS: replaceCommand("$ help") + placeCommand("$ ls-*", "$ rl-*", "$ pg-*", "$ spring-stop", "$ spring-start")
    L2-->>JVM: ProcessingResult success — "<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>"
    JVM->>SRM: new SpringRuntimeModule(environment) + addAdditionalModule("spring-runtime", holder)
    JVM->>SRM: launchInitial(args) — no secret reseed on the boot path
    SRM->>Runner: run(args)
    Runner->>Spring: app.run(args) — @ComponentScan creates controllers/services/repositories
    Spring-->>SRM: ConfigurableApplicationContext — captured in the holder
    Note over Spring: MongoDBSetter.mongoClient() @Bean runs during refresh and returns null with an ERROR log when MongoDBModule.wereLoaded() is false
    JVM->>SRM: clearSecrets() — removes MONGO_DB_AUTH_*, KEY_STORE_PWD, TRUST_STORE_PWD
    JVM->>TS: terminal.start() — interactive "> " loop
    Note over TS,SRM: runtime — $ spring-stop → holder.stop() (graceful close + stale repo-module cleanup)
    Note over TS,SRM: runtime — $ spring-start → holder.start() (both-layer secret reseed → new context)
```

## Phases

### Phase 0 — core bootstrap (`Main.main`, lines 27–40)

1. `ModuleManager.getEnvironment()` resolves the `LxEnvironmentInt` that core
   registered during its own startup.
2. `CoreBootstrapModule.builder().appVersion(InfraPlaneVersion.get())
   .environment(environment).startTerminal(false).build().start()` runs the full
   core L0 sequence (modules, secrets, HTTP clients, registries) and returns a
   `ProcessingResult<Boolean>`. `InfraPlaneVersion.get()` reads the filtered
   `infra-plane-version.properties` resource.
3. `startTerminal(false)` defers terminal creation; `Main` calls
   `ModuleManager.initTerminal(false)` itself after core bootstrap so the
   terminal exists before `L1CommandSetter` registers commands. The `false`
   makes the terminal thread **non-daemon**: with the survivable flags off,
   every other core thread is a daemon and the embedded Tomcat threads are
   the only other non-daemon threads, so after `$ spring-stop` kills Tomcat
   the terminal thread keeps the JVM — and the interactive session — alive.
   When `MAIN_MODULE_FAILSAFE_MODE` or `MAIN_MODULE_NEVER_TERMINATE_MODE` is
   set, core additionally engages the non-daemon `jvm-liveness-sentinel`
   thread right after `BASIC_STARTED` as a second JVM pin (and
   `NEVER_TERMINATE_MODE` also engages the non-daemon terminal keep-alive
   during core bootstrap — see the failure-semantics note below).
4. Any core failure → `ProcessingResult.error` + `ShutdownControllerModule.shutdown(1)`.

### Phase 1 — L2 starter (`L2AppStarterImpl.processingWithResult`)

Runs inside a `TerminalProgressRunnerModule` session named `l2-bootstrap` with
4 step units and logs `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` /
`<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>` milestones. Steps:

1. `L2DataLoadController.loadEnvData()` — `MongoDBModule_EnvLoader` parses the
   `MONGO_DB_*` and collection-name env vars into `MongoDBModule` statics and
   sets `WERE_LOADED`; then `InfraPlanePerformanceModuleBuilder` is registered
   in `BuilderRegistry` under `"infra-plane-performance"` and built (a build
   failure is **non-fatal** — defaults are used with a `WARNING`), and the
   resulting `InfraPlanePerformanceModule` is upserted into the typed module
   registry. `loadRemoteData()` is **not** invoked by the starter (it is a
   successful no-op in `L2DataLoadController`).
2. `L2DataLoadController.loadEnvSecrets()` — `MongoDBSecrets_EnvLoader` stores
   `MONGO_DB_AUTH_DATA_BASE`/`MONGO_DB_AUTH_USER`/`MONGO_DB_AUTH_PWD` as `char[]`
   in the `LxSecretStoreInt`.
3. `L2DataLoadController.loadRemoteSecrets()` —
   `AdditionalVaultSecrets_EnvLoader` stores the `ADDITIONAL_VAULT_SECRET_*`
   coordinates, then `AdditionalSecrets_Loader` uses them to fetch remote
   secrets through core's `VaultServerAdapterModule`.
4. `L1CommandSetter.processing()` — registers `$ help` (replace) plus the
   `$ ls-*`, `$ rl-*`, `$ pg-*` saved-entities commands and the
   `$ spring-stop`/`$ spring-start` lifecycle commands on the core
   `TerminalModule`. **Failure is non-fatal:** `L2AppStarterImpl` invokes the
   setter's `processing()` (a `void` entry point that discards
   `processingWithResult()`), so per-command registration failures are only
   logged inside the setter — the L2 layer still completes and Spring starts.

Any loader step failure → error `ProcessingResult` → `ShutdownControllerModule.shutdown(1)`;
command-registration failures are logged but do not abort bootstrap.

### Phase 2 — Spring context (`springBootStart` → `SpringRuntimeModule`)

`Main.springBootStart` creates a `SpringRuntimeModule` — the service's
spring-runtime holder — registers it in the `ModuleManager` additional-modules
registry under the key `"spring-runtime"`, and calls `launchInitial(args)`.
The holder delegates to `SpringBootApplicationRunner`, which builds
`SpringApplication(Main.class)` with the banner and startup info off, Spring
logging muted to `WARN`, and the pinned `DEFAULT_PROPERTIES`
(`server.shutdown=graceful`,
`spring.lifecycle.timeout-per-shutdown-phase=30s` — Spring Boot 4.2.0 already
ships both values; the explicit pin is drift protection so a future Boot
upgrade cannot silently change drain semantics). Unlike the previous inline
`app.run(args)` call, the returned `ConfigurableApplicationContext` is
**captured in the holder** so `$ spring-stop`/`$ spring-start` can close and
relaunch it at runtime. `launchInitial` performs **no secret reseed** —
secrets were loaded once by the core and L2 bootstrap and have not been
cleared yet. A launch failure returns an error `ProcessingResult`; `Main`
then logs and calls `ShutdownControllerModule.shutdown(1)`, preserving the
previous fail-fast behavior, and `clearSecrets()` is skipped — the same
exposure as the old exception path.

`@ComponentScan` picks up `io.github.dp3510.infra_plane` **and**
`io.github.dp3510.core`. During context refresh:

- `MongoDBSetter.mongoClient()` (`@Bean`) builds the `MongoClient` from
  `MongoDBModule` host/port and core `NetworkModule` SSL/mTLS settings. It
  returns `null` with an `ERROR` log if `MongoDBModule.wereLoaded()` is false —
  repositories then fail on `getCollection`.
- The five `@Repository` implementations resolve their
  `MongoCollection<Document>` via `MongoCollectionFactory` and self-register
  into `ModuleManager` under their `X_RepositoryInt` type.
- `@Service`/`@RestController` beans wire by constructor injection.

### Phase 3 — cleanup, terminal, and runtime lifecycle

1. `SpringRuntimeModule.clearSecrets()` removes `MONGO_DB_AUTH_DATA_BASE`,
   `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`, `KEY_STORE_PWD`, and
   `TRUST_STORE_PWD` from the secret store (the `ADDITIONAL_VAULT_*`
   coordinates are removed by `AdditionalSecrets_Loader` itself after use).
2. `ModuleManager.getTerminal().start()` enters the interactive `> ` command
   loop. While Spring runs, the embedded Tomcat threads are non-daemon and
   keep the JVM alive; after `$ spring-stop` closes the context they exit, and
   it is the **non-daemon terminal thread** (`initTerminal(false)`, Phase 0)
   that keeps the process — and every other `$` command — alive. Under the
   survivable flags the `jvm-liveness-sentinel` thread is a second non-daemon
   pin alongside it (it never initiates shutdown itself).
3. Runtime control lives in the holder behind two thin commands:
   `$ spring-stop` closes the context gracefully (in-flight HTTP requests
   drain, new connections are refused, bounded by the 30s shutdown-phase
   timeout) and unconditionally removes the four stale typed repository
   modules (`Configs_`/`Services_`/`ServiceReports_`/`Tokens_RepositoryInt`)
   so a later launch re-registers fresh beans; `$ spring-start` reseeds
   secrets on **both** layers in boot order — core `DataLoadControllerModule`
   (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/Vault coordinates) then
   `L2DataLoadController` (`MONGO_DB_AUTH_*`), env then remote each — runs a
   fresh `SpringApplication` through the same runner, captures the new
   context, and clears the secrets again. `$ spring-restart` runs the same
   transition atomically under the same lock — env refresh → stop → start —
   degrading to a plain start on an already-stopped holder, aborting before
   relaunch when the stop fails, and leaving an honest stopped state when the
   relaunch itself fails. All transitions are serialized on
   the holder's lifecycle lock.

## Failure semantics

| Failure point | Result |
|---------------|--------|
| Core bootstrap | error log + `shutdown(1)`, process exits |
| Any L2 loader step (`loadEnvData`/`loadEnvSecrets`/`loadRemoteSecrets`) | error `ProcessingResult` propagates; `Main` logs + `shutdown(1)` |
| `L1CommandSetter` registration failure | logged inside the setter only — `processing()` result is discarded by `L2AppStarterImpl`, bootstrap continues (non-fatal) |
| `MongoDBModule.wereLoaded() == false` at bean creation | `mongoClient()` returns `null` with `ERROR`; repositories fail when resolving collections |
| `springBootStart`/`launchInitial` failure at boot | error `ProcessingResult` → `Main` logs + `shutdown(1)`; `clearSecrets()` skipped (fail-fast preserved) |
| Missing terminal after Spring start | `ERROR` + `shutdown(1)` |
| Uncaught exception anywhere in `main` | `EXCEPTION` log + `shutdown(1)` |
| `$ spring-start` secret-reseed failure | ERROR, `runner.run` never invoked, layer stays stopped — retryable, no JVM shutdown |
| `$ spring-start` launch failure (port in use, bean error) | ERROR + stale repository modules cleaned; layer stays stopped — retryable via another `$ spring-start` |
| `$ spring-stop` on an already-stopped layer | WARNING "not running"; the idempotent stale-module cleanup still runs (heals failed-start residue) |
| `$ spring-stop`/`$ spring-start` while the opposite transition runs | serialized on the holder's lifecycle lock; the loser sees post-transition state and reports WARNING |
| `$ spring-restart` relaunch failure | ERROR; the holder reports the honest stopped state — retryable via `$ spring-start` |

Every `shutdown(status != 0)` call above goes through core's
`ShutdownControllerModule`, which two opt-in `MAIN_MODULE_*` switches can
suppress: `MAIN_MODULE_FAILSAFE_MODE=true` keeps the process alive on a core
bootstrap failure (terminal keep-alive while the lifecycle stays `FAILED`)
and suppresses `status != 0` shutdowns **only while the bootstrap window is
open** — once `ModuleManager.getTerminal().start()` latches a normal
terminal session (`NORMAL_TERMINAL_SESSION_ESTABLISHED`) the failsafe is
permanently inert for the session;
`MAIN_MODULE_NEVER_TERMINATE_MODE=true` suppresses **all** `status != 0`
shutdowns for the process lifetime. Either flag also engages core's
non-daemon `jvm-liveness-sentinel` thread right after `BASIC_STARTED`
(`CoreStarterModule`) as a second JVM pin, and `NEVER_TERMINATE_MODE`
additionally engages the non-daemon terminal keep-alive during core
bootstrap — `Main`'s `initTerminal(false)` then finds the terminal already
running and no-ops. All flags are re-read from the environment at
shutdown-call time, and normal `status == 0` termination is never
suppressed — see the core `variables/main/` pages.

`ProcessingResult` details: see
[DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) and the request
path in [request-flow.md](request-flow.md).

## Related

- [module-orientation.md](module-orientation.md) — package map and `ModuleManager` usage.
- [saved-entities.md](saved-entities.md) — what the `$ ls-*`/`$ rl-*`/`$ pg-*` commands operate on.
- Env vars: [docs/2.0.0/arguments/README.md](../2.0.0/arguments/README.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
