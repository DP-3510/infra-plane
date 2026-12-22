# Engineering Guarantees Registry

**Source:** `io.github.dp3510.infra_plane` — whole `infra-plane/` artifact (registry
spans `builders/`, `execution/`, `loaders/`, `modules/`, `tools/`, `jcstress/`)
**API surface:** [api/](../api/) contract pages + [service/](../service/) subsystem pages
**Audience:** contributors, reviewers, integrators auditing behavioral guarantees

## Purpose

This page is the published, condensed form of the guarantee→code→test map for
infra-plane. Every row maps one engineering guarantee to the code that enforces
it and the test class(es) that prove it, so reviewers and consumers can answer
"what does infra-plane promise, and what proves the promise?" without
re-deriving coverage from the test tree.

The `plan/` working tree carries step-level evidence for reviewers; it is a
local artifact and is never linked from `docs/` (see
[../development/maintenance.md](../development/maintenance.md)).

## How to read the status column

| Status | Meaning |
|--------|---------|
| `covered` | Dedicated test class(es) exist, pass in `mvn clean verify`, and assert the guarantee's observable contract. |
| `partial` | Coverage is indirect, thin, or in-flight — never silently upgraded. See the note column/footnote for what is missing. |
| `documented-limitation` | An accepted, documented bound of the guarantee (a recorded decision, not a defect). Tests pin the current behavior. |

Test class names are short forms under `infra-plane/src/test/java` (package
implied). JCStress classes under `jcstress/` run only via the opt-in
`-Pjcstress` profile — they are not part of the default `clean verify` suite.

## Configuration & environment loading

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| The `MONGO_DB_*` group is all-or-nothing: `MONGO_DB_USE` is required with no default; when `true`, every dependent variable must parse or the whole load fails; when `false` the group is skipped. | `MongoDBModule_EnvLoader.tryToLoad`/`validate`; `MongoDBModule.wereLoaded()`/`state()` snapshot gate | `MongoDBModule_EnvLoaderTest` (missing/invalid `USE`, false-skips, true-all-or-nothing, bad port), `MongoDBModuleStateTest` (atomic publish/snapshot semantics) | covered |
| The `INFRA_PLANE_*` performance group is all-or-nothing and non-fatal: any parse/range failure fails the whole build and bootstrap continues on defaults — a per-knob mix is never applied. | `InfraPlanePerformanceModuleBuilder.build`; `L2DataLoadController.loadEnvData` fallback to `new InfraPlanePerformanceModule()` | `InfraPlanePerformanceModuleBuilderTest` (invalid int, out-of-range batch, mixed-validity, defaults), `InfraPlanePerformanceModuleTest` | covered |
| MongoDB auth secrets load from env only when `MONGO_DB_AUTH=true` and Vault is off; existing store entries are never overwritten by env values. | `MongoDBSecrets_EnvLoader` gating; `LxSecretStoreInt` put semantics | `MongoDBSecrets_EnvLoaderTest` (skip-when-auth-off, skip-when-vault-on, not-loaded precondition, missing var, no-overwrite) | covered |
| `ADDITIONAL_VAULT_*` env secrets load only when `VAULT_USE && MONGO_DB_AUTH`; remote Vault fetch requires both coordinates, uses the preferred HTTP client (CUSTOM→DEFAULT→TRUST_EVERY_ONE, the last built only under the SEC-001 double opt-in `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` + `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`; the OkHttp-backed trust-all client bypasses chain-of-trust AND HTTPS SAN/hostname verification), and removes the coordinates after fetch. | `AdditionalVaultSecrets_EnvLoader`; `AdditionalSecrets_Loader` + core `VaultServerAdapterModule` | `AdditionalVaultSecrets_EnvLoaderTest`, `AdditionalSecrets_LoaderTest` (skip matrix, missing coords, no-client error, preferred-client order, default fallback — stub `HttpClient`, no network) | covered |

## Saved-entities caches

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| `Saved*` caches enforce `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (oldest-first eviction; `-1` disables the bound) and `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` (idle expiry at the boundary). | `Saved{Services,Configs,ServiceReports,Tokens}.tryToClear`/`enforceSizeBound`; `InfraPlanePerformanceModule.resolve` | `SavedEntitiesBoundsTest` (size bound at default max, `-1` escape hatch, TTL boundary eviction) | covered |
| The four `Saved*` caches are static `HashMap` pairs fully `synchronized` on the class monitor (fix-01); `keySet()`/`lastActivityList()` return defensive snapshots so no live map view escapes the monitor, and reload/purge mutations additionally serialize through `SavedEntitiesExecutor.ENGINE_LOCK`. | `tools/saved_entities/Saved*.java`; `execution/SavedEntitiesExecutor.ENGINE_LOCK` | `jcstress/SavedEntitiesCacheStressTest` (feat-05 — grades actor-throws, map-pair key agreement, quiescent size bound; `-Pjcstress` profile, not in default verify) + `SavedEntitiesCacheConcurrencyTest` (always-on concurrent smoke: no actor throws, key-set agreement, bound holds) | covered |
| `tryToClear` eviction runs only on successful lookup/mutation paths — early-return denials/misses skip it. | `Saved*.tryToClear` call sites | Pinned indirectly by `SavedEntitiesBoundsTest` eviction scenarios | partial |
| The eviction/size-bound sweep is amortized: `tryToClear` early-returns while `now - lastSweep < INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`; `<= 0` is the test seam (builder enforces `>= 1`). Residency bound `O(maxSize + adds-per-interval)`. | `Saved*.lastSweep`/`enforceSizeBound`; `InfraPlanePerformanceModuleBuilder` | `SavedEntitiesSweepTest` (<=1 sweep per interval via `lastSweep`, sweep still evicts after interval, `getIfPresent` atomic probe, `addBatch` skip-existing) | covered |
| `Saved*` `getIfPresent(id)` performs contains+get under one monitor acquisition (closes the contains-then-get eviction race); `addBatch` bulk-inserts with skip-existing semantics and one sweep per batch. | `Saved*.getIfPresent`/`addBatch`; `QuickEntitiesAccess.fetch*` | `SavedEntitiesSweepTest`, `SavedEntitiesCacheConcurrencyTest` | covered |
| `$ rl-*` reload refuses before workload registration unless the spring context is running AND mongo is effectively available (`mongoDbUse && wereLoaded` on the `MongoDBModule.state()` snapshot — not `wereLoaded` alone, which stays `true` on `MONGO_DB_USE=false`); `$ pg-*` is unaffected (RAM-only). | `SavedEntitiesExecutor.reload` precondition; `modules/SpringRuntimeModule.isRunning` | `SavedEntitiesReloadGuardTest` (no module / never-launched / stopped / `MONGO_DB_USE=false`+`WERE_LOADED=true` / `WERE_LOADED=false` / null-store / purge-bypass), `SavedEntitiesExecutorEngineTest` (reload preconditions) | covered |
| Declared residual: `MONGO_DB_USE=true` with a failed `MongoClient` build still passes the configuration-snapshot guard — the client probe lives on the factory bean inside the spring context. | `SavedEntitiesExecutor.reload` guard comment | Pinned as accepted limitation (guard matrix tests document the boundary) | documented-limitation |

## Execution-engine integration (`$ rl-*` / `$ pg-*`)

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| Reload is wipe-then-refetch per cached id with per-item continue-on-failure; unresolved items surface as a success-with-WARNING summary, never a silent drop. | `SavedEntitiesReloadTask.processTask`; `SavedEntityStoreInt.refetchItem` adapters | `SavedEntitiesReloadTaskTest` (success, per-item failure continue, empty input, null/missing inputs) | covered |
| Cancellation is cooperative and checkpoints BEFORE the cache wipe (`saved-<key>-reload-start`, `saved-<key>-purge-start`) and per item — a pre-cancelled run never deletes the cache. | `SavedEntities{Reload,Purge}Task` cancellation-token checkpoints | `SavedEntitiesReloadTaskTest`/`SavedEntitiesPurgeTaskTest` (cancel-before-start, cancel-mid-loop) | covered |
| Purge is count-then-wipe: the purged count travels through a per-run `AtomicLong` channel reset in `fetchTasks`, so a stale count cannot leak into a later run. | `SavedEntitiesPurgeWorkload.fetchTasks`; `SavedEntitiesPurgeTask` | `SavedEntitiesPurgeWorkloadTest` (channel reset, stale-count isolation), `SavedEntitiesPurgeTaskTest` | covered |
| Workload `fetchTasks` snapshots cached ids once per run into a fresh task — later cache mutations cannot alter an in-flight run. | `SavedEntitiesReloadWorkload.fetchTasks` | `SavedEntitiesReloadWorkloadTest` (fresh snapshot, isolation from later changes, empty cache) | covered |
| Executor outcome contract: only `COMPLETED` reports success; `FAILED`/`CANCELLED`/`TERMINATED` map to `ProcessingResult.error` naming the outcome; bounded drain timeout reports an honest WARNING ("outcome unknown, check `$ exe-status`"). All submissions serialize under one static `ENGINE_LOCK`; workloads register once per engine instance. | `SavedEntitiesExecutor` (`ENGINE_LOCK`, `RunResultCollector`, `awaitResult`) | `SavedEntitiesExecutorEngineTest` — real-engine E2E: reload/purge success, empty cache, FAILED via escaping `RuntimeException`, CANCELLED via `requestWorkloadCancellation`, cross-store concurrent serialization | covered |
| Store adapters bind each `Saved*` cache + `QuickEntitiesAccess.fetchX` to `SavedEntityStoreInt` — snapshot/wipe/refetch/purge delegate to the same paths the old synchronous commands used. | `Saved{Tokens,Services,Configs,ServiceReports}StoreAdapter` | `SavedEntityStoreAdaptersTest` (stable identity, full snapshot→wipe→refetch→purge cycle per store against real caches + fake repositories) | covered |

## Security & secrets hygiene

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| `InfraPlanePerformanceModule` implements `LxModuleSecInt`: `UNPROTECTED` default, opt-in transitions (`requestLock`/`requestUnlock`/`requestProtect`/`requestUnprotect`) gated by `checkPermission`→policy `authorize` BEFORE the state change, PROTECT→LOCKED mapping, idempotent transitions, null policy → `OpenSecurityPolicyModule`, `SECURITY_LOCK` linearization, 4-arg policy-injection constructor. | `modules/InfraPlanePerformanceModule.java` | `InfraPlanePerformanceModuleSecurityTest` (default state, open policy, all four transitions, deny-keeps-state, selective policy, null-credential rejection, null-policy fallback) | covered |
| Module security transitions are race-safe under concurrent protect/unprotect/lock/read. | `InfraPlanePerformanceModule.SECURITY_LOCK`; `PROTECTION_STATE` | `jcstress/InfraPlanePerformanceModuleSecurityStressTest` (feat-05, landed — not in default verify) | partial |
| `AuthHashSupport` produces deterministic lowercase-hex SHA-256 hashes for `Auth-Clear-Key`/`Id` headers and rejects null/empty input; `hashHeaderValue` and `hashAuthClearKey` agree. | `tools/AuthHashSupport.java` → core `Parse.toSha256` | `AuthHashSupportTest` (known-vector, determinism, distinct inputs, null/empty rejection, cross-method equality) | covered |
| MongoDB/Vault secret material enters the core `char[]` secret store only through the gated loaders above and is removed post-launch (`SpringRuntimeModule.clearSecrets` wipes `MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD` — invoked by `Main` after `launchInitial`, by `$ spring-start`/`$ spring-restart` after their reseed, and twice per `$ rb-modules` rebuild around the reseed); Vault coordinates self-remove after fetch. | `SpringRuntimeModule.clearSecrets`/`rebuildConfigurationModules`; `AdditionalSecrets_Loader` coordinate removal; core `LxSecretStoreInt`/`SecretManagerModule` (`use`/`useAndClear` zeroing — proven in core's own suite) | Loader tests above pin the gating; `SpringRuntimeModuleTest` pins the five-key removal and the both-layer reseed order; `InfraPlaneBuildModulesCommandTest` pins abort-before-clear on envData failure; wipe mechanics are core-owned and covered by core `SecretManagerModuleTest` | partial |
| `char[]` discipline cannot defeat `String` intermediates the JVM/GC may retain (env parsing, Vault JSON, TLS APIs) — an accepted ecosystem bound, not a defect. | Documented in [../service/secrets-management.md](../service/secrets-management.md); core D-SEC-10 precedent | Behavior pinned by loader tests; boundary documented | documented-limitation |

## HTTP layer, repositories & commands

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| Chunked universal many-operations split ranges by `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default 1000, `>= 1`). | `tools/BatchingSupport.chunkRanges`; `Universal_RepositoryImpl` call sites; `InfraPlanePerformanceModule.UNIVERSAL_BATCH_SIZE` | `BatchingSupportTest` (zero/negative size, exact multiple, remainder, batch>size) — proves the chunker; repository wiring untested | partial |
| Time-range scan contract: `fetch-ids-by-time-range`/`fetch-docs-by-time-range` run ONE indexed range query per page — `gte(timeField,from) AND lt(timeField,to)` plus a strictly-after `(timeField,_id)` cursor resume predicate, compound `(timeField ASC,_id ASC)` sort, `pageSize+1` `hasMore` probe; `limit` must be `>= 1`, clamps at `10000`, absent → `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (default `1000`). | `Universal_RepositoryImpl.scanByTimeRange`; `models/universal/{TimeRangeScanRequest,TimeRangeIdsPage,TimeRangeDocumentsPage,UniversalScanCursor}` | `UniversalScanRepositoryTest` (range bounds, cursor resume, +1 probe → `hasMore`/`nextCursor`, ids projection, validation matrix incl. boxed-`Long` absence and bad `timeField`, empty page, exception paths, N-thread ensure race + failure-never-cached retry), `UniversalScanCursorTest` (codec round-trip incl. `:`-containing `_id`, malformed rejection) | covered |
| Lazy scan-index ensure: compound `(timeField,_id)` `createIndex` issued once per `(dataBaseName,collectionName,timeField)` SUCCESS via `ensuredScanIndexes`; failures return `EXCEPTION`, are never cached (next call retries), and the scan never runs unindexed; racing first-accesses may issue a benign duplicate idempotent `createIndex`. | `Universal_RepositoryImpl.ensureScanIndex` + `ensuredScanIndexes` `ConcurrentHashMap` | `UniversalScanRepositoryTest` (ensure-once-per-key, failure-not-cached retry, concurrent first-access correctness) | covered |
| HTTP authorization: every secured service method routes through `SecurityController` (READ/WRITE/DELETE per collection, owned-* variants, token-usage oracle); the full matrix is documented. | `security/SecurityController.java`, `security/ValidateAction.java`, `services/*_Service.java` | **No dedicated authz test classes exist for the pre-existing operations** — the two universal scan service methods ARE covered (`UniversalServiceScanTest`: unregistered/ungranted/hash-mismatch denials → `SECURITY`, authorized scans reaching the repo); enforcement of the rest is verified by review and the [security-model matrix](../service/security-model.md); see Known coverage gaps | partial |
| `ProcessingResult<T>`-as-body: application outcomes (incl. SECURITY denials) return HTTP 200 with the result payload; no `@ResponseStatus` anywhere; transport errors surface as container 400/404/405. Inner failures propagated via `ProcessingResult.error(x.getLog())` surface `logStatus=ERROR` in the envelope regardless of the inner status (repo-wide idiom; the true status is still logged at construction). | All controllers; `Base_Service.status()` exception | `UniversalControllerScanTest` covers the scan endpoints' envelope paths (auth-hash short-circuit ERROR, SECURITY denial, real-chain success); the remaining endpoints have **no controller tests** — contract documented in [api/interfaces/endpoints.md](../api/interfaces/endpoints.md); see Known coverage gaps | partial |
| Repository BSON mapping: hand-built `org.bson.Document` read/write per entity, including the `Tokens_RepositoryImpl` `allowedEndPoints` write/read asymmetry (open question). Collection resolution itself is now covered (lazy per-call factory row above); the BSON field mapping is not. | `repositories/implementations/*_RepositoryImpl.java` | `LazyCollectionResolutionTest` covers resolution/failure paths only — no BSON round-trip tests exist; schemas documented in [../service/data-models.md](../service/data-models.md); see Known coverage gaps | partial |
| Terminal registry: `L1CommandSetter` issues 22 registration calls — 20 `placeCommand` (5 `ls-*` + 5 `rl-*` + 5 `pg-*` + 3 `spring-*` + `$ mongo-status` + `$ iperf-stats`) + 2 `replaceCommand` (`$ help`, `$ rb-modules` overlay) — on top of 28 core built-ins; `rl-*`/`pg-*` fan-out order services→configs→reports→tokens. | `setters/L1CommandSetter.java`, `commands/main/L1HelpCommand.java` | `L1CommandRegistrationTest` (all new commands placed, `$ rb-modules` resolves to the infra-plane overlay, help rows + overlay note) — registration covered; `ls-*`/`rl-*`/`pg-*` per-command output rows remain untested; see Known coverage gaps | partial |
| Spring lifecycle state machine: `start()`/`stop()`/`launchInitial()` serialize on one `lifecycleLock` with a `volatile` context; `stop()` closes the context then unconditionally removes the four stale typed repository modules (`Configs_/Services_/ServiceReports_/Tokens_RepositoryInt`) — also on already-stopped calls and every failed-launch path; `start()` reseeds secrets in boot order (core env → core remote → L2 env → L2 remote) before `runner.run` and clears them after; already-running/already-stopped transitions report WARNING without side effects. | `modules/SpringRuntimeModule.java`; `modules/SpringBootApplicationRunner.java` (`DEFAULT_PROPERTIES` pins `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s`); commands `commands/lifecycle/Spring{Stop,Start}Command.java` | `SpringRuntimeModuleTest` (stop-on-empty, close + 4× module removal, stop-twice, running-rejection without reseed, exact both-layer reseed order, per-phase reseed aborts, launch-failure cleanup + retry, null/throwing runner, DEFAULT_PROPERTIES pin, 6-thread serialization race), `SpringLifecycleCommandsTest` (null-holder ERROR, success/failure paths) | covered |
| `$ spring-restart` atomicity: `restart()` snapshots launch args, runs env-refresh → stop → start under the same `lifecycleLock`; a stopped holder degrades to start, a stop failure aborts before relaunch, a relaunch failure leaves an honest stopped state. | `SpringRuntimeModule.restart`; command `commands/lifecycle/SpringRestartCommand.java` | `SpringRestartCommandTest` (null-holder no-throw, running→old context closed + relaunch with same args, stopped→start degrade, relaunch-failure stopped state, stop-failure abort); reseed order inside restart reuses the `performStart` path proven by `SpringRuntimeModuleTest` | covered |
| `$ rb-modules` overlay: core `BuildModulesCommand` delegation → env-identity refresh → `loadEnvData` (MongoDBModule atomic state publish + `InfraPlanePerformanceModule` upsert) → secrets clear → both-layer reseed → trailing clear (secrets-absent steady state); envData failure aborts before any secret is cleared; perf caches (`Saved*` stores + live `Universal_RepositoryImpl`/`Universal_Service`/`MongoCollectionFactory` beans) invalidated on every attempt; running context gets a `$ spring-restart` advisory. | `commands/modules/InfraPlaneBuildModulesCommand.java`; `SpringRuntimeModule.rebuildConfigurationModules`/`refreshDataLoadControllersIfNeeded` | `InfraPlaneBuildModulesCommandTest` (delegation observed via recording L2 controller, envData-failure leaves secrets untouched + caches still invalidated, perf-cache swap proven behaviorally), `L1CommandRegistrationTest` (overlay resolution); the full envData→clear→reseed→clear ordering inside `rebuildConfigurationModules` is verified by review — no dedicated ordering assertion exists | partial |
| Env freshness: `$ env-edit` replaces the registered `LxEnvironmentInt`; the holder detects the identity change and rebuilds both data-load controllers before start/restart/rebuild so edited env values reach the loaders; with no environment change the injected controllers are preserved. | `SpringRuntimeModule.refreshDataLoadControllersIfNeeded` | Tests pin only the no-env fake-preservation path (all command/module tests remove the seeded system env); the positive env-replacement path is verified by review — no dedicated test | partial |
| `$ mongo-status` honest degraded reporting: the `MongoDBModule` configuration snapshot always printed (flags/names only, never secrets); collection rows print `EXISTS`/`MISSING` only with a live client+connection, `UNKNOWN` when the probe is undetermined, `SKIPPED` when mongo is disabled/unloaded — client-down never reads as MISSING. | `commands/status/MongoStatusCommand.java`; `SpringRuntimeModule.getBean`; `MongoDBSetter.MongoCollectionFactory.{isClientAvailable,checkConnection,collectionExistenceCheck}` | `MongoStatusCommandTest` (disabled→all SKIPPED, null statics, no-context→UNKNOWN, no-bean→UNKNOWN, clientless/failing client→UNKNOWN never MISSING, healthy→EXISTS/MISSING, no secret material in output) | covered |
| `$ iperf-stats` prints `InfraPlanePerformanceModule` registration (`REGISTERED`/`NOT_REGISTERED`), `ARE_SET`, and the four knobs (`SAVED_ENTITIES_IDLE_TTL_MS`, `SAVED_ENTITIES_MAX_SIZE`, `UNIVERSAL_BATCH_SIZE`, `UNIVERSAL_SCAN_PAGE_SIZE`). | `commands/status/InfraPlanePerformanceStatsCommand.java` | `InfraPlanePerformanceStatsCommandTest` (not-registered, registered knobs incl. `UNIVERSAL_SCAN_PAGE_SIZE`, default `ARE_SET=false`) | covered |
| Lazy per-call collection resolution: all four fixed repositories store the `MongoCollectionFactory` and resolve `FACTORY.getCollection(...)` per call (self-healing when a namespace appears later); `Tokens_RepositoryImpl`'s former `static COLLECTION` is gone; services capture the `MongoDBModule.config()` snapshot per call for db/collection names instead of captured `public final` fields. | `repositories/implementations/{Configs,Services,ServiceReports,Tokens}_RepositoryImpl.java` `collection()` helpers; `services/*_Service.java` | `LazyCollectionResolutionTest` (unloaded-statics error-not-throw ×4, null-client/factory propagation, per-call/self-heal resolution ×4, scripted factory failure), `ServicePermissionResolutionTest` (per-call statics on all 4 services + fail-closed null statics) | covered |
| Degraded mongo mode: `mongoClient()` returns `null` (never throws) when `!WERE_LOADED`, `MONGO_DB_USE=false`, auth secrets missing (`SECURITY` error), or SSL context/password fails — each with an ERROR log; `mongoCollectionFactory` builds via `ObjectProvider` with an absent client; `getCollection`/`collectionExistenceCheck`/`checkConnection`/`isClientAvailable` are null-safe; missing collection logs WARNING. | `setters/MongoDBSetter.java` | `MongoDBSetterTest` (all `mongoClient()` degradation paths incl. USE=false-with-WERE_LOADED=true, auth-secrets-missing SECURITY, SSL file/password paths, factory null/throwing/live-client probes) | covered |
| Declared residuals (accepted limitations, tests pin the boundary): `MONGO_DB_USE=true`-but-client-failed passes the `rl-*` configuration-snapshot guard; `collectionExistenceCheck` exception→`false` edge (negatives are never cached — a deleted-then-recreated collection re-probes after TTL); `MongoDBModule` publication is a single volatile snapshot write (the torn-read hazard is closed); per-call `getCollection` positive namespace-existence results are cached in a bounded TTL/size map (`INFRA_PLANE_COLLECTION_CACHE_*`); `$ env-edit` of non-secret env still needs `$ rb-modules` (+ `$ spring-restart` for mongo coordinates) because `start()`/`restart()` reseed secrets only; Vault wins over env-edit on reseed. | scattered (see known-issues) | boundary cases pinned where reachable (`SavedEntitiesReloadGuardTest`, `MongoDBSetterTest`, `MongoStatusCommandTest`); residuals documented, not hidden | documented-limitation |
| Graceful web-layer drain and JVM keep-alive: `$ spring-stop` relies on the pinned `server.shutdown=graceful` + `30s` shutdown-phase timeout so in-flight HTTP requests finish and new connections are refused, and `Main`'s `ModuleManager.initTerminal(false)` keeps the JVM alive after Tomcat threads exit; under `MAIN_MODULE_FAILSAFE_MODE`/`MAIN_MODULE_NEVER_TERMINATE_MODE` core additionally engages the non-daemon `jvm-liveness-sentinel` thread at bootstrap (and `NEVER_TERMINATE_MODE` the terminal keep-alive) as the survivable-mode JVM pin. | `SpringBootApplicationRunner.DEFAULT_PROPERTIES`; `Main.main` `initTerminal(false)`; `SpringRuntimeModule.stop` `context.close()` | `DEFAULT_PROPERTIES` values pinned by `SpringRuntimeModuleTest`; real-Tomcat drain, port refusal, and post-stop JVM survival are verified manually only — no test boots a real web server | documented-limitation |
| Untestable-by-unit-test runtime paths: a real `checkConnection()`/`collectionExistenceCheck` probe against live MongoDB, a degraded-mode real context launch with a `null` `MongoClient`, the `VAULT_USE=true` remote-secret rebuild ordering, and `$ spring-restart` against a real Tomcat drain — all verified manually / by review, never implied covered by `clean verify`. | `MongoDBSetter.MongoCollectionFactory` probes; `MongoDBSetter.mongoClient` degraded paths; `L2DataLoadController.loadRemoteSecrets`; `SpringRuntimeModule.restart` | Fake/proxy-based unit tests cover the decision logic around each path (`MongoDBSetterTest`, `MongoStatusCommandTest`, `InfraPlaneBuildModulesCommandTest`, `SpringRestartCommandTest`); the live-transport behaviors themselves are manual-verification items | documented-limitation |

## Build, test & release infrastructure

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| Compilation is warning-free: `-Xlint:all -Werror` on every build. | `infra-plane/pom.xml` compilerArgs | `mvn clean verify` green | covered |
| The documentation gate is blocking in CI: markdownlint + link check + mermaid render + freshness/registry check. | `tools/docs/check-docs.sh`; `.github/workflows/ci.yml` `docs` job | `bash tools/docs/check-docs.sh` green locally and in CI | covered |
| JaCoCo coverage report is produced at `infra-plane/target/site/jacoco/index.html`. | `infra-plane/pom.xml` jacoco-maven-plugin | Build artifact verified by `clean verify` | covered |
| No coverage thresholds and no test-tier gating: every Surefire test runs in the default `verify`; opt-in profiles (`-Pjcstress`, `-Prelease`) never bind to the default lifecycle. | `infra-plane/pom.xml` surefire config (no `excludedGroups`) + profiles | Profile structure verified against pom; `clean verify` unaffected | documented-limitation |
| JCStress verdicts are reported, not gated — an INTERESTING outcome is a finding to characterize, not a build failure. | `infra-plane/pom.xml` `jcstress` profile exec goal | Scenario classes `jcstress/SavedEntitiesCacheStressTest`, `jcstress/InfraPlanePerformanceModuleSecurityStressTest` (feat-05, landed) | documented-limitation |

## Known coverage gaps (no proving tests yet)

These guarantees are enforced by code and documented, but have **no**
automated proving tests in this repository today. They are listed honestly —
not as `covered` or silently omitted:

- **HTTP authorization denials** — the `SecurityController` permission matrix
  (every service method → guard → collection → READ/WRITE/DELETE) is covered
  for the two universal time-range scan methods by `UniversalServiceScanTest`
  and `UniversalControllerScanTest`; all other service/controller paths still
  have no dedicated tests — see
  [../service/security-model.md](../service/security-model.md).
- **Repository BSON round-trips** — `UniversalScanRepositoryTest` covers the
  universal scan query/ensure contract against scripted fakes (no live
  MongoDB); the fixed repositories' BSON field mapping still has no tests —
  the `allowedEndPoints` asymmetry is an open question in
  [../service/data-models.md](../service/data-models.md).
- **REST wire contract** — `UniversalControllerScanTest` covers the two scan
  endpoints (auth-hash short-circuit, reflective route wiring, real
  service+repo chain); the remaining endpoints have no controller tests for
  the `ProcessingResult`-as-body envelope, header binding, or routing.
- **Command registration & output rows** — `L1CommandRegistrationTest`
  covers the full 22-call registration surface (all `placeCommand`s, both
  `replaceCommand`s, help rows), but no tests assert the `ls-*`/`rl-*`/`pg-*`
  per-command output rows (`WORKLOAD_RUN_ID`/`TOTAL_ELEMENTS`/
  `PURGED_ELEMENTS`); the `$ spring-*`/`$ spring-restart`/`$ mongo-status`/
  `$ iperf-stats`/`$ rb-modules` paths have dedicated tests
  (`SpringLifecycleCommandsTest`, `SpringRestartCommandTest`,
  `MongoStatusCommandTest`, `InfraPlanePerformanceStatsCommandTest`,
  `InfraPlaneBuildModulesCommandTest`).
- **Secrets wipe end-to-end** — `SpringRuntimeModule.clearSecrets` (the five-key
  removal is pinned by `SpringRuntimeModuleTest`) and post-launch removal are
  untested at the infra-plane level beyond that (the store mechanics are covered
  in core).

## Related

- [../service/security-model.md](../service/security-model.md) — authz matrix behind the security rows
- [../service/secrets-management.md](../service/secrets-management.md) — `char[]` secret flow
- [../service/saved-entities.md](../service/saved-entities.md) — cache + engine subsystem
- [../api/interfaces/endpoints.md](../api/interfaces/endpoints.md) — REST contract
- [../development/onboarding.md](../development/onboarding.md) — how to run the proving suites
- [../operations/terminal.md](../operations/terminal.md) — command reference

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
