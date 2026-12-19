# Migration guide — infra-plane `1.5.x` → `2.0.0-beta-01-SNAPSHOT`

This guide is the operator-facing breaking-change reference for upgrading an infra-plane
deployment from the `1.5.x` line to `2.0.0-beta-01-SNAPSHOT`.

## Status and scope

- `2.0.0-beta-01-SNAPSHOT` is a development snapshot, not a Maven Central release. Build
  and run it from source during development.
- **There is no backward compatibility.** The service artifact, its core dependency, and
  the deployment environment contract all changed; `1.5.x` and `2.0.0` artifacts must not
  be mixed in one deployment.
- This guide covers **operators and deployers**. It does not cover Java consumers of the
  core library — for the full core API migration see the core
  `docs/2.0.0/migration.md` (in the `DP-3510/core` repository).
- REST endpoint paths and JSON payload shapes are the wire contract consumed by
  `infra-plane-integration-sdk`; they are unchanged by this release (the earlier
  `.../fetch-all` endpoint removal already shipped on the development line — see
  CHANGELOG.md).

## Compatibility matrix

| Line | Maven coordinate | Core dependency | Consumer effect |
| --- | --- | --- | --- |
| `1.5.x` | `io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT` | `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT` | Previous line; not compatible with `2.0.0`. |
| `2.0.0` | `io.github.dp-3510:infra-plane:2.0.0-beta-01-SNAPSHOT` | `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` | Requires version bump, env-var renames, log-layout updates, and redeploy; no mixed classpaths. |

## 1. Version and dependency changes

| Area | `1.5.x` | `2.0.0` | Migration consequence |
| --- | --- | --- | --- |
| Service version | `1.5.1-beta-01-SNAPSHOT` | `2.0.0-beta-01-SNAPSHOT` | Deploy the new jar; `infra-plane-version.properties` reports the version at runtime. |
| Core dependency | `core:1.5.1-beta-01-SNAPSHOT` | `core:2.0.0-beta-01-SNAPSHOT` | Baked into the service jar; no consumer POM change needed. |
| Java | Java 21 | unchanged | Same runtime requirement. |
| Spring Boot | Boot BOM `4.2.0` | unchanged | No web-stack realignment. |

## 2. Core environment variable renames

Core `2.0.0` renamed the environment variables that lacked module identity (minimal-prefix
rule). infra-plane parses them through core builders, so **deployments must rename these
variables** in `.env` files, container environments, and secret stores. Variables that
already carried a module or domain prefix (`FILE_LOGGING_*`, `VAULT_*`, `KEY_STORE_*`,
`TRUST_STORE_*`, `SSL_*`, `TLS_VERSION`, `SSL_CONTEXT_NAME`, `HTTP_REQUESTS_TIME_OUT_MS`,
`*_HTTP_CLIENT_*`, `BUILD_*_HTTP_CLIENT`, `NTW_VAULT_*`) kept their names.

| `1.5.x` env var | `2.0.0` env var | Owner |
| --- | --- | --- |
| `INFO_OUT_PUT` | `DEBUGGING_MODULE_INFO_OUT_PUT` | `DebuggingModule` |
| `MESSAGE_OUT_PUT` | `DEBUGGING_MODULE_MESSAGE_OUT_PUT` | `DebuggingModule` |
| `WARNING_OUT_PUT` | `DEBUGGING_MODULE_WARNING_OUT_PUT` | `DebuggingModule` |
| `ERROR_OUT_PUT` | `DEBUGGING_MODULE_ERROR_OUT_PUT` | `DebuggingModule` |
| `EXCEPTION_OUT_PUT` | `DEBUGGING_MODULE_EXCEPTION_OUT_PUT` | `DebuggingModule` |
| `SECURITY_OUT_PUT` | `DEBUGGING_MODULE_SECURITY_OUT_PUT` | `DebuggingModule` |
| `TOGGLE_TIME_HOURS` | `DEBUGGING_MODULE_TOGGLE_TIME_HOURS` | `DebuggingModule` |
| `APP_NAME` | `MAIN_MODULE_APP_NAME` | `MainModule` |
| `APP_PORT` | `MAIN_MODULE_APP_PORT` | `MainModule`/`NetworkModule` |
| `CORE_AUTO_START` | `MAIN_MODULE_CORE_AUTO_START` | `MainModule` |
| `IS_APP_ACTIVE` | `MAIN_MODULE_IS_APP_ACTIVE` | `MainModule` |
| `PERF_STATS_LOG_ENABLED` | `PERFORMANCE_MODULE_STATS_LOG_ENABLED` | `PerformanceModule` |
| `PERF_STATS_LOG_INTERVAL_MS` | `PERFORMANCE_MODULE_STATS_LOG_INTERVAL_MS` | `PerformanceModule` |

infra-plane-owned variables are **unchanged**: `MONGO_DB_*`, `INFRASTRUCTURE_DATA_BASE_NAME`,
the four `*_COLLECTION_NAME` variables, `MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_*`, and the
`INFRA_PLANE_*` performance group keep their `1.5.x` names. See
[arguments/](arguments/README.md) for the per-variable contracts.

New core `2.0.0` variables that may be relevant to a deployment (all optional):
`FILE_LOGGING_TASK_LOGS_ENABLED`, `FILE_LOGGING_TASKS_DIRECTORY_NAME`, the
`EXECUTION_MODULE_*` family, and the `PERF_*` perf-module family. See the core
`docs/2.0.0/arguments/` tree.

## 3. File-logging session tree

When `FILE_LOGGING_ENABLED=true`, core `2.0.0` writes logs into a two-level tree instead of
the flat `1.5.x` layout:

- `<base>/<app-session>/<date-session>/` where the active date-session is literally named
  `current-run` and is renamed to `yyyy.MM.dd-NN` on graceful shutdown (`!yyyy.MM.dd-NN` for
  runs recovered after an interruption);
- `<app-session>` is `<app-slug>-<yyyy.MM.dd-HHmmss>` derived from `MAIN_MODULE_APP_NAME`.

**Deployment impact:** any log-shipping, backup, or audit tooling keyed on the old flat
`<base>/<run>/...` paths must be updated. Flat-layout folders from `1.5.x` runs are not
migrated automatically; delete them manually when no longer needed. See
[platform-support.md](platform-support.md) and the core `docs/2.0.0/logging/` docs.

## 4. Terminal command changes

The core command surface changed as follows; infra-plane's own commands are unchanged:

| `1.5.x` command | `2.0.0` command | Note |
| --- | --- | --- |
| `$ rb-config` | `$ rb-modules` | Renamed; the old name is removed with no alias. |
| `$ log-audit` | `$ log-audit` | Same name; now the audit half of the `$ log-sessions` + `$ log-audit` pair. |

New core commands adopted on this line include `$ env`, `$ env-var`,
`$ env-edit`, `$ log-sessions`, `$ log-audit`, `$ exe-stats`, `$ exe-status`,
`$ prf-stats`, and `$ gc`. The execution engine is not idle: infra-plane
registers its saved-entity reload/purge operations as workloads — every
`$ rl-*`/`$ pg-*` run appears in `$ exe-stats`/`$ exe-status` and prints a
`WORKLOAD_RUN_ID` row (see [usage/rest-api.md](usage/rest-api.md) and the
operations terminal reference).

Unchanged infra-plane commands: `$ help` (replaced by `L1HelpCommand` to include the
infra-plane list), `$ ls-services`, `$ ls-configs`, `$ ls-reports`, `$ ls-tokens`,
`$ ls-entities`, `$ rl-*` ×5, `$ pg-*` ×5. Automation scripts that invoke `$ rb-config`
must be updated to `$ rb-modules`.

New infra-plane commands on this line: `$ spring-restart` (atomic graceful
stop+start of the embedded context), `$ mongo-status` (live MongoDB module state
and per-collection `EXISTS`/`MISSING`/`UNKNOWN`/`SKIPPED` diagnostics), and
`$ iperf-stats` (performance-module knobs). `$ rb-modules` is additionally
overlaid: it now rebuilds infra-plane's own configuration modules (env data,
secrets clear → reseed → clear, performance-cache invalidation) after the core
rebuild — see [known-issues.md](known-issues.md) and
[../operations/terminal.md](../operations/terminal.md).

## 5. Secrets handling

Secret mechanics are unchanged in intent: `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`,
`MONGO_DB_AUTH_PWD`, `KEY_STORE_PWD`, and `TRUST_STORE_PWD` are held as `char[]` in the
in-memory secret store and cleared after Spring Boot starts. The Vault path/token pair
(`ADDITIONAL_VAULT_SECRET_PATH`, `ADDITIONAL_VAULT_SECRET_TOKEN`) is still consumed only
when `VAULT_USE=true` and `MONGO_DB_AUTH=true`, and is removed from the store after the
remote fetch. Rotate any secrets that were stored in plaintext env files when moving to
Vault-backed loading.

## 6. REST API and SDK wire compatibility

Endpoint paths under `/infra-plane` and JSON payload shapes are unchanged by this release
and remain the contract consumed by `infra-plane-integration-sdk`. No SDK upgrade is
required for the `2.0.0` service line beyond what the SDK's own release notes specify.
Deploy the service and SDK versions documented as compatible; do not assume a `1.5.x`
SDK client contract drifted — verify against [usage/](usage/README.md) and the
evergreen [api/interfaces/endpoints.md](../api/interfaces/endpoints.md) for the
canonical endpoint tables.

## 7. Operator checklist

1. Build/install `2.0.0-beta-01-SNAPSHOT` from source (see
   [getting-started.md](getting-started.md) §3).
2. Rename the 13 core env vars in §2 in every deployment environment, `.env` file, and
   container secret store.
3. Update log-collection paths for the new session tree (§3).
4. Update terminal automation: `$ rb-config` → `$ rb-modules` (§4).
5. Verify `MONGO_DB_USE=true` and the full MongoDB group are still set — infra-plane-owned
   names did not change (§2).
6. Restart the service and smoke-test `GET /infra-plane/status` and `$ help`.
7. If `FILE_LOGGING_ENABLED=true`, confirm new sessions write under the two-level tree and
   that `current-run` is renamed on shutdown.
8. Keep the `1.5.x` jar out of the deployment — never run mixed `1.5.x`/`2.0.0` artifacts.
