# Known design constraints and migration notes

This file describes intentional constraints and remaining limitations in the current
`2.0.x` line.

## No backward compatibility

`2.0.0-beta-01-SNAPSHOT` is a breaking release. The core dependency moved to
`2.0.0-beta-01-SNAPSHOT`, which removed deprecated APIs rather than keeping them; infra-plane
internal packages, class names, and module keys were reorganized to match the core
module-orientation conventions. Operators must apply the renames in
[migration.md](migration.md); there are no compatibility shims.

## Process-wide runtime registry

`ModuleManager` (from core) is a static process-scoped runtime registry. infra-plane
registers its modules (`MongoDBModule` static fields, `InfraPlanePerformanceModule`,
repositories, `Saved*` caches) into that single registry, so exactly one infra-plane
instance can run per JVM. This matches the deployable-service model; embedding multiple
isolated instances in one JVM is not supported.

## Static MongoDB configuration holder

`MongoDBModule` remains a static-field holder populated once at bootstrap by
`MongoDBModule_EnvLoader`. It was deliberately kept rename-only in this release (no
builder/POJO conversion). Changing MongoDB connection values at runtime is not supported;
redeploy with new environment values instead.

## `$ rb-modules` does not cover the infra-plane performance module

`InfraPlanePerformanceModuleBuilder` is registered in core's `BuilderRegistry` under the
kebab-case key `infra-plane-performance`, but core's `$ rb-modules` command iterates only
its own fixed module-key lists. Rebuilding the infra-plane performance module through that
command is therefore not available; the `INFRA_PLANE_*` values are read once at bootstrap.

## Secrets lifecycle

`MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, and `TRUST_STORE_PWD` are cleared from the in-memory
secret store after Spring Boot starts (`SpringRuntimeModule.clearSecrets`, invoked by
`Main` post-launch and by `$ spring-start` after every relaunch). Vault path/token coordinates
are removed after the remote fetch. Secrets held as `String` by external systems (Vault
JSON parsing, TLS APIs) cannot always be erased reliably on the JVM — see the core
`docs/2.0.0/known-issues.md` for the same constraint.

## Universal controller security posture

`Universal_Controller` carries a stale `// TEMPORALLY NO SECURE LAYERS` marker, but the
service layer does enforce token permissions (`SecurityController.hasPermittionForActionInCollection`
etc.) on universal operations. Treat the comment as historical; the authoritative endpoint
and auth contract is documented under [usage/](usage/README.md) in this tree and in the
evergreen [security model](../service/security-model.md).

## `/infra-plane/status` needs the core network module

`GET /infra-plane/status` (`Base_Controller` → `Base_Service.status()`) dereferences
`ModuleManager.getNetworkModule().APP_PORT`. With the default
`MAIN_MODULE_CORE_AUTO_START=false` the core Phase-2 modules — including the network
module — are never built, so the endpoint throws and answers **HTTP 500**. The REST API
itself is unaffected and keeps serving on the embedded Tomcat port. Set
`MAIN_MODULE_CORE_AUTO_START=true` for a working status payload; see
[getting-started.md](getting-started.md) §6.

## `Saved*` caches concurrency note (fixed)

The four `Saved*` entity caches (`tools/saved_entities/`) are static `HashMap`
pairs whose every map access is `synchronized` on the class monitor, and whose
`keySet()`/`lastActivityList()` accessors return defensive snapshots — the
unsynchronized-maps race found by the feat-05 jcstress scenario was remediated
in fix-01. Reload/purge mutations are additionally serialized through the
execution engine's `SavedEntitiesExecutor.ENGINE_LOCK`. The caches remain
best-effort accelerators, not a consistency boundary; MongoDB remains the
source of truth.

## Tokens `allowedEndPoints` read/write asymmetry (open question)

`Tokens_RepositoryImpl.place`/`replaceById` append an `AllowedEndPoints_Model` instance
to the `allowedEndPoints` field, while `fetchById` decodes the same field as
`List<String>`. Whether mixed-shape documents round-trip correctly is an open question
tracked in [../service/data-models.md](../service/data-models.md); no repository test
covers it yet.

## Release publication is not yet complete

The Maven build is prepared for open-source release quality, but publication still
requires external namespace verification, credentials/signing setup, repository
visibility decisions, and a release workflow execution. See [RELEASING.md](../../RELEASING.md).
