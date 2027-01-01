# Configuration guide

How infra-plane configuration is organized: which environment variables this
repository owns, which core-owned families are in effect at runtime, and how
to change values without redeploying where possible.

The canonical per-variable reference is
[../reference/configuration/README.md](../reference/configuration/README.md) —
this page is the task-oriented overview; it does not duplicate the tables.

## Loading order

`Main.main` (`Main.java:23-102`) loads configuration in this order:

1. **Core bootstrap** — `CoreBootstrapModule` builds core env modules from a
   snapshot of `System.getenv()`. Phase-1 builders always run; Phase-2
   builders (`vault-module`, `network-module`, `clients-module`) run only
   when `MAIN_MODULE_CORE_AUTO_START=true`.
2. **L2 env data** — `L2DataLoadController.loadEnvData()` runs
   `MongoDBModule_EnvLoader` (fatal on failure) and
   `InfraPlanePerformanceModuleBuilder` (non-fatal: a failed build logs the
   error and bootstrap continues on `InfraPlanePerformanceModule` defaults).
3. **L2 env secrets** — `MongoDBSecrets_EnvLoader`, skipped when Vault is
   enabled or `MONGO_DB_AUTH=false`.
4. **L2 remote secrets** — `AdditionalVaultSecrets_EnvLoader` then
   `AdditionalSecrets_Loader` fetch `MONGO_DB_AUTH_*` from Vault when
   `VAULT_USE=true`.
5. `SpringRuntimeModule.launchInitial` starts Spring Boot and captures the
   context in the `"spring-runtime"` holder; `SpringRuntimeModule.clearSecrets()`
   then wipes the loaded secret values from the in-memory store.

## Infra-plane-owned variables (18)

All parsed inside this repository; full tables with types, defaults, and
`file:line` sources live in the
[configuration reference](../reference/configuration/README.md):

| Family | Variables | Notes |
|--------|-----------|-------|
| MongoDB connection | `MONGO_DB_USE`, `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH` | `MONGO_DB_USE` required, no default; the other three required when `true`; all-or-nothing group |
| Database & collection names | `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_COLLECTION_NAME`, `CONFIGS_COLLECTION_NAME`, `SERVICES_REPORTS_COLLECTION_NAME`, `TOKENS_COLLECTION_NAME` | required when `MONGO_DB_USE=true`; consumed by `MongoCollectionFactory` |
| Secrets | `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`, `ADDITIONAL_VAULT_SECRET_PATH`, `ADDITIONAL_VAULT_SECRET_TOKEN` | `char[]` end-to-end, never `String`, never logged; env or Vault source selected by core's `VAULT_USE` |
| Performance | 12 builder knobs — `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` (`600000`), `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (`10000`, `-1` = unlimited), `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` (`1000`), `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (`1000`), `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (`1000`), `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` (`10000`), `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` (`1000`), `INFRA_PLANE_BINARY_MAX_BYTES` (`536870912`), `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` (`300000`), `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` (`4096`, `-1` = unlimited), `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` (`64`), `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` (`1024`, `-1` = unlimited) — plus 4 per-request security keys `INFRA_PLANE_ADMIN_DATABASES`, `INFRA_PLANE_MANAGEMENT_WRITERS`, `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS` | optional; the 12 builder knobs are all-or-nothing via `InfraPlanePerformanceModuleBuilder` (builder key `infra-plane-performance`), the 4 security keys are read live per request and deny on bad values |

Per-variable pages for the 2.0.0 release line:
[../2.0.0/arguments/](../2.0.0/arguments/README.md).

## Core-owned families in effect

infra-plane boots on `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`, so the
core variable families below are parsed by core builders — infra-plane does
not re-declare them. Core documents **152 variables**; the pointer table with
per-family counts and core-doc links is in the
[configuration reference](../reference/configuration/README.md#core-owned-variable-families-pointer-table).

**Phase 1 — always parsed** (105 variables):

- `MAIN_MODULE_*` (`APP_NAME`, `CORE_AUTO_START`, `IS_APP_ACTIVE`,
  `FAILSAFE_MODE`, `NEVER_TERMINATE_MODE` — the last two are survivable-mode
  switches: either engages core's non-daemon `jvm-liveness-sentinel` thread
  at bootstrap as a second JVM pin; `NEVER_TERMINATE_MODE` suppresses
  `status != 0` shutdowns for the process lifetime, `FAILSAFE_MODE` only
  while no normal terminal session exists — or a keep-alive session is
  engaged)
- `CORE_DEFAULT_PRESET_FALLBACK` — cross-module build fallback (parsed by
  `ModuleBuilderControllerModule` on every core module-group build, Phase 1+2)
- `DEBUGGING_MODULE_*`
- `FILE_LOGGING_*` (18 vars; `FILE_LOGGING_BASE_DIRECTORY` required when
  `FILE_LOGGING_ENABLED=true`)
- `PERFORMANCE_MODULE_*` (3 vars), `PERF_*` (36 vars)
- `EXECUTION_MODULE_*` (16 vars — backs the execution engine that runs the
  `$ rl-*`/`$ pg-*` workloads)
- `ROOT_PROTECTION_*` (3 vars)
- `SECURITY_*` (3 vars — `SECURITY_TOKEN_*` tunes core's token-manager
  defaults; see [../service/module-security.md](../service/module-security.md))
- `TERMINAL_PROGRESS_*` (9 vars — terminal progress-bar rendering)

**Phase 2 — parsed only when `MAIN_MODULE_CORE_AUTO_START=true`** (43
variables + 4 core secrets):

- Network/SSL: `MAIN_MODULE_APP_PORT` (default `8080`), `SSL_ENABLED`,
  `SSL_CONTEXT_NAME`, `TLS_VERSION`, `mTLS_ENABLED`, `KEY_STORE_*`,
  `TRUST_STORE_*`
- `VAULT_*` (5 vars)
- HTTP clients: `BUILD_*_HTTP_CLIENT`, `*_HTTP_CLIENT_*`,
  `HTTP_REQUESTS_*`, `HTTP_RESPONSE_*_BODY_BYTES`,
  `HTTP_BODY_READER_*` (27 vars)
- Core secrets: `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`,
  `NTW_VAULT_SECRET_TOKEN`

Each of the 12 core module builders also exposes a `<PREFIX>_IS_CUSTOM`
boolean (default `true`): setting it to `false` makes that module ignore every
custom env var of its family and build with pure defaults — see the core
`docs/2.0.0/arguments/<module>/…_IS_CUSTOM.md` pages.

Because infra-plane never sets `MAIN_MODULE_CORE_AUTO_START`, Phase 2 is off
unless you set it. Consequences worth knowing:

- the REST API binds Spring Boot's `server.port` (default `8080`), not
  `MAIN_MODULE_APP_PORT`, until Phase 2 is enabled;
- `GET /infra-plane/status` needs `NetworkModule` (Phase 2) for its port
  line — see [getting-started.md](getting-started.md#phase-2-core-modules-recommended-for-a-full-surface);
- `VAULT_USE=true` additionally requires the Phase-2 Vault module **and**
  infra-plane's `ADDITIONAL_VAULT_SECRET_*` coordinates.

Core's own loading contract — builder phases, `LxEnvironmentInt` parse
semantics, secret `char[]` handling — is documented in the core repository at
`core/docs/reference/configuration/README.md`.

## Changing configuration at runtime

- **Inspect**: `$ env`, `$ env-var`, `$ env-edit` (core built-ins — see
  [../operations/terminal.md](../operations/terminal.md)); `$ mongo-status`
  for live mongo state and `$ iperf-stats` for the performance knobs.
- **Rebuild modules**: `$ rb-modules` is overlaid by infra-plane — it runs
  the core rebuild **and** the app rebuild: `L2DataLoadController.loadEnvData()`
  (so the `MongoDBModule` state snapshot and `INFRA_PLANE_*` are re-read
  from the current environment) plus a secrets clear → reseed → clear cycle and
  performance-cache invalidation. A failed `INFRA_PLANE_*` parse still
  falls back to all defaults (non-fatal), and `VAULT_USE=true` still wins
  over env-edited secret values on the reseed.
- **MongoDB connection values**: the `MongoDBModule` state snapshot is
  published by `MongoDBModule_EnvLoader` at boot **and re-published by
  `$ rb-modules`** —
  runtime changes are possible but bounded. Because the running
  `MongoClient` bean is bound at context creation, changed mongo
  coordinates reach it only after a context relaunch: the typical flow is
  `$ env-edit` → `$ rb-modules` → `$ spring-restart` (`$ rb-modules` prints
  the `$ spring-restart` advisory itself when the context is running).
  Caveat: `start()`/`restart()` reseed **secrets only** — they do not
  re-run `loadEnvData`, so non-secret configuration (`MONGO_DB_*`,
  collection names, `INFRA_PLANE_*`, core module settings) still requires
  `$ rb-modules` first.
- **What `$ spring-stop` + `$ spring-start`/`$ spring-restart` can change
  without redeploy:** the secret *values* re-entering the store, including
  env-edited ones. `SpringRuntimeModule` refreshes its two data-load
  controllers whenever the registered `LxEnvironmentInt` instance is
  replaced by `$ env-edit`, then reseeds both secret layers in boot order —
  core `DataLoadControllerModule` (env + remote: `KEY_STORE_PWD`,
  `TRUST_STORE_PWD`, Vault coordinates) then `L2DataLoadController` (env +
  remote: `MONGO_DB_AUTH_*`) — before building the new context, which reads
  credentials from that store. Secrets fetched from **Vault** are re-fetched
  on every restart, so rotating them in Vault and bouncing the web layer
  picks up the new values. Env-sourced secrets are re-read through the
  refreshed controllers and the cleared store, so `$ env-edit`-ed secret
  values now take effect on the next restart/rebuild — the old "env edits
  never apply without a process restart" claim no longer holds **for
  secrets**; non-secret env still needs `$ rb-modules` as described above.

## Secrets handling

- All five infra-plane secret variables are `char[]` end-to-end
  (`parseCharArray` → `LxSecretStoreInt` → `use(...)` consumers); they never
  appear as `String`, in logs, or in exceptions.
- Source selection: `VAULT_USE=false` → `MONGO_DB_AUTH_*` from the
  environment (`MongoDBSecrets_EnvLoader`); `VAULT_USE=true` → fetched from
  Vault by `AdditionalSecrets_Loader` using the `ADDITIONAL_VAULT_SECRET_*`
  coordinates, which are removed from the store after the fetch.
- Post-boot wipe: `SpringRuntimeModule.clearSecrets()` removes
  `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`,
  `KEY_STORE_PWD`, and `TRUST_STORE_PWD` from the secret store — invoked by
  `Main` after the initial launch, again by `$ spring-start`/`$ spring-restart`
  after every relaunch, and twice per `$ rb-modules` rebuild (before and after
  the reseed, preserving the secrets-absent steady state).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
