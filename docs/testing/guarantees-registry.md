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
| The `MONGO_DB_*` group is all-or-nothing: `MONGO_DB_USE` is required with no default; when `true`, every dependent variable must parse or the whole load fails; when `false` the group is skipped. | `MongoDBModule_EnvLoader.tryToLoad`/`validate`; `MongoDBModule.WERE_LOADED` gate | `MongoDBModule_EnvLoaderTest` (missing/invalid `USE`, false-skips, true-all-or-nothing, bad port) | covered |
| The `INFRA_PLANE_*` performance group is all-or-nothing and non-fatal: any parse/range failure fails the whole build and bootstrap continues on defaults — a per-knob mix is never applied. | `InfraPlanePerformanceModuleBuilder.build`; `L2DataLoadController.loadEnvData` fallback to `new InfraPlanePerformanceModule()` | `InfraPlanePerformanceModuleBuilderTest` (invalid int, out-of-range batch, mixed-validity, defaults), `InfraPlanePerformanceModuleTest` | covered |
| MongoDB auth secrets load from env only when `MONGO_DB_AUTH=true` and Vault is off; existing store entries are never overwritten by env values. | `MongoDBSecrets_EnvLoader` gating; `LxSecretStoreInt` put semantics | `MongoDBSecrets_EnvLoaderTest` (skip-when-auth-off, skip-when-vault-on, not-loaded precondition, missing var, no-overwrite) | covered |
| `ADDITIONAL_VAULT_*` env secrets load only when `VAULT_USE && MONGO_DB_AUTH`; remote Vault fetch requires both coordinates, uses the preferred HTTP client (CUSTOM→DEFAULT→TRUST_EVERY_ONE, the last built only under the SEC-001 double opt-in `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` + `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`), and removes the coordinates after fetch. | `AdditionalVaultSecrets_EnvLoader`; `AdditionalSecrets_Loader` + core `VaultServerAdapterModule` | `AdditionalVaultSecrets_EnvLoaderTest`, `AdditionalSecrets_LoaderTest` (skip matrix, missing coords, no-client error, preferred-client order, default fallback — stub `HttpClient`, no network) | covered |

## Saved-entities caches

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| `Saved*` caches enforce `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (oldest-first eviction; `-1` disables the bound) and `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` (idle expiry at the boundary). | `Saved{Services,Configs,ServiceReports,Tokens}.tryToClear`/`enforceSizeBound`; `InfraPlanePerformanceModule.resolve` | `SavedEntitiesBoundsTest` (size bound at default max, `-1` escape hatch, TTL boundary eviction) | covered |
| The four `Saved*` caches are static `HashMap` pairs fully `synchronized` on the class monitor (fix-01); `keySet()`/`lastActivityList()` return defensive snapshots so no live map view escapes the monitor, and reload/purge mutations additionally serialize through `SavedEntitiesExecutor.ENGINE_LOCK`. | `tools/saved_entities/Saved*.java`; `execution/SavedEntitiesExecutor.ENGINE_LOCK` | `jcstress/SavedEntitiesCacheStressTest` (feat-05 — grades actor-throws, map-pair key agreement, quiescent size bound; `-Pjcstress` profile, not in default verify) + `SavedEntitiesCacheConcurrencyTest` (always-on concurrent smoke: no actor throws, key-set agreement, bound holds) | covered |
| `tryToClear` eviction runs only on successful lookup/mutation paths — early-return denials/misses skip it. | `Saved*.tryToClear` call sites | Pinned indirectly by `SavedEntitiesBoundsTest` eviction scenarios | partial |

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
| MongoDB/Vault secret material enters the core `char[]` secret store only through the gated loaders above and is removed post-launch (`SpringRuntimeModule.clearSecrets` wipes `MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD` — invoked by `Main` after `launchInitial` and again by `$ spring-start` after its reseed); Vault coordinates self-remove after fetch. | `SpringRuntimeModule.clearSecrets`; `AdditionalSecrets_Loader` coordinate removal; core `LxSecretStoreInt`/`SecretManagerModule` (`use`/`useAndClear` zeroing — proven in core's own suite) | Loader tests above pin the gating; wipe mechanics are core-owned and covered by core `SecretManagerModuleTest` | partial |
| `char[]` discipline cannot defeat `String` intermediates the JVM/GC may retain (env parsing, Vault JSON, TLS APIs) — an accepted ecosystem bound, not a defect. | Documented in [../service/secrets-management.md](../service/secrets-management.md); core D-SEC-10 precedent | Behavior pinned by loader tests; boundary documented | documented-limitation |

## HTTP layer, repositories & commands

| Guarantee | Enforcing code | Proving test(s) | Status |
|-----------|----------------|-----------------|--------|
| Chunked universal many-operations split ranges by `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default 1000, `>= 1`). | `tools/BatchingSupport.chunkRanges`; `Universal_RepositoryImpl` call sites; `InfraPlanePerformanceModule.UNIVERSAL_BATCH_SIZE` | `BatchingSupportTest` (zero/negative size, exact multiple, remainder, batch>size) — proves the chunker; repository wiring untested | partial |
| HTTP authorization: every secured service method routes through `SecurityController` (READ/WRITE/DELETE per collection, owned-* variants, token-usage oracle); the full matrix is documented. | `security/SecurityController.java`, `security/ValidateAction.java`, `services/*_Service.java` | **No dedicated authz test classes exist** — enforcement verified by review and the [security-model matrix](../service/security-model.md); see Known coverage gaps | partial |
| `ProcessingResult<T>`-as-body: application outcomes (incl. SECURITY denials) return HTTP 200 with the result payload; no `@ResponseStatus` anywhere; transport errors surface as container 400/404/405. | All controllers; `Base_Service.status()` exception | **No controller tests exist** — contract documented in [api/interfaces/endpoints.md](../api/interfaces/endpoints.md); see Known coverage gaps | partial |
| Repository BSON mapping: hand-built `org.bson.Document` read/write per entity, including the `Tokens_RepositoryImpl` `allowedEndPoints` write/read asymmetry (open question). | `repositories/implementations/*_RepositoryImpl.java` | **No repository tests exist** — schemas documented in [../service/data-models.md](../service/data-models.md); see Known coverage gaps | partial |
| Terminal registry: exactly 18 infra-plane registrations (`$ help` replace + 5 `ls-*` + 5 `rl-*` + 5 `pg-*` + 2 `spring-*`) on top of 28 core built-ins; `rl-*`/`pg-*` fan-out order services→configs→reports→tokens. | `setters/L1CommandSetter.java`, `commands/main/L1HelpCommand.java` | **No saved-entity command tests exist** — registry verified by review in [../operations/terminal.md](../operations/terminal.md); the `spring-*` lifecycle commands have dedicated tests (rows below); see Known coverage gaps | partial |
| Spring lifecycle state machine: `start()`/`stop()`/`launchInitial()` serialize on one `lifecycleLock` with a `volatile` context; `stop()` closes the context then unconditionally removes the four stale typed repository modules (`Configs_/Services_/ServiceReports_/Tokens_RepositoryInt`) — also on already-stopped calls and every failed-launch path; `start()` reseeds secrets in boot order (core env → core remote → L2 env → L2 remote) before `runner.run` and clears them after; already-running/already-stopped transitions report WARNING without side effects. | `modules/SpringRuntimeModule.java`; `modules/SpringBootApplicationRunner.java` (`DEFAULT_PROPERTIES` pins `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s`); commands `commands/lifecycle/Spring{Stop,Start}Command.java` | `SpringRuntimeModuleTest` (stop-on-empty, close + 4× module removal, stop-twice, running-rejection without reseed, exact both-layer reseed order, per-phase reseed aborts, launch-failure cleanup + retry, null/throwing runner, DEFAULT_PROPERTIES pin, 6-thread serialization race), `SpringLifecycleCommandsTest` (null-holder ERROR, success/failure paths) | covered |
| Graceful web-layer drain and JVM keep-alive: `$ spring-stop` relies on the pinned `server.shutdown=graceful` + `30s` shutdown-phase timeout so in-flight HTTP requests finish and new connections are refused, and `Main`'s `ModuleManager.initTerminal(false)` keeps the JVM alive after Tomcat threads exit. | `SpringBootApplicationRunner.DEFAULT_PROPERTIES`; `Main.main` `initTerminal(false)`; `SpringRuntimeModule.stop` `context.close()` | `DEFAULT_PROPERTIES` values pinned by `SpringRuntimeModuleTest`; real-Tomcat drain, port refusal, and post-stop JVM survival are verified manually only — no test boots a real web server | documented-limitation |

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
  (every service method → guard → collection → READ/WRITE/DELETE) has no
  service/controller test classes; see
  [../service/security-model.md](../service/security-model.md).
- **Repository BSON round-trips** — no repository tests; the
  `allowedEndPoints` asymmetry is an open question in
  [../service/data-models.md](../service/data-models.md).
- **REST wire contract** — no controller tests for the
  `ProcessingResult`-as-body envelope, header binding, or endpoint routing.
- **Command registration & output rows** — no tests assert the full
  18-registration registry or `WORKLOAD_RUN_ID`/`TOTAL_ELEMENTS`/
  `PURGED_ELEMENTS` output; the `$ spring-*` lifecycle command paths are
  covered by `SpringLifecycleCommandsTest`.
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

**Last verified:** 2.0.0-beta-01 — 2026-12-19
