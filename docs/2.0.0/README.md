# Infra-plane Service Documentation

Documentation for the **`io.github.dp-3510:infra-plane`** service, version
`2.0.0-beta-01-SNAPSHOT`.

infra-plane is a deployable Java 21 Spring Boot application backed by MongoDB. It exposes a
REST API and an interactive terminal for stored services, configurations, tokens, universal
entities, and service reports. It runs on the DP-3510 core runtime
(`io.github.dp-3510:core`), which provides environment-driven bootstrap, secrets management,
HTTP clients, the terminal command loop, structured operational output, file logging, and
shared modules.

`2.0.0-beta-01-SNAPSHOT` is a development snapshot and is not available as a Maven Central
release. This line contains breaking changes relative to the `1.5.x` line: the core
dependency moved to `2.0.0-beta-01-SNAPSHOT` (which renamed packages, classes, and
environment variables without compatibility shims), and earlier on the development line the
REST API dropped all five `.../fetch-all` endpoints as unbounded reads. There is no backward
compatibility with `1.5.x`; read the [migration guide](migration.md) before upgrading a
deployment.

This `docs/2.0.0` tree documents the current unreleased 2.0.0 line, renamed from the former
`docs/1.5.1` tree. See [migration.md](migration.md) for the breaking changes in this line.

## What this service is

- A **deployable Spring Boot service**, not a library JAR — it has a `main` method and serves
  HTTP on an embedded Tomcat port.
- A **MongoDB-backed entity store** for services, configs, tokens, service reports, and
  universal entities, reached through the `MONGO_DB_*` environment configuration family.
- An **L2 layer over core**: it bootstraps core, loads its own environment data and secrets,
  registers its terminal commands, and then starts Spring Boot.
- An **interactive terminal host** with the full core command surface plus
  infra-plane entity commands (`$ ls-*`, `$ rl-*`, `$ pg-*`), Spring lifecycle
  commands (`$ spring-stop`, `$ spring-start`, `$ spring-restart`), and status
  commands (`$ mongo-status`, `$ iperf-stats`).
- **Environment-variable driven for configuration**, with safe defaults for optional groups;
  there are no `application.properties` or YAML files for its own settings.

## What this service is not

- It is not a library to embed; consumers integrate over HTTP through
  `infra-plane-integration-sdk`.
- It does not define business logic for market data or features — it stores and serves
  operator-defined entities.
- It does not implement its own configuration, logging, terminal, or HTTP-client machinery;
  those come from core and are documented in the core `docs/2.0.0/` tree.

## Documentation map

| Section | Location | Description |
|---------|----------|-------------|
| **Getting started** | [getting-started.md](getting-started.md) | Build, configure, run, and smoke-test the service from zero |
| **Migration guide** | [migration.md](migration.md) | Operator-facing `1.5.x` → `2.0.0` breaking changes: env renames, file-logging layout, commands |
| **Known design constraints** | [known-issues.md](known-issues.md) | Remaining limitations and compatibility constraints |
| **Platform support** | [platform-support.md](platform-support.md) | Verified platforms, terminal and file-logging caveats |
| **Environment variables** | [arguments/](arguments/) | One file per boot-contract variable, grouped by family |
| **Usage** | [usage/](usage/) | REST contract summary, terminal usage, configuration and integration pointers for this line |
| **Components** | [components/](components/) | Index of infra-plane's own modules, loaders, setters, commands, and engine machinery |

Deeper evergreen documentation — the full REST endpoint tables, security model,
architecture pages, and contributor guides — lives in the
[root documentation index](../README.md); the version-scoped records on this page
remain the point-in-time description of the 2.0.0 line.

## Quick start

Build and install the snapshot locally (the Maven module is the `infra-plane/` child of the
repository root; there is no aggregator POM):

```bash
mvn -B -ntp -f infra-plane/pom.xml clean install
```

Minimum environment for a MongoDB-backed run:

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

Run the service:

```bash
java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

The REST API is served under `/infra-plane` on the embedded Tomcat port (Spring
`server.port`, default `8080`; `MAIN_MODULE_APP_PORT` applies only when
`MAIN_MODULE_CORE_AUTO_START=true`). `GET /infra-plane/status` reports service
health when the core network module is built — with the default
`MAIN_MODULE_CORE_AUTO_START=false` it answers HTTP 500 (see
[known-issues.md](known-issues.md)). The interactive
terminal accepts `$ help` for the registered command list; `$ mongo-status`
prints the live MongoDB module state and per-collection `EXISTS`/`MISSING`/
`UNKNOWN`/`SKIPPED` rows — the first diagnostic when entity calls fail (the
service also boots in degraded mode with mongo disabled or unreachable; see
[known-issues.md](known-issues.md)). See
[getting-started.md](getting-started.md) for the full walkthrough, including MongoDB
authentication and Vault-backed secrets.

## Version

`2.0.0-beta-01-SNAPSHOT`. The Maven build filters `infra-plane-version.properties`; the
runtime version is exposed through `InfraPlaneVersion`. A snapshot cannot be the Maven
Central release version. Any future non-SNAPSHOT release requires the manual version,
signing, namespace, migration, and portal-review decisions documented in
[RELEASING.md](../../RELEASING.md).
