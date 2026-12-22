# Getting started with infra-plane from zero

This guide shows how to build, configure, run, and smoke-test the infra-plane service
(`io.github.dp-3510:infra-plane:2.0.0-beta-01-SNAPSHOT`) on a local machine.

## 1. What infra-plane provides

infra-plane is the L2 deployable service of the DP-3510 stack. On top of the core runtime it
provides:

- a Spring Boot REST API under `/infra-plane` for services, configs, tokens, service
  reports, and universal entities;
- MongoDB persistence for all stored entities, configured through the `MONGO_DB_*`
  environment family;
- secrets loading from the environment or, when Vault is enabled, from a remote Vault
  server (`ADDITIONAL_VAULT_*` family);
- an interactive terminal with core commands plus `$ ls-*`, `$ rl-*`, `$ pg-*`
  saved-entity commands, `$ spring-start`/`$ spring-stop`/`$ spring-restart` for
  runtime control of the embedded web layer, and `$ mongo-status`/`$ iperf-stats`
  status commands;
- optional in-memory `Saved*` entity caches tuned by the `INFRA_PLANE_*` performance
  variables.

infra-plane does not provide market-data or feature logic; it stores and serves
operator-defined entities for the rest of the ecosystem.

## 2. Prerequisites

- **Java 21** — the service bytecode and the Spring Boot `4.2.0` baseline require it.
- **Maven 3.8+** — for building the snapshot.
- **MongoDB** — a reachable instance (local or remote). The service persists every stored
  entity in MongoDB; there is no embedded or file-based fallback.
- Optional: a HashiCorp Vault server when `VAULT_USE=true` and MongoDB authentication is
  enabled (see §7).

## 3. Build the service

There is no aggregator POM at the repository root; the Maven module is `infra-plane/`:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean install
```

This produces the executable Spring Boot jar:

```text
infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

## 4. Minimal environment configuration

infra-plane configuration is environment-variable driven. The only **required** group is
the MongoDB connection group: `MONGO_DB_USE` must be set explicitly, and when it is `true`
all dependent variables are required together (the group is all-or-nothing — if any value
fails to parse, bootstrap fails).

```bash
# MongoDB connection — required
export MONGO_DB_USE=true
export MONGO_DB_HOST=localhost
export MONGO_DB_PORT=27017
export MONGO_DB_AUTH=false
export INFRASTRUCTURE_DATA_BASE_NAME=infra_plane
export SERVICES_COLLECTION_NAME=services
export CONFIGS_COLLECTION_NAME=configs
export SERVICES_REPORTS_COLLECTION_NAME=service_reports
export TOKENS_COLLECTION_NAME=tokens
```

`MONGO_DB_USE=false` is accepted by the configuration loader and skips the whole MongoDB
group; the service then boots in **degraded mode** — `mongoClient()` returns `null`,
the factory bean wraps the absent client, and every MongoDB-backed call fails
per-request with a clean error (`$ mongo-status` reports the collections as
`SKIPPED`). Treat `MONGO_DB_USE=true` with a reachable MongoDB as the supported
configuration.

Core-owned variables all have safe defaults; set them only when you need to override:

```bash
# Optional core overrides
export MAIN_MODULE_APP_NAME=infra-plane        # default: "not-set" (used in logs/status)
export MAIN_MODULE_APP_PORT=8080               # core network-module port; see note below
export MAIN_MODULE_CORE_AUTO_START=false       # default: false — see the /status caveat in §6
export MAIN_MODULE_IS_APP_ACTIVE=false         # default: false
export MAIN_MODULE_FAILSAFE_MODE=false         # default: false — bootstrap-window survivability; engages the jvm-liveness-sentinel pin
export MAIN_MODULE_NEVER_TERMINATE_MODE=false  # default: false — suppresses all status!=0 shutdowns for the process lifetime; engages sentinel + terminal keep-alive
```

> **Port note:** with the default `MAIN_MODULE_CORE_AUTO_START=false` the core
> network module is not built, so `MAIN_MODULE_APP_PORT` has no effect — the
> embedded Tomcat binds Spring's `server.port` (default `8080`). Set
> `MAIN_MODULE_CORE_AUTO_START=true` to let `MAIN_MODULE_APP_PORT` drive the
> port (and to enable the Vault/SSL/HTTP-client modules).

The `INFRA_PLANE_*` performance variables are optional and all-or-nothing; see
[arguments/](arguments/README.md) and
`expl/environment/infra-plane-performance.env.example`.

## 5. Run the service

```bash
java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

Startup order: core bootstrap → non-daemon terminal init → L2 data load
(`MongoDBModule` config, environment secrets, remote Vault secrets) → command
registration → Spring Boot context captured in the `spring-runtime` holder
module → post-boot secret wipe → interactive terminal. A successful boot
logs `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` and
`<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>` milestones.

## 6. Smoke test

Health endpoint (no authentication required):

```bash
curl -s http://localhost:8080/infra-plane/status
```

> **`/status` caveat:** with the default `MAIN_MODULE_CORE_AUTO_START=false`
> this endpoint answers **HTTP 500** — `Base_Service.status()` dereferences the
> absent core network module (`ModuleManager.getNetworkModule().APP_PORT`).
> Set `MAIN_MODULE_CORE_AUTO_START=true` for a working status payload; the REST
> API itself serves normally either way (on `server.port` by default). See
> [known-issues.md](known-issues.md).

Terminal smoke test — type into the running service's console:

```text
$ help
```

`$ help` lists the registered commands: the core command surface plus infra-plane's
`$ ls-services`, `$ ls-configs`, `$ ls-reports`, `$ ls-tokens`, `$ ls-entities`,
`$ rl-*` (reload saved entities from MongoDB into the RAM caches), `$ pg-*`
(purge saved entities), the "Spring lifecycle" group `$ spring-stop` /
`$ spring-start` / `$ spring-restart` (gracefully stop, relaunch, or atomically
restart the embedded web layer at runtime — `$ spring-restart` does the whole
stop+start under one lock), and the "Status" group `$ mongo-status` (live
MongoDB module state + per-collection `EXISTS`/`MISSING`/`UNKNOWN`/`SKIPPED`
rows — the first diagnostic when mongo calls fail) / `$ iperf-stats`
(performance-module knobs).

The REST contract for this line — base path, auth headers, response envelope,
and the endpoint groups — is in [usage/rest-api.md](usage/rest-api.md); the
per-endpoint tables live in the evergreen
[api/interfaces/endpoints.md](../api/interfaces/endpoints.md).

## 7. MongoDB authentication and Vault secrets

When the MongoDB instance requires authentication, set `MONGO_DB_AUTH=true` and provide
the three credential secrets. Each secret can come from the environment **or** from Vault
— never commit real values:

```bash
# Option A — environment variables
export MONGO_DB_AUTH=true
export MONGO_DB_AUTH_DATA_BASE=admin
export MONGO_DB_AUTH_USER=infra_plane
export MONGO_DB_AUTH_PWD=REPLACE_ME
```

```bash
# Option B — Vault (requires VAULT_USE=true plus the Vault connection variables
# documented in the core docs/2.0.0/arguments/ tree)
export MONGO_DB_AUTH=true
export ADDITIONAL_VAULT_SECRET_PATH=secret/data/infra-plane/mongo
export ADDITIONAL_VAULT_SECRET_TOKEN=REPLACE_ME
```

In Vault mode the secret document must contain the keys `MONGO_DB_AUTH_DATA_BASE`,
`MONGO_DB_AUTH_USER`, and `MONGO_DB_AUTH_PWD`. After Spring Boot starts, infra-plane
clears `MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, and `TRUST_STORE_PWD` from the in-memory secret
store (`SpringRuntimeModule.clearSecrets`, invoked by `Main` after launch,
again by `$ spring-start`/`$ spring-restart` after every relaunch, and twice
per `$ rb-modules` rebuild around the secret reseed).

Environment templates live under `expl/environment/`; copy a `.example` file, fill real
values locally, and never commit secrets.

## 8. Optional: file logging

File logging is a core feature, disabled by default. Enable it with the core-owned
`FILE_LOGGING_*` family (see the core `docs/2.0.0/arguments/` tree for the per-variable
contract):

```bash
export FILE_LOGGING_ENABLED=true
export FILE_LOGGING_BASE_DIRECTORY=./logs
export FILE_LOGGING_MODE=ALL_IN_ONE
export FILE_LOGGING_ALL_IN_ONE_FILE_NAME=infra-plane.log
```

Core's `FileLoggingModule` normalizes every `FILE_LOGGING_*_FILE_NAME` value:
a name without the `.log` suffix gets it appended automatically, so the suffix
in the example above is optional.

Since `2.0.0-beta-01-SNAPSHOT` core writes a two-level session tree
(`<base>/<app-session>/<date-session>/`); see
[migration.md](migration.md) for the deployment impact.

## 9. Troubleshooting first boot

- **`Failed to load MONGO_DB_USE configuration.`** — `MONGO_DB_USE` is unset or not a
  valid boolean; it has no default and must be `true` or `false`.
- **`Failed to load one or more MongoDB configurations.`** — with `MONGO_DB_USE=true`,
  one of the eight dependent variables is missing or unparseable; the group is
  all-or-nothing.
- **`MongoDB secrets environment loading was skipped because MongoDB authentication is
  disabled.`** — informational; `MONGO_DB_AUTH=false` needs no `MONGO_DB_AUTH_*` secrets.
- **`Cannot load additional secrets because Vault secret coordinates are missing.`** —
  `VAULT_USE=true` and `MONGO_DB_AUTH=true` but `ADDITIONAL_VAULT_SECRET_PATH`/`_TOKEN`
  are absent.
- **`GET /infra-plane/status` returns HTTP 500** — `MAIN_MODULE_CORE_AUTO_START`
  is `false` (the default), so the core network module the status payload needs
  was never built. Set it to `true` (see §6) or treat the endpoint as
  unavailable on this configuration.
- Port already in use — with `MAIN_MODULE_CORE_AUTO_START=false` the port is
  Spring's `server.port` (default `8080`); with auto-start enabled it is
  `MAIN_MODULE_APP_PORT` (default `8080`).
- **Entity commands or REST calls fail with mongo errors after a successful
  boot** — run `$ mongo-status` first: it prints the `MongoDBModule` configuration snapshot,
  the live client/connection probe, and one row per collection.
  `EXISTS`/`MISSING` mean the client is live — act on the reported namespace
  (create it; repositories resolve collections lazily per call, so it becomes
  reachable on the next call without a restart). `UNKNOWN` means the probe
  could not determine existence (client down, context stopped) — check
  `CONNECTION`/`CLIENT_AVAILABLE` and the printed host/port; a context
  relaunch (`$ spring-restart`) is needed only after mongo coordinates
  changed (`$ env-edit` + `$ rb-modules` first). `SKIPPED` means mongo is
  disabled or not loaded — `MONGO_DB_USE=false` is a degraded run mode, not
  a supported one (see [known-issues.md](known-issues.md)).
- **Process stays alive after a bootstrap failure** — check
  `MAIN_MODULE_FAILSAFE_MODE` and `MAIN_MODULE_NEVER_TERMINATE_MODE`. Either
  flag engages core's non-daemon `jvm-liveness-sentinel` thread at bootstrap
  (a second JVM pin alongside the terminal thread; it never initiates
  shutdown itself and is visible in thread dumps). `FAILSAFE_MODE` suppresses
  `status != 0` shutdowns only until a normal terminal session is
  established — after `terminal.start()` it is permanently inert;
  `NEVER_TERMINATE_MODE` suppresses them for the whole process lifetime and
  also engages the non-daemon terminal keep-alive during core bootstrap (see
  [../architecture/boot-sequence.md](../architecture/boot-sequence.md)).
