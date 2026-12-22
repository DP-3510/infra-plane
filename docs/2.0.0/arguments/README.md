# Environment Variables Index (Boot Contracts)

Every configuration value in infra-plane can be supplied through an **environment
variable** (or, for secrets, through the configured vault secret). Each variable is
documented in its own file below. These files are the boot contracts an operator
customizes.

The MongoDB variables form one all-or-nothing group: `MONGO_DB_USE` has **no
default** and must be set explicitly; when it is `true`, every other variable in
the `mongodb/` and `collections/` groups is required — a single missing or
unparsable value fails the whole load and the service does not boot.

The `INFRA_PLANE_*` performance variables form a second all-or-nothing group: they
are parsed together at bootstrap into `InfraPlanePerformanceModule`, and if **any**
of them fails to parse or is out of range, the whole group falls back to defaults —
a per-knob mix is never applied. The failure is non-fatal; the service continues to
boot on defaults.

Core-owned variable families (`MAIN_MODULE_*`, `DEBUGGING_MODULE_*`,
`FILE_LOGGING_*`, `PERFORMANCE_MODULE_*`, `PERF_*`, `VAULT_*`, `KEY_STORE_*`,
`TRUST_STORE_*`, `SSL_*`, `mTLS_ENABLED`, `SSL_CONTEXT_NAME`, `TLS_VERSION`, …) are
specified in the core `docs/2.0.0/arguments/` tree and are not duplicated here —
see the pointer table in [core/README.md](core/README.md).

---

## MongoDB connection configuration

Required when `MONGO_DB_USE=true`; `MONGO_DB_USE` itself is always required.

| Variable | Type | Default | File |
|----------|------|---------|------|
| `MONGO_DB_USE` | boolean | none (required) | [mongodb/MONGO_DB_USE.md](mongodb/MONGO_DB_USE.md) |
| `MONGO_DB_HOST` | string | none | [mongodb/MONGO_DB_HOST.md](mongodb/MONGO_DB_HOST.md) |
| `MONGO_DB_PORT` | integer (port) | none | [mongodb/MONGO_DB_PORT.md](mongodb/MONGO_DB_PORT.md) |
| `MONGO_DB_AUTH` | boolean | none | [mongodb/MONGO_DB_AUTH.md](mongodb/MONGO_DB_AUTH.md) |

**Loaded in:** L2 environment-data stage (`L2DataLoadController.loadEnvData` → `MongoDBModule_EnvLoader`)

---

## MongoDB database & collection names

All five are required when `MONGO_DB_USE=true`; none are parsed when it is `false`.

| Variable | Type | Default | File |
|----------|------|---------|------|
| `INFRASTRUCTURE_DATA_BASE_NAME` | string | none | [collections/INFRASTRUCTURE_DATA_BASE_NAME.md](collections/INFRASTRUCTURE_DATA_BASE_NAME.md) |
| `SERVICES_COLLECTION_NAME` | string | none | [collections/SERVICES_COLLECTION_NAME.md](collections/SERVICES_COLLECTION_NAME.md) |
| `CONFIGS_COLLECTION_NAME` | string | none | [collections/CONFIGS_COLLECTION_NAME.md](collections/CONFIGS_COLLECTION_NAME.md) |
| `SERVICES_REPORTS_COLLECTION_NAME` | string | none | [collections/SERVICES_REPORTS_COLLECTION_NAME.md](collections/SERVICES_REPORTS_COLLECTION_NAME.md) |
| `TOKENS_COLLECTION_NAME` | string | none | [collections/TOKENS_COLLECTION_NAME.md](collections/TOKENS_COLLECTION_NAME.md) |

**Loaded in:** L2 environment-data stage (`L2DataLoadController.loadEnvData` → `MongoDBModule_EnvLoader`)

---

## Secrets

Secret values can come from environment variables or from the vault secret selected
by `ADDITIONAL_VAULT_SECRET_PATH`/`ADDITIONAL_VAULT_SECRET_TOKEN` (or the core
`VAULT_*`/`NTW_VAULT_*` family). `MONGO_DB_AUTH_*` are required only when
`MONGO_DB_AUTH=true`; the `ADDITIONAL_VAULT_*` pair is required only when
`VAULT_USE=true` and vault-backed secrets are enabled. Secret values are held as
`char[]` in `SecretManagerModule` and cleared after Spring Boot starts.

| Variable | Type | Default | File |
|----------|------|---------|------|
| `MONGO_DB_AUTH_DATA_BASE` | string (secret) | none | [secrets/MONGO_DB_AUTH_DATA_BASE.md](secrets/MONGO_DB_AUTH_DATA_BASE.md) |
| `MONGO_DB_AUTH_USER` | string (secret) | none | [secrets/MONGO_DB_AUTH_USER.md](secrets/MONGO_DB_AUTH_USER.md) |
| `MONGO_DB_AUTH_PWD` | string (secret) | none | [secrets/MONGO_DB_AUTH_PWD.md](secrets/MONGO_DB_AUTH_PWD.md) |
| `ADDITIONAL_VAULT_SECRET_PATH` | string | none | [secrets/ADDITIONAL_VAULT_SECRET_PATH.md](secrets/ADDITIONAL_VAULT_SECRET_PATH.md) |
| `ADDITIONAL_VAULT_SECRET_TOKEN` | string (secret) | none | [secrets/ADDITIONAL_VAULT_SECRET_TOKEN.md](secrets/ADDITIONAL_VAULT_SECRET_TOKEN.md) |

**Loaded in:** L2 environment-secret and remote-secret stages (`L2DataLoadController.loadEnvSecrets`/`loadRemoteSecrets`)

---

## Infra-plane performance configuration

| Variable | Type | Default | File |
|----------|------|---------|------|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | long (ms) | `600000` | [infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md](infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md) |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | int (`-1` = unlimited) | `10000` | [infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md](infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md) |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | int (`>= 1`) | `1000` | [infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md](infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md) |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | int (`>= 1`) | `1000` | [infra-plane/INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE.md](infra-plane/INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE.md) |
| `INFRA_PLANE_BINARY_MAX_BYTES` | long (`>= 1`) | `536870912` | [infra-plane/INFRA_PLANE_BINARY_MAX_BYTES.md](infra-plane/INFRA_PLANE_BINARY_MAX_BYTES.md) |
| `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` | long (`>= 1`) | `300000` | [infra-plane/INFRA_PLANE_COLLECTION_CACHE_TTL_MS.md](infra-plane/INFRA_PLANE_COLLECTION_CACHE_TTL_MS.md) |
| `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` | int (`>= 1` or `-1` = unlimited) | `4096` | [infra-plane/INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE.md](infra-plane/INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE.md) |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | long (`>= 1`) | `1000` | [infra-plane/INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS.md](infra-plane/INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS.md) |
| `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` | int (`>= 1`) | `10000` | [infra-plane/INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST.md](infra-plane/INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST.md) |
| `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` | int (`>= 1`) | `1000` | [infra-plane/INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST.md](infra-plane/INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST.md) |
| `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` | int (`>= 1`) | `64` | [infra-plane/INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES.md](infra-plane/INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES.md) |
| `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` | int (`>= 1` or `-1` = unlimited) | `1024` | [infra-plane/INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE.md](infra-plane/INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE.md) |

**Loaded in:** L2 environment-data stage (`L2DataLoadController.loadEnvData`)

**Example file:** `expl/environment/infra-plane-performance.env.example`

---

## Universal endpoint security

`INFRA_PLANE_ADMIN_DATABASES` is **not** part of the all-or-nothing
performance group above — it is a per-request security gate read directly
from the environment module, so a bad value denies rather than fails the
build.

| Variable | Type | Default | File |
|----------|------|---------|------|
| `INFRA_PLANE_ADMIN_DATABASES` | string (comma-separated allowlist: `*`, `dbName`, or `dbName.collectionName`) | unset — `create-collection` denied for everyone | [infra-plane/INFRA_PLANE_ADMIN_DATABASES.md](infra-plane/INFRA_PLANE_ADMIN_DATABASES.md) |
| `INFRA_PLANE_MANAGEMENT_WRITERS` | string (comma-separated service-id allowlist; exact match, no wildcard) | unset — management writes denied for everyone | [infra-plane/INFRA_PLANE_MANAGEMENT_WRITERS.md](infra-plane/INFRA_PLANE_MANAGEMENT_WRITERS.md) |
| `INFRA_PLANE_SCAN_INDEX_POLICY` | string (`auto`/`allowlist`/`never`) | unset — behaves as `allowlist` | [infra-plane/INFRA_PLANE_SCAN_INDEX_POLICY.md](infra-plane/INFRA_PLANE_SCAN_INDEX_POLICY.md) |
| `INFRA_PLANE_SCAN_INDEX_FIELDS` | string (comma-separated field paths) | unset — empty allowlist | [infra-plane/INFRA_PLANE_SCAN_INDEX_FIELDS.md](infra-plane/INFRA_PLANE_SCAN_INDEX_FIELDS.md) |

**Read in:** per request — `SecurityController.hasPermittionToCreateCollection`
gates `POST /infra-plane/universal/create-collection`;
`SecurityController.hasPermittionForManagementWrite` gates the management
`place`/`replace-by-id` writes on the four fixed collections;
`Universal_RepositoryImpl.ensureScanIndex` gates the scan-index `createIndex`
for `INFRA_PLANE_SCAN_INDEX_POLICY`/`INFRA_PLANE_SCAN_INDEX_FIELDS`.

**Example file:** `expl/environment/infra-plane-admin.env.example`

---

## Core-owned variables

Core configuration families are owned and documented by core — see the pointer
table in [core/README.md](core/README.md) and the core `docs/2.0.0/arguments/`
tree.
