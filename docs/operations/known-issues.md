# Known issues and design constraints

Intentional constraints and remaining limitations of the current
`2.0.0-beta-01` line, verified against source. The version-scoped record for
the 2.0.0 release line is
[../2.0.0/known-issues.md](../2.0.0/known-issues.md); this page is the
evergreen summary.

## No backward compatibility

`2.0.0-beta-01-SNAPSHOT` is a breaking release: the core dependency moved to
`2.0.0-beta-01-SNAPSHOT` (deprecated APIs removed, not kept), and
infra-plane's internal packages, class names, and module keys were
reorganized to core's module-orientation conventions. There are no
compatibility shims — apply the renames in
[../2.0.0/migration.md](../2.0.0/migration.md).

## Process-wide runtime registry

Core's `ModuleManager` is a static process-scoped registry. infra-plane
registers its modules (`MongoDBModule` static fields,
`InfraPlanePerformanceModule`, repositories, `Saved*` caches) into that
single registry, so exactly one infra-plane instance can run per JVM. This
matches the deployable-service model; embedding multiple isolated instances
in one JVM is not supported.

## Static MongoDB configuration holder

`MongoDBModule` is a static-field holder populated once at bootstrap by
`MongoDBModule_EnvLoader` (deliberately kept rename-only — no
builder/POJO conversion). Changing MongoDB connection values at runtime is
not supported; redeploy with new environment values.

## `MONGO_DB_USE=false` is not a run mode

The loader accepts `MONGO_DB_USE=false` (clears the dependent variables and
skips the group), but `MongoDBModule.WERE_LOADED` still validates `true`, so
`MongoDBSetter.mongoClient()` builds a `MongoClient` from the cleared
host/port and the Spring context cannot initialize. Persistence is
mandatory — see [../guides/getting-started.md](../guides/getting-started.md).

## `$ rb-modules` does not cover the infra-plane performance module

`InfraPlanePerformanceModuleBuilder` is registered in core's
`BuilderRegistry` under key `infra-plane-performance`, but `$ rb-modules`
iterates only core's fixed BASIC/ADDITIONAL module-key lists
(`ModuleBuilderControllerModule`). The infra-plane performance module cannot
be rebuilt at runtime; `INFRA_PLANE_*` values are read once at bootstrap.
Details: [terminal.md](terminal.md).

## `/infra-plane/status` requires core Phase 2

`Base_Service.status()` dereferences `ModuleManager.getNetworkModule().APP_PORT`
(`services/Base_Service.java:13`). `NetworkModule` is a Phase-2 module built
only when `MAIN_MODULE_CORE_AUTO_START=true`; with the default Phase-1-only
bootstrap the endpoint throws and returns HTTP 500. The REST API itself is
unaffected — set the flag for a working status endpoint (and for
`MAIN_MODULE_APP_PORT` control). See
[../guides/getting-started.md](../guides/getting-started.md#phase-2-core-modules-recommended-for-a-full-surface).

## Secrets lifecycle

`MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, and `TRUST_STORE_PWD` are cleared from
the in-memory secret store after Spring Boot starts
(`Main.clearSecrets`, `Main.java:85-94`); Vault path/token coordinates are
removed after the remote fetch. Secret values are `char[]` end-to-end in
infra-plane's own code, but secrets held as `String` by external systems
(Vault JSON parsing, TLS APIs) cannot always be erased reliably on the JVM —
the same constraint core documents in its own known-issues page.

## Universal controller security posture

`Universal_Controller` carries a stale `// TEMPORALLY NO SECURE LAYERS`
comment (`controllers/Universal_Controller.java:23`), but the service layer
does enforce `SecurityController` permission checks on universal operations
against caller-supplied database/collection namespaces — see
[../api/interfaces/endpoints.md](../api/interfaces/endpoints.md) and
[../api/components/security-controller.md](../api/components/security-controller.md).
Treat the comment as historical, not as a missing-authz signal; the
namespace-level permission model is documented in the service security pages.

## Release publication

The Maven build is prepared for open-source release quality, but publication
still requires external namespace verification, credentials/signing setup,
repository visibility decisions, and a release workflow execution — see
[../../RELEASING.md](../../RELEASING.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
