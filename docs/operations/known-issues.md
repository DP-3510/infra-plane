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

## MongoDB configuration is static-field state, rebuildable via `$ rb-modules`

`MongoDBModule` is a static-field holder populated by
`MongoDBModule_EnvLoader` (deliberately kept rename-only — no
builder/POJO conversion). The fields are **not** `volatile`, so cross-thread
visibility relies on the lifecycle lock and happens-before edges of the
callers — treat them as effectively immutable between rebuilds. Runtime
changes are possible but bounded: `$ env-edit` + `$ rb-modules` re-runs the
env loader and fully overwrites the statics (including the
`MONGO_DB_USE=false` clear path), and `$ spring-restart` relaunches the
context so beans re-resolve. Two caveats: the running `MongoClient` bean is
bound at context creation, so changed mongo coordinates only reach it after
a context relaunch (`$ rb-modules` prints a `$ spring-restart` advisory);
and `MONGO_DB_USE=true`-but-client-failed still passes the
`MONGO_DB_USE && WERE_LOADED` availability guard used by `$ rl-*` and
`$ mongo-status` — the client probe lives on the factory bean, not the
statics.

## `MONGO_DB_USE=false` runs degraded, not refused

The loader accepts `MONGO_DB_USE=false` (clears the dependent variables and
skips the group; `WERE_LOADED` still ends up `true`). Since the mongo
hardening, `MongoDBSetter.mongoClient()` returns `null` instead of throwing,
the `mongoCollectionFactory` bean is built through an `ObjectProvider` with
a `null` client, and the Spring context **does start** — every repository
call then fails per-request with a clean `ProcessingResult` error
("MongoDB configurations are not loaded." / "Mongo client is not
available."), `$ mongo-status` reports the collection rows as `SKIPPED`,
and `$ rl-*` reloads refuse up front. Persistence-disabled is therefore a
degraded run mode, not a supported production mode — see
[../guides/getting-started.md](../guides/getting-started.md).

## `$ rb-modules` covers core and infra-plane modules (overlay)

Core's `$ rb-modules` (`BuildModulesCommand`) iterates only core's fixed
BASIC/ADDITIONAL module-key lists (`ModuleBuilderControllerModule`), so the
`infra-plane-performance` builder key is outside the core rebuild.
`L1CommandSetter` therefore **replaces** `$ rb-modules` with
`InfraPlaneBuildModulesCommand`
(`commands/modules/InfraPlaneBuildModulesCommand.java`): the core rebuild
runs first (delegated verbatim), then
`SpringRuntimeModule.rebuildConfigurationModules()` reloads the L2 env
data (`MongoDBModule` statics + `InfraPlanePerformanceModule`), runs the
secrets clear → reseed → clear cycle, and every cached
`InfraPlanePerformanceModule` consumer is invalidated. Env-edited values
take effect on the next rebuild/restart; a running context gets a
`$ spring-restart` advisory because the `MongoClient` bean is not rebuilt.
Details: [terminal.md](terminal.md#infra-plane-modules-rebuild--rb-modules-overlay).

## Graceful-shutdown timeout is a code default, not a knob

`$ spring-stop` relies on `server.shutdown=graceful` +
`spring.lifecycle.timeout-per-shutdown-phase=30s`, pinned as
`SpringBootApplicationRunner.DEFAULT_PROPERTIES`
(`modules/SpringBootApplicationRunner.java`). There is **no environment
variable** for the drain bound — Spring Boot 4.2.0 already ships both values,
so the pin is drift protection rather than new behavior. Changing the timeout
requires a code change and rebuild; the alternative (`$ spring-stop` blocking
until in-flight requests finish) has no upper bound beyond whatever the
context close enforces.

## `jvm-liveness-sentinel` thread under survivable modes

When `MAIN_MODULE_FAILSAFE_MODE` or `MAIN_MODULE_NEVER_TERMINATE_MODE` is
`true`, core engages a dedicated non-daemon `jvm-liveness-sentinel` thread
right after `BASIC_STARTED` (`CoreStarterModule` →
`JvmLivenessSentinelModule`) as a second JVM keep-alive pin alongside the
terminal thread — it exists so the process stays alive even over an
all-daemon thread set. It is a design constraint, not a defect: the thread
never initiates shutdown (no `System.exit`, no shutdown handler), polls the
core lifecycle state every 30s, and exits on interrupt or once the lifecycle
reaches `SHUTTING_DOWN`/`TERMINATED`. Expect it in thread dumps
(`jstack`/`jcmd`) whenever a survivable flag is on.
`NEVER_TERMINATE_MODE` additionally engages the non-daemon terminal
keep-alive during core bootstrap; `FAILSAFE_MODE` keeps its keep-alive
failure-path only and its shutdown suppression goes inert once a normal
terminal session is established — see
[../architecture/boot-sequence.md](../architecture/boot-sequence.md).

## Spring restart reseeds secrets; configuration needs `$ rb-modules`

`$ spring-start`/`$ spring-restart` (`SpringRuntimeModule.start()`/
`restart()`) reseed **secrets only**, in boot order: core
`DataLoadControllerModule` env+remote (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/
Vault coordinates) then `L2DataLoadController` env+remote
(`MONGO_DB_AUTH_*`), followed by `clearSecrets()` after the new context
launches. They do **not** call `loadEnvData`/`loadRemoteData`, so
`MongoDBModule` statics, collection names, and `INFRA_PLANE_*` values are
not reloaded by a plain restart — rebuild them first with `$ rb-modules`,
then bounce the context with `$ spring-restart` so changed mongo
coordinates reach the new `MongoClient`. What **did** change: the holder
refreshes its two data-load controllers whenever the registered
`LxEnvironmentInt` instance is replaced (an `$ env-edit`), so env-sourced
**secrets** edited via `$ env-edit` are honored on the next
`$ spring-start`/`$ spring-restart`/`$ rb-modules` — the old "env snapshot
is immutable, env-sourced secrets are identical on every restart" claim no
longer holds for secrets. Vault-fetched values are still re-fetched on
every reseed. Core module settings (`NetworkModule` SSL/mTLS,
`MAIN_MODULE_APP_PORT`, Vault endpoints) remain bootstrap-time values —
`$ rb-modules` rebuilds core modules but a running context still needs
`$ spring-restart` to pick them up. Details:
[../guides/configuration.md](../guides/configuration.md#changing-configuration-at-runtime).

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
(`SpringRuntimeModule.clearSecrets`, invoked by `Main` post-launch);
Vault path/token coordinates are removed after the remote fetch. The same
wipe runs after every `$ spring-start`/`$ spring-restart` relaunch — and
those commands briefly re-seed those keys before the new context builds
(see the "Spring restart reseeds secrets" entry above). `$ rb-modules`
runs a wider cycle — clear → reseed → clear — so env-edited secret values
overwrite the fill-if-absent loaders while the steady-state invariant
(secrets absent at rest) is preserved; a reseed failure mid-cycle can
leave a partially-empty store and the command error says so explicitly.
Secret values are `char[]` end-to-end in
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

**Last verified:** 2.0.0-beta-01 — 2026-12-20
