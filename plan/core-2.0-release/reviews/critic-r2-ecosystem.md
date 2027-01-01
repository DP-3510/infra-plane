# Critic verdict — core-2.0-release (round 2, final verification)

- Lens: verify every r1 finding is resolved in current artifacts + check for new defects introduced by the fixes (step count, depends_on graph, wave assignments, superseded markers, MongoDBModule decision, `$ rb-modules` claim, commit ordering, doc-04a/04b coverage).
- Reviewed: `PLAN.md` (incl. §10 "r1-critic resolutions"), `sections/01-repo-build-code.md`, `sections/02-docs-expl-verify-publish.md`, `STATUS.md` (2026-12-15, post-r1 revision).
- Evidence re-verified against `sdks/core` @ `main`=`035aeac` (`CoreVersion.java`, `BuildModulesCommand.java`, `ModuleBuilderControllerModule.java`, `BuilderRegistry.java`) and the infra-plane tree (file paths confirmed via `find`).
- Verdict: **CHANGES**

The r1 resolutions are correctly *recorded* in PLAN.md §10 and are factually accurate (verified: `CoreVersion` returns `"unknown"` silently — `core/core/CoreVersion.java:8-30`; `$ rb-modules` iterates fixed `BASIC_MODULE_KEYS`/`ADDITIONAL_MODULE_KEYS`, never `BuilderRegistry.getBuilderKeys()` — `BuildModulesCommand.java:24-25`, `ModuleBuilderControllerModule.java:52-66`). However, most corrections were **not propagated into the section files or into PLAN.md §9/§12**, leaving direct contradictions between artifacts that fresh-context implementers will read. This is the same defect class r1 blocked on, one level down.

## Blocking findings

### 1. `$ rb-modules` false claim survives in PLAN.md §9 and all of section-01

- **PLAN.md §9 line 82** still states: "core 2.0 commands (`$ exe-stats`, …, `$ rb-modules`) become available through bootstrap; **infra-plane builders registered so `$ rb-modules` covers them**." This directly contradicts PLAN.md §10 line 104 ("registering infra-plane builders alone does NOT make them rebuildable … acceptance no longer claims `$ rb-modules` coverage").
- **sections/01 §E line 322** still says: "Register infra-plane env builders (rb-09) **so `$ rb-modules` covers them**."
- **sections/01 rb-09 prose lines 275-277** still says: "register infra-plane's env builders … **so `$ rb-modules` rebuilds them** — this is the cheap, aligned adoption."
- **sections/01 rb-09 goal line 482** still claims "its builders are rebuildable via `$ rb-modules`."
- Evidence: `BuildModulesCommand.java:24-25` calls only `buildBasicModulesWithResult()`/`buildAdditionalModulesWithResult()`, which iterate the fixed key lists (`ModuleBuilderControllerModule.java:52-66, 96-121`). A builder registered under `infra-plane-performance`/`mongo-db` is never reached.
- **Correction:** apply the §10 resolution everywhere: §9 → "builders registered in `BuilderRegistry` for API alignment; `$ rb-modules` covers only core's fixed module keys — documented limitation"; §E row and rb-09 prose/goal likewise; docs steps must state the limitation.

### 2. `MongoDBModule` rename-only decision recorded in PLAN.md but not propagated to section-01 rb-09

- PLAN.md §10 line 103 decides: **rename-only** `MongoDBConfgurations`→`MongoDBModule` keeping the static-holder shape; POJO/builder conversion deferred as a recorded deviation.
- **sections/01 rb-09 table line 269 is unchanged** and still prescribes the opposite: "`public final` UPPER_SNAKE POJO … (verify which during implementation — it is populated by `MongoDBConfigurations_EnvLoader`, so **POJO + builder**)." The step still leaves the decision open, and its `touches` (line 484) still lists `builders/env/modules/*.java` + "Add `MongoDBModuleBuilder` if MongoDBModule becomes env-built" (line 272) without recording the decided answer.
- This is exactly the ~10x step-size ambiguity r1 finding 2 demanded be closed. As written, two implementers (or the same one reading section-01) can legitimately choose the POJO conversion, blowing up rb-09b's scope (51 static reads across ~14 files per r1 evidence).
- **Correction:** edit section-01 §D rb-09 table + rb-09b step text to state the rename-only default, name it a deviation, and scope `MongoDBModuleBuilder` out.

### 3. rb-09 split exists only in PLAN.md — no rb-09a/rb-09b step schemas; stale `rb-09` id references

- PLAN.md §10/W3 define canonical ids `rb-09a`/`rb-09b`, but **section-01 §F still defines a single `rb-09` step** (lines 478-492) with `depends_on: [rb-08]` and the pre-split goal. There are no step schemas (goal/touches/acceptance/depends_on) for rb-09a or rb-09b anywhere — implementers have no machine-readable contract for half the refactor.
- **rb-10 `depends_on: [rb-08, rb-09]` (line 499)** references the now-nonexistent id `rb-09`; should be `rb-09b` (transitively rb-09a). PLAN wave table W3 has the correct order but the section file does not.
- **Correction:** split the rb-09 step block in section-01 into rb-09a (renames incl. typo fix) and rb-09b (`LxBuildableInt` builders + registry + typed lookups, `depends_on: [rb-08, rb-09a]`), and update rb-10's depends_on.

### 4. Section-02 §E publication plan is stale and contradicts PLAN.md §12 — pub-01 points at it

- **sections/02 §E lines 337-345** still specifies the OLD 5-commit split with `impr:`/`test:`/`docs:`/`chore:` prefixes and the OLD order (commit 1 = core 2.0 migration, commit 2 = "repo-parity refactor … version source, pom metadata"). That order is the compile-unsafe one r1 verification-publication finding 2 blocked on (`InfraPlaneVersion`/version resource land in rb-04 but `Main.java` consumes them in rb-05).
- PLAN.md §12 was correctly rewritten (6 compile-safe commits, no prefixes), but **pub-01's goal (line 511) says "the ordered split from §E"** — ambiguous; if the implementer follows section-02 §E they reproduce both r1 defects. Section-02 §E line 345 even still says "Commit message style: short capitalized English sentence" while its own examples carry prefixes — internally contradictory.
- **Correction:** rewrite section-02 §E to mirror PLAN.md §12 verbatim (or replace it with a pointer to PLAN.md §12 as canonical).

### 5. Section-01 §B `InfraPlaneVersion` spec still prescribes the wrong fallback

- Lines 163-166 still say: "log a `ProcessingResult.error` fallback returning `"not-set"` if unreadable — match core's `CoreVersion` behavior exactly."
- Verified `sdks/core/core/.../core/CoreVersion.java:8-30`: returns `"unknown"`, **no logging, no `ProcessingResult`**, reads key `core.version`. PLAN.md §10 line 109 records the correction; section-01 was not edited. An implementer following §B writes a spec-violating class.
- **Correction:** update §B text to "mirror `CoreVersion` exactly: silent `"unknown"` fallback" (or state a deliberate deviation).

## Non-blocking findings (fix in same revision)

### 6. Step count arithmetic wrong: actual canonical steps = 23, PLAN says 22

PLAN.md line 97: "Total: 22 steps (rb-01…rb-11 minus superseded = 11, …)". rb-01…rb-11 is 11 ids, but the rb-09→rb-09a/rb-09b split adds one → 12 rb-steps. 12 + 6 doc + expl-01 + docker-01 + verify-01 + verify-02 + pub-01 = **23**. Also "minus superseded" is wrong phrasing — rb-12…rb-15 were never inside rb-01…rb-11. Fix the count and the parenthetical.

### 7. Residual r1 items not applied in section files

- **doc-05 acceptance (section-02 line 446)** still conditional: "no stale `*Configurations` names remain **if the rename landed**" — r1 required unconditional on final names.
- **verify-01 goal (line 483)** still includes "update the 5 existing test files' core imports" — duplicates rb-07's green-gate scope (r1 sizing finding 8 asked to tighten to new test classes only). Harmless since depends_on ordering makes them no-ops, but the contract is still wrong.
- **rb-06 touches (section-01 line 436)** still lists `loaders/env/...`, `setters/MongoDBSetter.java` "(paths pre-move; see rb-08)" — those paths do not exist pre-move (actual: `additional_modules/loaders/env/...`, confirmed via `find`); acceptance line 440 correctly greps `additional_modules/...`. Normalize touches to real paths.
- **§E perf row (section-01 line 317)** still conflates `getPerfModule()` (`LxPerfModuleInt` runtime facade) with `PerformanceTuningModule`/`PERF_*` config — PLAN §10 claims the distinction was made; section unchanged.
- **API phrasing (section-01 lines 199, 202)**: `TerminalProgressRunnerModule.processing(...)` still written as a static call (actual: instance method — `new TerminalProgressRunnerModule(controller).processing(...)` per SDK `L1AppStarter.java:48-58`); `LogOutputModule.printCommandOutput` still lacks the `getInstance()` accessor note.

### 8. Minor graph/wave inconsistencies

- W4 notation `{doc-04a, doc-04b, doc-05}` implies parallelism, but `doc-04b depends_on: [doc-01, doc-04a, rb-10]` — doc-04b must run after doc-04a. Write the wave as `doc-04a → doc-04b`.
- `doc-04a` and `doc-04b` both list `docs/2.0.0/usage/README.md` in `touches` — serialized by depends_on so not fatal, but assign README ownership to one step.
- Section-02 verify-02 still lacks the concrete boot-smoke command; PLAN §10/§11 now names `mvn -B -ntp -f ./infra-plane/pom.xml spring-boot:run` with a minimal env file — propagate that into verify-02/D.3 (r1 finding 6 partially resolved at PLAN level only).
- rb-04 acceptance still doesn't state that `-Werror` covers test-compile (PLAN §10 asserts it; add one line to rb-04).

## Verified resolved (no action needed)

- **Dedup/superseded markers**: PLAN §10 banner + section-01 §F banner (lines 335-338, "Do NOT implement rb-12…rb-15") are unambiguous; W4 row no longer lists rb-12…rb-15.
- **depends_on corrections**: doc-02/03 → `[doc-01, rb-10]`; doc-04a → `[doc-01, rb-10]`; doc-04b → `[doc-01, doc-04a, rb-10]`; doc-05 → `[doc-01, rb-10]`; verify-01 → `[rb-10]`. Graph is acyclic; every section-02 step has explicit deps.
- **doc-04a/04b coverage vs original doc-04 scope**: complete — rest-api (04a) + usage/{terminal,configuration,operations} + integration/{README,sdk-consumers,endpoints,wire-compatibility} + conventions + architecture/{README,request-lifecycle} + components/README stub (04b) covers §A.2's usage/integration/conventions/architecture surface; components detail remains doc-05.
- **PLAN §12 commit order**: compile-safe — (1) rb-02/03/04 green on core 1.5.1 incl. `InfraPlaneVersion`+version resource, (2) rb-05/06/07 migration, (3) rb-08/09a/09b/10 refactor, (4) verify-01, (5) rb-11+docs, (6) expl-01+docker-01. Each commit provides what later ones use.
- **Commit-message style**: PLAN §12 correctly specifies plain capitalized sentences, no prefixes (matches core history).
- **Enforcer/Maven floor**: "copy core pom machinery verbatim" is an acceptable resolution of r1 finding 7.
- **Ecosystem spot-checks**: `CoreVersion` "unknown" fallback, `BuildModulesCommand` fixed key lists, `BuilderRegistry.getBuilderKeys()` existence, infra-plane file inventory and `additional_modules/` layout all confirmed against source.

## Open questions / unverified assumptions

- Whether section-01's rb-12…rb-15 bodies should be physically deleted vs. banner-marked — banner is sufficient if implementers honor it, but deleting would eliminate the stale-acceptance risk entirely (optional).
- OQ-2 (`MONGO_DB_USE=false` boot) still empirically pending — correctly deferred to verify-02.
- I did not execute any build; all verification is static.

## Required before approval

1. Propagate the `$ rb-modules` limitation into PLAN §9 and all section-01 spots (finding 1).
2. Propagate the `MongoDBModule` rename-only decision into section-01 rb-09/rb-09b (finding 2).
3. Create real rb-09a/rb-09b step schemas in section-01; fix rb-10 depends_on (finding 3).
4. Rewrite or pointer-fix section-02 §E to match PLAN §12 (finding 4).
5. Fix the `InfraPlaneVersion` fallback spec in section-01 §B (finding 5).
6. Fold in non-blocking items 6-8 in the same pass.
