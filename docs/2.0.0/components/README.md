# Infra-plane components — `2.0.0-beta-01-SNAPSHOT`

Index of the service's own building blocks, grouped by package under
`io.github.dp3510.infra_plane`. Core-owned components (`ModuleManager`,
`ProcessingResult`, the execution engine, secret store, terminal) are documented
in the core `docs/2.0.0/components/` tree and are not repeated here.

Contract-level detail for the security, repository, service, and cross-cutting
machinery lives in the evergreen tree — linked per group below.

## Modules and builders

| Component | Package | Role |
|-----------|---------|------|
| `MongoDBModule` | `modules` | Atomic env-loaded snapshot holder: `config()`/`state()`/`wereLoaded()` accessors over an immutable `MongoDBModuleState` (single volatile publish; legacy public statics removed) |
| `EndPointModule` | `modules` | Compile-time REST path constants (`/infra-plane` root + per-resource segments) |
| `InfraPlanePerformanceModule` | `modules` | Immutable `INFRA_PLANE_*` knobs (12 builder knobs: saved-entity cache bounds + sweep interval, universal batch/scan-page/request-cardinality caps, binary upload cap, collection-cache bounds, create-collection index cap, scan-index marker bound); implements `LxModuleSecInt` (feat-03) |
| `InfraPlanePerformanceModuleBuilder` | `builders.env.modules` | All-or-nothing env parser for the `INFRA_PLANE_*` group; registered in core `BuilderRegistry` under `infra-plane-performance` |

## Bootstrap and loading

| Component | Package | Role |
|-----------|---------|------|
| `Main` | root | Entry point: core bootstrap → non-daemon terminal init (`initTerminal(false)`, keeps the JVM alive after `$ spring-stop`; under `MAIN_MODULE_FAILSAFE_MODE`/`MAIN_MODULE_NEVER_TERMINATE_MODE` core's `jvm-liveness-sentinel` is a second non-daemon JVM pin) → L2 start → `SpringRuntimeModule.launchInitial` → `clearSecrets` → terminal start |
| `L2AppStarterImpl` | `main` | L2 `LxAppStarterInt`: `l2-bootstrap` progress session → `L2DataLoadController` env-data/env-secrets/remote-secrets → `L1CommandSetter` |
| `L2DataLoadController` | `loaders` | `LxDataLoadControllerInt`: runs `MongoDBModule_EnvLoader`, registers + builds `InfraPlanePerformanceModule`, runs `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`, `AdditionalSecrets_Loader` |
| `MongoDBModule_EnvLoader` / `MongoDBSecrets_EnvLoader` / `AdditionalVaultSecrets_EnvLoader` | `loaders.env` | Env-source loaders for the all-or-nothing `MONGO_DB_*` group and the `MONGO_DB_AUTH_*`/`ADDITIONAL_VAULT_*` secrets |
| `AdditionalSecrets_Loader` | `loaders.remote` | Remote Vault fetch via core `VaultServerAdapterModule` + `getPreferredHttpClient`; gated on `VAULT_USE && MONGO_DB_AUTH`; removes coordinates after fetch |
| `L1CommandSetter` | `setters` | Registers the 22 infra-plane terminal registrations (20 `placeCommand` + 2 `replaceCommand`: `$ help` → `L1HelpCommand`, `$ rb-modules` → `InfraPlaneBuildModulesCommand` overlay) — 5 `ls-*` + 5 `rl-*` + 5 `pg-*` + 3 `spring-*` + `$ mongo-status` + `$ iperf-stats` |
| `MongoDBSetter` | `setters` | Spring `@Configuration`: `MongoClient`/`MongoCredential`/SSL context beans (gated on `MongoDBModule.wereLoaded()`) + `MongoCollectionFactory` existence-checked collection resolution |

## HTTP layer

| Component | Package | Role |
|-----------|---------|------|
| `Base_Controller` + 5 entity controllers | `controllers` | 6 `@RestController`s exposing the 48 endpoints under `/infra-plane`; `Base_Controller.status()` is the unauthenticated health endpoint |
| `Base_Service` + 5 `@Service`s | `services` | Business layer; every secured method routes through `SecurityController` before the repository |
| `*_RepositoryInt` / `*_RepositoryImpl` | `repositories.interfaces` / `repositories.implementations` | 5 contract/impl pairs (Services, Configs, ServiceReports, Tokens, Universal); impls self-register into `ModuleManager`'s typed registry |
| `SecurityController` + `ValidateAction` | `security` | 8-method authorization facade + permission helpers behind every service guard |

Evergreen contract pages: [../../api/interfaces/](../../api/interfaces/)
(endpoints, repositories, services) ·
[../../api/components/](../../api/components/) (security-controller,
auth-hash-support, quick-entities-access, mongo-collection-factory,
universal-repository, performance-module).

## Models

`models/` holds the Mongo-bound POJOs: `service/` (`Service_Model`,
`DataBase_Model`, `Collection_Model`, `Permissions_Model`, `Report_Model`),
`config/Config_Model`, `service_report/ServiceReport_Model`,
`token/` (`Token_Model`, `AllowedEndPoints_Model`). BSON wire shapes are
documented field-by-field in [../../service/data-models.md](../../service/data-models.md).

## Terminal commands

| Group | Commands | Path |
|-------|----------|------|
| Help | `$ help` (replaced by `L1HelpCommand`) | `commands.main` |
| List | `$ ls-services`, `$ ls-configs`, `$ ls-reports`, `$ ls-tokens`, `$ ls-entities` | `commands.entities.list` |
| Reload | `$ rl-services`, `$ rl-configs`, `$ rl-reports`, `$ rl-tokens`, `$ rl-entities` | `commands.entities.reload` |
| Purge | `$ pg-services`, `$ pg-configs`, `$ pg-reports`, `$ pg-tokens`, `$ pg-entities` | `commands.entities.purge` |
| Spring lifecycle | `$ spring-stop`, `$ spring-start`, `$ spring-restart` (atomic stop+start under the lifecycle lock) | `commands.lifecycle` |
| Status | `$ mongo-status` (module statics + client/connection probe + per-collection `EXISTS`/`MISSING`/`UNKNOWN`/`SKIPPED`), `$ iperf-stats` (performance-module knobs) | `commands.status` |
| Modules | `$ rb-modules` (replaceCommand overlay: core rebuild + env-data/secrets/perf-cache rebuild) | `commands.modules` |

Every `rl-*`/`pg-*` command submits a workload to the core execution engine via
`execution.SavedEntitiesExecutor` and prints a `WORKLOAD_RUN_ID` row — see
[../../operations/terminal.md](../../operations/terminal.md).

## Saved-entity caches and execution engine

| Component | Package | Role |
|-----------|---------|------|
| `SavedServices` / `SavedConfigs` / `SavedServiceReports` / `SavedTokens` | `tools.saved_entities` | Static `HashMap` RAM caches with TTL/size eviction (`INFRA_PLANE_SAVED_ENTITIES_*`) |
| `QuickEntitiesAccess` | `tools` | Read-through facade: `requireModule` → repository `fetchById` → cache `add` |
| `AuthHashSupport` | `tools` | SHA-256 hashing of `Auth-Clear-Key` plus constant-time compare (`hashAuthClearKey`, `compareAuthHashes`); `hashHeaderValue` retained but unused since the raw token-id transport (D5) |
| `BatchingSupport` | `tools` | Chunk-range splitting for the universal many-operations |
| `InfraPlaneVersion` | `tools` | Runtime version from filtered `infra-plane-version.properties` |
| `SavedEntityStoreInt` | `execution` | Store contract (snapshotIds/wipe/refetchItem/purge) the engine tasks drive |
| `Saved{Tokens,Services,Configs,ServiceReports}StoreAdapter` | `execution` | Singleton adapters binding each `Saved*` cache + `QuickEntitiesAccess.fetchX` to the contract |
| `SavedEntitiesReloadWorkload`/`Task`, `SavedEntitiesPurgeWorkload`/`Task`, `SavedEntitiesPurgeResult` | `execution` | Generic engine workloads/tasks; workload ids `saved-<key>-reload`/`saved-<key>-purge` |
| `SavedEntitiesExecutor` | `execution` | Shared executor: `ENGINE_LOCK` serialization, register-once-per-engine, `RunResultCollector` outcome correlation, COMPLETED-only success |

Deep dives: [../../service/saved-entities.md](../../service/saved-entities.md) ·
[../../architecture/saved-entities.md](../../architecture/saved-entities.md) ·
[../../service/secrets-management.md](../../service/secrets-management.md) ·
[../../service/module-security.md](../../service/module-security.md).
