# Core-owned environment variables (pointer)

infra-plane boots on top of **core** (`io.github.dp-3510:core`), which owns a large family of
environment variables for its own modules: main identity, debugging output toggles,
file logging, performance tuning, the execution engine, root protection, network/SSL,
Vault, HTTP clients and core secrets. These variables are **not duplicated** in this repository's argument pages —
they are documented in the core repository.

> **Where the core docs live:** core is a sibling public repository
> (`DP-3510/core`, Apache-2.0) checked out next to this repo under `../../sdks/core`
> relative to this repository's root in the
> DP-3510 workspace layout. Paths below are **repo-relative to the core repository root**
> (notation `core/docs/...`), not links inside this repository.

| Variable family | Core module | Core docs (repo-relative) |
|-----------------|-------------|---------------------------|
| `MAIN_MODULE_*` | `MainModule` | `core/docs/2.0.0/arguments/main/` |
| `CORE_DEFAULT_PRESET_FALLBACK` | `ModuleBuilderControllerModule` | `core/docs/2.0.0/arguments/modules/` |
| `DEBUGGING_MODULE_*` | `DebuggingModule` | `core/docs/2.0.0/arguments/debugging/` |
| `FILE_LOGGING_*` | file-logging module | `core/docs/2.0.0/arguments/file-logging/` |
| `PERFORMANCE_MODULE_*` | performance stats logging | `core/docs/2.0.0/arguments/performance/` |
| `PERF_*` | `PerformanceTuningModule` | `core/docs/2.0.0/arguments/perf-module/` |
| `EXECUTION_MODULE_*` | `ExecutionModule` | `core/docs/2.0.0/arguments/execution/` |
| `ROOT_PROTECTION_MODE`, `ROOT_PROTECTION_MAX_ACTIVE_TOKENS`, `ROOT_PROTECTION_IS_CUSTOM` | `RootProtectionModule` | `core/docs/2.0.0/arguments/root-protection/` |
| `SECURITY_TOKEN_SECRET_LENGTH_CHARS`, `SECURITY_TOKEN_ID_GENERATION_ATTEMPTS`, `SECURITY_MODULE_IS_CUSTOM` | `SecurityModule` | `core/docs/2.0.0/arguments/security/` |
| `TERMINAL_PROGRESS_*` (9 vars) | `ProgressModule` | `core/docs/2.0.0/arguments/progress/` |
| `SSL_ENABLED`, `SSL_CONTEXT_NAME`, `TLS_VERSION`, `mTLS_ENABLED`, `KEY_STORE_*`, `TRUST_STORE_*`, `KEY_STORE_ALIAS`, `NETWORK_MODULE_IS_CUSTOM` | `NetworkModule` | `core/docs/2.0.0/arguments/network/` |
| `VAULT_USE`, `VAULT_PROTOCOL`, `VAULT_HOST`, `VAULT_PORT`, `VAULT_MODULE_IS_CUSTOM` | `VaultModule` | `core/docs/2.0.0/arguments/vault/` |
| `BUILD_*_HTTP_CLIENT`, `*_HTTP_CLIENT_*` (incl. `*_HTTP_CLIENT_FALLBACK_ENABLED`, `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`), `HTTP_REQUESTS_TIME_OUT_MS`, `HTTP_RESPONSE_MAX_BODY_BYTES`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES`, `HTTP_REQUESTS_RETRY_DELAY_MS`, `HTTP_REQUESTS_RETRY_BACKOFF_BASE_MS`, `HTTP_REQUESTS_RETRY_BACKOFF_MAX_MS`, `HTTP_REQUESTS_RETRY_JITTER_MS`, `HTTP_REQUESTS_RETRYABLE_FAILURE_STAGES`, `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS`, `HTTP_BODY_READER_POOL_SIZE`, `HTTP_BODY_READER_QUEUE_CAPACITY`, `HTTP_BODY_READER_WAIT_ENABLED`, `HTTP_BODY_READER_WAIT_MILLIS`, `CLIENTS_MODULE_IS_CUSTOM` | `ClientsModule` | `core/docs/2.0.0/arguments/clients/` |
| `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`, `NTW_VAULT_SECRET_TOKEN` | core secrets (`SecretManagerModule`) | `core/docs/2.0.0/arguments/secrets/` |

Notes specific to infra-plane:

- Each of the 12 core module builders also parses a `<PREFIX>_IS_CUSTOM` boolean
  (e.g. `VAULT_MODULE_IS_CUSTOM`, `NETWORK_MODULE_IS_CUSTOM`). All default to
  `true`; setting one to `false` makes that module ignore every custom env var of
  its family and build with pure defaults — see
  `core/docs/2.0.0/arguments/<module>/…_IS_CUSTOM.md`.
- `MAIN_MODULE_APP_PORT` (`core/docs/2.0.0/arguments/main/MAIN_MODULE_APP_PORT.md`) is the
  port the infra-plane REST API binds to (default `8080`) **only when
  `MAIN_MODULE_CORE_AUTO_START=true`** builds the core network module. With the default
  `false`, the network module is absent and the embedded Tomcat falls back to Spring's
  `server.port` (default `8080`) — see
  [../../getting-started.md](../../getting-started.md) §4 and
  [../../known-issues.md](../../known-issues.md).
- `SSL_ENABLED` / `mTLS_ENABLED` also govern the optional TLS context that
  `MongoDBSetter.buildMongoSSLContext()` reuses for the MongoDB connection.
- `VAULT_USE=true` switches the MongoDB credentials `MONGO_DB_AUTH_*` from the environment
  source to the Vault source — see [../secrets/MONGO_DB_AUTH_DATA_BASE.md](../secrets/MONGO_DB_AUTH_DATA_BASE.md)
  and the `ADDITIONAL_VAULT_SECRET_*` pages in the same group.
- Core secret values (`KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_*`) are cleared
  post-boot together with the infra-plane `MONGO_DB_AUTH_*` secrets by
  `SpringRuntimeModule.clearSecrets`.
- `EXECUTION_MODULE_*` also covers the opt-in `EXECUTION_MODULE_PERMIT_WAIT_ENABLED` /
  `EXECUTION_MODULE_PERMIT_WAIT_MILLIS` bounded permit-acquisition wait (disabled by
  default) and the `EXECUTION_MODULE_METRICS_*` knobs; `FILE_LOGGING_*` and `PERF_*`
  cover the full file-logging and performance-tuning surfaces respectively.
- HTTP retry semantics: non-idempotent methods are **not** retried unless
  `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS=true`; the `HTTP_BODY_READER_*` family
  bounds the shared response-body reader pool, and `HTTP_BODY_READER_WAIT_ENABLED=true`
  adds a bounded queue wait (`HTTP_BODY_READER_WAIT_MILLIS`) before rejection.
- `TRUST_EVERY_ONE_HTTP_CLIENT` is built only under the SEC-001 double opt-in
  (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` **and**
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` both `true`). The OkHttp-backed client
  bypasses chain-of-trust **and** HTTPS SAN/hostname verification — it trusts
  every certificate for every host and must never be enabled outside
  controlled local development.
- Byte-size suffixes: `HTTP_RESPONSE_MAX_BODY_BYTES`,
  `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES`, and the `PERF_*_WARNING_BYTES` knobs
  (`PERF_NON_HEAP_WARNING_BYTES`, `PERF_DIRECT_MEMORY_WARNING_BYTES`,
  `PERF_ALLOCATION_RATE_WARNING_BYTES_PER_SEC`) accept `KB`/`MB`/`GB` decimal-1000
  suffixes via core `Parse.toBytes`.
- `SECURITY_TOKEN_*` tunes core's `TokenManagerModule`/`TokenSecretModule`
  defaults (used by core's `registry-unlock` privileged channel); infra-plane's own
  `Tokens_Service` is unaffected. `TERMINAL_PROGRESS_*` tunes core's terminal
  progress-bar rendering only.
- The full core index, including per-variable pages, defaults and required-when rules, is
  `core/docs/2.0.0/arguments/README.md`.
