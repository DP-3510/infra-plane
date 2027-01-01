# PLAN — qre-patterns-rollout (infra-plane)

- slug: qre-patterns-rollout
- created: 2026-12-13
- last-updated: 2026-12-13
- STATUS: APPROVED (all open questions ruled by user 2026-12-13; r1 critic findings resolved)

## 1. Goal and one-sentence outcome

Unify infra-plane's behavior and coding patterns with the QRE pattern set that maps to a
Spring Boot service — server-side bounded remote ops, an `INFRA_PLANE_*`
performance-config module, bounded `Saved*` caches, and a checked auth-key hash sweep —
plus two small residual fixes absorbed from the already-migrated `core-alignment` tree.
One-sentence outcome: infra-plane adopts every applicable QRE pattern core-alignment does
not already own, with explicit recorded non-adoptions for terminal-app-only patterns and
an overlap-resolution matrix sequencing this work behind `core-alignment`'s pending steps.

## 2. Confirmed scope and explicit non-goals

Confirmed (user mandate at intake, 2026-12-13; research-verified):

- Server-side bounded ops: internal chunked batching for exactly **5** caller-sized ops in
  `Universal_RepositoryImpl` — `checkExistanceManyById` (:63), `fetchManyById` (:124),
  `placeMany` (:188), `replaceManyById` (:243), `removeManyById` (:295) — preserving the
  existing driver calls per chunk (`bulkWrite ordered(false)`, `deleteMany`,
  `find(in(...))`). **Wire-compatible**: signatures and `ProcessingResult` REST envelope
  unchanged; chunk-boundary partial-failure delta **approved by user (OQ-8)** as
  RAM-reduction hardening.
- **`fetchAll` REMOVED entirely (user ruling, former OQ-1):** all five `/fetch-all`
  endpoints (Universal + 4 domain) deleted across controllers → services → repository
  ints/impls → `EndPointConfigurations` constants, plus the 5 dead
  `*_FETCH_ALL_END_POINT` constants in the SDK's `EndPointConfigurations` (no SDK client
  method exists). Breaking REST change — recorded in CHANGELOG; consumer-app migration is
  a separate initiative. Spec: `sections/07-fetchall-removal.md`.
- `INFRA_PLANE_*` performance-config module in the QRE trio shape (config class + env
  builder + static `resolve()` + kebab module key `infra-plane-performance-config` +
  `expl/environment` example); defaults preserve current behavior **except**
  `SAVED_ENTITIES_MAX_SIZE=10000` — bounded by default per user ruling (former OQ-3).
- `Saved*` bounded cache: configurable idle TTL + max-size oldest-first eviction via
  cached `volatile` config holder.
- Full test infrastructure (formerly core-alignment s06-02 scope, gate waived): JUnit5
  deps + `src/test` bootstrap owned by this initiative (step q07), then unit tests (q08).
- Unchecked `Parse.toSha256(...).getData()` sweep across all 5 controllers via one shared
  helper.
- Residual absorbs: `spring-boot-starter-data-mongodb` → explicit `mongodb-driver-sync`
  dependency swap (the starter is the SOLE provider of the driver — plain removal breaks
  compilation); `STYLE_GUIDE.md` repo-local correction.
- Docs pages for the new env vars under `docs/1.5.1/arguments/infra-plane/` — the broader
  docs tree does not exist yet on disk; q10 creates only the minimal subtree it needs.

Explicit non-goals:

- No re-planning of remaining core-alignment scope: stats commands, progress wiring,
  `INFRA_PLANE_TERMINAL_DAEMON`, service→`*RepositoryInt` seam, `replaceById` INFO-bug
  sweep, bulk docs/expl/docker content — all **defer** (matrix in
  `sections/01-overlap-resolution.md` §2). The three external gates are **WAIVED by user
  ruling (OQ-7)**: `s03-03`, `s06-02`, `s05-02b` treated as effectively done; this
  initiative absorbs the test-infra and minimal-docs slices it needs (q07, q10).
- No REST contract changes beyond the approved `fetchAll` removal: no new endpoints, no
  other changed signatures, `ProcessingResult` envelope preserved everywhere else.
- No consumer-app refactors for the `fetchAll` break — separate initiative (user ruling).
- No auth-behavior changes: `// TEMPORARILY NO SECURE LAYERS` marker and shared
  Auth-Clear-Key semantics stay as-is, flagged for a future security initiative (OQ-4).
- No changes to core, QRE, or sibling apps; SDK change limited to the 5 dead
  `*_FETCH_ALL_END_POINT` constants (write scope extended for that removal only).
- No async writer, simulation RAM machinery, output formatters, or client-side
  `ChunkedFetchSupport` — recorded non-adoptions (`sections/01` §4).
- No git publication without explicit per-action user request.

## 3. Current-state constraints (evidence)

- Tree is **already post-migration** on `dev` (`io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT`,
  Boot 4.2.0, Jackson 3 BOM, `io.github.dp3510.*`, `CoreBootstrap`, typed modules,
  `TerminalProgressRunner`) — but `plan/core-alignment/STATUS.md` shows all steps PENDING.
  Desync resolved per-item by disk evidence (`research/infra-plane-current-state.md` §2,
  `sections/01` §1-2).
- `ProcessingResult<T>` is the REST response envelope for every controller/repo/service —
  wire compatibility with SDK clients is a hard requirement
  (`research/…current-state.md` §2.2, §4.4).
- Unbounded ops confirmed: `Universal_RepositoryImpl.java` decls `:63` (`checkExistanceManyById`),
  `:124` (`fetchManyById`), `:188` (`placeMany` — `bulkWrite ordered(false)` :199-205),
  `:243` (`replaceManyById` — `bulkWrite ordered(false)` :253-262), `:295` (`removeManyById` —
  `deleteMany` :306). `fetchAll` (:145 + 4 domain impls) — **removed entirely by q09**
  (user ruling; `sections/07`). No internal consumers exist (verified:
  `QuickEntitiesAccess`/`Saved*`/`SecurityController` all per-id).
- Hardcoded cache TTL: `SavedServices.java:24` (`60_000 * 10`); four `Saved*` classes are
  unbounded `HashMap`s with idle eviction only.
- 41 unchecked `Parse.toSha256(authClearKey).getData()` sites across 5 controllers.
- Dead Spring Data dep: `infra-plane/pom.xml:55-58` `spring-boot-starter-data-mongodb` —
  sole provider of `mongodb-driver-sync` (core has zero Mongo deps); zero Spring Data
  usage. Requires swap, not removal (sections/06 §1).
- `STYLE_GUIDE.md` stale: "core is the project being built" (~:135-139), verify command
  `-f core/pom.xml` (:218).
- Still-pending core-alignment residuals verified on disk: `Tokens_RepositoryImpl.java:222`
  INFO-on-success bug; services inject impls not interfaces (`Services_Service.java:19`,
  ctor :25-29);
  `Main.java:43` `initTerminal()` with no `INFRA_PLANE_TERMINAL_DAEMON`; zero `src/test`.
- Build: Maven module `infra-plane/` (pom at `infra-plane/pom.xml`), Java 21,
  `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT` — present in local `~/.m2`
  (verified `~/.m2/repository/io/github/dp-3510/core/1.5.1-beta-01-SNAPSHOT/` exists);
  fresh environments need `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install` first.

## 4. Conventions implementation must follow

- DP-3510 Java style + infra-plane Spring exception: `@Service`/`@Repository`,
  constructor injection into `private final`, no `@Autowired`; `Entity_Suffix` naming;
  `ProcessingResult<T>` everywhere; try/catch bodies; `LogStatus` semantics
  (`SECURITY "Access denied."` pattern preserved); 4-space/LF; one-param-per-line
  signatures; `// SECTION` comments; no streams/lambdas/Optional/enhanced-for/var/Lombok/
  Javadoc/records; import header sections (`// java`, `// mvn`/`// spring`, `// core`,
  `// sdk`, `// own`).
- QRE pattern shapes per `research/qre-pattern-catalog.md` §2.3 (config trio +
  `resolve()`), adapted — not copied blindly (server-side, static consumers).
- `STYLE_GUIDE.md` is repo canon once `q02` lands.
- Preserve existing misspellings in kept identifiers (`checkExistanceById`,
  `MongoDBConfgurations`, `AdditionalVautlSecrets_EnvLoader`, `chekExistanceById` at
  `Universal_Controller.java:41`); new names spelled correctly.

## 5. Proposed structure

```text
infra-plane/src/main/java/io/github/dp3510/infra_plane/
├── additional_modules/
│   ├── AdditionalDataLoadController_Impl.java        (modified — perf-config registration)
│   └── configs/
│       ├── InfraPlanePerformanceConfigurations.java            (new)
│       └── builders/env/InfraPlanePerformanceConfigurationsBuilder.java (new)
├── controllers/                                     (modified — q06 hash sweep; q09 fetchAll removal ×5)
│   ├── Base_Controller.java, Configs/…, Universal_Controller.java
├── services/                                       (modified — q09 fetchAll removal ×5)
├── repositories/{interfaces,implementations}/      (modified — q04 Universal chunking; q09 fetchAll removal ×5 int+impl)
├── additional_modules/configs/EndPointConfigurations.java (modified — q09 constant removal ×5)
├── tools/
│   ├── AuthHashSupport.java                         (new — q06)
│   ├── BatchingSupport.java                         (new — q04)
│   └── saved_entities/Saved{Services,Configs,ServiceReports,Tokens}.java (modified — q05)
└── src/test/java/...                                (new — q07 test-infra bootstrap, q08 unit tests)

expl/environment/infra-plane-performance.env.example  (new — q03)
docs/1.5.1/arguments/infra-plane/INFRA_PLANE_*.md     (new — q10; minimal subtree created, broader docs tree is core-alignment scope)
docs/1.5.1/arguments/README.md                        (new minimal index — q10)
infra-plane/pom.xml                                   (modified — q01 starter→driver swap; q07 adds JUnit5 test deps)
STYLE_GUIDE.md                                        (modified — q02)
CHANGELOG.md                                          (modified — q09 breaking-change entry)
sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/src/main/java/io/github/dp3510/infra_plane_integration_sdk/configs/EndPointConfigurations.java (modified — q09: 5 dead FETCH_ALL constants removed; write scope extended for this file only)
```

Interface note: `Universal_RepositoryInt` and the four domain `*_RepositoryInt` LOSE their
`fetchAll` decls (q09) — the only interface change in the plan, an approved breaking REST
change. All other signatures stay identical — that is the wire-compat mechanism for
everything else.

## 6. Ecosystem integration plan

- infra-plane IS the persistence/backend service consumed by SDK `InfraPlaneAdapter`
  clients (all L2 apps). Every change here is wire-compat-checked **except the approved
  `fetchAll` removal**: signatures, envelopes, and all other endpoint paths unchanged;
  only internal batching, cache bounds, config defaults, an error-path tightening
  (`sections/05`), and the five deleted `/fetch-all` routes differ.
- SDK integration: the SDK has **no fetchAll client method** — only 5 dead
  `*_FETCH_ALL_END_POINT` constants in its `EndPointConfigurations.java`, removed by q09
  (write scope extended to that single file). Verified: QRE and sibling apps have zero
  `fetchAll`/`FETCH_ALL` references — no in-ecosystem consumer breaks; external/legacy
  callers of `/fetch-all` get 404 (breaking change, CHANGELOG-recorded, consumer
  migration = separate initiative).
- Depends on `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT` only — uses existing core APIs
  (`ModuleManager.addAdditionalModule/requireAdditionalModule`, `Environment.parseX`,
  `Parse.toSha256`, `ProcessingResult`); **no core changes required**.
- Sibling initiatives (market-data-collector, feature-engine `qre-patterns-rollout`) own
  client-side patterns — no overlap; this initiative deliberately adopts only the
  server-side analog of `ChunkedFetchSupport`.
- New env vars are additive; existing deployments unaffected (defaults preserve behavior).

## 7. Data contracts

- REST: **one approved break** — the five `GET .../fetch-all` routes are deleted (q09);
  every other endpoint, signature, and the `ProcessingResult` envelope is preserved.
  Chunked ops merge per-chunk results preserving each op's existing semantics
  (`bulkWrite ordered(false)`, summed `deleteMany` counts, driver-order `$in` results —
  same ordering class as today, OQ-2 decision); per-chunk fail-fast matches existing
  whole-op failure semantics (chunk-boundary delta approved, OQ-8).
- Env contract (additive): `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` (long, default
  600000), `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (int, default **10000** — bounded by
  default per user ruling; `-1` = unlimited escape hatch),
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (int, default 1000). Parsed via
  `Environment.parseLong/parseInt` two-arg forms; invalid values fail the build result →
  defaults + WARNING, never block boot.
- Module contract: additional module key `"infra-plane-performance-config"` →
  `InfraPlanePerformanceConfigurations`; resolved via static `resolve()`
  (`ModuleManager.getAdditionalModules` + cast, WARNING+defaults fallback — QRE idiom)
  but **cached per consumer in a `volatile` holder** — `getAdditionalModules` logs 2× INFO
  per call and infra-plane consumers are per-request paths (`sections/03` §3.5).
- Mongo: same collections, same document models; only query batching changes (multiple
  smaller `$in`/bulk ops instead of one large op — result-equivalent).

## 8. Deployment plan

Not a new deployable — infra-plane's existing `docker/java-21/` assets (core-alignment
s05-05) already cover the image. New env vars are optional; `expl/environment/
infra-plane-performance.env.example` documents them for operators. No Dockerfile, compose,
or CI changes in this initiative. If `q10` docs reveal a needed `expl/` cross-reference,
it is a one-line edit inside already-planned files — flagged, not scoped.

## 9. Control and operational surface

- **Removed surface:** all five `GET .../fetch-all` endpoints (Universal + domain) —
  approved breaking change (q09). All other endpoints unchanged.
- No new terminal commands, endpoints, or stats — command-layer work is core-alignment's
  (deferred). `TerminalProgressRunner` retained consciously over QRE's
  `TerminalProgressSupport` (recorded non-adoption, `sections/01` §4).
- No auth-behavior change: `// TEMPORARILY NO SECURE LAYERS` marker and shared
  Auth-Clear-Key semantics stay as-is (OQ-4 decision — flagged for a future security
  initiative).
- New operator surface = three env vars + WARNING logs on: perf-config build failure
  (defaults used), module-registration failure, `Saved*` size-bound eviction, per-chunk
  repository failures (existing `ProcessingResult.error` propagation).
- `expl/environment/infra-plane-performance.env.example` is the operator reference.

## 10. Step decomposition

All external `core-alignment:` gates are **WAIVED by user ruling (OQ-7, 2026-12-13)** —
the migrated tree is treated as the post-core-alignment reality. No step carries an
external `depends_on` anymore; the test-infra (q07) and minimal-docs (q10) slices that
core-alignment would have owned are absorbed explicitly below rather than silently.

### Step q01 — Swap dead Spring Data starter for explicit `mongodb-driver-sync`
- id: q01-build-dep-swap
- stage: implementation
- title: Replace `spring-boot-starter-data-mongodb` with BOM-managed `mongodb-driver-sync`
- goal: pom declares the driver the code actually uses and drops all Spring Data artifacts — the starter is the SOLE provider of `com.mongodb.*` (core has zero Mongo deps), so plain removal breaks compilation
- depends_on: []
- touches: [infra-plane/pom.xml]
- inputs: [sections/06 §1, plan/core-alignment/PLAN.md:14, sections/02-build-migration.md:120,330, reviews/critic-sizing-verification.md F1]
- outputs: [infra-plane/pom.xml (starter block → org.mongodb:mongodb-driver-sync, no <version> — BOM-managed)]
- acceptance:
  - `grep -n "spring-boot-starter-data-mongodb\|spring-data" infra-plane/pom.xml` → 0 hits
  - `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.springframework.data` → no spring-data artifacts
  - `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.mongodb` → driver-sync + driver-core present
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green from repo root
- size: one concern (single dependency swap)

### Step q02 — Correct `STYLE_GUIDE.md` for infra-plane
- id: q02-docs-style-guide
- stage: docs
- title: Repo-local correction of stale core references in STYLE_GUIDE.md
- goal: STYLE_GUIDE.md references infra-plane paths/packages/commands, keeps all generic rules
- depends_on: []
- touches: [STYLE_GUIDE.md]
- inputs: [sections/06 §2, plan/core-alignment/sections/01-repo-skeleton.md:200-204]
- outputs: [STYLE_GUIDE.md (corrected references)]
- acceptance:
  - `grep -n "core/pom.xml\|core is the project\|DP-3510-frameworks\|own-frameworks" STYLE_GUIDE.md` → 0 hits
  - `grep -n "infra-plane/pom.xml" STYLE_GUIDE.md` → ≥1 hit
- size: one file, one concern

### Step q03 — `InfraPlanePerformanceConfigurations` trio + wiring
- id: q03-perf-config
- stage: implementation
- title: Performance-config module (config + env builder + resolve + registration + env example)
- goal: Three `INFRA_PLANE_*` knobs resolvable via `resolve()` with behavior-preserving defaults except `SAVED_ENTITIES_MAX_SIZE=10000` (bounded by default per user ruling), non-fatally registered at bootstrap
- depends_on: []
- touches: [additional_modules/configs/InfraPlanePerformanceConfigurations.java, additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java, additional_modules/AdditionalDataLoadController_Impl.java, expl/environment/infra-plane-performance.env.example]
- inputs: [sections/03, research/qre-pattern-catalog.md §2.3]
- outputs: [new config class, new builder, modified AdditionalDataLoadController_Impl, new env example]
- acceptance:
  - `mvn -B -ntp -f infra-plane/pom.xml clean compile` green
  - `git grep -n "INFRA_PLANE_" expl/environment/infra-plane-performance.env.example` lists all three vars with defaults 600000 / 10000 / 1000
  - `InfraPlanePerformanceConfigurations` no-arg defaults: `SAVED_ENTITIES_MAX_SIZE == 10000`
  - Boot with invalid `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` logs WARNING and continues on defaults (manual smoke or q08 unit coverage)
- size: one module boundary (config trio + one wiring point)

### Step q04 — Server-side chunked batching in `Universal_RepositoryImpl`
- id: q04-bounded-ops
- stage: implementation
- title: Internal chunked ops for the 5 caller-sized repository ops (behavior-preserving)
- goal: `checkExistanceManyById`, `fetchManyById`, `placeMany`, `replaceManyById`, `removeManyById` process caller-sized lists in `UNIVERSAL_BATCH_SIZE` chunks using the SAME driver calls per chunk (`bulkWrite ordered(false)`, `deleteMany`, `find(in(...))`); interfaces, REST envelope, and per-op semantics preserved; `resolve()` consumed via a cached volatile holder (never per-request); **every chunked path returns a correct `ProcessingResult`** — success payloads, merged counts/messages, and per-chunk error propagation verified (OQ-8 approved)
- depends_on: [q03-perf-config]
- touches: [tools/BatchingSupport.java, repositories/implementations/Universal_RepositoryImpl.java]
- inputs: [sections/02, sections/03 §3.5, research/infra-plane-current-state.md §2.3, reviews/critic-ecosystem-overlap.md F1/F4, reviews/critic-sizing-verification.md F3]
- outputs: [new BatchingSupport, modified Universal_RepositoryImpl]
- acceptance:
  - `Universal_RepositoryInt.java` unchanged by THIS step (`git diff` on the fetchAll decl stays — q09 owns interface edits; the 5 chunked signatures untouched)
  - `grep -n "chunkRanges" infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` → exactly 5 call sites
  - `grep -n "ordered(false)" .../Universal_RepositoryImpl.java` → preserved per chunk; no `insertMany`/`ordered(true)` introduced
  - `chunkRanges` result handled via explicit `getSuccess()` check — no new unchecked `.getData()`
  - `resolve()` appears only inside a cached `performanceConfig()` accessor, not inline per call
  - Return-correctness review (OQ-8): each of the 5 ops returns the same `ProcessingResult` success payload shape as before (merged docs, prefilled existence map, static messages, summed `removeManyById` count); a chunk failure returns `ProcessingResult.error` propagating that chunk's log — code-review checklist item in sections/02 §3.2
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green
- size: one repository + one helper class

### Step q05 — `Saved*` configurable TTL + bounded size (default 10000)
- id: q05-saved-cache-bounds
- stage: implementation
- title: Bounded Saved* caches consuming performance config
- goal: Four `Saved*` classes honor `SAVED_ENTITIES_IDLE_TTL_MS` and `SAVED_ENTITIES_MAX_SIZE` (default **10000**, `-1` = unlimited) oldest-first eviction via a cached `static volatile` config holder (`resolve()` never on hot paths); public API unchanged
- depends_on: [q03-perf-config]
- touches: [tools/saved_entities/SavedServices.java, tools/saved_entities/SavedConfigs.java, tools/saved_entities/SavedServiceReports.java, tools/saved_entities/SavedTokens.java]
- inputs: [sections/04, sections/03 §3.5]
- outputs: [four modified Saved* classes]
- acceptance:
  - `grep -rn "60_000 \* 10" infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/` → 0 hits
  - Each class has `private static volatile InfraPlanePerformanceConfigurations` holder; `resolve()` called only inside its `performanceConfig()` accessor
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green
  - Default (no env) behavior: cache bounded at 10000 entries — deliberate hardening per user ruling, noted in review
- size: one concern across four sibling classes (identical shape)

### Step q06 — Checked auth-clear-key hashing across controllers
- id: q06-auth-hash-sweep
- stage: implementation
- title: Replace unchecked `Parse.toSha256(...).getData()` with shared `AuthHashSupport` helper
- goal: All ~41 call sites check the hash result; helper centralizes null/empty + failure handling
- depends_on: []
- touches: [tools/AuthHashSupport.java, controllers/Base_Controller.java (unchanged — reference only), controllers/Configs_Controller.java, controllers/ServiceReports_Controller.java, controllers/Services_Controller.java, controllers/Tokens_Controller.java, controllers/Universal_Controller.java]
- inputs: [sections/05]
- outputs: [new AuthHashSupport, five modified controllers]
- acceptance:
  - `grep -rn "toSha256" infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` → 0 hits
  - `grep -rn "hashAuthClearKey" infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` → ~41 hits
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green
- size: one helper + one mechanical sweep (may split per-controller if review requires)

### Step q07 — Test infrastructure bootstrap (absorbed core-alignment s06-02 slice)
- id: q07-test-infra
- stage: tests
- title: Minimal JUnit5 test infrastructure so `mvn test` runs
- goal: `infra-plane/pom.xml` gains JUnit5 test deps and `src/test/java` exists with a smoke test proving the harness — this initiative now OWNS the test infra core-alignment s06-02 would have provided (gate waived, OQ-7); deliberately minimal, NOT the full s06-02 scope (no TestSupport framework, no InMemoryRepositories, no Boot test slice)
- depends_on: [q01-build-dep-swap]
- touches: [infra-plane/pom.xml, infra-plane/src/test/java/**]
- inputs: [STYLE_GUIDE.md §9 (JUnit prescription), plan/core-alignment/sections/06-verification.md (s06-02 intent — reference only, do not replicate wholesale)]
- outputs: [pom test-scope deps, src/test skeleton + one smoke test]
- acceptance:
  - pom gains `org.junit.jupiter:junit-jupiter` (test scope, BOM-managed version — no `<version>`); NO spring-boot-starter-test unless a test demonstrably needs it
  - `mvn -B -ntp -f infra-plane/pom.xml test` executes ≥1 test and exits green
  - Smoke test is deterministic, no Spring context, no Mongo, no private infra
  - `git diff infra-plane/pom.xml` shows ONLY the test-dep addition on top of q01's swap
- size: one concern (pom deps + test skeleton) — serialized after q01 because both touch pom.xml

### Step q08 — Unit tests for new pure helpers
- id: q08-unit-tests
- stage: tests
- title: JUnit tests for BatchingSupport, config resolve/defaults, Saved* bounds
- goal: `src/test` coverage proving chunk edge cases, env-parse fallback incl. MAX_SIZE=10000 default, cached-holder resolution, eviction order — no Mongo required
- depends_on: [q03-perf-config, q04-bounded-ops, q05-saved-cache-bounds, q07-test-infra]
- touches: [infra-plane/src/test/java/**]
- inputs: [sections/02 §6, sections/03 §7, sections/04 §4]
- outputs: [test classes under src/test/java/io/github/dp3510/infra_plane/...]
- acceptance:
  - `mvn -B -ntp -f infra-plane/pom.xml test` green with all new suites
  - `BatchingSupportTest` covers: size 0, size == batchSize, size % batchSize == 0, size < batchSize, batchSize > size
  - Config tests cover: defaults (incl. MAX_SIZE 10000), invalid env → builder failure → defaults fallback, `resolve()` unregistered → WARNING+defaults
  - Saved* tests cover: bound enforcement evicts oldest-first at 10000 default, `-1` disables, TTL boundary
  - Tests are deterministic, no private infrastructure (STYLE_GUIDE §9 rules)
- size: one test suite group for three pure units

### Step q09 — Remove all `fetchAll` endpoints and methods (breaking change)
- id: q09-fetchall-removal
- stage: implementation
- title: Delete the five `/fetch-all` REST endpoints + full vertical fetchAll surface + SDK dead constants
- goal: User ruling "fetch all is unsecure" — remove all five fetchAll endpoints (Universal + 4 domain), their service/repository-int/repository-impl methods, `EndPointConfigurations` constants, SDK `EndPointConfigurations` dead constants, and record the break in CHANGELOG
- depends_on: [q04-bounded-ops, q06-auth-hash-sweep]
- touches: [controllers/{Universal,Services,Configs,Tokens,ServiceReports}_Controller.java, services/{Universal,Services,Configs,Tokens,ServiceReports}_Service.java, repositories/interfaces/*_RepositoryInt.java, repositories/implementations/*_RepositoryImpl.java, additional_modules/configs/EndPointConfigurations.java, CHANGELOG.md, sdks/infra-plane-integration-sdk/.../configs/EndPointConfigurations.java]
- inputs: [sections/07-fetchall-removal.md]
- outputs: [fetchAll surface deleted across 5 vertical slices; SDK constants removed; CHANGELOG breaking-change entry]
- acceptance:
  - `grep -rn "fetchAll\|FETCH_ALL\|fetch-all" infra-plane/src` → 0 hits
  - `grep -rn "FETCH_ALL" /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/src` → 0 hits
  - SDK diff limited to `configs/EndPointConfigurations.java` only
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green
  - `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean verify` green
  - `CHANGELOG.md` contains a breaking-change entry naming the removed `/fetch-all` routes
- size: one concern (dead-surface vertical removal ×5 + SDK constants) — larger than typical but fully mechanical; may split domain-vs-universal at review if needed

### Step q10 — Docs pages for new env vars (minimal docs subtree)
- id: q10-perf-docs
- stage: docs
- title: `docs/1.5.1/arguments/infra-plane/` pages + minimal `arguments/README.md` for the three INFRA_PLANE_* perf vars
- goal: Operator docs for the new env vars; creates only the minimal `docs/1.5.1/arguments/` subtree it needs — the broader docs tree is core-alignment s05-01..s05-03 scope (gates waived, NOT claimed done; this step does not replicate it)
- depends_on: [q03-perf-config]
- touches: [docs/1.5.1/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md, docs/1.5.1/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md, docs/1.5.1/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md, docs/1.5.1/arguments/README.md]
- inputs: [sections/03, plan/core-alignment/sections/05-docs-examples-deployment.md §1.3 (:102,:501-507) — format reference only]
- outputs: [three arguments/infra-plane pages + minimal README index containing the infra-plane group]
- acceptance:
  - One page per var under `arguments/infra-plane/` documenting env name, type, default (600000/10000/1000), effect, and example
  - `docs/1.5.1/arguments/README.md` exists and lists the three vars under an infra-plane group; it MUST NOT fabricate sibling groups (core-inherited/MONGO_DB_* pages remain core-alignment scope — index may note them as pending or omit)
  - `git grep -l "INFRA_PLANE_UNIVERSAL_BATCH_SIZE" docs/` → ≥1 hit
- size: three small doc pages + one index — unblocked (gate waived)

## 11. Verification plan

Exact commands (repo root = `/home/main/Projects/Repositories/own/apps/infra-plane`):

- **Prerequisite (fresh env only):** `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install` — core snapshot is local-only. Verified present in `~/.m2` on this machine; record caveat in STATUS if a clean env fails to resolve.
- **Canonical verify (CI parity, `.github/workflows/ci.yml:50`):**
  `mvn -B -ntp -f infra-plane/pom.xml clean verify`
- **Compile-only cheap gate:** `mvn -B -ntp -f infra-plane/pom.xml clean compile`
- **Tests:** `mvn -B -ntp -f infra-plane/pom.xml test` (q07 infra + q08 suites).
- **SDK verify (q09 only):** `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean verify`
- **Static acceptance greps** per step (listed in each step's acceptance; e.g., zero
  `toSha256` in controllers, zero `spring-boot-starter-data-mongodb`/`spring-data` in pom,
  zero `60_000 * 10` in saved_entities, zero `fetchAll`/`FETCH_ALL`/`fetch-all` in
  `infra-plane/src` and SDK `src`).
- **Wire-compat:** no signature/envelope diff by construction except the approved
  fetchAll removal; if core-alignment's s06-03 normalized-baseline smoke exists at
  execution time, re-run its REST smoke after q04/q06/q09 land (manual checklist).
- **Breaking-change smoke:** confirm `GET <base>/fetch-all` returns 404 on all five
  route groups after q09; confirm all other endpoints still respond.
- **Manual smoke (optional, operator-visible):** boot with
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE=10` against a Mongo with >10 docs and confirm chunked
  fetch returns merged results; invalid batch size → WARNING + defaults.

## 12. Publication plan

- **Target branch: `dev`** (user ruling, former OQ-6 — NOT `impr`; the core-alignment
  branch collision is moot). Work-type classification remains `impr` (improvement work);
  commits land on `dev` directly per user instruction — still never on `main`.
- **`plan/` gitignore is now a HARD precondition:** `.gitignore` does NOT ignore `plan/`
  (verified 2026-12-13: `git check-ignore plan/` fails, `git status` shows `?? plan/`).
  core-alignment's s01-root-files has not landed it. **First commit of this initiative
  must add `plan/` and `*.env` to `.gitignore`** (same rule core-alignment uses) — or a
  standalone `.gitignore` commit precedes all others. Verify `git check-ignore plan/`
  passes before any other file is committed.
- Commit split by concern (each step = one logical commit group):
  0. `.gitignore` — "Ignore plan artifacts and env files." (precondition, first)
  1. `q01` build hygiene — "Replaced Spring Data Mongo starter with mongodb-driver-sync."
  2. `q07` test infra — "Added JUnit test infrastructure."
  3. `q03` perf config — "Added infra-plane performance configuration module."
  4. `q04` bounded ops — "Chunked universal repository batch operations."
  5. `q05` cache bounds — "Bounded saved-entities caches with configurable eviction."
  6. `q06` auth hash — "Checked auth clear key hashing in controllers."
  7. `q08` tests — "Added unit tests for batching, config, and cache bounds."
  8. `q09` fetchAll removal — "Removed fetch-all endpoints (breaking change)."
  9. `q10` docs — "Documented infra-plane performance env vars."
  10. `q02` style guide — "Corrected STYLE_GUIDE.md for infra-plane."
- Order: `.gitignore` → q01/q02 anytime → q07 → q03 → q04/q05/q06 → q08 → q09 → q10.
  (q09 after q04+q06 to serialize same-file edits; q08 after all three impl steps.)
- **Push only on explicit user request**; no commit to `main`.

## 13. Open questions — ALL RESOLVED (user rulings, 2026-12-13)

**User decisions:**

- ~~OQ-1 `fetchAll` bounding~~ → **REMOVED ENTIRELY** — "fetch all is unsecure, remove it
  from infra-plane and sdk"; all five `/fetch-all` endpoints + full vertical surface +
  SDK dead constants deleted (q09, `sections/07`). Breaking change; consumer-app
  migration = separate initiative.
- ~~OQ-3 `SAVED_ENTITIES_MAX_SIZE` default~~ → **10000** (bounded by default, active
  hardening; `-1` = unlimited escape hatch).
- ~~OQ-4 `// TEMPORARILY NO SECURE LAYERS`~~ → **NO-ACTION** — auth is a shared
  Auth-Clear-Key header (SHA-256'd per request); no per-user layers exist or are added.
  Marker and semantics unchanged; flagged for a future security initiative.
- ~~OQ-6 publication branch~~ → **`dev`** (not `impr`).
- ~~OQ-7 core-alignment gates~~ → **ALL THREE WAIVED** (`s03-03`, `s06-02`, `s05-02b`
  treated as done); q07 now owns minimal test-infra bootstrap, q10 owns minimal docs
  subtree — both explicitly scoped, not silent absorption.
- ~~OQ-8 chunk-boundary partial-failure~~ → **APPROVED** as RAM-reduction hardening;
  return-correctness acceptance added to q04/`sections/02` §3.2.

**Plan-resolved during r1 (critics agreed, no user input needed):**

- ~~OQ-2 result ordering~~ → **DECIDED**: `$in`/bulk ops return driver order, not
  id-order, before and after chunking; no ordering contract exists to preserve.
- ~~OQ-5 negative caching~~ → **DECIDED: NOT-ADOPTED** for this initiative.

**No open questions remain.** Implementation may proceed; deviations still go through
`STATUS.md` deviation log + orchestrator.
