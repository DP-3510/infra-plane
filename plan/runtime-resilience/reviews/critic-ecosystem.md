# Critic verdict — ecosystem/design correctness

- Lens: ecosystem/design correctness — plan claims verified against actual
  code in `infra-plane` (target repo, branch `dev`) and read-only
  `/home/main/Projects/Repositories/own/sdks/core`.
- Reviewed: `plan/runtime-resilience/PLAN.md` + `sections/*.md` +
  `research/*.md`, STATUS.md dated 2026-12-19 (STATUS: DRAFT).
- Verdict: **CHANGES**

## Findings (ordered by severity)

### F1 — REQUIRED: `$ rb-modules` reseed leaves secrets populated, breaking the cleared-at-steady-state invariant and creating a fill-if-absent staleness regression

Plan location: `sections/design-decisions.md` §5 step 2
(`clearSecrets()` then `reseedSecrets()` inside
`rebuildConfigurationModules()`); PLAN.md §8 secrets contract; step
`rb-modules-app` acceptance.

Evidence:

- Boot invariant: secrets exist only transiently for context construction.
  `Main.java:89-94` calls `launchInitial(args)` then
  `springRuntimeModule.clearSecrets()`; `SpringRuntimeModule.start()`
  (`modules/SpringRuntimeModule.java:71-79`) does
  `reseedSecrets()` → `launch()` → `clearSecrets()`. Steady state = the 5
  keys (`MONGO_DB_AUTH_{DATA_BASE,USER,PWD}`, `KEY_STORE_PWD`,
  `TRUST_STORE_PWD`) are ABSENT from the secret store
  (`SpringRuntimeModule.java:178-183`).
- The plan's rebuild path ends with `reseedSecrets()` and never clears
  again → after any `$ rb-modules`, all 5 secrets remain in the store.
- Consequence (staleness): secret env loaders are fill-if-absent —
  `MongoDBSecrets_EnvLoader.tryToLoad` guards every put with
  `!secretManager.exist(...)` (`loaders/env/MongoDBSecrets_EnvLoader.java:32-57`);
  core `NetworkSecretsEnvLoaderModule` does the same for
  `KEY_STORE_PWD`/`TRUST_STORE_PWD`
  (core `loaders/env/secrets/NetworkSecretsEnvLoaderModule.java:47-60`).
  Sequence: `$ rb-modules` (secrets now populated) → `$ env-edit
  MONGO_DB_AUTH_PWD <new>` → `$ spring-start` (no rb-modules). `start()`
  calls `reseedSecrets()` (`SpringRuntimeModule.java:71`), the env
  loaders see `exist()==true` and skip, and `mongoClient()` builds with
  the OLD password — a silent-wrong-credential regression versus today,
  where boot cleared the secrets so `spring-start` always reseeds fresh.
- The plan's own goal is env-edit freshness; this hole contradicts it.

Correction required: in `rebuildConfigurationModules()`, after
`reseedSecrets()` succeeds, call `clearSecrets()` again — mirroring the
`start()`/boot pattern (secrets are needed only at context build time;
verified no runtime consumer reads them: `SslSetterModule.customize` is a
`WebServerFactoryCustomizer` invoked during context refresh,
core `setters/SslSetterModule.java:19`; `MongoDBSetter` beans at creation;
`CustomHttpClientBuilder` at module build; `VaultServerAdapterModule` only
inside `NetworkSecretsLoaderModule.execute` during remote loads). This is
safe even with a live context and restores the invariant for both the
running and stopped cases.

### F2 — OBSERVATION (non-blocking): per-call `getCollection` costs two Mongo round-trips per repository op

`MongoCollectionFactory.getCollection` → `collectionExistenceCheck` does
`listDatabaseNames()` + `listCollectionNames()` per call
(`setters/MongoDBSetter.java:160-179`). The lazy refactor moves the 4
named repos from resolve-once to resolve-per-call, so every REST
repository op now pays 2 extra round-trips. `Universal_RepositoryImpl`
already pays this per call (`Universal_RepositoryImpl.java:69` etc.), so
it is the established in-repo pattern and the self-healing property
requires it — accept, but the docs step should state the cost. No plan
change required.

### F3 — OBSERVATION (non-blocking): `MongoDBModule` statics are non-volatile; per-call reads have no happens-before edge

`modules/MongoDBModule.java:7-26` fields are plain `public static`. After
`$ rb-modules` rewrites them on the terminal thread, request threads may
read stale values indefinitely (JMM). Bounded in practice because the
documented flow ends in `$ spring-restart` (new beans, and statics are
re-read per call anyway), but consider documenting the caveat or making
the fields `volatile` in the docs step. No plan change required.

### F4 — OBSERVATION (non-blocking): core rebuild failure is unobservable to the overlay

`BuildModulesCommand.processing()` returns `void` and swallows all
exceptions into its own printed section
(core `terminal/available_commands/modules_secrets_management/BuildModulesCommand.java:18-44`).
The overlay will proceed to `loadEnvData`/secret reseed even when the
core rebuild failed. The plan already documents this (§5 step 1, §9);
confirmed there is no typed channel to do better without core changes
(out of scope). Accept as documented.

## Verified-correct claims (evidence)

1. **Lazy resolution is equivalent-safe for all 4 repos.** Every
   `COLLECTION` use is inside a method body — no field initializers,
   lambdas, or cross-method atomicity requirements:
   `Configs_RepositoryImpl.java:23,30,44,62,93,104,125,136,155,158`;
   `Services_RepositoryImpl.java:25,32,46,64,223,305,324`;
   `ServiceReports_RepositoryImpl.java:24,30,44,62,93,104,125,136,153,156`;
   `Tokens_RepositoryImpl.java:29` (`private static`, confirmed stale-
   across-context defect). Each method resolves once into a local —
   identical semantics to the cached handle (Mongo ops were never atomic
   anyway). Named repos use fixed `MongoDBModule` statics
   (`INFRASTRUCTURE_DATA_BASE_NAME` + per-collection `*_COLLECTION_NAME`),
   so a no-arg `collection()` helper reading statics is correct;
   `Universal_RepositoryImpl` pattern verified at lines 51, 55-59, 69-70,
   387-398.
2. **Service `public final` fields are only used in permission checks.**
   `Tokens_Service.java:20-21` etc.; all uses are
   `SecurityController.hasPermittionForActionInCollection(...)` args
   (verified across all 4 services; `Universal_Service` takes them as
   parameters). No controller/other consumer reads them (grep over
   `controllers/`, `tools/`, `execution/` — clean). Per-call static reads
   are safe; null statics fail closed through
   `ValidateAction.serviceToCollection` null guards
   (`security/ValidateAction.java:23-29`).
3. **mongoClient degraded mode.** Only `MongoDBSetter` declares
   `@Bean`/`@Configuration` in infra-plane (`setters/MongoDBSetter.java:32,35,147`);
   the only other core `@Configuration` is `SslSetterModule` (no
   MongoClient). `mongoCollectionFactory(MongoClient client)`
   (line 148) is the sole MongoClient injection point — switching it to
   `ObjectProvider<MongoClient>` is the correct null-safe fix: a `@Bean`
   returning null registers a `NullBean`, the provider resolves it to
   `null` via `getIfAvailable()` without failing the context. The
   `mongoClient()` gap is real: `MongoDBModule_EnvLoader.validate()`
   returns `true` early when `MONGO_DB_USE=false`
   (`loaders/env/MongoDBModule_EnvLoader.java:100-101`), leaving
   `WERE_LOADED=true` with null host/port → `new ServerAddress(null,
   null)`/unboxing NPE at `MongoDBSetter.java:46-48`.
4. **`$ rb-modules` overlay is feasible.** `terminal.replaceCommand` is
   update-only but `$ rb-modules` is placed by core
   `CommandSetterModule.java:137` before L1 setters run, so the overlay
   replaces a live entry (`TerminalModule.java:163-186`). Core
   `BuildModulesCommand` implements `LxNonInteractiveCommandInt`
   (`interfaces/commands/LxNonInteractiveCommandInt.java`) with void
   `processing()` — delegable as plan describes. BuilderRegistry does
   hold the 3 HTTP-client builders
   (`ModuleBuilderControllerModule.java:51-53,536-545`), confirming
   option (b) would misfire; the fixed key lists are at lines 55-71.
5. **Env freshness.** `ModuleManager.setEnvironmentVariable` calls
   `environment.with(key,value)` (contract: returns a NEW instance,
   `LxEnvironmentInt.java:177-188`) and `storeModule`s it
   (`ModuleManager.java:290-313`), so the captured-environment staleness
   is real and the identity-check refresh
   (`current != controllersEnvironment` → rebuild
   `DataLoadControllerModule`/`L2DataLoadController`, ctor signatures
   verified at `DataLoadControllerModule.java:21-25` and
   `L2DataLoadController.java:29-33`) is correct and necessary.
6. **Secret-clear-then-reseed ordering is required and sufficient.**
   Fill-if-absent loaders confirmed for the 5 cleared keys; vault
   coordinate loaders (`AdditionalVaultSecrets_EnvLoader`,
   `VaultSecretsEnvLoaderModule`) use unconditional `put`, so env-edit
   freshness for coords survives without clearing. `VAULT_USE` /
   `MONGO_DB_AUTH` gating verified
   (`MongoDBSecrets_EnvLoader.java:88-97`,
   `AdditionalVaultSecrets_EnvLoader.java:44-51`,
   `AdditionalSecrets_Loader.java:71-77`). The transient cleared window
   is inside one `lifecycleLock`-serialized terminal command and no
   runtime secret consumer exists (see F1) — no live-context hazard.
7. **`$ spring-restart` launchArgs.** `stop()` nulls `launchArgs`
   (`SpringRuntimeModule.java:145`) — the plan's snapshot-BEFORE-
   `performStop()` ordering is required and correctly specified;
   `launch()` re-stores args (line 238). `stop()` returns
   WARNING-success when not running (lines 147-148), matching the
   degrade-to-start design. Lock reuse of `lifecycleLock` is correct —
   it already serializes `start()`/`stop()`/`launchInitial()`.
8. **rl-* guard.** `SavedEntitiesExecutor.reload/purge` signatures
   verified (`SavedEntitiesExecutor.java:60,101`); guard placement before
   `ensureWorkloadRegistered` (line 77) inside `synchronized
   (ENGINE_LOCK)` is correct. `purge()` is RAM-only —
   `SavedEntityStoreInt.purge()` = count+wipe cache
   (`SavedEntityStoreInt.java:41-44`,
   `SavedEntitiesPurgeTask.java:15-16`), so leaving it unguarded is
   sound. The wipe-then-refetch hazard is real
   (`SavedEntitiesReloadTask.java:122` `store.wipe()`); refetch goes
   through `QuickEntitiesAccess` → removed repo module → null →
   unresolved items.
9. **Command feasibility.** `MongoDBModule` statics are public-readable;
   `collectionExistenceCheck` exists (`MongoDBSetter.java:160`);
   `checkConnection` via `client.listDatabaseNames()` is feasible;
   `InfraPlanePerformanceModule` exposes `ARE_SET` + the three knobs
   (`InfraPlanePerformanceModule.java:39-43,95-104`) and
   `ModuleManager.getModule` typed lookup is the established pattern.
   `SpringRuntimeModule.getBean` is additive and needed by both
   `status-commands` and `rb-modules-app` (depends_on ordering covers it).
10. **No missed consumers.** Full `MongoDBModule.*` consumer inventory:
    loaders, `MongoDBSetter`, 5 repo impls, 4 services — all covered by
    the plan. `MongoCollectionFactory` consumers = exactly the 5 repos.
    `Saved*StoreAdapter`s reach repos only via `QuickEntitiesAccess`.
    Public API signatures (`reload`, `purge`, repo interfaces, service
    methods) are unchanged — no downstream breakage.

## Open questions / unverified assumptions

- Spring `NullBean` → `ObjectProvider.getIfAvailable()` returning `null`
  is asserted from documented Spring semantics, not executed; the test
  step (`tests-runtime-hardening`) should include a fake/null-client
  factory case, which covers the infra-plane side regardless.
- F1's correction assumes `clearSecrets()` post-reseed is acceptable to
  the user; it matches the existing boot/`start()` invariant exactly, so
  risk is minimal.

## Required before approval

Apply F1 to `sections/design-decisions.md` §5 (and PLAN.md §8/step
`rb-modules-app` acceptance): append `clearSecrets()` after successful
`reseedSecrets()` in `rebuildConfigurationModules()`, with a one-line
rationale (secrets are build-time-only; preserves the
cleared-at-steady-state invariant and prevents fill-if-absent staleness
on a later `$ spring-start`).
