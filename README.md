# DP-3510 infra-plane

`io.github.dp-3510:infra-plane` is the DP-3510 infrastructure plane service: a Java 21
Spring Boot application backed by MongoDB that exposes a REST API and an interactive
terminal for stored services, configurations, tokens, universal entities, and service
reports. It is a deployable service, not a library JAR.

The service is built on the DP-3510 core runtime (`io.github.dp-3510:core`), which
provides environment-driven bootstrap, secrets management, HTTP clients, the terminal
command loop, structured operational output, file logging, and shared modules. It runs
on Spring Boot `4.2.0` with the `mongodb-driver-sync` driver and persists all stored
entities in a MongoDB database reached through the `MONGO_DB_*` configuration family.

The current development artifact is `2.0.0-beta-01-SNAPSHOT`. It is not available as a
Maven Central release: this repository has not completed publication, and a `-SNAPSHOT`
version is not a Maven Central release version. During development, build and install
the snapshot locally before consuming it from another project.

This development line contains breaking changes: the core dependency moved to
`2.0.0-beta-01-SNAPSHOT`, which removed deprecated APIs rather than keeping them, and
the REST API dropped all five `.../fetch-all` endpoints as unbounded reads. There is
no backward compatibility with the `1.5.x` line. See the
[CHANGELOG](CHANGELOG.md) and the core
[migration guide](https://github.com/DP-3510/core/blob/main/docs/2.0.0/migration.md).

## Feature highlights of the current development line

- **REST API** — Spring Boot controllers under `/infra-plane/...` serve services,
  configurations, tokens, universal entities, and service reports, with per-id and
  scoped reads (`fetch-by-id` everywhere, plus `fetch-many-by-id` on `/universal`
  and `fetch-owned-*` on `/configs` and `/service-reports`).
- **MongoDB persistence** — all owned entities are stored in MongoDB through the
  `MONGO_DB_*` environment configuration family; collection layout is documented in
  `docs/2.0.0/arguments/`.
- **Secrets management** — MongoDB credentials and additional Vault secrets load from
  the environment and, when configured, from a remote Vault server through the
  `ADDITIONAL_VAULT_*` family; secrets are held in memory as `char[]` values.
- **Interactive terminal** — entity commands `$ ls-services`, `$ ls-configs`,
  `$ ls-reports`, `$ ls-tokens`, `$ ls-entities`, reload commands `$ rl-*`, and purge
  commands `$ pg-*`; Spring lifecycle commands `$ spring-stop`, `$ spring-start`,
  and the atomic `$ spring-restart`; status commands `$ mongo-status` (MongoDB
  module state + per-collection availability) and `$ iperf-stats`
  (performance-module knobs); and `$ rb-modules`, which infra-plane overlays to
  also rebuild its own configuration modules (env data, secrets, performance
  caches) — alongside the full core command surface (`$ help`, `$ env`,
  `$ env-var`, `$ env-edit`, `$ log-sessions`, `$ log-audit`,
  `$ exe-stats`, `$ prf-stats`, `$ gc`, and more).
- **Core 2.0 runtime surface** — performance tuning via `PERF_*` variables,
  session-tree file logging (`<base>/<app-session>/current-run → yyyy.MM.dd-NN`),
  and live runtime status through the shared core modules.
- **Deployment-ready packaging** — a Spring Boot fat JAR with a `release` Maven
  profile that produces sources and Javadoc artifacts.

## Requirements

- Java 21
- Maven 3.8 or newer for building from source
- A running MongoDB instance reachable through `MONGO_DB_*` configuration
- Spring Boot `4.2.0` is provided by the service itself; consumers do not need to align
  their own Spring dependencies.

## Build and test

Run the canonical verification command from the repository root:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

The build treats compiler warnings as errors, runs JUnit tests, and produces a JaCoCo
coverage report at `infra-plane/target/site/jacoco/index.html`.

## Run

The service starts through `Main` (`io.github.dp3510.infra_plane.Main`), which bootstraps
the core runtime and the Spring Boot application context. The minimal configuration
is the `MONGO_DB_*` family; additional configuration families are documented in
`docs/2.0.0/arguments/`:

- `MONGO_DB_*` — MongoDB connection, database, credentials, and collection settings;
- `ADDITIONAL_VAULT_*` — remote Vault secret loading;
- `INFRA_PLANE_*`, `SERVICES_*`, `CONFIGS_*`, `TOKENS_*` — service-specific settings;
- core-owned families such as `MAIN_MODULE_*`, `DEBUGGING_MODULE_*`,
  `FILE_LOGGING_*`, and `PERF_*` — inherited from core 2.0 (see the core
  [arguments reference](https://github.com/DP-3510/core/blob/main/docs/2.0.0/arguments/README.md)
  and the core migration guide for renamed variables).

Environment templates and runnable examples live under `expl/`; deployment templates
live under `docker/java-21/`.

## Operating the service

The service is built to stay diagnosable and recoverable at runtime:

- **Degraded MongoDB mode** — the app still boots when `MONGO_DB_USE=false` or the
  MongoDB endpoint is unreachable: `mongoClient()` returns `null`, the collection
  factory wraps the absent client, and MongoDB-backed calls fail per-request with
  clean errors while the terminal, the REST surface, and non-Mongo commands keep
  working.
- **`$ mongo-status` is the diagnostic** for that class of issue — it prints the
  `MongoDBModule` statics (never secrets), the live client/connection probe, and
  one row per collection: `EXISTS` / `MISSING` on a live connection, `UNKNOWN`
  when the probe cannot determine existence (client down, spring context stopped),
  `SKIPPED` when mongo is disabled or not loaded. Run it first when entity
  commands or REST calls start failing. Repositories resolve their collection
  lazily per call, so a namespace created after boot self-heals on the next
  call — no restart needed, at the cost of a live existence probe per call.
- **`$ spring-restart` is the one-shot rebuild** — an atomic graceful stop+start of
  the embedded Spring context (secret reseed included) under the lifecycle lock.
  Prefer it over a manual `$ spring-stop` → `$ spring-start` pair; on an
  already-stopped layer it degrades to a plain start.
- **`$ rb-modules` is overlaid**: beyond the core module rebuild it also reloads
  env data (`MongoDBModule` statics, `INFRA_PLANE_*`), runs the secrets
  clear → reseed → clear cycle, and invalidates the performance-config caches —
  then prints a `$ spring-restart` advisory whenever the context is running, so
  the new `MongoClient` bean picks up changed mongo coordinates. Documented
  limitations (a `$ env-edit` reaches
  the `MongoClient` bean only after a context relaunch, Vault wins on reseed for
  Vault-managed keys, process-env changes still need a container recreate,
  per-call collection probe cost, non-volatile `MongoDBModule` statics, and the
  `MONGO_DB_USE=true`-but-client-failed residual that still passes the `$ rl-*`
  availability guard) are tracked in
  [docs/operations/known-issues.md](docs/operations/known-issues.md).

## REST API

The REST surface is unchanged for `1.5.x`-era clients except for the removed
`fetch-all` endpoints. The canonical per-endpoint reference — method, path,
headers, body, response payload, and required permission for all 47 endpoints —
is the evergreen
[`docs/api/interfaces/endpoints.md`](docs/api/interfaces/endpoints.md); the
release-line contract summary for `2.0.0-beta-01-SNAPSHOT` (base path, port
rules, auth headers, response envelope, endpoint groups) is in
[`docs/2.0.0/usage/rest-api.md`](docs/2.0.0/usage/rest-api.md).

## Security notes

- MongoDB credentials are environment- or Vault-provided secrets; never commit real
  values. See [SECURITY.md](SECURITY.md) for reporting and supported-version policy.
- `Universal_Controller` carries a "TEMPORALLY NO SECURE LAYERS" marker; review its
  authorization behavior before exposing it to untrusted networks.
- File logging can write operational output to disk; choose a log directory with
  correct permissions and avoid enabling output types that would expose sensitive
  data.

## Documentation

Current-version documentation:

- [2.0.0-beta-01-SNAPSHOT documentation](docs/2.0.0/README.md) (the `docs/2.0.0` tree
  covers the unreleased 2.0.x line)
- [Migration guide](docs/2.0.0/migration.md)
- [Environment arguments](docs/2.0.0/arguments/README.md)
- [Usage and integration](docs/2.0.0/usage/README.md)
- [Components](docs/2.0.0/components/README.md)
- [Examples](expl/README.md)

Project files:

- [Changelog](CHANGELOG.md)
- [Release process](RELEASING.md)
- [Contributing](CONTRIBUTING.md)
- [Security policy](SECURITY.md)
- [Code of conduct](CODE_OF_CONDUCT.md)

## License

Copyright 2026 Dmytro Pylypenko.

Licensed under the [Apache License, Version 2.0](LICENSE).
