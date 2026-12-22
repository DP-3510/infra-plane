# Step decomposition — infra-audit-hardening (revision r1)

Ordered minimal steps per the plan-format step schema. Design details
live in `remediation-design.md`; finding evidence in
`research/{api-security,concurrency,performance,surface-drift}-audit.md`.
All work on branch `main-dev`, local commits only (publication step is
planned but gated on explicit user request per protocol §1).

Path prefixes: `M/` = `infra-plane/src/main/java/io/github/dp3510/infra_plane/`,
`T/` = `infra-plane/src/test/java/io/github/dp3510/infra_plane/`.

**`depends_on` semantics:** a step may start only after ALL listed steps
are DONE (implemented + reviewed). `BLOCKED` steps list their decision
dependencies in `status-note`; downstream steps that genuinely share
`touches` files must list the blocked step in `depends_on` (they inherit
the stall — flagged where relevant); steps that do NOT share files must
NOT list blocked steps, so they are never stalled by pending decisions.
**Deferral semantics:** steps marked "landed-steps semantics" (st-26,
st-36, st-28) depend on every NON-blocked implementation step plus
whichever BLOCKED steps actually reach DONE; a decision-declined or
explicitly deferred BLOCKED step satisfies the dependency trivially
(nothing to document/test/commit for it). This rule is recorded once
here and applies wherever the phrase appears.

## Discovered verification commands (never assume `mvn test`)

Prereq once per machine (core SNAPSHOT must be installed; CI does the
same at `.github/workflows/ci.yml:55-69`):

```bash
# from authorized read-only core checkout (writes only to ~/.m2)
mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install -DskipTests
```

Per-step verification (run from repo root
`/home/main/Projects/Repositories/own/apps/infra-plane`):

```bash
# full build + unit tests + jacoco (CI "verify" job equivalent)
mvn -B -ntp -f ./infra-plane/pom.xml clean verify

# focused test class during development
mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=`<TestClassName>`

# JCStress stress tests (opt-in profile, pom.xml:273-316)
mvn -B -ntp -f ./infra-plane/pom.xml -Pjcstress verify -Djcstress.iters=1 -Djcstress.time=50   # smoke
mvn -B -ntp -f ./infra-plane/pom.xml -Pjcstress verify                                          # full

# docs gate (CI "docs" job equivalent; node_modules already present)
bash tools/docs/check-docs.sh

# docker preset syntax gate (used by st-34)
docker compose -f docker/java-21/docker-compose.yml config --quiet

# whitespace gate (CI step 1)
git diff --check
```

Notes: `-Werror -Xlint:all` on main sources (pom.xml:180-181) — any new
warning fails the build. Spring Boot parent is **4.2.0** (pom.xml:11) —
verify relaxed-binding names against Boot 4.x, not 3.x. MongoDB driver
is **5.13.0** (spring-boot-dependencies managed) —
`MongoBulkWriteException`/`MongoWriteException` in driver-core.

## Conventions binding every implementation step

`ProcessingResult<T>` everywhere; exceptions converted at boundaries;
constructor injection `private final`, no `@Autowired`; `char[]` secrets
wiped after use; no streams/lambdas/`var`/**records** in production code
(plain final classes); anonymous classes for callbacks; UPPER CASE
section comments; every new `*RepositoryInt` method mirrored in the
in-memory test doubles in the same step; every new env tunable gets
builder parse + module field + `InfraPlanePerformanceStatsCommand`
output + docs/`expl`/preset env entries + reload via
`InfraPlaneBuildModulesCommand`; per-call env keys (ADMIN_DATABASES
precedent) skip builder wiring but MUST appear in stats output (st-07
owns all stats rows).

## Env-knob ownership table (every knob has exactly one owner step)

| Env key / knob | Defined/stats-owned by | Consumed/enforced by | Notes |
|---|---|---|---|
| `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` (def 300000) | st-07 | st-05 | builder knob |
| `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` (def 4096, -1=∞) | st-07 | st-05 | builder knob |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` (def 1000) | st-07 | st-06 | builder knob |
| `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` (def 10000) | st-07 | st-12 | builder knob |
| `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` (def 1000) | st-07 | st-12 | builder knob |
| `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` (def 64) | st-07 | st-12 | builder knob |
| `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` (def 1024, -1=∞) | st-07 | st-16 | builder knob |
| `INFRA_PLANE_SCAN_INDEX_POLICY` (`auto`/`allowlist`/`never`) | st-07 (stats row only) | st-16 | per-call env, no builder |
| `INFRA_PLANE_SCAN_INDEX_FIELDS` (csv) | st-07 (stats row only) | st-16 | per-call env, no builder |
| `INFRA_PLANE_MANAGEMENT_WRITERS` (csv) | st-07 (stats row only) | st-17 | per-call env, no builder |
| `INFRA_PLANE_ADMIN_DATABASES` (existing) | st-07 (stats row only — fixes known gap) | existing `create-collection` | per-call env |
| `SERVER_TOMCAT_*` / `SERVER_MAX_*` pins | st-31 (constants in `DEFAULT_PROPERTIES`; env-overridable via relaxed binding) | runtime | NOT builder knobs — justified: safe defaults, documented in st-26 |
| `tlsEnabled` stats line | st-30 | — | informational, not a knob |
| `INFRA_PLANE_AUTH_LOCKOUT_*` (failure window, lockout duration, max tracked ids — names TBD at impl) | **st-20** (conditional — only if D4=implement; st-07-style builder wiring) | st-20 | CONDITIONAL on D4/D8 — no rows exist unless the decision approves lockout |
| Mongo pool knobs (`MONGO_DB_*` pool/socket/timeout) | **DEFERRED** — recorded in remediation-design P7 | — | follow-up, not this initiative |
| Bulk-write ordering | code-only (st-09) — no knob | — | semantics fixed by design |

---

## Step group A — independent foundation (parallel-safe, disjoint touches)

### Step st-01 — Fix `ServiceReports_Service.fetchOwnedList` always-deny + log-level consistency

- id: st-01
- stage: implementation
- title: ServiceReports owned-list success return + SECURITY denial levels
- goal: `fetchOwnedList` returns the filtered list on the authorized path (currently always falls through to `ProcessingResult.error(SECURITY)`); `fetchOwnedById` denial uses `LogStatus.SECURITY`; null-guard on `fetchService(requestMarketId)` before `.getOwnedServiceReports()`.
- depends_on: []
- touches: [M/services/ServiceReports_Service.java, T/services/ServiceReportsServiceOwnedListTest.java (new)]
- inputs: [research/api-security-audit.md §3.3, remediation-design.md S3.1-S3.2, services/ServiceReports_Service.java:116-156, services/Configs_Service.java:135-148 (correct precedent)]
- outputs: [fixed fetchOwnedList/fetchOwnedById, new unit test covering authorized/unauthorized/null-service paths]
- acceptance:
  - authorized service with owned active reports receives `ProcessingResult.success` containing exactly the owned∩active∩bidirectional reports
  - unauthorized/absent-service paths return `LogStatus.SECURITY` errors, no NPE→EXCEPTION
  - `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=ServiceReportsServiceOwnedListTest` green
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one service class + one test class

### Step st-03 — Additive `MongoDBConfig`/`MongoDBModuleState` holder (C2 phase 1 — compile-green)

- id: st-03
- stage: implementation
- title: introduce immutable config holder + atomic publish API; fields untouched
- goal: add `modules/MongoDBConfig` (immutable, `private final` fields for the 10 values) and `modules/MongoDBModuleState` (or single holder — implementer chooses, prefer one class: `MongoDBConfig config` + `boolean wereLoaded`, both final); `MongoDBModule` gains `private static volatile MongoDBModuleState STATE = MongoDBModuleState.empty()` — `empty()` produces a NON-NULL holder whose `MongoDBConfig` is also non-null but carries null/default FIELDS and `wereLoaded=false` (preserves pre-load `WERE_LOADED=false` semantics at ~81 read sites; `config()` never returns null and never NPEs — field reads return null exactly as today's statics do), `config()`, `state()`, `wereLoaded()`, `publish(state)` accessors. Existing public static fields and all readers remain unchanged — nothing calls `config()` yet.
- depends_on: []
- touches: [M/modules/MongoDBModule.java, M/modules/MongoDBConfig.java (new), M/modules/MongoDBModuleState.java (new or folded), T/modules/MongoDBModuleStateTest.java (new)]
- inputs: [research/concurrency-audit.md F2/§2.2, remediation-design.md C2 phase-1, modules/MongoDBModule.java:8-25]
- outputs: [holder types + volatile STATE + accessors; unit test: default state non-null, wereLoaded=false, publish swaps atomically]
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green with ZERO reader changes (purely additive)
  - `config()` never returns null before first publish (test asserts)
- size: one module boundary, additive only

### Step st-07 — Extend `InfraPlanePerformanceModule` + stats surface for ALL new/per-call env keys

- id: st-07
- stage: implementation
- title: builder knobs + stats rows for every new tunable and per-call env key
- goal: parse+fields for the 7 numeric knobs (see ownership table); `InfraPlanePerformanceStatsCommand` prints all effective values INCLUDING per-call env keys `INFRA_PLANE_ADMIN_DATABASES`, `INFRA_PLANE_MANAGEMENT_WRITERS`, `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS` (read via `ModuleManager.getEnvironment()` at command runtime — effective value or "`<unset>`").
- depends_on: []
- touches: [M/builders/env/modules/InfraPlanePerformanceModuleBuilder.java, M/modules/InfraPlanePerformanceModule.java, M/commands/status/InfraPlanePerformanceStatsCommand.java, T/builders/env/modules/InfraPlanePerformanceModuleBuilderTest.java, T/modules/InfraPlanePerformanceModuleTest.java, T/modules/InfraPlanePerformanceModuleSecurityTest.java, T/commands/status/* (update)]
- inputs: [research/surface-drift-audit.md §1.1/§3.4, remediation-design.md §7-conventions + knob table, builders/env/modules/InfraPlanePerformanceModuleBuilder.java:40-48, commands/status/InfraPlanePerformanceStatsCommand.java:28-33]
- outputs: [7 parsed knobs w/ safe defaults + range validation; stats command prints every effective value incl. 4 per-call env keys; all-or-nothing group semantics preserved]
- acceptance:
  - each knob: missing→default, invalid→whole-group build failure, boundary values honored
  - stats output contains all values (5 existing perf + 7 new perf + 4 per-call env keys)
  - `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=InfraPlanePerformanceModuleBuilderTest` green; `clean verify` green
- size: one builder+module+command group
- status-note: defaults per ownership table; BLOCKED only if user overrides a default at approval.

### Step st-08 — Honest atomic writes in the four entity repositories (C4)

- id: st-08
- stage: implementation
- title: driver result counts + DuplicateKey→WARNING; drop find-pre-checks
- goal: `place` maps duplicate-key to WARNING "already exists"; `replaceById`/`removeById` return WARNING on 0 matched/deleted; remove redundant `find().first()` pre-checks.
- depends_on: []
- touches: [M/repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java, T/repositories/ (new EntityRepositoryWriteHonestyTest or per-repo tests)]
- inputs: [research/concurrency-audit.md F4, remediation-design.md C4, repositories/implementations/Configs_RepositoryImpl.java:105-178, Services_RepositoryImpl.java:235-345, Tokens_RepositoryImpl.java:146-216, ServiceReports_RepositoryImpl.java:105-178]
- outputs: [insertOne+duplicate-key→WARNING; UpdateResult/DeleteResult count checks→WARNING on 0; tests per repo: place-dup, replace-missing, remove-missing, happy paths]
- acceptance:
  - unit tests cover all four outcomes per repo (fakes per RepositoryTestFakes pattern)
  - no `find().first()` existence pre-check remains in entity-repo write paths
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: four repository classes, one concern

### Step st-09 — Ordered bulk writes + committed-count error reporting (C5)

- id: st-09
- stage: implementation
- title: ordered bulkWrite for universal placeMany/replaceManyById/removeManyById
- goal: stop unordered partial-commit ambiguity; error results report committed-prefix count inferred from first `MongoBulkWriteException.getWriteErrors().get(0).getIndex()` (driver 5.13.0 — driver does NOT report a committed count).
- depends_on: []
- touches: [M/repositories/implementations/Universal_RepositoryImpl.java, M/services/Universal_Service.java (error-message pass-through only if needed), T/repositories/Universal*Test.java, T/services/UniversalService*Test.java]
- inputs: [research/concurrency-audit.md F5, remediation-design.md C5, Universal_RepositoryImpl.java:312-408,654-687]
- outputs: [ordered bulk semantics on all bulkWrite/deleteMany chunk paths; EXCEPTION result states "processed N of M before failure"; tests for mid-batch failure]]
- acceptance:
  - test: injected mid-batch failure → error result states committed count; earlier chunks committed; failing-chunk prefix = firstErrorIndex
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one repository+service concern

### Step st-10 — `RunResultCollector` bounded eviction instead of clear-all (C8)

- id: st-10
- stage: implementation
- title: evict oldest results at bound 128; preserve in-flight outcomes
- goal: replace `results.clear()` at bound with oldest-entry eviction; document engine-recreate `clearResults()` (F9) as intentional.
- depends_on: [st-04]
- touches: [M/execution/SavedEntitiesExecutor.java, T/execution/SavedEntitiesExecutorEngineTest.java]
- inputs: [research/concurrency-audit.md F9/§2.4, research/performance-audit.md F8, execution/SavedEntitiesExecutor.java:297-345]
- outputs: [oldest-half/FIFO eviction at bound; test: >128 stragglers evict oldest only, in-flight result survives]]
- acceptance:
  - unit test proves bound eviction preserves most-recent results
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one class + test
- note: core-side listener-threading open question (concurrency §5) must be resolved or risk-accepted before sign-off — recorded in open questions.

### Step st-21 — `@ControllerAdvice` transport-error envelope normalization (A4 envelope scope)

- id: st-21
- stage: implementation
- title: normalize Spring MVC exceptions to error-envelope JSON
- goal: missing headers/params, type mismatch, malformed JSON → same envelope style as `binaryErrorResponse`; envelope is a PLAIN FINAL CLASS (records banned); HTTP-200+ProcessingResult contract unchanged.
- depends_on: []
- touches: [M/controllers/advice/ (new package+class), T/controllers/ (advice tests)]
- inputs: [research/api-security-audit.md §3.6/§4.2, remediation-design.md A4 + decision D7, controllers/Universal_Controller.java:398-414]
- outputs: [advice mapping HttpMessageNotReadable/MissingServletRequestParameter/MethodArgumentTypeMismatch etc.→400 envelope, unexpected→500; tests per existing controller-test style]
- acceptance:
  - malformed request → 400 + envelope JSON (not Whitelabel); secured endpoints deny identically
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one new class + tests

### Step st-31 — Pin servlet/server limits in `DEFAULT_PROPERTIES` (P6)

- id: st-31
- stage: implementation
- title: server.tomcat.threads.max + header/swallow-size constants
- goal: pin safe defaults (`server.tomcat.threads.max`≈200, `server.tomcat.max-swallow-size`, `server.max-http-request-header-size`) in `SpringBootApplicationRunner.DEFAULT_PROPERTIES`; verify names against Boot 4.2 relaxed binding; env override via `SERVER_*` documented (st-26).
- depends_on: []
- touches: [M/modules/SpringBootApplicationRunner.java, T/modules/ (runner/properties test if exists else new small test)]
- inputs: [research/performance-audit.md F9, remediation-design.md P6, modules/SpringBootApplicationRunner.java:19-22]
- outputs: [DEFAULT_PROPERTIES entries; comment documenting env-override path + that body-size is governed by st-12 app caps not Tomcat form limits]
- acceptance:
  - properties present in DEFAULT_PROPERTIES map; Boot 4.x names verified (cite Boot docs/source in code comment)
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one file + test

### Step st-32 — `ValidateAction.serviceToServiceReport` null-guard + SECURITY log (S3.3)

- id: st-32
- stage: implementation
- title: symmetric denial logging + null-safety in report permission check
- goal: `serviceToServiceReport` returns false WITH `LogStatus.SECURITY` log on absent report id and guards `ownedServiceReports == null`, symmetric with `serviceToCollection`.
- depends_on: []
- touches: [M/security/ValidateAction.java, T/security/ValidateActionTest.java (new or extend)]
- inputs: [research/api-security-audit.md §3.3, remediation-design.md S3.3, security/ValidateAction.java:75-103]
- outputs: [null-guard + SECURITY denial log; tests: absent id→false+log, null list→false, granted→true, denied→false]
- acceptance:
  - tests cover all branches; behavior change is log-only (return values unchanged)
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one class + tests — MUST land before st-24 (test sweep certifies fixed behavior)

### Step st-34 — docker env-presets: add `network.env` + `clients.env` (surface-drift §2.2/§5.4)

- id: st-34
- stage: implementation
- title: 9 presets × 2 missing env files + README count fix
- goal: each `docker/env-presets/<name>/` gains `network.env` + `clients.env` (18 files total) modeled on `docker/java-21/infra-plane-env/{network,clients}.env.example`; fix `docker/env-presets/README.md` "nine env_file entries" → eleven.
- depends_on: []
- touches: [docker/env-presets/*/network.env (9 new), docker/env-presets/*/clients.env (9 new), docker/env-presets/README.md]
- inputs: [research/surface-drift-audit.md §2.2/§5.4, docker/java-21/docker-compose.yml:19-40, docker/java-21/infra-plane-env/network.env.example, clients.env.example]
- outputs: [18 new preset env files (commented reference style consistent with existing preset files); README corrected]
- acceptance:
  - `docker compose -f docker/java-21/docker-compose.yml config --quiet` exits 0
  - every preset dir contains all 11 env_file entries the compose file references
  - file contents are commented/placeholder style — NO real secrets
- size: one concern (preset parity), mechanical

---

## Step group B — dependent implementation

### Step st-02 — Stop mutating the live cached `ServiceReport_Model` in `replaceContentOfOwnedById`

- id: st-02
- stage: implementation
- title: C1 — fetch repository-fresh copy before `setContent`
- goal: `replaceContentOfOwnedById` no longer calls `setContent` on the instance returned by `QuickEntitiesAccess.fetchServiceReport` (shared cached object — data race + cache poisoning on write failure).
- depends_on: [st-01, st-08]
- touches: [M/services/ServiceReports_Service.java, M/repositories/implementations/ServiceReports_RepositoryImpl.java (verify-only unless fetchById shares state — if a main-source repo edit IS needed, that is a deviation: escalate to planner rather than editing concurrently-landed st-08 code), T/services/ServiceReportReplaceContentTest.java (new)]
- inputs: [research/concurrency-audit.md F1, remediation-design.md C1, services/ServiceReports_Service.java:158-177]
- outputs: [service uses `serviceReportsRepository.fetchById(id)` fresh instance (or explicit copy), null→WARNING, then `setContent`+`replaceById`; test proving cached instance content unchanged when repository write fails]
- acceptance:
  - code inspection: no `setContent` on `QuickEntitiesAccess.fetch*` result anywhere in src/main
  - test: simulated repository replaceById failure → cached model content unchanged
  - `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=ServiceReportReplaceContentTest` green; `clean verify` green
- size: one method + one test

### Step st-04 — Migrate all `MongoDBModule.*` readers + remove fields (C2 phase 2)

- id: st-04
- stage: implementation
- title: assemble-then-publish loader + 14-file reader migration + field removal
- goal: `MongoDBModule_EnvLoader` builds candidate `MongoDBConfig`, `validate(candidate)` pre-publish, single `publish`; all readers use `config()`/`state()`/`wereLoaded()`; public static fields removed; coupled test files updated.
- depends_on: [st-03]
- touches: [M/modules/MongoDBModule.java, M/loaders/env/MongoDBModule_EnvLoader.java, M/commands/status/MongoStatusCommand.java, M/execution/SavedEntitiesExecutor.java, M/loaders/env/AdditionalVaultSecrets_EnvLoader.java, M/loaders/env/MongoDBSecrets_EnvLoader.java, M/loaders/remote/AdditionalSecrets_Loader.java, M/repositories/implementations/{Configs,ServiceReports,Services,Tokens}_RepositoryImpl.java, M/services/{Configs,ServiceReports,Services,Tokens}_Service.java, M/setters/MongoDBSetter.java, T/** — 12 coupled test files (grep-verified `MongoDBModule.[A-Z]` refs): commands/status/MongoStatusCommandTest.java, execution/SavedEntitiesExecutorEngineTest.java, execution/SavedEntitiesReloadGuardTest.java, loaders/env/AdditionalVaultSecrets_EnvLoaderTest.java, loaders/env/MongoDBModule_EnvLoaderTest.java, loaders/env/MongoDBSecrets_EnvLoaderTest.java, loaders/remote/AdditionalSecrets_LoaderTest.java, repositories/LazyCollectionResolutionTest.java, repositories/PerformanceConfigResetTest.java, repositories/RepositoryTestFakes.java, setters/MongoDBSetterTest.java, tools/ServicePermissionResolutionTest.java]
- inputs: [research/concurrency-audit.md §2.2 reader list (14 files verified by grep), remediation-design.md C2 phase-2, loaders/env/MongoDBModule_EnvLoader.java:26-149]
- outputs: [loader publishes single state; all call sites migrated with per-call snapshot capture where ≥2 fields used; fields deleted; tests green]
- acceptance:
  - `grep -rn "MongoDBModule\.[A-Z]" M/ T/ --include=*.java | grep -v "MongoDBModule.java\|MongoDBModuleState\|MongoDBConfig"` returns empty
  - `validate()` checks the candidate holder BEFORE publish (code inspection)
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: mechanical migration ~14 main files + ~10 test files — one concern; if implementer needs >1 session, split loaders vs services/repos and record deviation

### Step st-05 — Positive-existence namespace cache in `MongoCollectionFactory` (P1)

- id: st-05
- stage: implementation
- title: cache collectionExistenceCheck; TTL/size knobs; reload-reset wiring
- goal: bounded positive-only `ConcurrentHashMap` cache eliminates 2 catalog round-trips per repo call; `createCollection` invalidates; `resetPerformanceConfig()` wired into `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches` via `getBean(MongoCollectionFactory.class)`.
- depends_on: [st-04, st-07]
- touches: [M/setters/MongoDBSetter.java, M/commands/modules/InfraPlaneBuildModulesCommand.java, T/setters/MongoDBSetterTest.java, T/repositories/LazyCollectionResolutionTest.java, T/commands/modules/ (build-modules test update)]
- inputs: [research/performance-audit.md F1/§2.1, remediation-design.md P1 (knob-resolution mechanism specified), setters/MongoDBSetter.java:230-293, commands/modules/InfraPlaneBuildModulesCommand.java:84-107]
- outputs: [knownNamespaces cache; volatile performanceConfig lazy via `InfraPlanePerformanceModule.resolve()` (:291); reset clears cache+config; tests: cached hit skips list calls, expiry re-checks, create invalidates, bound eviction, reset-on-rebuild]
- acceptance:
  - unit test proves second `getCollection` for same namespace does not invoke `listDatabaseNames`/`listCollectionNames` (counting fake client)
  - negative results never cached
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one class + command wiring + tests

### Step st-06 — Amortize `Saved*` sweep + atomic `getIfPresent` + `addBatch` (P2 + C7)

- id: st-06
- stage: implementation
- title: sweep-interval gate, single-pass size bound, getIfPresent, bulk add
- goal: `tryToClear()` gated by `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`; `enforceSizeBound` single-pass O(n log n); atomic `getIfPresent` used by `QuickEntitiesAccess`; `addBatch` for st-15b; declared residency bound `O(maxSize + sweepInterval × addRate)` in class comments.
- depends_on: [st-07]
- touches: [M/tools/saved_entities/Saved{Services,Configs,ServiceReports,Tokens}.java, M/tools/QuickEntitiesAccess.java, T/tools/saved_entities/*, T/tools/ServicePermissionResolutionTest.java]
- inputs: [research/performance-audit.md F2, research/concurrency-audit.md F7, remediation-design.md P2/C7, tools/saved_entities/SavedServices.java:44-163]
- outputs: [sweep gate + lastSweep stamp; bounded enforceSizeBound; getIfPresent on 4 caches; QuickEntitiesAccess uses it; addBatch; tests: ≤1 sweep per interval, atomic getIfPresent, batch add]]
- acceptance:
  - test: N rapid `get` calls trigger ≤1 sweep; LRU ordering preserved
  - existing `SavedEntitiesCacheConcurrencyTest`, `SavedEntitiesBoundsTest` green
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: four near-identical classes + one caller — one concern

### Step st-11 — `char[]` secret hygiene (C6) — AFTER st-04 (shares loader files)

- id: st-11
- stage: implementation
- title: wipe secret intermediates; char[] path in AdditionalSecrets_Loader
- goal: `AdditionalSecrets_Loader`/`AdditionalVaultSecrets_EnvLoader` use `char[]` end-to-end with `finally` wipes; `MongoDBSetter` keeps the two DRIVER-FORCED `new String` conversions (`MongoCredential.createCredential(String,String,char[])` — verified signature) but wipes intermediate arrays and documents why; sweep `toString()`/logs for `@Sensitive` leaks.
- depends_on: [st-04, st-05]
- touches: [M/loaders/remote/AdditionalSecrets_Loader.java, M/loaders/env/AdditionalVaultSecrets_EnvLoader.java, M/setters/MongoDBSetter.java, T/loaders/remote/AdditionalSecrets_LoaderTest.java, T/loaders/env/AdditionalVaultSecrets_EnvLoaderTest.java, T/setters/MongoDBSetterTest.java]
- inputs: [research/concurrency-audit.md F12, remediation-design.md C6 (driver-forced Strings documented), setters/MongoDBSetter.java:110-135]
- outputs: [char[] intermediates wiped; no NEW `new String` on secret material beyond the two documented driver-forced ones; tests assert secret-store contents unchanged]
- acceptance:
  - `grep -n "new String" M/loaders/remote/AdditionalSecrets_Loader.java` → none on secret material; `MongoDBSetter.java` → only the two documented credential conversions remain
  - `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=AdditionalSecrets_LoaderTest` + `MongoDBSetterTest` green; `clean verify` green
- size: two loader files + setter + tests

### Step st-12 — Request-size caps on universal `*-many` endpoints (S5 enforcement)

- id: st-12
- stage: implementation
- title: enforce MAX_IDS/MAX_DOCUMENTS/MAX_INDEXES caps in Universal_Service
- goal: reject oversized lists with WARNING before any Mongo work.
- depends_on: [st-07, st-04, st-09]
- touches: [M/services/Universal_Service.java, T/services/UniversalService*Test.java]
- inputs: [research/api-security-audit.md §3.5, remediation-design.md S5, services/Universal_Service.java]
- outputs: [cap checks at service entry; tests: at-cap passes, cap+1 rejected WARNING before repo call (fake repo counter), create-collection index cap]]
- acceptance:
  - rejection happens before repository invocation
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one service class

### Step st-13 — Input validation: db/collection names, `place-many` `_id`s, no-match honesty (S6)

- id: st-13
- stage: implementation
- title: namespace validation + per-doc _id check + matched-count honesty
- goal: length/blank/control-char guard on `dataBaseName`/`collectionName` (WARNING not EXCEPTION); `placeMany` validates every doc has string `_id` (whole-request WARNING); universal `removeById`/`replaceById` report WARNING on 0 matches.
- depends_on: [st-05, st-12, st-09]
- touches: [M/services/Universal_Service.java, M/repositories/implementations/Universal_RepositoryImpl.java, T/services/UniversalService*Test.java, T/repositories/Universal*Test.java]
- inputs: [research/api-security-audit.md §2.4/§3.3/§3.6, remediation-design.md S6, setters/MongoDBSetter.java:272-293]
- outputs: [validation helpers + tests; honest no-match LogStatus on universal remove/replace]]
- acceptance:
  - illegal/over-length names → WARNING, no Mongo call
  - `place-many` doc without `_id` → whole-request WARNING
  - no-match remove/replace → WARNING not silent success
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one service+repository concern

### Step st-33 — Universal `place()`/`placeMany` single-write (perf F6 / concurrency F4 universal domain)

- id: st-33
- stage: implementation
- title: drop find-then-insert pre-check; rely on unique _id + duplicate-key mapping
- goal: `Universal_RepositoryImpl.place`/`placeMany` stop doing `find().first()` existence pre-checks; duplicate `_id` surfaces as WARNING via st-08-style mapping (coordinate exception mapping with st-09's bulk path — single ops use `MongoWriteException` code 11000).
- depends_on: [st-09, st-12, st-13]
- touches: [M/repositories/implementations/Universal_RepositoryImpl.java, M/services/Universal_Service.java (message pass-through if needed), T/repositories/Universal*Test.java, T/services/UniversalService*Test.java]
- inputs: [research/performance-audit.md F6/§2.3, research/concurrency-audit.md F4, remediation-design.md S6-last-bullet, Universal_RepositoryImpl.java:289-336]
- outputs: [single insertOne path; duplicate→WARNING "already exists"; tests: dup place, concurrent-place simulation]]
- acceptance:
  - no `find().first()` pre-check in universal place paths; dup `_id` → WARNING not EXCEPTION
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one repository concern

### Step st-14 — Evict-before-write cache ordering in entity repositories (C3)

- id: st-14
- stage: implementation
- title: Saved*.delete before Mongo op for replace/remove
- goal: close ghost-authorization window; failed Mongo op self-heals via read-through repopulation.
- depends_on: [st-08]
- touches: [M/repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java, T/repositories/ (ordering tests)]
- inputs: [research/concurrency-audit.md F3, remediation-design.md C3]
- outputs: [delete-then-write ordering on removeById/replaceById; place unchanged+documented; tests: cache miss→DB refetch after simulated write failure]]
- acceptance:
  - code inspection: no `Saved*.update/delete` after Mongo op on security-relevant paths
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: four repositories, one ordering concern

### Step st-15a — Batch fetch seam on entity repositories (P5 part 1)

- id: st-15a
- stage: implementation
- title: fetchByIds on four entity repos + fakes + repo tests
- goal: `fetchByIds(List<String>)` chunked `Filters.in("_id",…)` by `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` on all four `*RepositoryInt` seams + impls; mirrored in ALL `Fake*Repository` doubles; repo tests.
- depends_on: [st-08, st-14]
- touches: [M/repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java, M/repositories/*Int seams (interfaces), T/execution/Fake{Configs,Services,ServiceReports,Tokens}Repository.java, T/repositories/ (new batch-fetch tests)]
- inputs: [research/performance-audit.md F5, remediation-design.md P5, repositories interfaces, Universal_RepositoryImpl.java:196-228 (in-chunk precedent)]
- outputs: [batch fetch per repo; fakes mirrored (compiler-enforced); tests: chunking, missing ids, empty list]]
- acceptance:
  - every new `*RepositoryInt` method mirrored in in-memory impls (repo rule)
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: repository seam + fakes — one concern

### Step st-15b — Chunked reload refetch in `SavedEntitiesReloadTask` (P5 part 2)

- id: st-15b
- stage: implementation
- title: reload uses batch fetch + addBatch
- goal: reload issues ⌈N/batch⌉ fetches not N; uses st-06 `addBatch`; progress/cancel checkpoints per chunk.
- depends_on: [st-15a, st-06, st-04]
- touches: [M/execution/{SavedEntitiesReloadTask,SavedEntitiesReloadWorkload,Saved*StoreAdapter,SavedEntityStoreInt}.java, T/execution/SavedEntitiesReload*Test.java, T/execution/FakeSavedEntityStore.java]
- inputs: [research/performance-audit.md §2.4, remediation-design.md P5, execution/SavedEntitiesReloadTask.java:124-156]
- outputs: [chunked refetch; store-seam extension if needed (default method or adapter change); tests: N ids → ⌈N/batch⌉ fetches (fake counting)]]
- acceptance:
  - test proves batch fetch count; cancellation still honored per chunk
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: executor task + store seam — one concern

### Step st-29 — GridFS concurrency hardening (C9/F6 — fix now)

- id: st-29
- stage: implementation
- title: eager stream-open, mid-stream failure honesty, overwrite-race tests
- goal: resolve `GridFSDownloadStream` BEFORE response commit (shrink find→commit window); wrap `transferTo` so mid-stream failure logs EXCEPTION loudly; overwrite-loser gets clean result; document residual delete-during-read.
- depends_on: [st-09, st-13, st-33]
- touches: [M/repositories/implementations/Universal_RepositoryImpl.java, M/controllers/Universal_Controller.java, M/services/Universal_Service.java, T/repositories/UniversalBinaryRepositoryTest.java, T/controllers/ (binary controller test update)]
- inputs: [research/concurrency-audit.md F6, remediation-design.md C9, Universal_RepositoryImpl.java:879-1130, Universal_Controller.java:314-414]
- outputs: [eager stream resolution; abort/log on mid-stream failure; overwrite race test; residual documented in code comments (docs in st-26)]]
- acceptance:
  - test: stream-open failure → error result before 200 commit; mid-stream failure logged EXCEPTION
  - concurrent-overwrite test: loser aborts cleanly via unique index
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one repository+controller concern

### Step st-18 — Strip `authHashKey` from service REST responses (S1 safe sub-fix) — BEFORE st-17

- id: st-18
- stage: implementation
- title: sanitize Service_Model authHashKey at controller-facing boundary
- goal: `fetch-by-id` (and echoing write responses) never return `authHashKey`; internal security paths keep full cached model.
- depends_on: [st-04]
- touches: [M/services/Services_Service.java, M/models/service/Service_Model.java (copy helper if needed), T/services/ServicesServiceSanitizeTest.java (new)]
- inputs: [research/api-security-audit.md §3.2, remediation-design.md S1-safe-1, models/service/Service_Model.java:15]
- outputs: [response copy with authHashKey nulled; tests: fetchById result sanitized while isServiceAuthorized still works via cache]]
- acceptance:
  - test proves sanitized response + unaffected auth path
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one service + model helper

### Step st-23 — Paginated `fetch-owned-list` variants (A3) — NOT gated on st-17

- id: st-23
- stage: implementation
- title: optional limit/cursor on configs + service-reports owned lists
- goal: additive `?limit=&cursor=` pagination over owned-id list, post ownership/`isActive` filter; short pages documented.
- depends_on: [st-01, st-02, st-04]
- touches: [M/controllers/{Configs,ServiceReports}_Controller.java, M/services/{Configs,ServiceReports}_Service.java, T/services/, T/controllers/]
- inputs: [research/api-security-audit.md §4.4/§3.6, remediation-design.md A3, models/universal/UniversalScanCursor.java]
- outputs: [optional params (BC-safe); page semantics documented; tests: page1/page2/exhaustion/denial]]
- acceptance:
  - disjoint pages cover all owned items; unauthorized unchanged
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: two services+controllers, one concern
- note: deliberately does NOT depend on decision-gated st-17; st-17 depends on st-23 instead (shared service files serialized in that direction).

### Step st-17 — Management-collection write allowlist (S1 core) — BLOCKED pending D1/D2

- id: st-17
- stage: implementation
- title: INFRA_PLANE_MANAGEMENT_WRITERS gate on 12 management write/remove endpoints
- goal: `hasPermittionForManagementWrite` guard = isServiceAuthorized + collection WRITE grant + allowlist membership (fail-closed per D1); self-modify guard per D2; stats row already owned by st-07.
- depends_on: [st-04, st-14, st-18, st-23]
- touches: [M/security/SecurityController.java, M/services/{Services,Configs,Tokens,ServiceReports}_Service.java, T/security/SecurityControllerManagementWriteTest.java (NEW — distinct from st-24's file), T/services/ManagementWrite*Test.java (new)]
- inputs: [research/api-security-audit.md §3.1, remediation-design.md S1 + decisions D1/D2, security/SecurityController.java:35-82 precedent]
- outputs: [guard + wiring; deny-path tests: non-allowlisted, unset-env, self-write, allowlisted-happy; READ/fetch-owned unaffected]]
- acceptance:
  - non-allowlisted service with collection WRITE → SECURITY denial on all 12 endpoints
  - unset env → deny all (or D1-approved semantics)
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one guard + four service wirings — split per-service if >1 session needed (record deviation)
- status-note: BLOCKED-pending-decision D1/D2.

### Step st-22 — `POST /universal/count-by-time-range` (A1) — ordered after st-16 (shared file)

- id: st-22
- stage: implementation
- title: new universal count endpoint with READ coverage
- goal: `countDocuments` equivalent of time-range scan; same READ permission as `fetch-docs-by-time-range`.
- depends_on: [st-09, st-13, st-33, st-29]
- touches: [M/modules/EndPointModule.java, M/controllers/Universal_Controller.java, M/services/Universal_Service.java, M/repositories/implementations/Universal_RepositoryImpl.java (+Int seam), expl/downstream/rest-api.example.http, T/ (controller+service+repo tests)]
- inputs: [research/api-security-audit.md §4.3, remediation-design.md A1, models/universal/TimeRangeScanRequest.java, Universal_RepositoryImpl.java:734-841]
- outputs: [endPoint constant; POST mapping; READ-gated service method; repo countDocuments same range filter; mirrored fakes; expl http entry; tests incl. denial]]
- acceptance:
  - count matches scan cardinality on fixtures; unauthorized → SECURITY denial
  - every new repo seam method mirrored in test doubles
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one endpoint vertical — one concern
- status-note: serialized AFTER st-29 in the universal-file chain (st-09 → st-12 → st-13 → st-33 → st-29 → st-22 → st-16). Decision-independent — does NOT wait on BLOCKED st-16; st-16 now depends on st-22 instead (edge reversed per r2 critic).

### Step st-16 — Scan-index creation policy (P4) — BLOCKED pending D6

- id: st-16
- stage: implementation
- title: INFRA_PLANE_SCAN_INDEX_POLICY/FIELDS env-gated auto-index + bounded map
- goal: stop unconditional permanent index creation; bound `ensuredScanIndexes` at `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`.
- depends_on: [st-09, st-13, st-33, st-29, st-22]
- touches: [M/repositories/implementations/Universal_RepositoryImpl.java, T/repositories/UniversalScanRepositoryTest.java]
- inputs: [research/performance-audit.md F4, remediation-design.md P4 + decision D6, Universal_RepositoryImpl.java:92,746-747,819-841]
- outputs: [per-call env policy read (ADMIN_DATABASES precedent); map size cap; tests for auto/allowlist/never modes]]
- acceptance:
  - `never`/non-allowlisted field → no createIndex, scan executes with one-time WARNING
  - map bounded; `clean verify` green
- size: one repository concern
- status-note: BLOCKED-pending-decision D6.

### Step st-19 — Token surface normalization (S4/A5) — BLOCKED pending D5

- id: st-19
- stage: implementation
- title: raw token _id convention + @RequestParam id transport
- goal: implement D5 decision — recommended: raw `_id` everywhere (server stops hashing `Id` header in approve — SDK wire format IDENTICAL, no SDK follow-up needed); `id` header→`@RequestParam` on CRUD (SDK doesn't call CRUD — verified); document oracle-only status + data-migration note for hashed docs.
- depends_on: [st-04, st-17, st-15a]
- touches: [M/controllers/Tokens_Controller.java, M/services/Tokens_Service.java, M/repositories/implementations/Tokens_RepositoryImpl.java (read-side only unless D5=hashed), T/ (token tests)]
- inputs: [research/api-security-audit.md §3.3/§5 + SDK contract (AdditionlRequestsBuilder.java:29-60, InfraPlaneAdapter.java:653-689), remediation-design.md S4 + decision D5, controllers/Tokens_Controller.java:33-116]
- outputs: [consistent id transport + hash convention; approve aligned; docs note (st-26)]]
- acceptance:
  - all token endpoints use same transport; hash handling consistent with chosen `_id` convention
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one controller+service concern
- status-note: BLOCKED-pending-decision D5.

### Step st-20 — Transport auth filter + env-gated auth-failure lockout (A6 + S2/D4) — BLOCKED pending D4/D8

- id: st-20
- stage: implementation
- title: OncePerRequestFilter credential extraction + optional failure lockout
- goal: single choke point hashing `Auth-Clear-Key` into request attribute (service-layer checks remain); optional bounded per-service failure counter + lockout window (knobs via builder if approved).
- depends_on: [st-04, st-07, st-17]
- touches: [M/security/ (new filter + WebMvcConfigurer registration class — do NOT edit `SpringBootApplicationRunner.java`, owned by st-31), M/security/SecurityController.java, T/security/ (filter+lockout tests)]
- inputs: [research/api-security-audit.md §3.2/§4.8, remediation-design.md S2/A6 + decisions D4/D8]
- outputs: [filter for /infra-plane/**; lockout bounded (max ids, window, duration); tests: lockout triggers/resets/bypass]]
- acceptance:
  - filter extracts+hashes once; service behavior unchanged
  - lockout (if D4=implement): N failures → temporary deny + SECURITY log; bounded memory
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: one new component + security integration — may split filter vs lockout (st-20a/b) at execution
- status-note: BLOCKED-pending-decision D4/D8.

### Step st-30 — TLS-disabled boot warning + stats line (S2 safe part)

- id: st-30
- stage: implementation
- title: warn when effective TLS is off; tlsEnabled stats row
- goal: at boot (and in `InfraPlanePerformanceStatsCommand` output) surface whether transport TLS is enabled via core `NetworkModule`/environment accessor; WARNING log if disabled; doc note deferred to st-26. If no readable accessor exists, record the gap and document requirement only — do NOT invent a detector.
- depends_on: [st-07]
- touches: [M/modules/SpringRuntimeModule.java or M/Main.java (boot warning site — verify best location), M/commands/status/InfraPlanePerformanceStatsCommand.java, T/ (warning/stats tests)]
- inputs: [research/api-security-audit.md §3.2, remediation-design.md S2-safe-now, sdks/core NetworkModule (read-only root — find TLS flag accessor)]
- outputs: [boot WARNING when TLS disabled; stats `tlsEnabled` line; fallback documented if accessor absent]]
- acceptance:
  - code inspection: warning path exists and is honest about what it reads
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: small cross-cutting check — one concern

---

## Step group C — test-gap coverage, stress tests, docs, audit, publication

### Step st-24 — Security-layer unit tests (SecurityController + ValidateAction + QuickEntitiesAccess)

- id: st-24
- stage: tests
- title: direct tests for ownership/permission methods
- goal: cover `approveConfigOwnerShip`, `approveServiceReportOwnerShip`, `approveTokenOwnerShip`, `hasPermittionForActionInCollection`, `hasAccessForConfig`, `hasAccessForServiceReport`, `isAuthorizedTokenUsage`, all `ValidateAction` branches, `QuickEntitiesAccess` fetch paths — happy/wrong-owner/inactive/null/absent per branch.
- depends_on: [st-02, st-06, st-14, st-32]
- touches: [T/security/SecurityControllerOwnershipMethodsTest.java (NEW file — deliberately NOT SecurityControllerTest.java to avoid collision with st-17's additions), T/security/ValidateActionTest.java (new), T/tools/QuickEntitiesAccessTest.java (new if absent)]
- inputs: [research/surface-drift-audit.md §4.2, security/SecurityController.java:84-270, security/ValidateAction.java, remediation-design.md S3.3]
- outputs: [branch-complete test matrix; certifies st-32's fixed ValidateAction behavior]]
- acceptance:
  - every public method in SecurityController + ValidateAction has ≥1 test per branch
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: test-only; split security vs validateaction if needed

### Step st-35 — CRUD services + entity repositories tests

- id: st-35
- stage: tests
- title: service+repo tests for Configs/Services/Tokens/ServiceReports + Base
- goal: `Configs_Service`, `Services_Service`, `Tokens_Service`, `ServiceReports_Service`, `Base_Service` tests (incl. st-01/st-02/st-08/st-14/st-18 landed behavior); repo tests for the four entity impls post-st-08/st-14 (ordering, honesty, batch seam from st-15a).
- depends_on: [st-01, st-02, st-08, st-14, st-15a, st-18, st-23]
- touches: [T/services/{Configs,Services,Tokens,ServiceReports,Base}Service*Test.java (new), T/repositories/{Configs,Services,Tokens,ServiceReports}*Test.java (new/extend)]
- inputs: [research/surface-drift-audit.md §4.2, services/*.java, repositories/implementations/*_RepositoryImpl.java]
- outputs: [service tests per endpoint method (authz deny + happy paths via fakes); repo tests for write honesty/ordering/batch]]
- acceptance:
  - every public service method has deny+happy coverage; every repo write path tested
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: large test-only step — split per-domain (services vs repos) at execution if needed; record deviation
- status-note: ordering risk — if BLOCKED st-17 lands AFTER this step, its management-write guard may invalidate service-test assertions written here; st-17 owns keeping these tests green (update assertions in its own step). Declined D1/D2 → no impact.

### Step st-36 — Controllers, commands, loaders, misc unit tests

- id: st-36
- stage: tests
- title: remaining coverage gaps — 5 controllers, 15 entities commands, L2DataLoadController, EndPointModule, models
- goal: controller tests for `Base_Controller`, `Configs_Controller`, `Services_Controller`, `Tokens_Controller`, `ServiceReports_Controller`; command-wrapper tests for `commands/entities/{list,purge,reload}/*` (15 classes); `L2DataLoadController`, `L1CommandSetter`, `EndPointModule`, `InfraPlaneVersion`, model POJO validation tests.
- depends_on: [st-04, st-21, st-22, st-23, st-29, st-30, st-31, st-33] — all NON-blocked; BLOCKED steps are NOT dependencies (landed-steps semantics per preamble): if st-16/st-17/st-19/st-20 land, they own updating any test assertions their behavior changes invalidate (each carries its own tests); if declined, nothing to do.
- touches: [T/controllers/ (new per-controller tests), T/commands/entities/ (new), T/loaders/L2DataLoadControllerTest.java (new), T/modules/EndPointModuleTest.java (new), T/models/ (new)]
- inputs: [research/surface-drift-audit.md §4.2 full gap table, controllers/*.java, commands/entities/**, loaders/L2DataLoadController.java]
- outputs: [controller mapping/auth-header tests; command registration+processing tests; loader orchestration tests; model validation tests]
- acceptance:
  - every previously-untested class in the gap table has ≥1 test
  - explicitly deferred items (if any) recorded in STATUS.md deviation log with rationale
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green
- size: largest test step — split per-area (controllers / commands / loaders+models) into st-36a/b/c at execution if needed; record deviation

### Step st-25 — JCStress scenarios for new concurrency surfaces

- id: st-25
- stage: tests
- title: stress tests — config holder publication, saved-sweep gate, runresult eviction, GridFS stream race
- goal: `@JCStressTest` classes under `T/jcstress/`: concurrent `publish`/`config()` readers (no torn state); `Saved*` get/add during sweep gate; `RunResultCollector` bound eviction vs `awaitResult`; optional GridFS find-vs-delete interleaving (hermetic fake).
- depends_on: [st-04, st-06, st-10, st-29]
- touches: [T/jcstress/ (new files only)]
- inputs: [research/concurrency-audit.md §4.6, existing T/jcstress/SavedEntitiesCacheStressTest.java + InfraPlanePerformanceModuleSecurityStressTest.java templates, pom.xml:273-316]
- outputs: [new jcstress classes; smoke-run evidence in STATUS.md]
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml -Pjcstress verify -Djcstress.iters=1 -Djcstress.time=50` completes; verdicts recorded (INTERESTING characterized, not ignored)
- size: test-only, one package
- note: BLOCKED on the core-engine listener-threading open question for the runresult scenario — may ship the other three scenarios first and record the deferral.

### Step st-26 — Documentation updates (docs gate)

- id: st-26
- stage: docs
- title: sync docs with landed behavior + new env vars + security model + expl
- goal: update `docs/service/security-model.md` (constant-time compare drift, cache-coherence contract S7, management-writers allowlist, token oracle status, GridFS residual C9), `docs/api/interfaces/endpoints.md` (count endpoint →48, pagination params, token transport), `docs/2.0.0/arguments/` pages for EVERY new env var (7 builder knobs + 4 per-call keys documented even though per-call), `expl/environment/` scenario files, `expl/downstream/rest-api.example.http` (count-by-time-range contract), docker preset `infra-plane.env` files (commented new vars), CHANGELOG.md, remove stale `// TEMPORALLY NO SECURE LAYERS` comment (Universal_Controller.java:37), fix stale "18 variables"→actual count in 5 doc locations (surface-drift §3.1).
- depends_on: [st-01, st-02, st-03, st-04, st-05, st-06, st-07, st-08, st-09, st-10, st-11, st-12, st-13, st-14, st-15a, st-15b, st-18, st-21, st-22, st-23, st-29, st-30, st-31, st-32, st-33, st-34] — **landed-steps semantics:** every NON-blocked implementation step must be DONE; BLOCKED steps (st-16, st-17, st-19, st-20) are included ONLY if they reach DONE — a declined/deferred decision excludes them (docs simply don't cover unlanded behavior). st-24/st-25/st-35/st-36 are test-stage and may still be in flight; docs verify against landed code at acceptance time regardless.
- touches: [docs/**, expl/**, docker/**/infra-plane.env, docker/env-presets/*/infra-plane.env, CHANGELOG.md, M/controllers/Universal_Controller.java (comment only)]
- inputs: [research/api-security-audit.md §3.6/§5, research/surface-drift-audit.md §3, remediation-design.md, all landed code]
- outputs: [docs describe ACTUAL landed code; every env var has argument page + expl + preset entries; Last verified footers accurate; rest-api.example.http includes new endpoint]
- acceptance:
  - `bash tools/docs/check-docs.sh` green
  - every new `INFRA_PLANE_*` var has exactly one argument page + expl + preset entries (mirror surface-drift §1.2 method)
  - no doc claims planned-but-unlanded behavior
- size: docs sweep — split env-var pages vs prose if large; record deviation

### Step st-27 — Config-consistency audit artifacts + STATUS finalization

- id: st-27
- stage: docs
- title: end-of-task env/config audit record (§11 protocol)
- goal: audit note verifying every tunable has module+stats+reload path; no dead/missing env vars across code/docs/expl/presets; deferred knobs (Mongo pool) recorded.
- depends_on: [st-26]
- touches: [plan/infra-audit-hardening/ only]
- inputs: [research/surface-drift-audit.md §1-2 method, knob ownership table above]
- outputs: [config-consistency audit artifact; STATUS.md step table fully populated]
- acceptance:
  - audit artifact lists every env var with parse site + doc + expl + preset coverage matrix
  - `bash tools/docs/check-docs.sh` green
- size: one audit artifact

### Step st-28 — Publication: split local commits by concern (GATED)

- id: st-28
- stage: implementation
- title: local commits on main-dev grouped by concern
- goal: commit landed work in logical commits (security / concurrency / performance+config / API additions / tests / docs) per protocol §1; NO push, NO PR.
- depends_on: [st-24, st-25, st-26, st-27, st-35, st-36] — landed-steps semantics apply transitively via st-26/st-36; declined BLOCKED decisions never block publication of landed work.
- touches: [git index only]
- inputs: [protocol §1 commit grouping, STATUS.md deviation log]
- outputs: [local commits on main-dev; publication record in STATUS.md]
- acceptance:
  - `git log --oneline main-dev` shows concern-separated commits, capitalized messages ending in period
  - `git status` clean; nothing pushed
  - explicit user request confirmed before executing
- size: publication step
- status-note: executes only on explicit user request; otherwise PENDING.

---

## Dependency summary / wave guidance

- **Group A (parallel-safe):** st-01, st-03, st-07, st-08, st-09, st-21, st-31, st-32, st-34 — disjoint touches. (st-10 moved to Group B: shares `SavedEntitiesExecutor.java` with st-04.)
- **Group B head:** st-02 (after st-01 + st-08 — shared `ServiceReports_Service.java`/`ServiceReports_RepositoryImpl.java`), st-04 (after st-03).
- **Group B:** st-05 (after st-04 — shared `MongoDBSetter.java`), st-06 (after st-07), st-10 (after st-04 — shared `SavedEntitiesExecutor.java`), st-11 (after st-04,st-05), st-12 (after st-07,st-04,st-09 — shared `Universal_Service.java`), st-13 (after st-05,st-12,st-09), st-14 (after st-08), st-15a (after st-08,st-14), st-15b (after st-15a,st-06,st-04 — shared `SavedEntitiesReloadGuardTest.java`), st-18 (after st-04), st-23 (after st-01,st-02,st-04), st-30 (after st-07).
- **Universal-file linear chain** (all share `Universal_RepositoryImpl.java`/`Universal_Service.java`/`Universal_Controller.java` — strictly serialized): **st-09 → st-12 → st-13 → st-33 → st-29 → st-22 → st-16(BLOCKED on D6, lands last)**.
- **Decision-gated:** st-17 BLOCKED (after st-04,st-14,st-18,st-23) → st-19 BLOCKED (after st-04,st-17,st-15a — also shares `Tokens_RepositoryImpl.java` with st-15a) → st-20 BLOCKED (after st-04,st-07,st-17). No non-blocked step depends on any BLOCKED step. st-35 additionally depends on st-23 (shared `T/services/` test glob).
- **Group C:** st-24 (after st-02,st-06,st-14,st-32), st-25 (after st-04,st-06,st-10,st-29), st-35, st-36, st-26 (landed-steps semantics over all impl), st-27, st-28.

## Open questions carried forward

- Core engine listener threading (concurrency §5) — needed before st-10/st-25 sign-off.
- Deployment topology (single vs multi instance) — documented limitation.
- Mongo `listDatabases` privilege assumption — confirm vs deployment.
- Management-collection WRITE grants in real deployments — S1 exposure.
- D1–D12 decision ledger (remediation-design §5) gates st-16, st-17, st-19, st-20 (and transitively st-22 via st-16, st-19/st-20 via st-17).
- Deferred: Mongo pool knobs, generic query endpoint (rejected — A2b), per-item bulk results, multi-instance invalidation, auth-protocol hardening (BC veto).

---

### Step st-18b — Sanitize `authHashKey` on universal Document responses (plan amendment, S1/D12 extension)

- id: st-18b
- group: B
- goal: universal REST endpoints that return raw Mongo `Document`s must not expose `authHashKey` when the resolved namespace is the configured services collection.
- depends_on: [st-18, st-13] (namespace guard + sanitizedCopy precedent landed)
- touches: [`infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java`, `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/` (new test), possibly a small shared redaction helper — keep inside touches]
- inputs: [S1 leak path, st-18 sanitizedCopy precedent, MongoDBConfig services-collection names]
- outputs: [Document responses with authHashKey redacted for services-collection targets; tests]
- acceptance:
  - fetch-by-id / fetch-many-by-id / fetch-docs-by-time-range (and any other universal Document-returning path on the services collection) never emit `authHashKey` in response Documents
  - redaction applies only when resolved (dataBaseName, collectionName) == configured services collection; other collections untouched
  - internal/auth paths unaffected; ProcessingResult/LogStatus discipline; tests cover hit + miss + nested/array docs
- size: small
- status-note: added 2026-12-22 after st-18 review (reviews/st-18-review.md finding 1).

---

### Step st-17b — Management-writer allowlist on universal writes (plan amendment, D1 extension)

- id: st-17b
- group: B
- goal: universal write endpoints must not bypass `INFRA_PLANE_MANAGEMENT_WRITERS` when the target namespace is a configured management collection (services/configs/tokens/serviceReports collections per MongoDBConfig).
- depends_on: [st-17, st-13] (allowlist helper + namespace guard landed)
- touches: [`infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java`, `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/SecurityController.java` (only if a shared helper is needed — prefer reuse), `infra-plane/src/test/java/io/github/dp3510/infra_plane/` new test file(s)]
- inputs: [D1 deny-all decision, st-17 hasPermittionForManagementWrite/isServiceInManagementWriters, MongoDBConfig collection names]
- outputs: [universal writes to management collections gated by allowlist; tests]
- acceptance:
  - every universal WRITE endpoint (place, place-many, replace-by-id, replace-many-by-id, remove-by-id, remove-many-by-id, upsert-by-id, increment-field, binary put/remove if they write) denies with SECURITY when target is a management collection and caller not in INFRA_PLANE_MANAGEMENT_WRITERS
  - non-management namespaces unaffected; READ endpoints unaffected (reads stay grant-gated; st-18b handles secret redaction)
  - deny-all when env unset (fail-closed); per-call env re-read; tests cover allow/deny/non-management/read-unaffected
- size: medium
- status-note: added 2026-12-22 after st-17 implementation flagged residual gap.

---

### Step st-24b — Null-guards on ownership/authz derefs (plan amendment, robustness)

- id: st-24b
- group: C
- goal: malformed cached models (null owned lists / permissions / dataBaseName / allowedServices / owners) must deny cleanly, never NPE→EXCEPTION.
- depends_on: [st-24, st-35]
- touches: [M/security/SecurityController.java, M/security/ValidateAction.java, T/security/ + T/services/ test additions within existing suites' globs]
- inputs: [reviews/st-24-review.md + st-35 review findings; approveServiceReportOwnerShip null-guard precedent]
- outputs: [null-safe guards returning SECURITY/false; tests per branch]
- acceptance:
  - every flagged deref path returns denial result, not exception
  - approveServiceReportOwnerShip behavior unchanged; tests cover each new guard
- size: small
- status-note: added 2026-12-22 from verified review findings.
