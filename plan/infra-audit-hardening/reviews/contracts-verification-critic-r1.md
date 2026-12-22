# Critic verdict — CONTRACT IMPLEMENTABILITY + VERIFICATION REALISM

- Lens: contract implementability + verification realism
- Plan reviewed: `plan/infra-audit-hardening/` @ 2026-12-22 (PLAN.md + sections/{remediation-design,step-decomposition,verification-ops-publication}.md + research/*.md), branch `main-dev`
- Verdict: **CHANGES_REQUESTED**

Every high-risk design was spot-checked against the real code. The plan is
substantially implementable and the verification commands are real and
CI-equivalent, but several spec gaps must be corrected before approval —
none require redesign.

## Verified implementable (evidence)

- **C2 immutable `MongoDBConfig` holder** — `modules/MongoDBModule.java:8-25`
  confirmed: exactly 10 `public static` non-volatile fields
  (`MONGO_DB_USE/HOST/PORT/AUTH`, `INFRASTRUCTURE_DATA_BASE_NAME`, 4
  collection names, `WERE_LOADED`). Loader writes field-by-field
  (`loaders/env/MongoDBModule_EnvLoader.java:26-37,75-86,145-156`) — the
  assemble-then-publish rewrite is feasible. 81 read sites across 14 files
  confirmed by grep.
- **P1 positive-existence cache** — `MongoCollectionFactory`
  (`setters/MongoDBSetter.java:212-234`) is a concrete singleton-nested
  class; `collectionExistenceCheck` (`:253-270`) runs
  `listDatabaseNames()`+`listCollectionNames()` per call as claimed;
  `createCollection` (`:304-340`) is the correct invalidation hook;
  `getGridFSBucket` (`:350-376`) shares the same check so the cache covers
  both paths. Bounded `ConcurrentHashMap` is implementable.
- **P2/C7 Saved\* amortized sweep + `getIfPresent`** — `tryToClear()`
  iterates all `lastActivity` keys on every `contains`/`get`/`add`/`update`
  (`tools/saved_entities/SavedServices.java:44-59,89-137`);
  `enforceSizeBound` is O(n²) (`:61-87`); the contains→get race is real
  (`tools/QuickEntitiesAccess.java:37,55,73,91`). All four caches are
  near-identical → one concern, four files. Feasible.
- **S1 management-writers allowlist** — precedent confirmed:
  `SecurityController.ADMIN_DATABASES_ENV_KEY` + per-call env read
  (`security/SecurityController.java:35-82`),
  `hasPermittionForActionInCollection` (`:179-188`),
  `isServiceAuthorized` (`:149-177`). `LxEnvironmentInt.get/isSet/
  parseString/parseInt/parseLong/parseBoolean/parseCharArray` all exist
  (core `LxEnvironmentInt.java:34-172`). Fail-closed semantics match.
- **S5/P3 request caps** — controller signatures take
  `@RequestBody List<String> ids` / `List<Document> documents`
  (`controllers/Universal_Controller.java:66,96,153,177,262`); every
  `Universal_Service` method funnels through a single
  `hasPermittionForActionInCollection`/`hasPermittionToCreateCollection`
  check then the repository — cap checks slot in cleanly before repo work.
- **A4 `@ControllerAdvice`** — no existing advice/handler anywhere in
  `src/`; controllers return `ProcessingResult<T>` bodies directly, so a
  `@RestControllerAdvice` emitting the same envelope is feasible.
  `fetchBinary`'s `ResponseEntity<Object>` path is unaffected.
- **C5 ordered bulkWrite + committed counts** — `bulkWrite(ops,
  new BulkWriteOptions().ordered(false))` confirmed at
  `Universal_RepositoryImpl.java:327,399`; chunked `deleteMany` at `:677`.
  Driver on classpath is mongodb-driver-sync **5.13.0** (Boot 4.2.0 BOM;
  verified in `~/.m2`). Ordered-mode committed-prefix is inferable from
  `MongoBulkWriteException.getWriteErrors()` indices — implementable;
  see finding 6 for naming precision.
- **C1 cached-model mutation** — `ServiceReports_Service.java:165-168`
  calls `setContent` on the `QuickEntitiesAccess` result; repo
  `fetchById` builds `new ServiceReport_Model()` fresh
  (`ServiceReports_RepositoryImpl.java:74`) — the plan's "verify at impl"
  hedge resolves positively.
- **st-01 fetchOwnedList bug** — confirmed: authorized path falls through
  to `ProcessingResult.error(SECURITY)` with no success return
  (`ServiceReports_Service.java:132-156`); `fetchOwnedById` denies at
  `LogStatus.WARNING` (`:125`).
- **C4 TOCTOU/false-success** — find-then-write + ignored
  `UpdateResult`/`DeleteResult` confirmed in
  `ServiceReports_RepositoryImpl.java:105-176` and
  `Services_RepositoryImpl.java` (`insertOne`→`SavedServices.update`
  post-write at ~:235-238; `replaceOne`/`deleteOne` results discarded).
- **C8 clear-all** — `results.clear()` at `RUN_RESULT_MAP_BOUND` confirmed
  (`execution/SavedEntitiesExecutor.java` ~:315).
- **C6 secrets** — `requireText` returns `String`
  (`loaders/remote/AdditionalSecrets_Loader.java:35-44`);
  `new String(char[])` at `MongoDBSetter.java:125-126` confirmed.
- **P5 batch reload** — `SavedEntitiesReloadTask` iterates
  `store.refetchItem(entityId)` per id (`:124-156`);
  `SavedEntityStoreInt.refetchItem` seam exists (`:37`) — the plan's
  "extend the store seam" preference is the right call; in-memory fakes
  (`execution/Fake*Repository.java`) exist for mirroring.
- **A1 count endpoint** — `TimeRangeScanRequest` (timeField/from/to/
  limit/cursor) is reusable; `countDocuments` + `Filters` are driver
  API; `EndPointModule` constant + controller + service + repo + Int-seam
  - fake-mirror pattern all present.
- **S4 token asymmetry** — `@RequestHeader("id")` on exist/fetch/remove
  vs `@RequestParam("endPoint")` on approve confirmed
  (`controllers/Tokens_Controller.java:37,50,90,106`).
- **P6 servlet pins** — `SpringBootApplicationRunner.DEFAULT_PROPERTIES`
  `Map.of` exists (`modules/SpringBootApplicationRunner.java:19-22`).
- **Verification commands — all real:**
  - `infra-plane/pom.xml`: surefire 3.7.0 (`:206-213`), JaCoCo
    `prepare-agent`+`report` bound to `test` (`:215-233`), `-Xlint:all
    -Werror` on main AND test compile (`:177-203`), enforcer Java
    `[21,22)` (`:151-156`), `jcstress` profile bound to `verify` with
    `-Djcstress.iters/-Djcstress.time/-Djcstress.forks` overridable
    (`:273-316`); `-t io.github.dp3510.infra_plane.jcstress` matches the
    actual test package.
  - `mvn clean verify` does NOT run jcstress (profile-gated) — plan
    states this correctly.
  - `tools/docs/check-docs.sh` exists, runs markdownlint + check-links +
    mermaid + freshness (4 stages), `set -euo pipefail`.
  - `.github/workflows/ci.yml`: `verify` job = whitespace + core install
    (`core-repo/core/pom.xml`) + `mvn -B -ntp -f ./infra-plane/pom.xml
    clean verify`; `docs` job = `npm ci --prefix tools/docs` +
    `check-docs.sh`; internal branches indeed get no CI (workflow comment
    `:138-145` prescribes exactly the local commands the plan lists).
  - Core prereq path `/home/main/Projects/Repositories/own/sdks/core/
    core/pom.xml` exists.
  - 54 test files; `iperf-stats` command + `L2DataLoadController`
    builder-registry keys + `invalidatePerformanceCaches` reload path
    (`InfraPlaneBuildModulesCommand.java:80-110`) all confirmed — the §7
    knob-wiring contract is real and followed by precedent
    (`Universal_RepositoryImpl.resetPerformanceConfig():1147`).

## Findings (ordered by severity)

1. **MEDIUM — st-04 `touches` omits three `MongoDBModule` reader files;
   file counts inaccurate.** `step-decomposition.md` st-04 lists
   "M/services/*.java (6 files), M/repositories/implementations/*.java
   (5 files), MongoDBSetter, MongoStatusCommand, SavedEntitiesExecutor,
   security/*". Actual readers (grep `MongoDBModule\.`): 4 services
   (ServiceReports/Configs/Services/Tokens — `Universal_Service` does not
   read it), 4 repository impls (same four — `Universal_RepositoryImpl`
   does not read it), plus **`loaders/env/AdditionalVaultSecrets_
   EnvLoader.java:48`, `loaders/env/MongoDBSecrets_EnvLoader.java:86,93`,
   `loaders/remote/AdditionalSecrets_Loader.java:79`** — all reading
   `MONGO_DB_AUTH`/`WERE_LOADED` — which are NOT in the touches list and
   would be compile-broken/missed if the implementer follows the list
   literally. The acceptance grep would catch it, but step
   decomposition should be accurate. **Correction:** replace the
   enumerated list with "all files matching
   `grep -rln 'MongoDBModule\.' src/main` (14 files)" or add the three
   loader files explicitly; fix the parenthetical counts.

2. **MEDIUM — C2 holder initial state unspecified → NPE risk at ~81 read
   sites.** `remediation-design.md` C2 specifies a "cleared" holder
   published by `clearDependentModules`, but never states the value of
   `CONFIG` before the FIRST `publish` (JVM start, or load failure
   before any clear). Today `WERE_LOADED` defaults `false` and fields
   are null; if `MongoDBModule.config()` returns null pre-load, every
   migrated read site NPEs (e.g. `MongoStatusCommand`,
   `SavedEntitiesExecutor.java:97`, `MongoDBSetter.java:49`). Also
   `MongoDBModule_EnvLoader.validate()` (`:94-139`) reads the static
   fields post-load — under assemble-then-publish it must validate the
   assembled `MongoDBConfig` BEFORE publish; the plan implies but does
   not state this. **Correction:** specify `CONFIG` initialized to a
   static empty/cleared `MongoDBConfig` at declaration (or a
   null-safe `config()`), and state that `validate()` inspects the
   candidate holder prior to publication.

3. **MEDIUM-LOW — st-05 does not specify how `MongoCollectionFactory`
   obtains the new TTL/size knobs or participates in `$ rb-modules`
   reload.** The factory is built by `new MongoCollectionFactory(client)`
   in `MongoDBSetter.mongoCollectionFactory` (`:199-210`) and directly in
   tests — it has no `InfraPlanePerformanceModule` reference. The
   established pattern is lazy `resolve()` + `resetPerformanceConfig()`
   wired into `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches`
   (`:80-110`, precedent `Universal_RepositoryImpl:1147`). Without
   naming this, the "verified reload path" acceptance for the two new
   knobs is unachievable as literally written (knobs parsed in st-07
   would never reach the factory, or reach it stale after rebuild).
   **Correction:** st-05 outputs/acceptance must name the mechanism —
   e.g. `InfraPlanePerformanceModule.resolve()` snapshot cached in the
   factory + a `resetPerformanceConfig()` invoked from
   `invalidatePerformanceCaches` via `springRuntime.getBean(
   MongoCollectionFactory.class)` (or per-call resolve if cheap —
   implementer verifies `resolve()` cost).

4. **LOW — st-11 acceptance grep criterion is unachievable as written.**
   `MongoCredential.createCredential(String userName, String source,
   char[] password)` (mongodb-driver-sync 5.x) REQUIRES `String` for
   username and source — the `new String(mongoDBAuthUser)` /
   `new String(mongoDBAuthDataBase)` at `MongoDBSetter.java:125-126`
   cannot be removed without a driver API that does not exist. The
   design text hedges ("where String is unavoidable… verify driver
   signature") but the acceptance `grep -n "new String" … shows no
   secret-material conversions` contradicts it. **Correction:** rewrite
   acceptance to "password handled as `char[]` end-to-end with wipe;
   username/source `String` conversions documented as driver-forced
   (or routed through a documented justification); no OTHER secret
   material as `String`."

5. **LOW — P2 sweep gate vs `enforceSizeBound` interaction unspecified.**
   `tryToClear()` calls `enforceSizeBound()` at its end
   (`SavedServices.java:58`); gating `tryToClear` on the sweep interval
   also amortizes the SIZE bound — between sweeps the cache can exceed
   `SAVED_ENTITIES_MAX_SIZE` (bounded overshoot ≤ sweep interval × add
   rate, but unbounded in count if adds are bursty). DP-3510 §8 requires
   every resident bound declared. **Correction:** state explicitly
   whether `enforceSizeBound` runs inside the gated sweep (document the
   transient over-bound) or per-`add` (keeps hard cap, still O(n) only
   when over bound — acceptable), and record the residency statement.

6. **LOW — C5 exception class naming imprecise.** Driver 5.x throws
   `com.mongodb.MongoBulkWriteException` (with `getWriteErrors()` →
   `BulkWriteError.getIndex()`), not a class literally named
   `BulkWriteException`; and "committed count" for an ordered batch is
   *inferred* (index of first write error; `writeConcernErrors`
   complicate exactness) — the driver does not report an applied-count.
   The plan's "processed N of M" reporting is honest, but
   **correction:** name `MongoBulkWriteException` and state the
   committed-prefix is derived from the first error index, with
   write-concern-error caveat documented.

7. **INFO — S2 TLS accessor already known.** Plan says "exact accessor
   TBD"; verified `NetworkModule.SSL_ENABLED` is a `public final
   boolean` field (`sdks/core .../modules/NetworkModule.java:11`),
   already used at `MongoDBSetter.java:60`. Not a defect — just
   resolvable now; saves implementer time.

8. **INFO — st-24 size risk acknowledged.** "large but test-only; split
   into st-24a/b/c at execution" — acceptable escape hatch; SecurityController
   - 4 services + 4 repos + ValidateAction is plausibly >1 session for a
   fresh implementer. Recommend the orchestrator pre-split into
   st-24a (security) / st-24b (services) / st-24c (repos) at approval to
   keep steps minimal per protocol.

## Open questions / unverified assumptions

- Whether `InfraPlanePerformanceModule.resolve()` is cheap enough for
  per-call use in `MongoCollectionFactory` (finding 3) — implementer
  verifies; either mechanism satisfies the contract.
- Research docs were not re-audited line-by-line; spot checks all
  confirmed. The four audits' remaining unverified line references are
  low-risk given the consistent accuracy observed.
- `docs/` freshness-lint exemption of `docs/2.0.0/` is asserted in
  verification-ops §Assumptions; not independently verified — low risk
  either way since `check-docs.sh` is the gate.

## Required revisions before re-review

1. Fix st-04 touches (finding 1).
2. Specify `MongoDBConfig` initial/publish semantics + `validate()`
   rework in remediation-design C2 and st-03 outputs (finding 2).
3. Add knob-resolution + reload-invalidation mechanism to st-05
   outputs/acceptance (finding 3).
4. Fix st-11 acceptance wording re driver-forced `String` (finding 4).
5. Declare `enforceSizeBound` gating semantics + residency bound in P2
   (finding 5).
6. Correct `MongoBulkWriteException` naming + committed-count derivation
   note in C5/st-09 (finding 6).
7. (Recommended) Pre-split st-24 into per-domain sub-steps (finding 8).

Another critique round is required after planner revision — findings 1–3
are plan-content corrections, not implementer discretion.
