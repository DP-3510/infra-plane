# STATUS — qre-patterns-rollout

## Initiative state

- slug: qre-patterns-rollout
- status: APPROVED (PLAN.md STATUS: APPROVED — all open questions ruled by user 2026-12-13)
- stage: COMPLETE — all 10 steps (q01–q10) IMPLEMENTED and APPROVED r1; last green `mvn -B -ntp -f infra-plane/pom.xml clean verify` = 27 tests (q08 review); awaiting publication stage on explicit user request
- last-updated: 2026-12-13
- work type: impr (improvement classification)
- purpose branch: **dev** (user ruling, former OQ-6 — NOT `impr`)
- mailbox task: none (no orch/ builder mailbox found)

## Current stage summary

Plan approved. r1 critique (two CHANGES verdicts) fully resolved; user then ruled on all
open questions. Final shape: **10 steps + 1 precondition commit** (`.gitignore` for
`plan/`+`*.env` — verified NOT ignored on disk, mandatory first commit since we publish
to `dev` directly).

Key rulings applied:

- **OQ-1 → fetchAll REMOVED entirely**: new step `q09` deletes all five `/fetch-all`
  endpoints + vertical surface (controllers/services/repo ints+impls/constants) + SDK
  dead `*_FETCH_ALL_END_POINT` constants (write scope extended to that one SDK file; no
  SDK fetchAll method exists). Breaking change → CHANGELOG entry; consumer migration is
  a separate initiative. Verified zero internal consumers.
- **OQ-7 → all three core-alignment gates WAIVED**: q04/q08/q10 unblocked. Consequence
  handled explicitly: `q07-test-infra` now owns minimal JUnit5 bootstrap (NOT full
  s06-02 scope); `q10-perf-docs` creates only the minimal `docs/1.5.1/arguments/`
  subtree (broader docs tree remains unclaimed core-alignment scope).
- **OQ-8 → APPROVED**: chunk-boundary partial-failure accepted; return-correctness
  acceptance added to q04.
- **OQ-3 → MAX_SIZE default 10000** (bounded by default; `-1` escape hatch).
- **OQ-4 → NO-ACTION**: `// TEMPORARILY NO SECURE LAYERS` semantics unchanged, flagged
  for future security initiative.
- **OQ-2/OQ-5** resolved by plan (ordering documented; negative caching not adopted).

## Step table

| id | stage | state | assigned agent | review state | notes |
| --- | --- | --- | --- | --- | --- |
| pre-gitignore | publication | PENDING | — | — | `.gitignore` += `plan/`,`*.env` — MANDATORY first commit (plan/ verified not ignored) |
| q01-build-dep-swap | implementation | IMPLEMENTED | implementer | APPROVED (r1) | starter→mongodb-driver-sync swap |
| q02-docs-style-guide | docs | IMPLEMENTED | implementer-subagent | APPROVED (r1) | STYLE_GUIDE.md stale core refs corrected; acceptance greps verified; reviews/q02-review-r1.md |
| q03-perf-config | implementation | IMPLEMENTED | implementer-subagent | APPROVED (r1) | config trio + resolve() + env example; MAX_SIZE=10000; reviews/q03-review-r1.md |
| q04-bounded-ops | implementation | IMPLEMENTED | implementer-subagent | APPROVED (r1) | 5 ops chunked; OQ-8 return-correctness acceptance; reviews/q04-review-r1.md |
| q05-saved-cache-bounds | implementation | IMPLEMENTED | implementer-subagent | APPROVED (r1) | deps: q03; default bound 10000; reviews/q05-review-r1.md; verify deferred to post-q09 (q09 mid-edit broke module compile, outside q05 scope) |
| q06-auth-hash-sweep | implementation | IMPLEMENTED | implementer-subagent | APPROVED (r1) | 41 hashAuthClearKey + 1 hashHeaderValue(id); reviews/q06-review-r1.md |
| q07-test-infra | tests | IMPLEMENTED | implementer-subagent | APPROVED (r1) | JUnit5 deps + src/test skeleton + smoke; deps: q01 (pom); reviews/q07-review-r1.md |
| q08-unit-tests | tests | IMPLEMENTED | implementer-subagent | APPROVED (r1) | deps: q03,q04,q05,q07; reviews/q08-review-r1.md; reviewer re-ran clean verify → 27 tests green |
| q09-fetchall-removal | implementation | IMPLEMENTED | implementer-subagent | APPROVED (r1) | BREAKING: 5 endpoints ×5 layers + SDK constants + CHANGELOG; deps: q04,q06; reviews/q09-review-r1.md |
| q10-perf-docs | docs | IMPLEMENTED | implementer-subagent | APPROVED (r1) | minimal arguments/infra-plane subtree; deps: q03; reviews/q10-review-r1.md |

## Deviation log

- 2026-12-13 r1 revision (planner, per two CHANGES verdicts): q01 starter→driver swap;
  resolve() cached-holder contract; q04 per-chunk `bulkWrite ordered(false)` semantics +
  OQ-8; q08→arguments/infra-plane layout; 5-op count/citation fixes; checked
  `chunkRanges` result handling; pom/Saved* overlap rows; q07 pom touch removed;
  gitignore precondition; OQ-2/OQ-5 resolved as decisions.
- 2026-12-13 q06 implementer: added `AuthHashSupport.hashHeaderValue(value, variableName)`
  beyond spec §2.1's single-method sketch — required because acceptance (`toSha256` → 0 hits
  in controllers/) covers the unchecked `Parse.toSha256(id)` at Tokens_Controller:97, which
  the spec's ~41-site count missed. Same file, same checked-result contract; `hashAuthClearKey`
  unchanged. No semantics change (identical SHA-256 values reach services).
- 2026-12-13 r2 revision (planner, per user OQ rulings): PLAN STATUS → APPROVED; fetchAll
  removal added as q09 (+sections/07, SDK write scope); gates waived → step renumber
  (q07-test-infra, q08-unit-tests, q09-fetchall-removal, q10-perf-docs); MAX_SIZE default
  10000; publication target `dev` not `impr`; `.gitignore` promoted to mandatory first
  commit; all OQs marked resolved.

## Verification evidence log

- 2026-12-13 q08 REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q08-review-r1.md`. Reviewer independently re-ran
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS, "Tests run: 27,
  Failures: 0, Errors: 0" (2 smoke + 9 BatchingSupport + 8 Builder + 5 Configurations
  + 3 SavedEntitiesBounds). Verified spec coverage vs PLAN §q08 + sections/02§6,
  03§7, 04§4 (all required cases present, no scope creep — src/test/** only),
  determinism (explicit lastActivity timestamps, no sleeps), and cleanup correctness
  (module key removed + all four volatile holders reset + maps cleared in
  @BeforeEach/@AfterEach). Non-blocking: O(n²) add-scan cost in bound test (~15 s
  suite total, fine); TTL test wall-clock margins ~seconds; resolve() wrong-type
  logs EXCEPTION not WARNING (pre-existing, q03 r1 note).

- 2026-12-13 q08-unit-tests IMPLEMENTED (implementer-subagent). Files created (all under
  `infra-plane/src/test/java/io/github/dp3510/infra_plane/`):
  `tools/BatchingSupportTest.java` (9 tests: size 0 → empty list, size==batchSize,
  exact multiple, size<batchSize, batchSize>size, remainder coverage, size<0 /
  batchSize<=0 → error result),
  `additional_modules/configs/InfraPlanePerformanceConfigurationsTest.java` (5 tests:
  no-arg defaults 600000/10000/1000 + ARE_SET=false, full ctor ARE_SET=true,
  `resolve()` unregistered → WARNING+defaults, wrong-type module → defaults,
  registered module returned as-is),
  `additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilderTest.java`
  (8 tests via `Environment.of(Map)`: empty env → defaults incl. MAX_SIZE=10000,
  parsed values incl. MAX_SIZE=-1, invalid int → whole-build failure, BATCH_SIZE 0/-3
  range rejection, all-or-nothing on mixed validity, static `processing(env)` delegate),
  `tools/saved_entities/SavedEntitiesBoundsTest.java` (3 tests × all four Saved* classes:
  bound enforcement evicts oldest-first at the 10000 default via 10001 adds +
  deterministic `lastActivityList()` timestamps, `-1` disables bound, TTL boundary —
  expired and exactly-at-TTL evicted, fresh/future kept). Config injection uses
  `ModuleManager.addAdditionalModule("infra-plane-performance-config", ...)` and the
  private static volatile `performanceConfig` holders are reset via reflection in
  `@BeforeEach`/`@AfterEach`; module removed and caches cleared after each test.
  No Spring context, no Mongo, deterministic (explicit timestamps, no sleeps).
  Evidence: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS,
  "Tests run: 27, Failures: 0, Errors: 0, Skipped: 0" (2 smoke + 9 + 8 + 5 + 3).
  No deviations from spec §q08 acceptance.

- 2026-12-13 q08-unit-tests IMPLEMENTING (implementer-subagent): writing JUnit5 unit tests
  for `tools/BatchingSupport.chunkRanges` edge cases, `InfraPlanePerformanceConfigurations`
  defaults/`resolve()` fallback, `InfraPlanePerformanceConfigurationsBuilder` env parsing
  (defaults, all-or-nothing, range rejection), and `Saved*` bound/TTL behavior via
  `ModuleManager.addAdditionalModule` + reflection reset of the private static volatile
  `performanceConfig` holders. No Spring context, no Mongo.

- 2026-12-13 q09 REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q09-review-r1.md`. Reviewer independently
  re-ran acceptance greps (0 `fetchAll`/`FETCH_ALL`/`fetch-all` hits in
  infra-plane/src and SDK src; repo-wide only CHANGELOG mentions; 0 consumer hits
  in QRE/market-data-collector/feature-engine), verified SDK `git diff` is exactly
  the 5 dead constants in `configs/EndPointConfigurations.java`, confirmed all 5
  `chunkRanges` call sites intact in `Universal_RepositoryImpl`, and verified
  CHANGELOG route paths against `EndPointConfigurations` root constants.
  Reviewer-produced builds: `mvn -B -ntp -f infra-plane/pom.xml clean verify` →
  BUILD SUCCESS (Tests run: 2); SDK `mvn -B -ntp -f
  infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean verify` →
  BUILD SUCCESS (Tests run: 38). Non-blocking: live 404 smoke deferred to
  operator per plan §11.

- 2026-12-13 q09-fetchall-removal IMPLEMENTED (implementer-subagent). Full
  fetchAll vertical surface deleted across all 5 slices (Universal + Services +
  Configs + Tokens + ServiceReports): controller `@GetMapping`+`fetchAll`
  methods, service `fetchAll` pass-throughs, `*_RepositoryInt.fetchAll` decls,
  `*_RepositoryImpl.fetchAll` bodies, and all 5 `*_FETCH_ALL_END_POINT`
  constants in infra-plane `EndPointConfigurations`. SDK
  `configs/EndPointConfigurations.java` lost the same 5 dead constants (SDK has
  no fetchAll adapter method — constants were the only residue; SDK diff is
  limited to that one file, verified via `git status`/`git diff --name-only`).
  `CHANGELOG.md` gained a `### Removed` breaking-change entry naming all five
  `/fetch-all` routes and their 404 behavior. Now-unused imports pruned:
  `java.util.List` from Services/Tokens service+controller+ints and
  Configs/ServiceReports ints, `java.util.ArrayList`+`List` from
  Configs/ServiceReports impls (Map kept — still used), `GetMapping` from
  Universal_Controller (no other GET mapping there). Consumer audit re-verified
  on disk before deleting: `QuickEntitiesAccess` uses only per-id fetchById;
  Saved* iterate ids → per-id fetch; zero `fetchAll`/`FETCH_ALL`/`fetch-all`
  callers anywhere in infra-plane/src (incl. src/test) or SDK src.
  Evidence: `grep -rn "fetchAll\|FETCH_ALL\|fetch-all" infra-plane/src` → 0 hits
  (exit 1); same grep on SDK `src` → 0 hits; `mvn -B -ntp -f
  infra-plane/pom.xml clean verify` → BUILD SUCCESS (Tests run: 2, Failures: 0);
  `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify` → BUILD
  SUCCESS (Tests run: 38, Failures: 0). NOT run: live 404 smoke (`GET
  .../fetch-all` → 404 on all five route groups) — requires a booted server +
  Mongo; deferred to operator/CI per plan §11 manual checklist. No deviations.

- 2026-12-13 q05 implementer (in progress): implementing configurable idle TTL +
  `SAVED_ENTITIES_MAX_SIZE` oldest-first bound in the four `tools/saved_entities/Saved*.java`
  classes via cached `private static volatile InfraPlanePerformanceConfigurations` holder +
  `performanceConfig()` accessor (`resolve()` never on hot paths). No `tryToClear` throttle
  added — spec §2.3 makes it optional and a 1 s floor could mask bound enforcement from
  q08's rapid-add tests; per-access invocation shape preserved.
- 2026-12-13 q05 IMPLEMENTED (implementer-subagent). Files changed:
  `tools/saved_entities/{SavedServices,SavedConfigs,SavedServiceReports,SavedTokens}.java`,
  `plan/qre-patterns-rollout/STATUS.md`. Each class gained: `private static volatile
  InfraPlanePerformanceConfigurations performanceConfig` holder + `performanceConfig()`
  accessor (`resolve()` called ONLY inside it — verified: 4 `resolve()` hits, all inside
  the accessor), `tryToClear()` now uses `getSavedEntitiesIdleTtlMs()` instead of
  `60_000 * 10`, and `enforceSizeBound()` (invoked at end of `tryToClear`, so it runs after
  every `add` put with `lastActivity` already refreshed — newest entry never self-evicts)
  evicts min-`lastActivity` keys until `size <= SAVED_ENTITIES_MAX_SIZE`; `maxSize < 0`
  returns early (unlimited escape hatch); one WARNING per enforcement pass via
  `ProcessingResult.error(LogStatus.WARNING, ...)`. No public signature changes.
  Evidence:
  - `grep -rn "60_000 \* 10" .../tools/saved_entities/` → 0 hits.
  - `grep -rn "private static volatile InfraPlanePerformanceConfigurations" .../saved_entities/` → 4 hits (one per class).
  - `grep -rn "resolve()" .../saved_entities/` → 4 hits, all inside `performanceConfig()`.
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (Tests run: 2,
    Failures: 0 — TestInfrastructureSmokeTest; jar repackaged).
  - Functional smoke (`/tmp/q05-smoke/Smoke.java`, registered
    `infra-plane-performance-config` with maxSize=3): 5 sequential `SavedTokens.add` →
    `SIZE=3 KEYS=[id-2,id-3,id-4]` (oldest-first eviction, WARNING logged once per pass);
    maxSize=-1 → `SIZE=5` all retained (unlimited).

- 2026-12-13 q05 REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q05-review-r1.md`. Reviewer re-ran acceptance
  greps: `60_000 * 10` → 0 hits; volatile holder → 4 hits; `resolve()` → 4 hits all
  inside `performanceConfig()` accessors. Reviewer-produced evidence: targeted
  `javac` of the four Saved* files + transitive source closure (19 classes incl.
  QuickEntitiesAccess, models, repository interfaces, config) → exit 0.
  Reviewer re-ran `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD FAILURE,
  but all 5 errors are `@Override fetchAll` mismatches in repository impls owned by
  in-flight q09 (interfaces already edited) — zero errors in q05 touch domain;
  implementer's earlier full-verify BUILD SUCCESS stands. Module-wide verify must
  be re-run green after q09 lands (q09 acceptance already requires it).
  Non-blocking: same-ms timestamp tie could theoretically self-evict the just-added
  key (inherent to spec's recommended min-scan; q08 tests should note it).
- 2026-12-13 q01 (implementer): pom swap done — `spring-boot-starter-data-mongodb` block replaced by `org.mongodb:mongodb-driver-sync` (no `<version>`, BOM-managed 5.13.0). Evidence: grep `spring-boot-starter-data-mongodb|spring-data` → 0 hits; `dependency:tree -Dincludes=org.springframework.data` → no artifacts; `-Dincludes=org.mongodb` → driver-sync 5.13.0 + driver-core + bson present; `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (66 sources compiled, jar packaged, "No tests to run" — test bootstrap is q07 scope). Files changed: infra-plane/pom.xml.
- 2026-12-13 q03-perf-config (implementer-subagent):
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (69 src files, 2 smoke tests green). Two earlier runs failed transiently on sibling q06 mid-edit `Parse` references in controllers — not q03 files; final run green.
  - `grep -n "INFRA_PLANE_" expl/environment/infra-plane-performance.env.example` → all 3 vars with defaults 600000 / 10000 / 1000 (NOTE: file is untracked until first commit, so `git grep` returns nothing pre-commit — plain grep used).
  - Smoke run (`/tmp/q03-smoke/Smoke.java` on target/classes + core jar): no-arg defaults ttl=600000 max=10000 batch=1000 areSet=false; `resolve()` unregistered → WARNING + defaults; env `BATCH_SIZE=250, MAX_SIZE=-1` → parsed (max=-1 accepted); `BATCH_SIZE=abc` → parse error → failed result → caller fallback defaults; `BATCH_SIZE=0` → WARNING out-of-range → failed result → defaults.
  - Files: `additional_modules/configs/InfraPlanePerformanceConfigurations.java` (new), `additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java` (new), `additional_modules/AdditionalDataLoadController_Impl.java` (loadEnvDataWithResult registers `infra-plane-performance-config` non-fatally after MongoDB env loader), `expl/environment/infra-plane-performance.env.example` (new).
- 2026-12-13 q03 REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q03-review-r1.md`. Reviewer independently re-ran
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (6.3s, smoke tests
  2/2). Verified all spec elements: 3 knobs/defaults (600000/10000/1000), ARE_SET
  semantics, uncached `resolve()` WARNING+defaults fallback, builder all-or-nothing with
  `UNIVERSAL_BATCH_SIZE<=0` rejection and `-1` MAX_SIZE escape, non-fatal wiring under
  key `infra-plane-performance-config`, env example lists all 3 vars. Non-blocking:
  wrong-type module in `resolve()` logs EXCEPTION not WARNING (fallback still correct);
  env example untracked so `git grep` acceptance line is moot pre-commit.
- 2026-12-13 q01 REVIEW (reviewer r1): **APPROVED** — verdict at
  `plan/qre-patterns-rollout/reviews/q01-review-r1.md`. Reviewer re-ran acceptance
  greps: pom grep 0 hits; `dependency:tree -Dincludes=org.springframework.data` →
  no artifacts; `-Dincludes=org.mongodb` → driver-sync/core/bson 5.13.0; `mvn
  compile` exit 0. Source audit: zero `org.springframework.data`/`auto
  configure.mongo` imports; `com.mongodb.*` used by 6 files, resolved by driver.
- 2026-12-13 q02-docs-style-guide IMPLEMENTED: corrected stale core references in
  `STYLE_GUIDE.md` — title, "core codebase"/"core output" phrasing, `// core`/`// sdk`/`// own`
  import-section meanings (own = `io.github.dp3510.infra_plane.*`, core = dependency),
  Spring Boot DI paragraph, example package, and verification command
  `mvn -B -ntp -f infra-plane/pom.xml clean verify`. Files changed: STYLE_GUIDE.md,
  plan/qre-patterns-rollout/STATUS.md. Acceptance verified:
  `grep -n "core/pom.xml\|core is the project\|DP-3510-frameworks\|own-frameworks" STYLE_GUIDE.md`
  → 0 hits; `grep -n "infra-plane/pom.xml" STYLE_GUIDE.md` → 1 hit (line 219).
- 2026-12-13 q02-docs-style-guide REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q02-review-r1.md`. Reviewer independently re-ran
  acceptance greps (0 stale hits; 1 infra-plane/pom.xml hit at line 219), verified claims:
  no SDK dep/imports (pom + source scan), own package `io.github.dp3510.infra_plane.*`
  confirmed, DI paragraph accurate (0 `@Autowired`, 16 Spring stereotype files).
  Non-blocking: report said "169 core imports"; reviewer counted 168 — deliverable
  unaffected (STYLE_GUIDE.md states no count).

- 2026-12-13 q06 implementer (in progress): found 42 `toSha256` sites in controllers
  (41 `authClearKey` + 1 `Parse.toSha256(id)` at Tokens_Controller:97 inside
  `approveAccessToEndPoint`). Acceptance requires 0 `toSha256` hits in controllers/,
  so the `id` hash must also be checked — will add a generic `hashHeaderValue` method
  to `AuthHashSupport` (same new file) rather than misusing `hashAuthClearKey` for a
  non-auth value. `Parse` import becomes unused in all 5 controllers → removed; no
  other `Parse.` usage exists in controllers.
- 2026-12-13 q07 implementer: pom gained `org.junit.jupiter:junit-jupiter` test-scope dep
  (no `<version>` — BOM-managed by spring-boot-starter-parent 4.2.0); NO
  spring-boot-starter-test per acceptance. New `src/test/java/io/github/dp3510/infra_plane/
  TestInfrastructureSmokeTest.java` (2 deterministic tests: JUnit assertion sanity +
  `Main.class` on test classpath; no Spring context, no Mongo). No TestSupport/
  InMemoryRepositories added — deliberately minimal per revised plan.
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS, "Tests run: 2,
  Failures: 0, Errors: 0". `git diff infra-plane/pom.xml` shows only the junit-jupiter
  block on top of q01's driver swap.
- 2026-12-13 q07 REVIEW r1 (reviewer): **APPROVED** — verdict file
  `plan/qre-patterns-rollout/reviews/q07-review-r1.md`. Reviewer independently re-ran
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS, "Tests run: 2,
  Failures: 0, Errors: 0". pom verified: junit-jupiter test-scope, no `<version>`
  (BOM-managed), no spring-boot-starter-test. Smoke test is pure JUnit assertions +
  `Main.class` class literal (no static init, no Spring/Mongo/network). src/test
  contains exactly 1 file; zero TestSupport/InMemoryRepositories/SpringBootTest hits.
  Non-blocking: class name `TestInfrastructureSmokeTest` reads awkwardly.

- 2026-12-13 q06 REVIEW r1 (reviewer): **APPROVED** — verdict at
  `plan/qre-patterns-rollout/reviews/q06-review-r1.md`. Reviewer independently re-ran all
  acceptance greps (0 `toSha256` in controllers/, 41 `hashAuthClearKey` + 1
  `hashHeaderValue`, 0 `Parse.` in controllers, 41/41 success checks) and re-ran
  `mvn -B -ntp -f infra-plane/pom.xml verify` → BUILD SUCCESS, tests 2/2. Verified
  `hashHeaderValue` deviation justified (Tokens_Controller `Id` header was also unchecked;
  acceptance demands 0 `toSha256` hits) and hash values reaching services unchanged.
  `// TEMPORALLY NO SECURE LAYERS` marker preserved (OQ-4).
- 2026-12-13 q06 IMPLEMENTED (implementer-subagent). Files changed:
  `tools/AuthHashSupport.java` (new), `controllers/{Configs,ServiceReports,Services,Tokens,Universal}_Controller.java`,
  `plan/qre-patterns-rollout/STATUS.md`. Evidence:
  `grep -rn "toSha256" infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` → 0 hits;
  `grep -rc "hashAuthClearKey" .../controllers/` → Configs 8, ServiceReports 9, Services 6, Tokens 7, Universal 11 = 41;
  `grep -rn "Parse" .../controllers/` → 0 hits (unused `Parse` import removed from all 5);
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (incl. TestInfrastructureSmokeTest 2/2 — q07 infra already present).
  Deviation (minor, within step scope): spec counted ~41 `toSha256(authClearKey)` sites but
  acceptance demands 0 `toSha256` in controllers/; Tokens_Controller:97 also hashed the `Id`
  header via unchecked `Parse.toSha256(id).getData()`. Added generic
  `AuthHashSupport.hashHeaderValue(value, variableName)` used for that site; `hashAuthClearKey`
  kept verbatim per spec §2.1. Hash values reaching services are unchanged (same `Parse.toSha256`).

- 2026-12-13 q10 IMPLEMENTED (implementer-subagent). Files created:
  `docs/1.5.1/arguments/README.md`, `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md`,
  `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md`,
  `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md`,
  `plan/qre-patterns-rollout/STATUS.md`. On-disk reality verified: `docs/` held only
  `docs/README.md` — no `docs/1.5.1/` tree existed (core-alignment s05-02a/s05-02b gates
  waived per OQ-7; this step created only the minimal `arguments/` subtree). Page format
  mirrors core `docs/1.5.0/arguments/` template (Name/Type/Category/Required when/
  Default/Purpose/Example/Used by/Stored in/Notes); index lists only the infra-plane
  group and notes sibling families (MongoDB/collections/Vault/terminal-daemon) remain
  core-alignment scope — no fabricated groups. All three vars document defaults
  600000/10000/1000, ranges (TTL long ms; MAX_SIZE int, `-1`=unlimited, `>=0` bounded;
  BATCH_SIZE int `>=1`), and all-or-nothing fallback (any parse failure or out-of-range →
  whole group defaults, non-fatal per `AdditionalDataLoadController_Impl`). Acceptance:
  `grep -rln "INFRA_PLANE_UNIVERSAL_BATCH_SIZE" docs/` → 3 hits; NOTE `git grep` returns
  nothing because `docs/1.5.1/` is untracked until first commit — same pre-commit caveat
  as q03's env example. Docs-only step: no build run; last green verify on record is
  q06's `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS.

- 2026-12-13 q04-bounded-ops IMPLEMENTED (implementer-subagent). Files changed:
  `tools/BatchingSupport.java` (new — pure static `chunkRanges(size, batchSize)` returning
  `ProcessingResult<List<int[]>>` of `[start,end)` pairs; rejects `size<0`/`batchSize<=0`),
  `repositories/implementations/Universal_RepositoryImpl.java` (5 ops chunked via cached
  `private volatile InfraPlanePerformanceConfigurations performanceConfig` + private
  `performanceConfig()` accessor — `resolve()` called only inside it, never per request;
  every op handles `rangesResult` via explicit `getSuccess()` check before `getData()`).
  Per-op semantics preserved: checkExistanceManyById pre-fills `false` map then sets `true`
  per found doc across per-chunk `find(in(...))`; fetchManyById `addAll` per chunk in order;
  placeMany per-chunk `bulkWrite(InsertOneModel, ordered(false))`; replaceManyById validates
  ALL `_id`s upfront before any chunk write, then per-chunk `ReplaceOneModel` bulkWrite
  ordered(false); removeManyById sums `getDeletedCount()` across chunks into the same message
  shape. Signatures, messages, and ProcessingResult envelopes unchanged; `fetchAll` untouched
  (q09 scope). Evidence:
  `grep -n "chunkRanges" .../Universal_RepositoryImpl.java` → exactly 5 call sites (:86,:149,:227,:297,:359);
  `grep -n "ordered(false)" ...` → 2 hits (per-chunk placeMany :241, replaceManyById :313),
  no `insertMany`/`ordered(true)`; `resolve()` only at :389 inside cached accessor;
  `git status` shows no changes to `Universal_RepositoryInt.java`, `services/`, `controllers/`
  from this step; `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS
  (Tests run: 2, Failures: 0 — q07 smoke).

- 2026-12-13 q10 REVIEWER (r1, APPROVED — reviews/q10-review-r1.md): independently
  verified all three doc pages + index against `InfraPlanePerformanceConfigurationsBuilder`
  (defaults 600000/10000/1000, `universalBatchSize <= 0` → WARNING+null all-defaults),
  `InfraPlanePerformanceConfigurations` (resolve() fallback), `SavedServices` cached holder +
  `enforceSizeBound` (`maxSize < 0` disables — doc says `-1`, accurate per spec), and
  `Universal_RepositoryImpl`/`AdditionalDataLoadController_Impl` consumers. Reviewer-run
  `grep -rln "INFRA_PLANE_UNIVERSAL_BATCH_SIZE" docs/` → 2 hits; `git grep` → 0 only because
  `docs/1.5.1/` is untracked pre-commit (same caveat as q03). Scope clean: only
  `docs/1.5.1/**` + STATUS.md. Non-blocking notes in review file (any-negative MAX_SIZE
  escape; generic 5-op wording).

## Publication record

- Target branch: `dev` (user ruling). Push only on explicit user request.
- Precondition: `.gitignore` must ignore `plan/`+`*.env` before first commit
  (`git check-ignore plan/` currently FAILS — first commit adds the entries).

- 2026-12-13 q04 REVIEW r1 (reviewer): **APPROVED** — verdict at
  `plan/qre-patterns-rollout/reviews/q04-review-r1.md`. Reviewer independently diffed all 5
  ops against `git show HEAD:` (messages, payload shapes, `ordered(false)`, upfront
  `replaceManyById` `_id` validation before ANY chunk write, summed `removeManyById`
  `deletedCount`, pre-filled `false` existence map), verified 5 `chunkRanges` call sites all
  gated by `getSuccess()`, `resolve()` confined to the cached `private volatile` accessor,
  `fetchAll` untouched by this step (q09 owns removal), and DP-3510 style. Reviewer re-ran
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS (70 src files, 2 smoke
  tests green); first attempt failed only on q09's concurrent half-applied fetchAll removal —
  retried after q09 settled, green. Non-blocking notes in review file.
