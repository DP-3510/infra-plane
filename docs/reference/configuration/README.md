# Configuration reference

**Source:** `io.github.dp3510.infra_plane.loaders.env`, `io.github.dp3510.infra_plane.loaders.remote`, `io.github.dp3510.infra_plane.builders.env.modules`, `io.github.dp3510.infra_plane.loaders.L2DataLoadController`, core `io.github.dp3510.core.builders.env.modules` / `io.github.dp3510.core.loaders.env.secrets`
**Audience:** operators, integrators, contributors

## Purpose

This page is the consolidated index of **every environment variable infra-plane
reads**: the **28 variables owned by this repository** (documented in full below,
each verified against its `LxEnvironmentInt.parse*` call site) plus **pointers to
the 152 core-owned variables** that are in effect because infra-plane boots on
`io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` (`infra-plane/pom.xml`). Core
variables are documented once, in the core repository — this page does not
duplicate them.

Per-variable pages for the 2.0.0 release line live under
[../../2.0.0/arguments/](../../2.0.0/arguments/) (infra-plane-owned) and
[../../2.0.0/arguments/core/README.md](../../2.0.0/arguments/core/README.md)
(core-owned pointer table).

## How configuration is loaded

`Main.main` (`infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`)
boots in this order:

1. **Core bootstrap** — `CoreBootstrapModule.builder().appVersion(...).environment(...).startTerminal(false).build().start()`
   builds every core env module from `ModuleManager.getEnvironment()` (a snapshot
   of `System.getenv()`). Phase-1 builders always run; Phase-2 builders
   (`vault-module`, `network-module`, `clients-module`) and the core secret
   loaders run **only when `MAIN_MODULE_CORE_AUTO_START=true`**.
2. **L2 environment data** — `L2DataLoadController.loadEnvData()` runs
   `MongoDBModule_EnvLoader` (the `MONGO_DB_*`/collection group, fatal on
   failure) and `InfraPlanePerformanceModuleBuilder` (the `INFRA_PLANE_*` group,
   **non-fatal**: a failed build logs the error and bootstrap continues on
   `new InfraPlanePerformanceModule()` defaults — `L2DataLoadController.java:52-60`).
3. **L2 environment secrets** — `loadEnvSecrets()` runs `MongoDBSecrets_EnvLoader`
   (skipped when Vault is enabled or `MONGO_DB_AUTH=false`).
4. **L2 remote secrets** — `loadRemoteSecrets()` runs
   `AdditionalVaultSecrets_EnvLoader` (env coordinates for the Vault path) then
   `AdditionalSecrets_Loader` (fetches `MONGO_DB_AUTH_*` from Vault).
5. `SpringRuntimeModule.launchInitial` starts the Spring Boot context and
   captures it in the `"spring-runtime"` holder; `SpringRuntimeModule.clearSecrets()`
   then removes the loaded secret values from `LxSecretStoreInt`
   (`modules/SpringRuntimeModule.java`).

Core's own loading contract (builder phases, `LxEnvironmentInt` semantics,
`$ env*`/`$ rb-modules` runtime editing) is documented in
`core/docs/reference/configuration/README.md`.

## Infra-plane-owned variables — MongoDB connection

Parsed by `MongoDBModule_EnvLoader.tryToLoad()`
(`loaders/env/MongoDBModule_EnvLoader.java`); stored in `MongoDBModule` statics.
`MONGO_DB_USE` itself is **always required** — it has no default and an unset or
unparsable value fails the whole load (`MongoDBModule_EnvLoader.java:40-42`).

| Variable | Type | Default | Required when | Source |
|----------|------|---------|---------------|--------|
| `MONGO_DB_USE` | boolean | none (required) | always | `MongoDBModule_EnvLoader.java:40` |
| `MONGO_DB_HOST` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:51` |
| `MONGO_DB_PORT` | port (integer) | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:52` |
| `MONGO_DB_AUTH` | boolean | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:62` |

When `MONGO_DB_USE=false` the loader accepts the value, clears every dependent
variable (`clearDependentModules`, `MongoDBModule_EnvLoader.java:26-37`), and
skips the rest of the group. The service then runs in **degraded mode**:
`mongoClient()` returns `null`, the factory bean wraps the absent client, the
context still launches, and every MongoDB-backed call fails per-request — see
[../../operations/known-issues.md](../../operations/known-issues.md) and
[../../2.0.0/getting-started.md](../../2.0.0/getting-started.md).

## Infra-plane-owned variables — database & collection names

Same loader and same all-or-nothing gate: all five are required when
`MONGO_DB_USE=true` and are not parsed at all when it is `false`. Consumed
per call by `MongoCollectionFactory.getCollection` inside the four
`*RepositoryImpl` `collection()` helpers (resolved on every repository
operation, re-read from the statics on every `$ rb-modules` rebuild).

| Variable | Type | Default | Required when | Source |
|----------|------|---------|---------------|--------|
| `INFRASTRUCTURE_DATA_BASE_NAME` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:55` |
| `SERVICES_COLLECTION_NAME` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:56` |
| `CONFIGS_COLLECTION_NAME` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:57` |
| `SERVICES_REPORTS_COLLECTION_NAME` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:58` |
| `TOKENS_COLLECTION_NAME` | string | none | `MONGO_DB_USE=true` | `MongoDBModule_EnvLoader.java:59` |

## Infra-plane-owned variables — secrets

Secret values are parsed as `char[]` via `LxEnvironmentInt.parseCharArray` and
stored in `LxSecretStoreInt` (`SecretManagerModule`) — never as `String`, never
logged (see [Secrets handling](#secrets-handling) below).

| Variable | Type | Default | Required when | Source |
|----------|------|---------|---------------|--------|
| `MONGO_DB_AUTH_DATA_BASE` | secret (`char[]`) | none | `MONGO_DB_USE=true` and `MONGO_DB_AUTH=true`; env path only when `VAULT_USE=false` | `MongoDBSecrets_EnvLoader.java:33`; Vault path `AdditionalSecrets_Loader.java:54` |
| `MONGO_DB_AUTH_USER` | secret (`char[]`) | none | same as above | `MongoDBSecrets_EnvLoader.java:42`; Vault path `AdditionalSecrets_Loader.java:55` |
| `MONGO_DB_AUTH_PWD` | secret (`char[]`) | none | same as above | `MongoDBSecrets_EnvLoader.java:51`; Vault path `AdditionalSecrets_Loader.java:56` |
| `ADDITIONAL_VAULT_SECRET_PATH` | secret (`char[]`) | none | `VAULT_USE=true` and `MONGO_DB_AUTH=true` | `AdditionalVaultSecrets_EnvLoader.java:29` |
| `ADDITIONAL_VAULT_SECRET_TOKEN` | secret (`char[]`) | none | `VAULT_USE=true` and `MONGO_DB_AUTH=true` | `AdditionalVaultSecrets_EnvLoader.java:30` |

Consumers: `MongoDBSetter.buildMongoCredential` reads `MONGO_DB_AUTH_*` through
`LxSecretStoreInt.use(...)`; `AdditionalSecrets_Loader` reads the
`ADDITIONAL_VAULT_*` coordinates via
`VaultServerAdapterModule.fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN")`
(`AdditionalSecrets_Loader.java:93`) and removes both from the store after a
successful fetch (`AdditionalSecrets_Loader.java:106-107`).

## Infra-plane-owned variables — performance

Parsed by `InfraPlanePerformanceModuleBuilder`
(`builders/env/modules/InfraPlanePerformanceModuleBuilder.java`) into
`InfraPlanePerformanceModule`, registered in `ModuleManager` under the typed
module and in `BuilderRegistry` under key `"infra-plane-performance"`.

| Variable | Type | Default | Required when | Source |
|----------|------|---------|---------------|--------|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | long (ms) | `600000` | never (optional) | `InfraPlanePerformanceModuleBuilder.java:40` |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | int (`-1` = unlimited) | `10000` | never (optional) | `InfraPlanePerformanceModuleBuilder.java:41` |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | int (`>= 1`) | `1000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:44`, range check `:58` |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | int (`>= 1`) | `1000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:45`, range check `:63` |
| `INFRA_PLANE_BINARY_MAX_BYTES` | long (`>= 1`) | `536870912` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:48`, range check `:73` |
| `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` | long (`>= 1`) | `300000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:53`, range check `:88` |
| `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` | int (`>= 1` or `-1` = unlimited) | `4096` | never (optional); `0`/`< -1` fails the build | `InfraPlanePerformanceModuleBuilder.java:54`, range check `:103` |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | long (`>= 1`) | `1000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:57`, range check `:118` |
| `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` | int (`>= 1`) | `10000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:60`, range check `:123` |
| `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` | int (`>= 1`) | `1000` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:61`, range check `:128` |
| `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` | int (`>= 1`) | `64` | never (optional); `<= 0` fails the build | `InfraPlanePerformanceModuleBuilder.java:62`, range check `:133` |
| `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` | int (`>= 1` or `-1` = unlimited) | `1024` | never (optional); `0`/`< -1` fails the build | `InfraPlanePerformanceModuleBuilder.java:65`, range check `:138` |

The group is **all-or-nothing**: any parse failure or out-of-range value fails
the whole build and every knob falls back to defaults — a per-knob mix is never
applied (`InfraPlanePerformanceModuleBuilder.java:14-19,46-65`). The failure is
non-fatal: `L2DataLoadController` logs the builder error and continues boot on
`new InfraPlanePerformanceModule()` defaults (`L2DataLoadController.java:52-60`).

## Infra-plane-owned variables — endpoint security

| Variable | Type | Default | Required when | Source |
|----------|------|---------|---------------|--------|
| `INFRA_PLANE_ADMIN_DATABASES` | string (comma-separated allowlist: `*`, `dbName`, or `dbName.collectionName`) | unset — `create-collection` denied for everyone | never (optional); gates `POST /infra-plane/universal/create-collection` | `SecurityController.isNamespaceAllowedForCreation` — per-request read via `LxEnvironmentInt.get`, **not** part of the performance builder group |
| `INFRA_PLANE_MANAGEMENT_WRITERS` | string (comma-separated service-id allowlist; exact match, no wildcard) | unset — management writes denied for everyone | never (optional); gates `place`/`replace-by-id` writes on the four fixed collections | `SecurityController.hasPermittionForManagementWrite` — per-request read via `LxEnvironmentInt.get`, **not** part of the performance builder group |
| `INFRA_PLANE_SCAN_INDEX_POLICY` | string (`auto`/`allowlist`/`never`; unset = `allowlist`) | unset — behaves as `allowlist` | never (optional); gates the scan-index `createIndex` ensure | `Universal_RepositoryImpl.ensureScanIndex` — per-request read via `ModuleManager.getEnvironment()`, **not** part of the performance builder group |
| `INFRA_PLANE_SCAN_INDEX_FIELDS` | string (comma-separated field paths) | unset — empty allowlist | never (optional); consulted only under `allowlist` policy | `Universal_RepositoryImpl.ensureScanIndex` — per-request read via `ModuleManager.getEnvironment()`, **not** part of the performance builder group |

## Secrets handling

- All five secret variables above are `char[]` end-to-end: `parseCharArray` →
  `LxSecretStoreInt.put` → `use(...)` consumers. Secret values are never held as
  `String` and never appear in logs, audit details, or exceptions.
- Two sources, selected by core's `VAULT_USE`:
  - `VAULT_USE=false` — `MONGO_DB_AUTH_*` come from the environment
    (`MongoDBSecrets_EnvLoader`); existing store entries are not overwritten.
  - `VAULT_USE=true` — the environment loader for `MONGO_DB_AUTH_*` is skipped
    entirely; `AdditionalSecrets_Loader` fetches them from Vault using the
    `ADDITIONAL_VAULT_SECRET_*` coordinates, which are themselves removed from
    the store after the fetch.
- `VAULT_USE`, `VAULT_PROTOCOL`, `VAULT_HOST`, `VAULT_PORT` are **core-owned**
  (Phase 2, see pointer table) — infra-plane reads `VaultModule.VAULT_USE` but
  does not parse them.
- Post-launch cleanup: `SpringRuntimeModule.clearSecrets()`
  (`modules/SpringRuntimeModule.java`) removes
  `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`,
  `KEY_STORE_PWD`, and `TRUST_STORE_PWD` from the secret store after Spring Boot
  starts — and again after every `$ spring-start`/`$ spring-restart` relaunch,
  which reseeds the secrets first. `$ rb-modules` runs a wider
  clear → reseed → clear cycle (see
  [../../service/secrets-management.md](../../service/secrets-management.md))
  so env-edited secret values overwrite the fill-if-absent loaders while the
  secrets-absent steady state is preserved. The `ADDITIONAL_VAULT_*`
  coordinates are already gone — `AdditionalSecrets_Loader` removes them
  itself.

## Core-owned variable families (pointer table)

These families belong to core `2.0.0-beta-01-SNAPSHOT` and are parsed by core's
`builders/env/modules/*Builder.java` + `loaders/env/secrets/*LoaderModule.java`.
Core documents **152 variables** in total (counted from the core
`builders/env/modules/*Builder.java` + `loaders/env/secrets/*LoaderModule.java`
call sites at core `1f940de`; the maintained index is
`core/docs/reference/configuration/README.md`: 6 + 1 + 10 + 18 + 3 + 36 + 16 + 3 + 3 + 9 =
105 Phase-1 variables; 11 + 5 + 27 = 43 Phase-2 variables; 4 secret variables).
Each of the 12 module builders also parses a `<PREFIX>_IS_CUSTOM` boolean
(default `true`); `false` rebuilds that module against an empty environment so
all of its custom variables are ignored and it builds with pure defaults.

| Family | Count | Phase / required when | Core docs (repo-relative to `DP-3510/core`) |
|--------|-------|------------------------|--------------------------------------------|
| `MAIN_MODULE_*` (`APP_NAME`, `CORE_AUTO_START`, `IS_APP_ACTIVE`, `IS_CUSTOM`, `FAILSAFE_MODE`, `NEVER_TERMINATE_MODE` — the last two are re-read at failure/shutdown time; either one also engages core's non-daemon `jvm-liveness-sentinel` thread at bootstrap, and `NEVER_TERMINATE_MODE` additionally engages the non-daemon terminal keep-alive) | 6 | Phase 1, always | `core/docs/reference/configuration/variables/main/` |
| `CORE_DEFAULT_PRESET_FALLBACK` | 1 | Phase 1+2 (`ModuleBuilderControllerModule`, parsed on every core module-group build) | `core/docs/reference/configuration/variables/modules/` |
| `DEBUGGING_MODULE_*` (incl. `*_CORE_OUT_PUT`, `*_CORE_EVENT_OUT_PUT`, `IS_CUSTOM`) | 10 | Phase 1, always | `core/docs/reference/configuration/variables/debugging/` |
| `FILE_LOGGING_*` (incl. `CORE_EVENT_*`, `IS_CUSTOM`) | 18 | Phase 1; `FILE_LOGGING_BASE_DIRECTORY` required when `FILE_LOGGING_ENABLED=true` | `core/docs/reference/configuration/variables/file-logging/` |
| `PERFORMANCE_MODULE_*` (incl. `IS_CUSTOM`) | 3 | Phase 1, always | `core/docs/reference/configuration/variables/performance/` |
| `PERF_*` (incl. `PERF_MODULE_IS_CUSTOM`) | 36 | Phase 1, always | `core/docs/reference/configuration/variables/perf-module/` |
| `EXECUTION_MODULE_*` (incl. `PERMIT_WAIT_*`, `METRICS_*`, `CANCELLATION_ABANDON_TIMEOUT_MS`, `IS_CUSTOM`) | 16 | Phase 1, always | `core/docs/reference/configuration/variables/execution/` |
| `ROOT_PROTECTION_*` (incl. `IS_CUSTOM`) | 3 | Phase 1, always | `core/docs/reference/configuration/variables/root-protection/` |
| `SECURITY_*` (`SECURITY_TOKEN_*`, `SECURITY_MODULE_IS_CUSTOM`) | 3 | Phase 1, always | `core/docs/reference/configuration/variables/security/` |
| `TERMINAL_PROGRESS_*` (incl. `IS_CUSTOM`) | 9 | Phase 1, always | `core/docs/reference/configuration/variables/progress/` |
| Network/SSL: `MAIN_MODULE_APP_PORT`, `SSL_ENABLED`, `SSL_CONTEXT_NAME`, `TLS_VERSION`, `mTLS_ENABLED`, `KEY_STORE_*`, `TRUST_STORE_*`, `NETWORK_MODULE_IS_CUSTOM` | 11 | Phase 2 (`MAIN_MODULE_CORE_AUTO_START=true`); store vars required when `SSL_ENABLED=true` | `core/docs/reference/configuration/variables/network/` + `variables/main/MAIN_MODULE_APP_PORT.md` |
| `VAULT_*` (incl. `VAULT_MODULE_IS_CUSTOM`) | 5 | Phase 2; `VAULT_HOST` required when `VAULT_USE=true` | `core/docs/reference/configuration/variables/vault/` |
| HTTP clients: `BUILD_*_HTTP_CLIENT`, `*_HTTP_CLIENT_*`, `HTTP_REQUESTS_*` (retry/backoff/jitter/stages/non-idempotent), `HTTP_RESPONSE_*_BODY_BYTES`, `HTTP_BODY_READER_*` (pool/queue/wait backpressure), `CLIENTS_MODULE_IS_CUSTOM` | 27 | Phase 2 | `core/docs/reference/configuration/variables/clients/` |
| Core secrets: `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`, `NTW_VAULT_SECRET_TOKEN` | 4 | Phase 2 secret loaders; required per SSL/Vault combination | `core/docs/reference/configuration/variables/secrets/` |

Phase-2 note for infra-plane: `Main.main` does not set
`MAIN_MODULE_CORE_AUTO_START`, so it defaults to `false` and the Phase-2
families above are **not parsed** unless the operator sets
`MAIN_MODULE_CORE_AUTO_START=true`. When it stays `false`, `VaultModule`,
`NetworkModule`, and `ClientsModule` are absent; infra-plane's secret loaders
and `MongoDBSetter` treat them as disabled (`vaultModule == null` /
`networkModule == null` guards). `MAIN_MODULE_APP_PORT` is parsed by
`NetworkModuleBuilder`, so the embedded-server port knob is also Phase-2 — the
Spring Boot default `server.port` applies when Phase 2 is off.

Core-owned variables relevant to this service specifically:

- `MAIN_MODULE_APP_PORT` (default `8080`) — the port the REST API binds to when
  Phase 2 runs.
- `SSL_ENABLED` / `mTLS_ENABLED` / `KEY_STORE_*` / `TRUST_STORE_*` —
  `MongoDBSetter.buildMongoSSLContext()` reuses the `NetworkModule` SSL
  configuration for the MongoDB connection when present.
- `VAULT_USE=true` switches `MONGO_DB_AUTH_*` from the environment source to
  the Vault source described above.
- `VAULT_*`/`NTW_VAULT_*` are the **network-secrets** Vault coordinates owned by
  core's own loaders; `ADDITIONAL_VAULT_*` are infra-plane's separate coordinates
  for the MongoDB credentials document.

The frozen per-variable pages for the 2.0.0 line remain at
`core/docs/2.0.0/arguments/` in the core repository; the evergreen indexes above
(`core/docs/reference/configuration/variables/*/README.md`) are the maintained
canonical list.

## Related

- [../../2.0.0/arguments/README.md](../../2.0.0/arguments/README.md) — version-scoped per-variable pages for infra-plane-owned vars
- [../../2.0.0/arguments/core/README.md](../../2.0.0/arguments/core/README.md) — core-owned pointer table (2.0.0 line)
- [../conventions/](../conventions/) — coding conventions
- Source: `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/`, `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/`

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
