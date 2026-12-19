# Getting started — run infra-plane locally

This guide takes you from a clean checkout to a running infra-plane service
with a verified smoke test. It covers the **current development line**
(`2.0.0-beta-01-SNAPSHOT`); the version-scoped companion page is
[../2.0.0/getting-started.md](../2.0.0/getting-started.md).

## What you need

- **Java 21** — the service compiles for Java 21 and the build uses the Spring
  Boot `4.2.0` parent (`infra-plane/pom.xml`).
- **Maven 3.8+** — to build the snapshot.
- **MongoDB** — a reachable instance (local or remote). Every stored entity is
  persisted in MongoDB; there is no embedded or file-based fallback
  (`MongoDBSetter.mongoClient`, `setters/MongoDBSetter.java`).
- **DP-3510 core installed locally** — infra-plane depends on
  `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`; build and `mvn install` the
  core repository first (its Maven module is `core/core/pom.xml`).

## Build

There is no aggregator POM at the repository root; the Maven module is
`infra-plane/`:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

`verify` also packages the executable Spring Boot fat jar (the
`spring-boot-maven-plugin` repackage goal is bound into the lifecycle):

```text
infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

## Minimal environment

Configuration is environment-variable driven. The only **required** group is
the MongoDB group: `MONGO_DB_USE` has no default and must parse as a boolean;
when it is `true`, all eight dependent variables are required together
(all-or-nothing — `MongoDBModule_EnvLoader.tryToLoad`,
`loaders/env/MongoDBModule_EnvLoader.java:39-92`):

```bash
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

`MONGO_DB_USE=false` is accepted by the loader (it clears the dependent
variables and reports "MongoDB usage is disabled") and now runs the service
in **degraded mode**: `MongoDBSetter.mongoClient()` returns `null`, the
`mongoCollectionFactory` bean wraps a null client, the Spring context still
launches, and every MongoDB-backed call fails per-request with a clean
`ProcessingResult` error (`$ mongo-status` shows the collection rows as
`SKIPPED`, `$ rl-*` reloads refuse up front). It is not a supported
production mode — always run with `MONGO_DB_USE=true` and a reachable
MongoDB.

For the full variable reference — all 17 infra-plane-owned variables plus the
core-owned families — see [../reference/configuration/README.md](../reference/configuration/README.md).
Per-variable pages for the 2.0.0 line live under
[../2.0.0/arguments/](../2.0.0/arguments/).

### Phase-2 core modules (recommended for a full surface)

Core boots in two phases. Phase-1 modules (main, debugging, file-logging,
performance, performance-tuning, execution, root-protection, security,
progress) always build; Phase-2 modules
(`network-module`, `vault-module`, `clients-module`) build **only when
`MAIN_MODULE_CORE_AUTO_START=true`** — the default is `false`
(`MainModuleBuilder`, core `builders/env/modules/MainModuleBuilder.java:28`).

With the default Phase-1-only bootstrap:

- the embedded server still runs, but on Spring Boot's `server.port`
  (default `8080`) — `MAIN_MODULE_APP_PORT` is parsed by the Phase-2
  `NetworkModuleBuilder` and has no effect until Phase 2 is enabled;
- `GET /infra-plane/status` fails: `Base_Service.status()` dereferences
  `ModuleManager.getNetworkModule().APP_PORT`
  (`services/Base_Service.java:13`) and `NetworkModule` is not registered;
- Vault secrets (`VAULT_*`), MongoDB TLS via `NetworkModule` SSL settings,
  and the core HTTP client families are unavailable.

For a smoke test that includes `/infra-plane/status`, the network port knob,
or Vault-backed secrets, start with:

```bash
export MAIN_MODULE_CORE_AUTO_START=true
```

All Phase-2 builders have safe defaults (`MAIN_MODULE_APP_PORT` defaults to
`8080`), so the flag alone is sufficient — no additional variables are
required unless you enable SSL, mTLS, or Vault.

## Run

Fat jar:

```bash
java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

Or directly from Maven:

```bash
mvn -B -ntp -f infra-plane/pom.xml spring-boot:run
```

Boot order (`Main.main`, `Main.java:23-74`): core bootstrap
(`CoreBootstrapModule`, terminal deferred via `startTerminal(false)`)
→ `ModuleManager.initTerminal(false)` (non-daemon terminal thread — keeps
the JVM alive after `$ spring-stop` kills the Tomcat threads; under
`MAIN_MODULE_FAILSAFE_MODE`/`MAIN_MODULE_NEVER_TERMINATE_MODE` core's
non-daemon `jvm-liveness-sentinel` thread is a second JVM pin) → L2 starter
(`L2AppStarterImpl` — env data, env secrets, remote secrets, command
registration) → `SpringRuntimeModule.launchInitial` → Spring Boot context
(captured in the `"spring-runtime"` holder module) →
`SpringRuntimeModule.clearSecrets()` (wipes `MONGO_DB_AUTH_*`,
`KEY_STORE_PWD`, `TRUST_STORE_PWD` from the secret store) → interactive
terminal start.

A successful L2 bootstrap logs the milestones
`<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` and
`<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>`.

## Verify

Health endpoint — no authentication, plain-text body (not a
`ProcessingResult`):

```bash
curl -s http://localhost:8080/infra-plane/status
```

Expected body (requires `MAIN_MODULE_CORE_AUTO_START=true`, see above):

```text
Core version        <core version>
<app name>          is up
<app name>          port 8080
```

`APP_NAME` comes from `MAIN_MODULE_APP_NAME` (default `"not-set"`). The REST
API itself is usable without Phase 2 on the default port; only the `/status`
port line needs `NetworkModule`.

Terminal smoke test — the running service presents an interactive `$`
prompt. Type:

```text
$ help
```

`$ help` is infra-plane's `L1HelpCommand`: it prints the core command text
followed by the `INFRA-PLANE commands` section — the `List entities`,
`Reload entities`, and `Purge entities` groups (`$ ls-*`, `$ rl-*`,
`$ pg-*`), a `Spring lifecycle` group (`$ spring-stop`, `$ spring-start`,
`$ spring-restart`), and a `Status` group (`$ mongo-status`, `$ iperf-stats`).
Bouncing the web layer without restarting the process: `$ spring-stop`
gracefully closes the embedded Spring context (in-flight requests drain,
new connections refused, ~30s bound) while core, the terminal, and every
other command keep working; `$ spring-start` reseeds secrets and relaunches
the context on the same port; `$ spring-restart` does the whole stop+start
atomically under the lifecycle lock (and degrades to a plain start when the
layer is already stopped). When mongo-backed calls start failing, run
`$ mongo-status` first — it prints the `MongoDBModule` statics, the live
client/connection probe, and per-collection `EXISTS`/`MISSING`/`UNKNOWN`/
`SKIPPED` rows (a disabled or unreachable mongo is a degraded run mode, not
a boot failure). The full command
reference is [../operations/terminal.md](../operations/terminal.md).

## Troubleshooting first boot

- **`Failed to load MONGO_DB_USE configuration.`** — `MONGO_DB_USE` is unset
  or not a valid boolean; it has no default.
- **`Failed to load one or more MongoDB configurations.`** — with
  `MONGO_DB_USE=true`, one of the eight dependent variables is missing or
  unparseable; the group is all-or-nothing
  (`MongoDBModule_EnvLoader.java:91`).
- **`MongoDB configurations loading was skipped because MongoDB usage is
  disabled.`** — informational for `MONGO_DB_USE=false`; the service now
  boots in degraded mode (null `MongoClient`, per-request mongo errors)
  rather than refusing to start, but this is still not a supported run
  mode.
- **`Cannot load additional secrets because Vault secret coordinates are
  missing.`** — `VAULT_USE=true` and `MONGO_DB_AUTH=true` but
  `ADDITIONAL_VAULT_SECRET_PATH`/`_TOKEN` are absent.
- **Port already in use** — with Phase 2 enabled change
  `MAIN_MODULE_APP_PORT`; with Phase 2 disabled change Spring Boot's
  `server.port` (e.g. `--server.port=9090` or `SERVER_PORT`).
- **`/infra-plane/status` returns HTTP 500** — `NetworkModule` is absent
  because `MAIN_MODULE_CORE_AUTO_START` is not `true` (see above).
- **Entity commands or REST calls fail with mongo errors after a
  successful boot** — run `$ mongo-status` first: it prints the
  `MongoDBModule` statics, the live client/connection probe, and one row
  per collection. `EXISTS`/`MISSING` mean the client is live — act on the
  reported namespace (create it; repositories resolve it lazily on the next
  call, no restart needed). `UNKNOWN` means the probe could not determine
  existence (client down, spring context stopped, thrown probe) — check
  `CONNECTION`/`CLIENT_AVAILABLE` and the printed host/port against the
  real MongoDB; a context relaunch (`$ spring-restart`) is needed only
  after mongo coordinates changed (`$ env-edit` + `$ rb-modules` first —
  the running `MongoClient` bean is bound at context creation).
  `SKIPPED` means mongo is disabled or not loaded (`MONGO_DB_USE=false` is
  a degraded run mode, not a supported one — see
  [../operations/known-issues.md](../operations/known-issues.md)).

Environment templates live under `expl/environment/`; copy a `.example`
file, fill real values locally, and never commit secrets (secret variables
are handled as `char[]` end-to-end — see
[../reference/configuration/README.md](../reference/configuration/README.md#secrets-handling)).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-20
