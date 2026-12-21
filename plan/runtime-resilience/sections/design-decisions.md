# runtime-resilience — detailed design decisions

Evidence: `research/gap-sweep.md`, `research/config-module-pattern.md`, and
file reads performed 2026-12-19. All paths relative to
`infra-plane/src/main/java/io/github/dp3510/infra_plane/` unless noted.

## 1. Lazy per-call collection resolution (repositories + services)

Current defect: all four repositories resolve
`factory.getCollection(...).getData()` once in the constructor and store the
result in a `COLLECTION` field; `getData()` on a failed
`ProcessingResult` yields `null`, so every later query NPEs inside the
repo's `catch (Exception)` and the failure is deferred to first use.
`Tokens_RepositoryImpl.COLLECTION` is additionally `private static`
(`repositories/implementations/Tokens_RepositoryImpl.java:29`), so it
outlives the Spring context and can point at a closed `MongoClient`.

Correct in-repo pattern: `Universal_RepositoryImpl` stores the
`MongoDBSetter.MongoCollectionFactory` (`FACTORY`, line 51) and calls
`FACTORY.getCollection(dataBaseName, collectionName)` per operation,
checking `getSuccess()` before `getData()` (lines 69-70 and every other op).

Target shape per repository (`Configs_`, `Services_`,
`ServiceReports_`, `Tokens_RepositoryImpl`):

- Replace the `COLLECTION` field with
  `private final MongoDBSetter.MongoCollectionFactory FACTORY;` assigned in
  the constructor.
- Add a private helper, e.g.
  `private ProcessingResult<MongoCollection<Document>> collection()`, that
  calls `FACTORY.getCollection(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME,
  MongoDBModule.<X>_COLLECTION_NAME)`, propagates `!getSuccess()` via
  `ProcessingResult.error(collectionResult.getLog())`, and additionally
  fails fast with `LogStatus.ERROR` when the db/collection statics are null
  ("MongoDB configurations are not loaded." — distinguishes "mongo not
  configured" from "collection does not exist").
- Every public method calls `collection()` first and uses
  `collectionResult.getData()` only after the success check — the exact
  `Universal_RepositoryImpl` idiom.
- `Tokens_RepositoryImpl`: drop `static` (and the `@SuppressWarnings` stays
  for the ctor `this`-escape registration pattern, unchanged).
- Constructor keeps the `ModuleManager.addModule(<X>_RepositoryInt.class,
  this)` self-registration — unchanged; `SpringRuntimeModule.
  removeStaleRepositoryModules()` cleanup stays valid.

Services (`services/{Configs,Services,ServiceReports,Tokens}_Service.java`)
each capture `public final String dataBaseName` /
`public final String collectionName` from `MongoDBModule` statics at bean
construction (e.g. `services/Tokens_Service.java:20-21`) — a null bake-in
risk and a stale-value risk once `$ rb-modules` rewrites the statics while
the context is alive. These fields are used ONLY inside their own
`SecurityController.hasPermittionForActionInCollection(...)` calls
(verified: no controller reads them). Replace the two public final fields
with private per-call resolution (private getters or inline
`MongoDBModule.*` reads at each use site). Removing the public fields is
safe: no external consumers exist in this repo — controllers take names
as `@RequestParam`, `Universal_Service` is a separate bean, and sibling
services consume REST only (verified by grep over `controllers/`,
`tools/`, `execution/`). This public-field removal is recorded as an
explicit accepted API-compat decision (no japicmp baseline exists in
`infra-plane/pom.xml`; review is the only gate).

Self-healing property: because names are read from `MongoDBModule`
statics per call, a collection created while the app runs becomes usable
on the next call without restart; a `MongoDBModule_EnvLoader` rebuild
changes names live (subject to the running `MongoClient` still pointing
at the old host — see §5 note).

Cost note (accepted): `MongoCollectionFactory.getCollection` →
`collectionExistenceCheck` performs `listDatabaseNames()` +
`listCollectionNames()` per call (`MongoDBSetter.java:160-170`), so the
lazy refactor makes every repository op pay two extra Mongo round-trips.
This is the established in-repo pattern (`Universal_RepositoryImpl`
already pays it per call) and the self-healing property requires it —
accepted; the docs step must state the cost.

## 2. MongoDBSetter / MongoCollectionFactory hardening

`setters/MongoDBSetter.java`:

- `mongoClient()` (lines 36-69): keep returning `null` when MongoDB is
  unavailable, but extend the guard to
  `!MongoDBModule.WERE_LOADED || !Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE)`
  — note `MongoDBModule_EnvLoader.validate()` returns `true` early when
  `MONGO_DB_USE=false` (`loaders/env/MongoDBModule_EnvLoader.java:100-101`),
  so `WERE_LOADED` alone is `true` with null host/port today and
  `new ServerAddress(null, null)` would blow up context launch.
- Auth gap (lines 61-66): today `MONGO_DB_AUTH=true` with any missing
  `MONGO_DB_AUTH_*` secret silently builds an UNAUTHENTICATED client.
  Change: when `MONGO_DB_AUTH` is true, require all three secrets via
  `secretManager.exist(...)`; if any is absent, log
  `ProcessingResult.error(LogStatus.ERROR, ...)` and return `null` (no
  client). Never fall back to an unauthenticated client. Also treat a
  `null` result from `buildMongoCredential` the same way.
- SSL gap (lines 49-57, 100-145): when `sslEnabled` and
  `buildMongoSSLContext()` returns `null`, today the driver silently uses
  the JVM default trust path. Change: `null` context → error log +
  `mongoClient()` returns `null`. Inside `buildMongoSSLContext`, add
  explicit guards: `TRUST_STORE_PWD`/`KEY_STORE_PWD` secret fetch failure
  or null password → error log and return `null` before `KeyStore.load`
  (today `load(fis, null)` proceeds and only fails indirectly).
- `mongoCollectionFactory` bean (lines 147-150): change the parameter to
  `ObjectProvider<MongoClient>` (or equivalent null-safe injection) so a
  `null` `mongoClient()` bean cannot fail the whole Spring context.
  `MongoCollectionFactory.client` becomes nullable.
- `MongoCollectionFactory` additions:
  - `collectionExistenceCheck` / `getCollection`: null-client guard →
    `getCollection` returns `ProcessingResult.error` ("Mongo client is not
    available.") instead of NPE; `collectionExistenceCheck` returns
    `false` on null client (it already returns `false` on null names).
  - `getCollection` missing-collection branch: `LogStatus.INFO` →
    `LogStatus.WARNING` (line 177-178); success branch →
    `ProcessingResult.successWithoutOutput` to stop per-request INFO
    noise (cheap, included per orchestrator judgment).
  - New `public ProcessingResult<Boolean> checkConnection()`: null client
    → error; otherwise probe `client.listDatabaseNames()` inside
    try/catch → success/`EXCEPTION` result. Used by `$ mongo-status`.
  - New `public boolean isClientAvailable()` → `this.client != null`.

Effect: with MongoDB disabled/failed, the Spring context still launches;
all repository ops return clean `ProcessingResult` errors through the
lazy-resolution path; `$ mongo-status` reports the degraded state.

## 3. Saved-entities reload guard

`execution/SavedEntitiesExecutor.java` `reload(...)` (lines 60-98): add a
precondition BEFORE `ensureWorkloadRegistered`, inside the existing
`synchronized (ENGINE_LOCK)`:

- `SpringRuntimeModule.get()` null or `!isRunning()` →
  `ProcessingResult.error(LogStatus.ERROR, "...spring application context
  is not running...")`.
- Effective mongo availability, NOT `WERE_LOADED` alone: the loader's
  `validate()` returns `true` early when `MONGO_DB_USE=false`
  (`MongoDBModule_EnvLoader.java:100-101`), so `WERE_LOADED == true` with
  all db/collection statics null — the exact case §2 hardens in
  `mongoClient()`. Guard on
  `Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE) &&
  MongoDBModule.WERE_LOADED`; failure → error "MongoDB is not available
  (MONGO_DB_USE=false or configurations not loaded)."
- Residual limitation (declared): with `MONGO_DB_USE=true` but client
  build failed (missing auth secrets / SSL), the statics check passes
  and reload still wipes the cache — the factory bean lives in the
  Spring context and `SpringRuntimeModule.getBean` only lands in
  `status-commands` (wave 3), so a client-availability probe cannot be
  wired in this wave-1 step without reordering. `$ mongo-status`
  exposes the degraded state; the wipe-refetch then produces per-item
  WARNINGs as today. Accepted and documented.

Rationale: `SavedEntitiesReloadTask` wipes the RAM cache then refetches
per id (`SavedEntitiesReloadTask.java:122-133`); with the context stopped
the repository modules are removed by
`SpringRuntimeModule.removeStaleRepositoryModules()`, every refetch
fails, and the cache ends EMPTY with only per-item WARNINGs — silent
wrong-data that `$ spring-start` does not heal.

`purge(...)`: deliberately NOT guarded — it only clears RAM
(`SavedEntityStoreInt.purge()`), needs no DB, and stays useful while
Spring is stopped. Recorded as an orchestrator decision (borderline item
from the sweep); `ls-*` commands are RAM-only and need no guard either.

`tools/QuickEntitiesAccess.java` `fetchRequiredModule` (lines 18-26):
when `ModuleManager.requireModule` fails, additionally log a WARNING
distinguishing "repository module is not registered — the spring
application context may be stopped" from a plain not-found, closing the
null-repo vs not-found observability collapse noted in the sweep.

## 4. `$ spring-restart` — atomic stop+start

`modules/SpringRuntimeModule.java`:

- Refactor the bodies of `stop()` and `start()` into private
  `performStop()` / `performStart(String[] args)` helpers; the public
  methods keep their signatures and `synchronized (lifecycleLock)`
  wrappers. All existing semantics (WARNING on not-running/already-running,
  stale repo cleanup, secret reseed order, launch-args retention) are
  preserved.
- New `public ProcessingResult<Boolean> restart()`:
  `synchronized (lifecycleLock)` → snapshot `this.launchArgs` →
  `performStop()` (tolerate the WARNING not-running case — restart on a
  stopped holder degrades to a start) → on stop failure return error →
  `performStart(snapshotArgs)` (null → empty args, same as `start()`).
  If the relaunch fails the context stays stopped and the error is
  returned honestly. Atomicity comes free: the whole sequence holds the
  same `lifecycleLock` that serializes `start()`/`stop()`
  (concurrency test already proves serialization,
  `SpringRuntimeModuleTest.concurrentStartAndStopTransitionsAreSerialized`).

`commands/lifecycle/SpringRestartCommand.java`: thin adapter identical in
shape to `SpringStopCommand`/`SpringStartCommand` — fetch
`SpringRuntimeModule.get()`, null → ERROR, else `restart()`, escalate
only real failures. Registered in `L1CommandSetter.setSpringCommands`
next to `$ spring-stop`/`$ spring-start`.

`commands/main/L1HelpCommand.java` (lines 43-51): add
`[$ spring-restart]` to the `springCommands` LinkedHashMap — `$ help`
text is hard-coded there and must list the new command.

`removeStaleRepositoryModules()` (`SpringRuntimeModule.java:253-274`)
keeps its explicit four-type removal list; add a short comment noting
the fragile coupling (a new `*_RepositoryInt` type must be added to this
list or its beans survive a context close) — this step already touches
the file, so the comment rides along at zero cost.

## 5. `$ rb-modules` app coverage — overlay command

Chosen design: option (a) — a `replaceCommand("$ rb-modules", ...)` overlay
in infra-plane, NOT core changes and NOT BuilderRegistry key iteration.

Why not (b): `BuilderRegistry.getBuilderKeys()` also contains the three
core HTTP-client builders (`default-http-client`, `custom-http-client`,
`trust-every-one-http-client`, registered by
`ModuleBuilderControllerModule.ensureHttpClientBuildersRegistered`,
core `builders/ModuleBuilderControllerModule.java:536-545`) whose build
products are `HttpClient`s placed via `ModuleManager.set*HttpClient`, not
registry modules — iterating "non-core keys" would mis-place them. It also
cannot express the env-data loaders (`MongoDBModule_EnvLoader` statics)
or the secret reseed, which are not `LxBuildableInt`s.

New command `commands/modules/InfraPlaneBuildModulesCommand.java`
implements `LxNonInteractiveCommandInt`, registered via
`terminal.replaceCommand("$ rb-modules", new InfraPlaneBuildModulesCommand())`
in `L1CommandSetter`. Sequence:

1. Core rebuild delegated verbatim:
   `new io.github.dp3510.core.terminal.available_commands.modules_secrets_management.BuildModulesCommand().processing()`
   — preserves core semantics including the file-logging restart and its
   own success/failure section (the core command returns `void`, so its
   result is observed through its own printed section; acceptable and
   documented).
2. App configuration rebuild via the spring-runtime holder:
   `SpringRuntimeModule.get()` → new public
   `rebuildConfigurationModules()`:
   - `synchronized (lifecycleLock)` (serializes against
     `start()`/`stop()`/`restart()` secret operations).
   - Refresh the two `LxDataLoadControllerInt`s from
     `ModuleManager.getEnvironment()` when the environment instance
     changed (see §6) — env edits must be visible.
   - `l2DataLoadController.loadEnvData()` FIRST: re-runs
     `MongoDBModule_EnvLoader` (full overwrite of the statics,
     `WERE_LOADED` recomputed, `MONGO_DB_USE=false` clears dependents) and
     rebuilds + upserts `InfraPlanePerformanceModule` via its registered
     `InfraPlanePerformanceModuleBuilder`. On failure → return error and
     leave secrets untouched (safer than clearing first).
   - `clearSecrets()` then `reseedSecrets()` then `clearSecrets()` again —
     the same both-layer order as `start()` plus a final clear. Clearing
     first is REQUIRED: `MongoDBSecrets_EnvLoader` and the core env secret
     loaders are fill-if-absent
     (`MongoDBSecrets_EnvLoader.java:32-57` `!secretManager.exist(...)`),
     so without `clearSecrets()` env-edited secret values never
     overwrite. The TRAILING `clearSecrets()` is equally required: the
     boot/`start()` invariant is that the 5 keys are ABSENT at steady
     state (`Main.java:89-94`, `SpringRuntimeModule.start()` lines
     71-79); without it, a later `$ env-edit` + `$ spring-start` (no
     rb-modules) would hit `exist()==true` in the fill-if-absent loaders
     and silently reuse the STALE pre-edit secrets — a regression versus
     today. Verified safe with a live context: no runtime consumer reads
     these secrets (`SslSetterModule.customize` runs at context refresh,
     `MongoDBSetter` beans at creation, `CustomHttpClientBuilder` at
     module build, `VaultServerAdapterModule` only inside remote loads).
     `VAULT_USE` gating is inherited unchanged: env loaders
     skip when Vault is on, `loadRemoteSecrets` (Vault coords env loader →
     `AdditionalSecrets_Loader` / core Vault loaders) fetches remotely;
     `AdditionalSecrets_Loader.putSecrets` overwrites unconditionally
     (`loaders/remote/AdditionalSecrets_Loader.java:62-64`).
   - Reseed-failure aftermath (documented trade-off): if `reseedSecrets()`
     fails after `clearSecrets()` (e.g. Vault unreachable), the store is
     left partially empty until the next reseed — a worse transient state
     than today. The command error must say so and advise recovery
     (re-run `$ rb-modules`, or `$ spring-start` which reseeds).
3. Performance-config cache invalidation (see §7).
4. Print a summary `Output.printSection` and, when
   `springRuntime.isRunning()`, log INFO advising `$ spring-restart` so a
   changed `MongoDBModule` host/port reaches the running context's
   `MongoClient` (the client is bound at bean creation; statics alone do
   not re-point it).

`L1HelpCommand` (lines 43-51): the overlay changes `$ rb-modules`
semantics (core rebuild + infra-plane config rebuild), but core's own
`HelpCommand` text still says "rebuilds core modules" and core is
read-only. Add a row to the `springCommands` group (or a new
"Configuration" group) noting that `$ rb-modules` also rebuilds
infra-plane configuration modules — the only place the correction can
live.

`L2DataLoadController.loadEnvData()` early-returns on MongoDB env failure
before the perf rebuild (lines 39-41) — kept as-is (boot-consistent); the
command reports the failure honestly.

## 6. Environment freshness in SpringRuntimeModule

`ModuleManager.setEnvironmentVariable` REPLACES the `LxEnvironmentInt`
module (`environment.with(key, value)` stored back,
core `ModuleManager.java:291-307`). `SpringRuntimeModule`'s 1-arg
constructor captures the environment once inside its two
`LxDataLoadControllerInt`s — after `$ env-edit`, `start()`/`restart()`/
`rebuildConfigurationModules()` would reseed secrets from the STALE
environment.

Fix: make the two controller fields non-final and add a private
`refreshDataLoadControllersIfNeeded()` invoked under `lifecycleLock` at
the top of `start()`, `restart()`, and `rebuildConfigurationModules()`:

- `LxEnvironmentInt current = ModuleManager.getEnvironment();`
- Refresh only when `current != null && current != this.controllersEnvironment`
  → rebuild `new DataLoadControllerModule(current)` /
  `new L2DataLoadController(current)` and store `controllersEnvironment`.
- The 3-arg test constructor leaves `controllersEnvironment = null`; when
  the environment module is absent (`getEnvironment() == null`, as in
  `ModuleManager.resetForTests()` tests) no refresh happens, so injected
  fakes keep working.

## 7. Performance-module cache invalidation on rebuild

`InfraPlanePerformanceModule` instances are immutable; consumers cache the
resolved instance:

- `Universal_RepositoryImpl.performanceConfig` — instance field, cached
  once (lines 387-398).
- `SavedConfigs`, `SavedServices`, `SavedServiceReports`, `SavedTokens` —
  `private static volatile InfraPlanePerformanceModule performanceConfig`
  cached once each (e.g. `SavedTokens.java:22,31-35`). These statics
  survive `$ spring-stop`/`$ spring-start`, so they MUST be reset on every
  app rebuild.

Add `public static void resetPerformanceConfig()` (sets the field to
`null`) to each of the four `Saved*` classes, and
`public void resetPerformanceConfig()` to `Universal_RepositoryImpl`.
`InfraPlaneBuildModulesCommand` invokes the four static resets always and
the bean reset via `springRuntime.getBean(Universal_RepositoryImpl.class)`
when the context is running (the bean dies with the context anyway).

## 8. New commands and module accessors

- `SpringRuntimeModule.getBean(Class<T>)`: new public accessor —
  null-safe `applicationContext == null || !isActive()` → error/null;
  else `applicationContext.getBean(type)` inside try/catch. Needed by
  `$ mongo-status` (factory bean) and the rb-modules perf-cache reset.
- `$ mongo-status` → `commands/status/MongoStatusCommand.java`
  (`LxNonInteractiveCommandInt`): prints a `Output.printSection` report —
  `MONGO_DB_USE`, `WERE_LOADED`, `MONGO_DB_HOST`, `MONGO_DB_PORT`,
  `MONGO_DB_AUTH` (flag only — never secret values),
  `INFRASTRUCTURE_DATA_BASE_NAME`, per-collection EXISTS/MISSING for the
  four known collections (`SERVICES_`, `CONFIGS_`,
  `SERVICES_REPORTS_`, `TOKENS_COLLECTION_NAME`) via
  `MongoCollectionFactory.collectionExistenceCheck` (each call wrapped so
  a Mongo exception reports ERROR, not a crash), `CLIENT_AVAILABLE` via
  `isClientAvailable()`, and `CONNECTION` via `checkConnection()`.
  Per-collection rows are GATED on client availability: when
  `isClientAvailable()`/`checkConnection()` reports the client down, each
  collection prints `UNKNOWN`/`SKIPPED` — NOT `MISSING` — because
  `collectionExistenceCheck` returns `false` on a null client and plain
  `MISSING` would be indistinguishable from "collections truly absent".
  Factory obtained via `SpringRuntimeModule.get().getBean(
  MongoDBSetter.MongoCollectionFactory.class)`; absent context/factory →
  statics still printed, collection checks reported as skipped.
  Naming decision: `$ mongo-status` (live runtime probe semantics, like
  `$ exe-status`) over `$ mongo-stats`; flagged in Open questions.
- `$ iperf-stats` → `commands/status/InfraPlanePerformanceStatsCommand.java`:
  reports `InfraPlanePerformanceModule` registration state
  (`ModuleManager.getModule(InfraPlanePerformanceModule.class)`),
  `ARE_SET`, and the three knobs (`savedEntitiesIdleTtlMs`,
  `savedEntitiesMaxSize`, `universalBatchSize`). No secrets involved.
- Both registered in `L1CommandSetter` (new `setStatusCommands` group or
  inside `setSpringCommands`-adjacent section — implementer picks the
  smallest diff consistent with the file's grouping style).

## 9. Known limitations (documented, accepted)

- `MongoDBModule` statics are NOT re-read by `$ spring-start`/
  `$ spring-restart` (secrets-only reseed by design). Env-data changes
  require `$ rb-modules` first; connection changes additionally require
  `$ spring-restart` for the running context. Documented in docs steps.
- `L2DataLoadController.loadEnvData` skips the perf rebuild when the
  MongoDB env load fails — kept (boot-consistent).
- `SavedEntitiesExecutor.purge` stays available while Spring is stopped
  (RAM-only operation).
- `rl-*` reload guard is statics-based (`MONGO_DB_USE && WERE_LOADED`);
  a `USE=true`-but-client-build-failed state still passes it (see §3
  residual note — `getBean` lands later).
- Core `BuildModulesCommand` cannot report a typed status through
  `processing()` (returns `void`, swallows exceptions into its own
  printed section — core `BuildModulesCommand.java:18-44`); the overlay
  proceeds to the app rebuild even when the core rebuild failed and
  observes only the printed section. No typed channel exists without
  core changes (out of scope) — documented.
- `MongoDBModule` statics are plain `public static` (non-volatile,
  `modules/MongoDBModule.java:7-26`): after `$ rb-modules` rewrites them
  on the terminal thread, request threads may read stale values
  indefinitely (JMM). Bounded in practice because the documented flow
  ends in `$ spring-restart` (new beans re-read statics per call anyway).
  Documented caveat; making the fields `volatile` is a possible
  follow-up, not planned.
- Untestable-by-unit-test items, declared as documented-limitation /
  manual verification (guarantees-registry vocabulary): a real
  `checkConnection()` probe against live Mongo, the degraded-mode real
  context launch (beans wiring with a null `MongoClient`), the
  `VAULT_USE=true` remote-secret rebuild path, and `$ spring-restart`
  against a real Tomcat drain.
