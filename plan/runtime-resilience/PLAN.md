# runtime-resilience — PLAN

## 1. Header

- Slug: `runtime-resilience`
- Created: 2026-12-19
- Last updated: 2026-12-19
- STATUS: DRAFT

## 2. Goal and outcome

Harden infra-plane runtime resilience: eliminate the silent-failure gaps
found in the post-spring-lifecycle gap sweep (null `COLLECTION` NPEs,
silent unauthenticated Mongo client, context-killing null bean,
cache-wiping `rl-*` while Spring is stopped), and add the missing
operational surface — `$ spring-restart`, `$ mongo-status`,
`$ iperf-stats`, and app-module coverage under `$ rb-modules`. One-sentence
outcome: every config module is observable and rebuildable, Mongo access
self-heals per call, and lifecycle/config operations fail loudly instead
of silently.

## 3. Confirmed scope and non-goals

In scope (user-confirmed 2026-12-19, see STATUS.md):

- Lazy per-call collection resolution in all 4 repositories
  (Configs/Services/ServiceReports/Tokens) using the
  `Universal_RepositoryImpl` factory pattern; fix `Tokens_RepositoryImpl`'s
  `static COLLECTION`.
- Uniform config-module treatment: `MongoDBModule` (env-loader statics)
  and `InfraPlanePerformanceModule` (builder-registered typed module) get
  stats/status commands and rebuild via `$ rb-modules`, with secrets
  auto-fetch honoring `VAULT_USE`.
- `$ spring-restart` — atomic graceful stop+start under the lifecycle
  lock.
- `$ mongo-status` — MongoDBModule state + per-collection
  EXISTS/MISSING probe (name decided: `mongo-status`, see §14).
- Gap fixes: `mongoClient()` null-bean guard (degraded mode, not
  context-fatal), `MONGO_DB_AUTH=true` + missing secrets → loud error,
  `rl-*` guard while Spring stopped / mongo not loaded,
  `getCollection` missing-collection log level, SSL context/password
  null guards in `MongoDBSetter`, `MongoDBModule` statics re-read on
  rebuild (env-data reload in the rb-modules path).
- `$ rb-modules` app coverage via a `replaceCommand` overlay command.
- Tests for all implemented behavior; full documentation sweep.

Non-goals:

- No core-repo (`DP-3510/core`) changes — the overlay composes around
  core's fixed-key `BuildModulesCommand`.
- No new env vars, no new collections, no REST API changes.
- Cosmetic-only items excluded by the user: double-logging in
  `clearSecrets`, `SavedEntitiesReloadTask` internals beyond the guard,
  `Universal_RepositoryImpl.performanceConfig()` exception fallback.
- `pg-*`/`ls-*` guards — purge is RAM-only by design (decision, §14).
- Automatic Spring restart after `$ rb-modules` — warn-only (§14).
- Explicitly deferred gap-sweep items (recorded after completeness
  review — every sweep finding now has a disposition):
  - `Saved* update()` no-op on absent key
    (`SavedTokens.java:124` `if (!tokens.containsKey(id)) return;` and
    siblings) — a newly placed entity is not cached until the next
    reload. Deferred: changing `update` semantics is a behavioral
    contract change to the saved-entity cache, separable from this
    resilience initiative; tracked as follow-up, not silently dropped.
  - Repo-down vs permission-denied indistinguishable in
    `SecurityController` — deferred observability item, out of scope.
  - `EndPointModule` commented-out `*_STATUS_ENDPOINT` constants and
    `Base_Controller` `/infra-plane/status` static-only payload —
    declared cosmetic non-goal; superseded by `$ mongo-status`.
  - `removeStaleRepositoryModules` fragile four-type coupling — NOT
    deferred: a coupling comment is added in `spring-restart` (the step
    already touches `SpringRuntimeModule.java`) at zero cost.

## 4. Current-state constraints (evidence)

- 4 repos cache `factory.getCollection(...).getData()` in ctor → null
  `COLLECTION` → deferred NPE; `Tokens_RepositoryImpl.java:29` static.
  Correct pattern: `Universal_RepositoryImpl.java:51-58,69-70`.
- `MongoDBSetter.mongoClient()` returns `null` when `!WERE_LOADED`
  (`MongoDBSetter.java:38-41`) → `mongoCollectionFactory` autowire fails
  the whole context; `MONGO_DB_AUTH=true` + missing secrets → silent
  unauthenticated client (lines 61-66); SSL null-context/password gaps
  (lines 51-56, 106-108, 122-124); `getCollection` logs missing
  collection at INFO (lines 177-178).
- `MongoDBModule_EnvLoader.validate()` returns `true` when
  `MONGO_DB_USE=false` (`MongoDBModule_EnvLoader.java:100-101`) →
  `WERE_LOADED=true` with null host/port.
- Only TWO config modules exist: `MongoDBModule` (statics,
  `modules/MongoDBModule.java`) populated by `MongoDBModule_EnvLoader`;
  `InfraPlanePerformanceModule` (`modules/InfraPlanePerformanceModule.java`)
  built by `InfraPlanePerformanceModuleBuilder` (registered under
  `"infra-plane-performance"`, `L2DataLoadController.java:22,102-128`).
- Core `$ rb-modules` = `BuildModulesCommand` →
  `ModuleBuilderControllerModule` iterates two FIXED key lists
  (BASIC+ADDITIONAL, core `builders/ModuleBuilderControllerModule.java:55-71`);
  no secrets, no app modules, no extension point. BuilderRegistry also
  holds 3 HTTP-client builders (`default/custom/trust-every-one`,
  lines 536-545) that must NOT be treated as registry modules.
- `L2DataLoadController` (`loaders/L2DataLoadController.java`):
  `loadEnvData` = MongoDBModule_EnvLoader + perf builder/upsert;
  `loadEnvSecrets` = `MongoDBSecrets_EnvLoader` (fill-if-absent,
  VAULT_USE/MONGO_DB_AUTH gated); `loadRemoteSecrets` = Vault coords env
  loader → `AdditionalSecrets_Loader` (overwrites via `put`).
- `SpringRuntimeModule` (`modules/SpringRuntimeModule.java`): owns
  `lifecycleLock`, `stop()`/`start()`/`launchInitial()`,
  `reseedSecrets()` (core env → core remote → L2 env → L2 remote),
  `clearSecrets()` (5 keys), `removeStaleRepositoryModules()`.
  Its two `LxDataLoadControllerInt`s capture the boot-time environment —
  stale after `$ env-edit` because `ModuleManager.setEnvironmentVariable`
  REPLACES the `LxEnvironmentInt` module (core `ModuleManager.java:291-307`).
- `SavedEntitiesReloadTask.java:122-133` wipes the RAM cache then
  refetches; with Spring stopped the repo modules are removed → cache
  ends empty, WARNING-only. `SavedEntitiesExecutor.reload/purge` have no
  Spring/Mongo precondition.
- Perf-config consumers cache the module instance: `Universal_RepositoryImpl.java:52,387-398`
  and `Saved{Configs,Services,ServiceReports,Tokens}.java` static fields.
- Services capture `MongoDBModule` statics into `public final` fields at
  bean construction (`services/*_Service.java:20-26`) used only in
  `hasPermittionForActionInCollection` calls.
- Commands: 18 registrations in `setters/L1CommandSetter.java`; lifecycle
  commands are thin adapters (`commands/lifecycle/Spring{Start,Stop}Command.java`).
- Repo is on branch `dev`; prior initiative `spring-lifecycle-commands`
  landed via PR #15.

## 5. Conventions implementation must follow

- DP-3510 style (pointer rule → canonical style guide): `ProcessingResult<T>`
  everywhere, try/catch→`ProcessingResult.error(LogStatus.EXCEPTION,...)`,
  `// SECTION` comments, one class per command implementing
  `LxNonInteractiveCommandInt`/`LxCommandInt`, kebab-case `$` commands,
  `terminal.placeCommand`/`replaceCommand` registration in
  `L1CommandSetter.processingWithResult` groups, plain `new`, no DI
  annotations beyond existing `@Repository`/`@Service`/`@Configuration`,
  4-space/LF, getters/setters one-liners, no streams/lambdas/var/Optional,
  secrets in `char[]` only (existing `secretManager.use/get` patterns).
- Progress bars: no new long-running loops are introduced; existing bars
  untouched.
- Security invariants: never log secret values; `mongo-status` prints the
  `MONGO_DB_AUTH` flag only; constant-time/Wipe rules already hold in
  `MongoDBSetter` (keep `Arrays.fill` wipes).
- Thread-race safety: all new shared state under `lifecycleLock` or
  existing `ENGINE_LOCK`/class monitors; volatile where cross-thread.
- Tests: JUnit5 + hand-rolled fakes (NO Mockito),
  `ModuleManager.resetForTests()`, close fake contexts — templates:
  `SpringRuntimeModuleTest`, `SpringLifecycleCommandsTest`.
- Public-repo rule: work on `dev` only; merge to `main` after green CI.

## 6. Proposed structure

New files:

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringRestartCommand.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/MongoStatusCommand.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/modules/InfraPlaneBuildModulesCommand.java`

Changed files:

- `repositories/implementations/{Configs,Services,ServiceReports,Tokens}_RepositoryImpl.java` — factory + per-call resolution.
- `services/{Configs,Services,ServiceReports,Tokens}_Service.java` — per-call db/collection names.
- `setters/MongoDBSetter.java` — null-safe factory, auth/SSL guards, log levels, `checkConnection`/`isClientAvailable`.
- `execution/SavedEntitiesExecutor.java` — reload precondition.
- `tools/QuickEntitiesAccess.java` — repo-missing WARNING.
- `modules/SpringRuntimeModule.java` — `restart()`, `performStop/performStart` refactor, `rebuildConfigurationModules()`, env-refresh, `getBean`.
- `tools/saved_entities/Saved{Configs,Services,ServiceReports,Tokens}.java` + `repositories/implementations/Universal_RepositoryImpl.java` — `resetPerformanceConfig()`.
- `setters/L1CommandSetter.java` — register `$ spring-restart`, `$ mongo-status`, `$ iperf-stats`, `replaceCommand("$ rb-modules", ...)`.
- `commands/main/L1HelpCommand.java` — `$ spring-restart`/`$ mongo-status`/`$ iperf-stats` help rows + `$ rb-modules` overlay note (touched by spring-restart, status-commands, rb-modules-app — serialized by depends_on).
- Tests under `src/test/java/io/github/dp3510/infra_plane/{modules,commands,execution,setters,repositories}/` (new files mirroring existing layout).
- Docs per §12 sweep.

Detailed rationale: `sections/design-decisions.md`.

## 7. Ecosystem integration

- Core (read-only usage): `LxDataLoadControllerInt` pair
  (`DataLoadControllerModule` + `L2DataLoadController`),
  `BuilderRegistry`/`ModuleBuilderControllerModule` semantics,
  `BuildModulesCommand` delegation, `ModuleManager.getEnvironment()`
  freshness, `LxSecretStoreInt` fill-if-absent + `VAULT_USE` gating.
  No core changes required.
- infra-plane-integration-sdk: not affected (no API surface change).
- Sibling services (quant-research-engine etc.): consume infra-plane
  REST only; degraded-mongo mode changes failure mode from context-fatal
  to per-request errors — downstream sees HTTP errors instead of a dead
  service; documented in docs sweep.
- Cross-repo effects: none; all changes inside infra-plane.

## 8. Data contracts

- No remote-config or remote-report changes. `MongoDBModule` statics
  remain the data contract for mongo coordinates; `MongoDBModule_EnvLoader`
  already overwrites them fully on `loadEnvData()` (including the
  `MONGO_DB_USE=false` clear path) — rebuild reuses it unchanged.
- Secrets contract unchanged: `MONGO_DB_AUTH_{DATA_BASE,USER,PWD}`,
  `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `ADDITIONAL_VAULT_SECRET_{PATH,TOKEN}`;
  `clearSecrets()` → fill-if-absent loaders → `clearSecrets()` again +
  `VAULT_USE` skip convention give correct env-edit semantics on rebuild
  (trailing clear preserves the secrets-absent steady state).
- `InfraPlanePerformanceModule` remains immutable; rebuild replaces the
  registered instance and consumers are cache-invalidated (§design §7).

## 9. Deployment plan

Not relevant — no image/Dockerfile changes; `docker/**` touched only if
docs comments about mongo failure behavior are stale (docs step decides).

## 10. Control and operational surface

- `$ spring-restart` — atomic graceful stop+start (same lock, args
  preserved, secrets reseeded).
- `$ mongo-status` — `MONGO_DB_USE`, `WERE_LOADED`, host/port, auth flag,
  db name, per-collection status, client availability, connection probe.
  Per-collection rows print `EXISTS`/`MISSING` only when the client is
  available; when the client is down they print `UNKNOWN`/`SKIPPED` so
  "mongo down" is never misread as "collections absent".
- `$ iperf-stats` — `InfraPlanePerformanceModule` registration,
  `ARE_SET`, three knobs.
- `$ rb-modules` (overlaid) — core rebuild + app env-data rebuild +
  secrets clear→reseed→clear (steady-state secrets-absent invariant
  preserved; failure after clear leaves a partially-empty store with an
  honest error advising re-run) + perf-cache invalidation +
  spring-restart advisory when running.
- `$ help` (`L1HelpCommand`) — gains `$ spring-restart`, `$ mongo-status`,
  `$ iperf-stats`, and a note that `$ rb-modules` also rebuilds
  infra-plane config modules.
- `$ rl-*` — now refuses with a clear error while Spring is stopped,
  mongo is not loaded, or mongo is effectively unavailable
  (`MONGO_DB_USE=false` with `WERE_LOADED=true`, or client not built) —
  previously wiped caches silently.
- Logs: mongo degraded mode, auth-required-but-secrets-missing, SSL
  context failure, collection-missing WARNING, repo-missing WARNING in
  `QuickEntitiesAccess`.

## 11. Step decomposition

See `sections/step-decomposition.md` for wave rationale. Steps:

### Step repos-lazy-collections — lazy per-call collection resolution
- id: repos-lazy-collections
- stage: implementation
- title: Store factory and resolve collections per call in 4 repos + per-call names in 4 services
- goal: eliminate null-COLLECTION NPE class and stale static capture
- depends_on: []
- touches: [repositories/implementations/*_RepositoryImpl.java (4 named), services/*_Service.java (4 named)]
- inputs: [sections/design-decisions.md §1, Universal_RepositoryImpl.java]
- outputs: [4 refactored repositories, 4 refactored services]
- acceptance:
  - No `COLLECTION` field or `static` collection remains; every repo op resolves via `FACTORY.getCollection` per call with `getSuccess()` guard.
  - Services read `MongoDBModule` names per call; no `public final` captured fields remain.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: one module boundary (repositories+services pair)

### Step mongo-setter-hardening — MongoDBSetter guards and factory probes
- id: mongo-setter-hardening
- stage: implementation
- title: Null-safe factory bean, loud auth/SSL failures, log levels, connectivity probe
- goal: mongo unavailability degrades to clean errors instead of context failure or silent wrong-auth
- depends_on: []
- touches: [setters/MongoDBSetter.java]
- inputs: [sections/design-decisions.md §2, setters/MongoDBSetter.java, loaders/env/MongoDBModule_EnvLoader.java]
- outputs: [hardended MongoDBSetter + MongoCollectionFactory]
- acceptance:
  - `mongoClient()` returns null (never throws) when `!WERE_LOADED`, `!MONGO_DB_USE`, auth secrets missing, or SSL context/password fails — each with an ERROR log.
  - `mongoCollectionFactory` builds with absent client; `getCollection`/`collectionExistenceCheck`/`checkConnection`/`isClientAvailable` null-safe.
  - Missing collection logs WARNING; per-request success no longer INFO-logs.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: one class

### Step saved-entities-guards — reload precondition + access logging
- id: saved-entities-guards
- stage: implementation
- title: Guard SavedEntitiesExecutor.reload and clarify QuickEntitiesAccess misses
- goal: stop silent cache wipe when Spring is stopped or mongo unloaded
- depends_on: []
- touches: [execution/SavedEntitiesExecutor.java, tools/QuickEntitiesAccess.java]
- inputs: [sections/design-decisions.md §3, execution/SavedEntitiesExecutor.java, execution/SavedEntitiesReloadTask.java, loaders/env/MongoDBModule_EnvLoader.java:94-139]
- outputs: [guarded reload(), WARNING on missing repo module]
- acceptance:
  - `reload()` returns ERROR before workload registration when `SpringRuntimeModule.get()` is null/not running OR mongo is effectively unavailable — guard checks `Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE) && MongoDBModule.WERE_LOADED` (NOT `WERE_LOADED` alone: `MongoDBModule_EnvLoader.validate()` returns true with `MONGO_DB_USE=false`, leaving `WERE_LOADED=true` and null statics); `purge()` unchanged. Declared residual: USE=true-but-client-build-failed still passes the statics guard (factory bean unreachable until `getBean` lands in wave 3) — documented limitation.
  - `fetchRequiredModule` logs a distinct WARNING when the repo module is absent.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: two small classes, one concern

### Step spring-restart — atomic restart command
- id: spring-restart
- stage: implementation
- title: SpringRuntimeModule.restart() + $ spring-restart command + registration
- goal: atomic graceful stop+start under lifecycleLock with args preserved
- depends_on: []
- touches: [modules/SpringRuntimeModule.java, commands/lifecycle/SpringRestartCommand.java, commands/main/L1HelpCommand.java, setters/L1CommandSetter.java]
- inputs: [sections/design-decisions.md §4, modules/SpringRuntimeModule.java]
- outputs: [restart(), SpringRestartCommand, "$ spring-restart" registered, L1HelpCommand springCommands entry]
- acceptance:
  - `restart()` on a running holder closes the old context, reseeds secrets in boot order, relaunches with the original args, all under `lifecycleLock`; on a stopped holder it behaves as `start()`.
  - Stop failure aborts before relaunch; launch failure leaves stopped state with honest error.
  - Command is a thin adapter; `L1CommandSetter` registers `$ spring-restart`; `L1HelpCommand` `springCommands` group lists `[$ spring-restart]`; `removeStaleRepositoryModules` gains the fragile-coupling comment (design §4).
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: one module + one command

### Step status-commands — $ mongo-status and $ iperf-stats
- id: status-commands
- stage: implementation
- title: Mongo status probe command, performance stats command, getBean accessor
- goal: observability surface for both config modules
- depends_on: [mongo-setter-hardening, spring-restart]
- touches: [modules/SpringRuntimeModule.java, commands/status/MongoStatusCommand.java, commands/status/InfraPlanePerformanceStatsCommand.java, commands/main/L1HelpCommand.java, setters/L1CommandSetter.java]
- inputs: [sections/design-decisions.md §8, setters/MongoDBSetter.java (post-hardening), commands/entities/list/* for Output style]
- outputs: [MongoStatusCommand, InfraPlanePerformanceStatsCommand, SpringRuntimeModule.getBean, registrations, L1HelpCommand status entries]
- acceptance:
  - `$ mongo-status` prints module statics always; per-collection status prints EXISTS/MISSING only when the client is available and UNKNOWN/SKIPPED when it is not (client-down must never read as collection-missing); `checkConnection` only when factory bean available; never prints secret values.
  - `$ iperf-stats` prints registration/ARE_SET/three knobs.
  - Both registered in `L1CommandSetter`; `L1HelpCommand` lists both new commands (new group or rows per file's grouping style); commands never throw from `processing()`.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: two commands + one accessor

### Step rb-modules-app — $ rb-modules app overlay
- id: rb-modules-app
- stage: implementation
- title: Overlay $ rb-modules with core delegation + app env-data/secrets rebuild + cache invalidation
- goal: app config modules rebuildable via $ rb-modules with env edits taking effect
- depends_on: [status-commands, repos-lazy-collections]
- touches: [commands/modules/InfraPlaneBuildModulesCommand.java, modules/SpringRuntimeModule.java, commands/main/L1HelpCommand.java, setters/L1CommandSetter.java, repositories/implementations/Universal_RepositoryImpl.java, tools/saved_entities/SavedConfigs.java, tools/saved_entities/SavedServices.java, tools/saved_entities/SavedServiceReports.java, tools/saved_entities/SavedTokens.java]
- inputs: [sections/design-decisions.md §5-§7, loaders/L2DataLoadController.java, core BuildModulesCommand/ModuleBuilderControllerModule]
- outputs: [InfraPlaneBuildModulesCommand, SpringRuntimeModule.rebuildConfigurationModules + env-refresh, 5 resetPerformanceConfig methods, replaceCommand registration, L1HelpCommand rb-modules note]
- acceptance:
  - `$ rb-modules` runs core rebuild (delegated `BuildModulesCommand.processing()`), then `l2DataLoadController.loadEnvData()` (fresh environment), then `clearSecrets()` → both-layer `reseedSecrets()` → `clearSecrets()` again (trailing clear preserves the secrets-absent steady-state invariant and prevents fill-if-absent staleness on a later `$ spring-start`; verified no runtime secret consumer exists).
  - Secret loaders see cleared stores so env-edited values overwrite (fill-if-absent defeated); `VAULT_USE` gating unchanged.
  - Reseed failure after clear leaves a partially-empty store — the command error states this and advises re-running `$ rb-modules` or `$ spring-start`.
  - `InfraPlanePerformanceModule` rebuilt and all 5 consumer caches invalidated.
  - Failed `loadEnvData` aborts before secret clearing; running context gets spring-restart advisory.
  - `L1HelpCommand` gains a note that `$ rb-modules` also rebuilds infra-plane config modules (core's help text is read-only).
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean compile` passes.
- size: one command + one module method + cache resets

### Step tests-runtime-hardening — tests for repos, setter, executor guards
- id: tests-runtime-hardening
- stage: tests
- title: Unit tests for lazy resolution, mongo setter/factory guards, reload precondition
- goal: cover all new failure/edge branches per pipeline test invariant
- depends_on: [repos-lazy-collections, mongo-setter-hardening, saved-entities-guards]
- touches: [src/test/java/io/github/dp3510/infra_plane/repositories/, src/test/java/io/github/dp3510/infra_plane/setters/, src/test/java/io/github/dp3510/infra_plane/execution/, src/test/java/io/github/dp3510/infra_plane/tools/]
- inputs: [existing test templates, sections/design-decisions.md]
- outputs: [new JUnit test classes]
- acceptance:
  - Repo ops with null-client/unavailable factory return error results, never throw; Tokens COLLECTION non-static verified behaviorally.
  - Self-heal case (headline property): mutate `MongoDBModule` statics (or swap the resolved collection via a non-final `MongoCollectionFactory` fake — class is non-final, ctor accepts null client) between two calls and assert the second call resolves the new name.
  - `mongoClient()` null paths (not loaded, USE=false, auth secrets missing, SSL pwd missing) + factory `checkConnection`/`isClientAvailable`/`getCollection` null-safety covered.
  - `SavedEntitiesExecutor.reload` rejects when spring stopped / mongo effectively unavailable (`WERE_LOADED=false`, AND `MONGO_DB_USE=false` even though `WERE_LOADED=true`) before registering workloads; purge unaffected.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` passes.
- size: one test concern group

### Step tests-commands — tests for restart, status, rebuild commands
- id: tests-commands
- stage: tests
- title: Unit tests for $ spring-restart, $ mongo-status, $ iperf-stats, $ rb-modules overlay, env-refresh, perf-cache reset
- goal: cover command adapters, restart atomicity/args, rebuild ordering, env freshness
- depends_on: [spring-restart, status-commands, rb-modules-app, tests-runtime-hardening]
- touches: [src/test/java/io/github/dp3510/infra_plane/modules/, src/test/java/io/github/dp3510/infra_plane/commands/]
- inputs: [SpringRuntimeModuleTest/SpringLifecycleCommandsTest templates, RecordingDataLoadController fake pattern]
- outputs: [new/extended JUnit test classes]
- acceptance:
  - restart: running→old context closed+new launched with same args+secret reseed order; stopped→start semantics; stop-failure aborts; serialized under lock (extend concurrency test).
  - env-refresh: env module replaced → controllers rebuilt; env absent → injected fakes preserved.
  - rebuild: call order envData→clear→core env/remote→l2 env/remote→clear secrets via recording fakes (assert the TRAILING clearSecrets too); reseed-failure path asserts honest error + recovery advice; perf caches reset asserted.
  - commands: null-holder no-throw; happy paths; mongo-status with/without factory AND client-down case asserting collections print UNKNOWN/SKIPPED (not MISSING).
  - help: `L1HelpCommand.fetchCommandText()` contains `$ spring-restart`, `$ mongo-status`, `$ iperf-stats`, and the `$ rb-modules` overlay note.
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` passes.
- size: one test concern group

### Step docs-registry — command registry, counts, guarantees, known-issues
- id: docs-registry
- stage: docs
- title: Update command registry/count pages, terminal command list, guarantees registry, known-issues, changelog
- goal: registry-level docs match landed commands and guarantees
- depends_on: [tests-commands]
- touches: [docs/operations/terminal.md, docs/reference/conventions/command-naming.md, docs/testing/guarantees-registry.md, docs/operations/known-issues.md, docs/2.0.0/known-issues.md, docs/service/README.md, docs/service/secrets-management.md, docs/service/saved-entities.md, docs/service/module-security.md, docs/api/components/mongo-collection-factory.md, docs/api/components/performance-module.md, docs/api/components/universal-repository.md, docs/api/interfaces/repositories.md, docs/api/interfaces/services.md, docs/architecture/module-orientation.md, docs/2.0.0/arguments/mongodb/MONGO_DB_USE.md, docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_DATA_BASE.md, docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_USER.md, docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_PWD.md, docs/operations/README.md, docs/guides/configuration.md, docs/reference/configuration/README.md, docs/README.md, README.md, CHANGELOG.md]
- inputs: [sections/verification.md docs scope, landed code]
- outputs: [updated registry docs with Last verified footers]
- acceptance:
  - `docs/operations/known-issues.md` AND `docs/2.0.0/known-issues.md` — resolved entries MUST be deleted or rewritten in BOTH files: "`$ rb-modules` does not cover the infra-plane performance module" (RESOLVED by the overlay), "`MONGO_DB_USE=false` is not a run mode" (degraded mode instead of context-fatal), "Static MongoDB configuration holder" + "Spring restart reseeds secrets but not configuration" (env-refresh makes "env snapshot is immutable / env-sourced secrets identical" FALSE — `$ env-edit` + `$ spring-start`/`$ rb-modules` now honor edited env; runtime mongo config changes possible via `$ rb-modules` + `$ spring-restart` with the running-client caveat).
  - `docs/operations/terminal.md`: registration count updated to **21 infra-plane registrations + 1 `$ rb-modules` replaceCommand overlay** (state the counting convention explicitly); update the `$ rb-modules` limitation section (~lines 220-231) and quick-reference block (~lines 240-250).
  - `docs/testing/guarantees-registry.md`: rewrite the "exactly 18 infra-plane registrations" row; add guarantee rows for lazy per-call resolution, reload precondition (incl. `MONGO_DB_USE=false`), degraded mongo mode, restart atomicity, rebuild ordering (envData→clear→secrets→clear); declare the untestable items (real-Mongo probe, degraded launch, Vault path, Tomcat drain) as `documented-limitation`/manual-verification rows.
  - `docs/reference/conventions/command-naming.md`: "17 `placeCommand`" → 20 placeCommand + 2 replaceCommand (`$ help`, `$ rb-modules`); place `mongo-status`/`iperf-stats` per the final naming decision (PLAN §14).
  - `docs/service/saved-entities.md`: "17 `placeCommand`" count + document the rl-* reload precondition.
  - `docs/service/secrets-management.md`: document the new `$ rb-modules` clear→reseed→clear path (different order than the post-launch wipe it describes, ~lines 46,51,107,123-127).
  - `docs/service/module-security.md`, `docs/api/interfaces/{repositories,services}.md`, `docs/api/components/universal-repository.md`: document lazy per-call resolution and removal of the 4 services' public `dataBaseName`/`collectionName` fields.
  - `docs/api/components/mongo-collection-factory.md`: new `checkConnection`/`isClientAvailable`, null-client semantics, WARNING/INFO log-level changes.
  - `docs/api/components/performance-module.md` + `docs/architecture/module-orientation.md`: fix "not reachable via core's `$ rb-modules`" claims — now reachable via the infra-plane overlay.
  - `docs/2.0.0/arguments/mongodb/MONGO_DB_USE.md` + `docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_*.md` + `docs/guides/getting-started.md` + `docs/2.0.0/getting-started.md`: fix "cannot start without MongoClient"/"not a supported run mode"/"secrets optional" claims (with `MONGO_DB_AUTH=true` the three secrets are now REQUIRED).
  - `docs/operations/README.md`, `docs/guides/configuration.md`, `docs/reference/configuration/README.md`, `docs/README.md`, root `README.md` (command-surface enumeration ~lines 38-41), `CHANGELOG.md` Unreleased section.
  - Every new/changed command and guarantee documented; counts consistent.
  - `bash tools/docs/check-docs.sh` passes.
- size: one docs concern

### Step docs-narrative — architecture, service, guides, env/docker notes, stale-claim sweep
- id: docs-narrative
- stage: docs
- title: Narrative docs + full-repo stale-claim sweep for resilience behavior
- goal: all docs describe actual landed behavior (docs-sync invariant)
- depends_on: [docs-registry]
- touches: [docs/architecture/*, docs/service/*, docs/guides/*, docs/2.0.0/**, docs/api/**, docs/development/**, docs/reference/**, docs/operations/examples/, expl/environment/*, docker/** (comments only if stale)]
- inputs: [sections/verification.md docs scope, landed code]
- outputs: [updated narrative docs; verified-clean pages untouched]
- acceptance:
  - Boot-sequence/rebuild/lifecycle narratives reflect `$ rb-modules` overlay, `$ spring-restart`, degraded mongo mode, rl-* precondition (incl. `MONGO_DB_USE=false`), lazy resolution, statics-not-reread-on-start limitation, per-call `getCollection` round-trip cost, and non-volatile `MongoDBModule` statics caveat.
  - No claim about unlanded behavior; footers updated on touched pages; spot-verify directory-glob pages rather than assuming clean.
  - `bash tools/docs/check-docs.sh` passes.
- size: one docs concern

## 12. Verification plan

```bash
# from repo root, after core install (ci.yml:65)
mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install -DskipTests
mvn -B -ntp -f ./infra-plane/pom.xml clean verify        # compile+tests+jcstress (ci.yml:68)
bash tools/docs/check-docs.sh                            # docs gate (ci.yml:102)
```

Per-step acceptance also requires `mvn -B -ntp -f ./infra-plane/pom.xml
clean compile` for implementation steps. Full details and docs sweep
scope: `sections/verification.md`.

## 13. Publication plan

- Purpose branch: `dev` (repo is public GPLv2; dev-first rule). Work
  continues on the current `dev` checkout — no new branch needed unless
  the orchestrator prefers one.
- Commit split (each its own commit, capitalized sentence ending with a
  period, implementation order):
  1. `Added lazy per-call collection resolution to saved entity repositories.` (repos+services)
  2. `Hardened mongo client construction against missing configuration and secrets.` (setter)
  3. `Guarded saved entities reload while spring runtime is stopped.` (executor+access)
  4. `Added spring restart command with atomic lifecycle transition.` (restart)
  5. `Added mongo status and infra-plane performance stats commands.` (status commands)
  6. `Extended modules rebuild command to infra-plane configuration modules.` (rb-modules)
  7. `Added runtime resilience tests.` (tests)
  8. `Updated docs for runtime resilience commands and behaviors.` (docs)
- Push `dev` → wait for green GitHub CI → open PR → merge to `main`
  ONLY on the user's explicit request (standing instruction).

## 14. Open questions (not blocking)

1. `$ mongo-status` vs `$ mongo-stats`: decided `mongo-status` (live
   probe semantics, `$ exe-status` precedent); core's module-state
   commands mostly use `-stats` (`$ vlt-stats`). Veto welcome.
2. `$ iperf-stats` naming for `InfraPlanePerformanceModule` — chosen to
   avoid clashing with core `$ prf-stats`; alternatives
   `$ perf-config-stats`.
3. `pg-*` left unguarded (RAM-only) — confirm acceptable vs user's
   literal "rl-*/pg-* guard" phrasing.
4. `$ rb-modules` does not auto-restart Spring when mongo connection
   config changed — warn-only; auto-restart could be a follow-up.
5. Degraded mongo mode means the context launches with mongo down —
   downstream REST calls fail per-request; confirm preferred over
   keeping the boot-blocker.
6. Accepted API-compat decision (completeness review finding 9): the 4
   services lose `public final dataBaseName/collectionName` fields —
   verified no in-repo consumers (controllers take names as
   `@RequestParam`), no repo tests reference them, siblings consume
   REST only; no japicmp baseline exists so review is the only gate.
7. Deferred sweep items (see §3): `Saved* update()` no-op on absent
   key, repo-down-vs-denied indistinguishability — both recorded as
   explicit follow-ups, not silently dropped.
