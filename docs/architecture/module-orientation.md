# Module orientation — `io.github.dp3510.infra_plane`

infra-plane is a Spring Boot service that sits **on top of the core L0 runtime**
(`io.github.dp3510.core`). It does not reimplement core infrastructure: environment
parsing, secrets (`LxSecretStoreInt`), HTTP clients, the terminal, the progress
controller, and the typed module registry all come from core via
`ModuleManager`. This page maps infra-plane's own packages, the Spring wiring,
and the `ModuleManager` touchpoints. The boot order is covered separately in
[boot-sequence.md](boot-sequence.md); the REST request path in
[request-flow.md](request-flow.md).

**Source:** `infra-plane/src/main/java/io/github/dp3510/infra_plane/**`
**Audience:** contributors

## Package map

| Package | Role | Key types |
|---------|------|-----------|
| `io.github.dp3510.infra_plane` (root) | Spring Boot entry point | `Main` — `@SpringBootApplication` + `@ComponentScan(basePackages = {"io.github.dp3510.infra_plane", "io.github.dp3510.core"})` |
| `main/` | L2 starter | `L2AppStarterImpl implements LxAppStarterInt` |
| `modules/` | Static configuration holders + perf config POJO + spring runtime holder | `MongoDBModule` (public static, non-`volatile` fields + `WERE_LOADED` flag), `EndPointModule` (`/infra-plane` endpoint path constants), `InfraPlanePerformanceModule` (immutable knobs, `resolve()` via `ModuleManager.getModule`), `SpringRuntimeModule` (the `"spring-runtime"` additional-module holder owning the volatile `ConfigurableApplicationContext` + lifecycle lock; `start()`/`stop()`/`restart()`/`launchInitial()`/`clearSecrets()`/`rebuildConfigurationModules()`/`getBean`, env-identity refresh of the two data-load controllers), `SpringApplicationRunnerInt` + `SpringBootApplicationRunner` (production runner pinning `DEFAULT_PROPERTIES` graceful-shutdown values) |
| `builders/env/modules/` | Env-var builder | `InfraPlanePerformanceModuleBuilder implements LxBuildableInt<InfraPlanePerformanceModule>`; parses `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`, `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` |
| `loaders/` | L2 load orchestration | `L2DataLoadController implements LxDataLoadControllerInt` (`loadEnvData`, `loadRemoteData`, `loadEnvSecrets`, `loadRemoteSecrets`) |
| `loaders/env/` | Environment-variable loaders | `MongoDBModule_EnvLoader` (parses `MONGO_DB_*` + collection names into `MongoDBModule` statics), `MongoDBSecrets_EnvLoader` (`MONGO_DB_AUTH_*` into the secret store), `AdditionalVaultSecrets_EnvLoader` (`ADDITIONAL_VAULT_SECRET_PATH`/`TOKEN`) |
| `loaders/remote/` | Remote (Vault) secrets | `AdditionalSecrets_Loader` — reads Vault coordinates from the secret store and fetches secrets via core `VaultServerAdapterModule.fetchSecrets` |
| `setters/` | Boot-time wiring | `L1CommandSetter` (terminal command registration), `MongoDBSetter` (`@Configuration` — `@Bean MongoClient`, `@Bean MongoCollectionFactory`) |
| `commands/` | Terminal commands | `main/L1HelpCommand` (replaces `$ help`); `entities/list/` (`$ ls-*`), `entities/reload/` (`$ rl-*`), `entities/purge/` (`$ pg-*`), `lifecycle/` (`$ spring-stop`, `$ spring-start`, `$ spring-restart` — thin adapters over `SpringRuntimeModule`), `status/` (`$ mongo-status`, `$ iperf-stats`), `modules/` (`InfraPlaneBuildModulesCommand` — `replaceCommand` overlay of core's `$ rb-modules`) — all implement core `LxCommandInt`/`LxNonInteractiveCommandInt` |
| `controllers/` | REST endpoints | `Base_Controller`, `Services_Controller`, `Configs_Controller`, `Tokens_Controller`, `ServiceReports_Controller`, `Universal_Controller` — all `@RestController` under `EndPointModule.ROOT_END_POINT` (`/infra-plane`) |
| `services/` | Service + authorization layer | `Services_Service`, `Configs_Service`, `Tokens_Service`, `ServiceReports_Service`, `Universal_Service` — five `@Service` beans; plus unannotated `Base_Service` exposing `static String status()` |
| `repositories/interfaces/` | Repository contracts | `Services_RepositoryInt`, `Configs_RepositoryInt`, `Tokens_RepositoryInt`, `ServiceReports_RepositoryInt`, `Universal_RepositoryInt` (`X_RepositoryInt` naming, not core's `Lx...Int`) |
| `repositories/implementations/` | MongoDB persistence | `X_RepositoryImpl` — `@Repository`, constructor-injected `MongoDBSetter.MongoCollectionFactory`, self-register into `ModuleManager`, resolve collections per call via the factory (self-healing; no cached `MongoCollection` field) |
| `security/` | Authorization | `SecurityController` (static facade), `ValidateAction` (static permission validators) |
| `models/` | Document POJOs | `service/` (`Service_Model`, `DataBase_Model`, `Collection_Model`, `Permissions_Model` enum `READ/WRITE/DELETE`, `Report_Model`), `config/` (`Config_Model`), `token/` (`Token_Model`, `AllowedEndPoints_Model`), `service_report/` (`ServiceReport_Model`) |
| `tools/` | Shared helpers | `AuthHashSupport` (SHA-256 via core `Parse.toSha256`), `BatchingSupport` (`chunkRanges` for universal batching), `QuickEntitiesAccess` (read-through cache facade), `InfraPlaneVersion`, `saved_entities/` (`SavedServices`, `SavedConfigs`, `SavedServiceReports`, `SavedTokens`) |

## Layering and dependency direction

```mermaid
flowchart TD
    subgraph Spring["Spring context (app.run)"]
        C["controllers/*_Controller<br/>@RestController"]
        S["services entity beans<br/>@Service (x5)"]
        R["repositories/implementations/*_RepositoryImpl<br/>@Repository"]
        MDS["setters/MongoDBSetter<br/>@Configuration"]
    end

    SEC["security/SecurityController + ValidateAction"]
    QEA["tools/QuickEntitiesAccess"]
    CACHE["tools/saved_entities/Saved*<br/>bounded HashMap stores"]
    RI["repositories/interfaces/*_RepositoryInt"]
    MDB[("MongoDB<br/>MongoCollection&lt;Document&gt;")]

    BOOT["loaders/L2DataLoadController<br/>+ loaders/env + loaders/remote"]
    MODS["modules/MongoDBModule snapshot holder<br/>(config()/state()/wereLoaded())<br/>+ InfraPlanePerformanceModule"]
    SET["setters/L1CommandSetter"]
    CMD["commands/** *Command"]
    MM["core ModuleManager<br/>typed + keyed registry"]

    C --> S
    S --> SEC
    SEC --> QEA
    QEA --> CACHE
    QEA --> RI
    RI -.->|implemented by| R
    R --> MDB
    R -->|self-register| MM
    MDS -->|provides MongoClient + factory| R
    MDS --> MDB
    BOOT --> MODS
    BOOT --> MM
    SET --> CMD
    CMD --> CACHE
    QEA -->|requireModule| MM
    SEC -->|entity lookups| QEA
```

Reading the graph top-down: controllers never touch repositories directly;
services authorize through the static `SecurityController` facade, which reads
entities through `QuickEntitiesAccess` (cache first, repository on miss). The
`Saved*` stores are written by repositories on mutations and by
`QuickEntitiesAccess` on cache misses. `L2DataLoadController` publishes the
`MongoDBModule` state snapshot and builds the `InfraPlanePerformanceModule`
**before** the Spring context starts, which is why
`MongoDBSetter.mongoClient()` can gate on `MongoDBModule.wereLoaded()`. Terminal commands (`$ ls-*`, `$ rl-*`, `$ pg-*`)
operate on the `Saved*` stores directly — see
[saved-entities.md](saved-entities.md).

## Spring wiring

- `Main` is the composition root: `@SpringBootApplication` plus
  `@ComponentScan(basePackages = {"io.github.dp3510.infra_plane", "io.github.dp3510.core"})`
  — the scan covers infra-plane's own packages **and** core's, so core beans
  (e.g. web customizers) are picked up too.
- Stereotypes: `@RestController` on the six controllers, `@Service` on the five
  entity services (`Base_Service` is deliberately unannotated — it only exposes
  the static `status()` helper used by `Base_Controller`), `@Repository` on the
  five repository implementations, `@Configuration` on `MongoDBSetter`.
- `MongoDBSetter` declares two beans: `mongoClient()` (builds
  `MongoClientSettings` from `MongoDBModule` host/port plus core
  `NetworkModule` SSL/mTLS flags; credentials via `secretManager.use` on
  `MONGO_DB_AUTH_*`; keystore/truststore passwords read as `char[]` and wiped
  with `Arrays.fill`; returns `null` — degraded mode, never throws — when
  mongo is disabled/unloaded, auth secrets are missing, or SSL material
  fails) and `mongoCollectionFactory(ObjectProvider<MongoClient>)` (a null
  client yields a null-client factory, so the context still launches).
- Constructor injection into `private final` fields everywhere; no `@Autowired`.
- Repositories keep the factory and resolve their `MongoCollection<Document>`
  **per call** via `factory.getCollection(MongoDBModule.config().getInfrastructureDataBaseName(), <collection name>)`
  (fixed repos through a `collection()` helper that null-checks the
  `MongoDBModule` statics first), then call
  `ModuleManager.addModule(X_RepositoryInt.class, this)` in the constructor so
  the same instances are reachable **outside** Spring — `QuickEntitiesAccess`
  and `SecurityController` fetch them with `ModuleManager.requireModule(X_RepositoryInt.class)`.
  This dual registration (Spring bean + typed module) is the bridge between the
  HTTP layer and the static security/cache helpers.

## `ModuleManager` usage (core shared state)

| Accessor | Used by | Purpose |
|----------|---------|---------|
| `getEnvironment()` → `LxEnvironmentInt` | `L2AppStarterImpl`, `L2DataLoadController`, loader no-arg constructors | env parsing/overlay source selected at bootstrap |
| `getSecretManager()` → `LxSecretStoreInt` | `MongoDBSetter`, `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`, `AdditionalSecrets_Loader`, `SpringRuntimeModule.clearSecrets` (boot post-launch + every `$ spring-start`) | `char[]` secret storage (`MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD`) |
| `getNetworkModule()` | `MongoDBSetter` | `SSL_ENABLED`, `mTLS_ENABLED`, keystore/truststore paths and types |
| `getTerminal()` → `TerminalModule` | `L1CommandSetter`, `Main` | command registry (`placeCommand`/`replaceCommand`) and `terminal.start()` |
| `getTerminalProgressController()` | `L2AppStarterImpl` | `l2-bootstrap` progress session (4 steps) |
| `getMainModule()` | `Base_Service.status`, `Main` catch block | `APP_NAME`, `CORE_VERSION` |
| `getBuilderRegistry()` | `L2DataLoadController` | registers `InfraPlanePerformanceModuleBuilder` under key `"infra-plane-performance"` (outside core's fixed `$ rb-modules` key lists — rebuilt instead by the infra-plane `$ rb-modules` overlay's `loadEnvData` pass) |
| `addModule`/`replaceModule`/`existModule`/`getModule`/`removeModule` (typed) | `L2DataLoadController` (`InfraPlanePerformanceModule.class`), repository constructors (`X_RepositoryInt.class`), `SpringRuntimeModule.removeStaleRepositoryModules` (`removeModule` ×4 on stop/launch-failure) | typed module registry |
| `requireModule` | `QuickEntitiesAccess` | typed lookup returning `ProcessingResult<T>` |
| `addAdditionalModule`/`getAdditionalModules` (keyed) | `Main.springBootStart`, `SpringRuntimeModule.get`, the `commands/lifecycle/` commands | `"spring-runtime"` holder registration/fetch |

## Naming conventions (infra-plane side)

- Spring-layer classes use the `Entity_Suffix` style: `X_Controller`,
  `X_Service`, `X_RepositoryInt`/`X_RepositoryImpl`, `X_Model`.
- Repository interfaces carry the `_Int` suffix (`Services_RepositoryInt`),
  distinct from core's consumer-facing `Lx...Int` role interfaces — infra-plane
  repositories are Spring beans first, module-registry entries second.
- Static facades and holders keep concrete names: `SecurityController`,
  `ValidateAction`, `QuickEntitiesAccess`, `Saved*`, `Base_Service.status`,
  `MongoDBModule`, `EndPointModule`, `AuthHashSupport`, `BatchingSupport`.
- Commands end in `Command` and implement `LxCommandInt` or
  `LxNonInteractiveCommandInt`; loaders end in `Loader` or
  `L2DataLoadController`; the L2 starter is `L2AppStarterImpl`.
- Endpoint paths are `public static final String` constants in
  `EndPointModule`; every controller is mounted under
  `ROOT_END_POINT = "/infra-plane"`.

## Related

- [boot-sequence.md](boot-sequence.md) — startup order and failure semantics.
- [request-flow.md](request-flow.md) — per-request authorization and persistence path.
- [saved-entities.md](saved-entities.md) — bounded cache stores and command triggers.
- [DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) — docs rules.
- Env-var reference: [docs/2.0.0/arguments/README.md](../2.0.0/arguments/README.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
