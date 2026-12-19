# Boot sequence — L2 over core

How `io.github.dp3510.infra_plane.Main` starts the process: core L0 bootstrap
first, then the infra-plane L2 layer (`L2AppStarterImpl`), then the Spring Boot
web context, secret cleanup, and the interactive terminal. Loader steps return
`ProcessingResult<Boolean>` and the first loader failure aborts startup through
`ShutdownControllerModule.shutdown(1)`; command-registration failures are
logged but non-fatal (see Phase 1, step 4).

**Source:** `Main.java`, `main/L2AppStarterImpl.java`,
`loaders/L2DataLoadController.java`, `setters/L1CommandSetter.java`,
`setters/MongoDBSetter.java`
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
    participant Spring as SpringApplication
    participant TS as TerminalModule (core)

    JVM->>MM: getEnvironment() → LxEnvironmentInt
    JVM->>Core: builder().appVersion(InfraPlaneVersion.get()).environment(env).startTerminal(false).build().start()
    Core-->>JVM: ProcessingResult success — core L0 up
    JVM->>MM: initTerminal()
    JVM->>L2: processingWithResult()
    L2->>MM: initTerminalProgressController()
    L2->>DLC: new L2DataLoadController(environment)
    L2->>DLC: loadEnvData()
    DLC->>LD: MongoDBModule_EnvLoader.processing()
    LD-->>MM: MongoDBModule statics + WERE_LOADED = true
    DLC->>MM: BuilderRegistry.addBuilder("infra-plane-performance", InfraPlanePerformanceModuleBuilder)
    DLC->>MM: addModule / replaceModule(InfraPlanePerformanceModule.class, module)
    L2->>DLC: loadEnvSecrets()
    DLC->>LD: MongoDBSecrets_EnvLoader.processing() → MONGO_DB_AUTH_* into secret store
    L2->>DLC: loadRemoteSecrets()
    DLC->>LD: AdditionalVaultSecrets_EnvLoader.processing()
    DLC->>LD: AdditionalSecrets_Loader.processing() → VaultServerAdapterModule.fetchSecrets
    L2->>CS: processing()
    CS->>TS: replaceCommand("$ help") + placeCommand("$ ls-*", "$ rl-*", "$ pg-*")
    L2-->>JVM: ProcessingResult success — "<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>"
    JVM->>Spring: app.run(args) — @ComponentScan creates controllers/services/repositories
    Note over Spring: MongoDBSetter.mongoClient() @Bean runs during refresh and returns null with an ERROR log when MongoDBModule.WERE_LOADED is false
    JVM->>MM: getSecretManager().remove(MONGO_DB_AUTH_*, KEY_STORE_PWD, TRUST_STORE_PWD)
    JVM->>TS: terminal.start() — interactive "> " loop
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
   `ModuleManager.initTerminal()` itself after core bootstrap so the terminal
   exists before `L1CommandSetter` registers commands.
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
   `$ ls-*`, `$ rl-*`, `$ pg-*` saved-entities commands on the core
   `TerminalModule`. **Failure is non-fatal:** `L2AppStarterImpl` invokes the
   setter's `processing()` (a `void` entry point that discards
   `processingWithResult()`), so per-command registration failures are only
   logged inside the setter — the L2 layer still completes and Spring starts.

Any loader step failure → error `ProcessingResult` → `ShutdownControllerModule.shutdown(1)`;
command-registration failures are logged but do not abort bootstrap.

### Phase 2 — Spring context (`springBootStart`)

`SpringApplication(Main.class)` runs with banner and startup info off and
Spring logging muted to `WARN`. `@ComponentScan` picks up
`io.github.dp3510.infra_plane` **and** `io.github.dp3510.core`. During context
refresh:

- `MongoDBSetter.mongoClient()` (`@Bean`) builds the `MongoClient` from
  `MongoDBModule` host/port and core `NetworkModule` SSL/mTLS settings. It
  returns `null` with an `ERROR` log if `MongoDBModule.WERE_LOADED` is false —
  repositories then fail on `getCollection`.
- The five `@Repository` implementations resolve their
  `MongoCollection<Document>` via `MongoCollectionFactory` and self-register
  into `ModuleManager` under their `X_RepositoryInt` type.
- `@Service`/`@RestController` beans wire by constructor injection.

### Phase 3 — cleanup and terminal

1. `clearSecrets()` removes `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`,
   `MONGO_DB_AUTH_PWD`, `KEY_STORE_PWD`, and `TRUST_STORE_PWD` from the secret
   store (the `ADDITIONAL_VAULT_*` coordinates are removed by
   `AdditionalSecrets_Loader` itself after use).
2. `ModuleManager.getTerminal().start()` enters the interactive `> ` command
   loop; the embedded web server (core network layer, `NetworkModule.APP_PORT`)
   keeps the JVM alive.

## Failure semantics

| Failure point | Result |
|---------------|--------|
| Core bootstrap | error log + `shutdown(1)`, process exits |
| Any L2 loader step (`loadEnvData`/`loadEnvSecrets`/`loadRemoteSecrets`) | error `ProcessingResult` propagates; `Main` logs + `shutdown(1)` |
| `L1CommandSetter` registration failure | logged inside the setter only — `processing()` result is discarded by `L2AppStarterImpl`, bootstrap continues (non-fatal) |
| `MongoDBModule.WERE_LOADED == false` at bean creation | `mongoClient()` returns `null` with `ERROR`; repositories fail when resolving collections |
| Missing terminal after Spring start | `ERROR` + `shutdown(1)` |
| Uncaught exception anywhere in `main` | `EXCEPTION` log + `shutdown(1)` |

Every `shutdown(status != 0)` call above goes through core's
`ShutdownControllerModule`, which two opt-in `MAIN_MODULE_*` switches can
suppress: `MAIN_MODULE_FAILSAFE_MODE=true` keeps the process alive on a core
bootstrap failure (terminal keep-alive while the lifecycle stays `FAILED`) and
suppresses `status != 0` shutdowns while the bootstrap window is open;
`MAIN_MODULE_NEVER_TERMINATE_MODE=true` suppresses **all** `status != 0`
shutdowns for the process lifetime. Both are re-read from the environment at
shutdown-call time, and normal `status == 0` termination is never suppressed —
see the core `variables/main/` pages.

`ProcessingResult` details: see
[DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) and the request
path in [request-flow.md](request-flow.md).

## Related

- [module-orientation.md](module-orientation.md) — package map and `ModuleManager` usage.
- [saved-entities.md](saved-entities.md) — what the `$ ls-*`/`$ rl-*`/`$ pg-*` commands operate on.
- Env vars: [docs/2.0.0/arguments/README.md](../2.0.0/arguments/README.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
