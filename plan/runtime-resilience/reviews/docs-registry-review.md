# Review — docs-registry (runtime-resilience)

- **Step:** docs-registry (stage: docs, review round 1)
- **Date:** 2026-12-19
- **Verdict:** APPROVED

## Evidence inspected

Reviewer-produced verification:

- `git diff -- docs/ README.md CHANGELOG.md` — 33 files, +638/−263; all
  changes are documentation/README/CHANGELOG only (implementation/test
  files in the working tree belong to earlier steps, untouched by this
  step's diff).
- `bash tools/docs/check-docs.sh` run by reviewer → `docs checks: OK`
  (markdownlint 0 issues / 148 files, check-links OK, check-mermaid OK
  16 blocks, check-freshness OK 50 files / 28 exemptions).
- Footer sweep over every touched file: all evergreen pages carry
  `**Last verified:** 2.0.0-beta-01 — 2026-12-19` in the existing format;
  `docs/2.0.0/**` pages have no footers (exempt, consistent with prior
  state); README/CHANGELOG have none by convention.

Claims spot-checked against actual code (all verified):

- **Command counts.** `L1CommandSetter` issues exactly 20 `placeCommand`
  (5 `ls-*` + 5 `rl-*` + 5 `pg-*` + 3 `spring-*` + `$ mongo-status` +
  `$ iperf-stats`) + 2 `replaceCommand` (`$ help`, `$ rb-modules` overlay
  via `terminal.replaceCommand`). terminal.md's "22 registration calls
over 21 names + 1 overlay" and command-naming.md's registry counts match.
  `L1HelpCommand` groups (List/Reload/Purge entities, Spring lifecycle,
  Status, Configuration) and the `$ rb-modules` overlay note match the
  code verbatim, including the core-help-read-only rationale comment.
- **`$ mongo-status`.** `MongoStatusCommand.COLLECTION_KEYS` are exactly
  the spaced labels `SERVICES COLLECTION` / `CONFIGS COLLECTION` /
  `SERVICES REPORTS COLLECTION` / `TOKENS COLLECTION`; semantics verified:
  `SKIPPED` when `!(MONGO_DB_USE==TRUE && WERE_LOADED)`, `UNKNOWN` when
  the probe cannot determine existence (no context/bean, client down,
  failed connection, null names, exception), `EXISTS`/`MISSING` only on a
  live client+connection; `CLIENT_AVAILABLE`/`CONNECTION` print
  SKIPPED/true/UNKNOWN and SKIPPED/OK/FAILED/UNKNOWN respectively; only
  flags/names printed, never secrets. `getBean` is the
  `SpringRuntimeModule.getBean(Class)` accessor.
- **`$ iperf-stats`.** Prints `REGISTRATION` REGISTERED/NOT_REGISTERED,
  `ARE_SET`, and the three knobs `SAVED_ENTITIES_IDLE_TTL_MS`,
  `SAVED_ENTITIES_MAX_SIZE`, `UNIVERSAL_BATCH_SIZE` — matches
  `InfraPlanePerformanceStatsCommand`.
- **`$ rb-modules` overlay.** `InfraPlaneBuildModulesCommand` delegates to
  core `BuildModulesCommand` first, then
  `SpringRuntimeModule.rebuildConfigurationModules()` under
  `lifecycleLock`: env-identity refresh → `loadEnvData()` (aborts before
  any secret clear on failure) → `clearSecrets()` (the five keys:
  `MONGO_DB_AUTH_*` ×3, `KEY_STORE_PWD`, `TRUST_STORE_PWD` — verified in
  `clearSecrets()`) → `reseedSecrets()` in boot order core env → core
  remote → L2 env → L2 remote → trailing `clearSecrets()`; perf caches
  (`Saved*.resetPerformanceConfig()` ×4 + live
  `Universal_RepositoryImpl.resetPerformanceConfig()` via `getBean`)
  invalidated on every attempt; `$ spring-restart` INFO advisory when
  `isRunning()`. Docs describe all of this accurately, including the
  reseed-failure partial-empty-store honesty note.
- **`$ spring-restart`.** `SpringRuntimeModule.restart()` snapshots
  `launchArgs` before `performStop()` nulls them, runs under
  `lifecycleLock`, degrades to start on a stopped holder (WARNING success
  from `performStop`), aborts on stop failure, honest stopped state on
  relaunch failure; env refresh precedes all state changes. boot-sequence.md
  and terminal.md match.
- **Lazy per-call resolution.** All five `*_RepositoryImpl` hold
  `private final MongoDBSetter.MongoCollectionFactory FACTORY` and resolve
  per call; `Tokens_RepositoryImpl` static `COLLECTION` is gone; services
  read `MongoDBModule` statics per permission check (no captured
  `dataBaseName`/`collectionName` fields). Per-call probe cost
  (two metadata round-trips) documented in mongo-collection-factory.md and
  guarantees-registry.md.
- **MongoDBSetter degraded mode.** `mongoClient()` returns `null` (never
  throws) on `!WERE_LOADED || !MONGO_DB_USE`, null host/port, SSL-context
  failure, missing auth secrets (`LogStatus.SECURITY`), credential
  failure; `mongoCollectionFactory(ObjectProvider<MongoClient>)` uses
  `getIfAvailable()`; factory probes `isClientAvailable`/`checkConnection`/
  `collectionExistenceCheck`/`getCollection` are null-safe; missing
  collection now WARNING, success `successWithoutOutput`.
- **`MONGO_DB_USE=false` claims.** `MongoDBModule_EnvLoader.validate()`
  returns `true` early on `!MONGO_DB_USE` → `WERE_LOADED=true` with null
  statics — the "degraded mode, not refused" known-issues rewrite is
  accurate; `mongoClient()` guards on both flags.
- **SavedEntitiesExecutor guard.** `reload()` checks
  `SpringRuntimeModule.get() != null && isRunning()` and
  `MONGO_DB_USE==TRUE && WERE_LOADED` before workload registration;
  `purge()` unguarded (RAM-only); the `USE=true`-but-client-failed
  residual is documented in code comments and docs alike.
- **QuickEntitiesAccess.** Missing repository module now logs a distinct
  `WARNING` naming the absent module before returning null — matches
  `fetchRequiredModule`.
- **guarantees-registry.** Every test class named exists on disk
  (`LazyCollectionResolutionTest`, `PerformanceConfigResetTest`,
  `MongoDBSetterTest`, `ServicePermissionResolutionTest`,
  `SavedEntitiesReloadGuardTest`, `L1CommandRegistrationTest`,
  `SpringRestartCommandTest`, `InfraPlaneBuildModulesCommandTest`,
  `MongoStatusCommandTest`, `InfraPlanePerformanceStatsCommandTest`,
  `SpringRuntimeModuleTest`, `SpringLifecycleCommandsTest`,
  `BatchingSupportTest`, `SavedEntitiesExecutorEngineTest`); covered/
  partial/documented-limitation classifications are honest (e.g. the
  env-refresh positive path and full rebuild ordering are marked
  `partial` — verified-by-review, not overclaimed).
- **known-issues RESOLVED rewrites.** Both `docs/operations/known-issues.md`
  and `docs/2.0.0/known-issues.md` accurately replace the stale
  "static MongoDB holder / rb-modules cannot cover infra-plane /
  USE=false cannot start" entries with the landed behavior, including
  non-`volatile` statics caveat and the secrets-only-restart boundary.
- **Secrets/examples.** No secret values or credentials added; only
  secret *key names* (already public surface). No planned-but-unlanded
  behavior found — every documented behavior traces to landed code.
- **Env-identity refresh claim.** Verified `ModuleManager.setEnvironmentVariable`
  exists in core and `EditEnvironmentVariableCommand` (`$ env-edit`) calls
  it; `refreshDataLoadControllersIfNeeded` compares by identity — docs'
  "$ env-edit is honored" claim is accurate.

## Findings

Blocking: none.

Non-blocking observations:

1. `docs/api/components/mongo-collection-factory.md` source line refs are
   off by ~1: `mongoClient()` cited as "36–99" (signature starts line 37),
   `mongoCollectionFactory()` as "191–202" (starts line 192). Cosmetic.
2. `docs/reference/conventions/command-naming.md` says the 22 calls cover
   "22 command names"; terminal.md's more precise "21 names + 1 overlay"
   phrasing is the accurate one (`$ rb-modules` overlays a core name).
   Harmless inconsistency, cosmetic.
3. `L1HelpCommand.java:22-65` / `L1CommandSetter.java:30-71` line refs are
   approximate ranges, consistent with the repo's existing citation style.

## Re-review required?

No. All acceptance criteria for the docs-registry step are satisfied:
docs synced to landed code, docs gate green (reviewer-run), footers
bumped on touched evergreen pages, no unlanded-behavior descriptions, no
secret leaks, diff scope docs-only.
