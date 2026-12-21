# Critic verdict — ecosystem completeness lens

- Lens: (a) ecosystem correctness vs core 2.0.0 APIs (`sdks/core` @ `main`=`035aeac`, `dev`=`84e9dd0`) and canonical consumer `sdks/infra-plane-integration-sdk`; (b) completeness vs user task (repo parity with core, docs/license/CI/coverage, latest core features, conventions/namings refactor, public-release prep).
- Reviewed: `plan/core-2.0-release/PLAN.md` + `sections/01-repo-build-code.md` + `sections/02-docs-expl-verify-publish.md` (2026-12-15).
- Verdict: **CHANGES**

## Findings (severity order)

### 1. BLOCKING — Step double-booking and wrong step count across sections/PLAN

PLAN.md §10 claims "Total: 21 steps" but the plan actually defines **25** steps (rb-01…rb-15 = 15; doc-01…05, expl-01, docker-01, verify-01, verify-02, pub-01 = 10). Worse, three work packages are owned by BOTH section files with no `depends_on` edge between them, so two fresh-context implementers would write the same files:

- **docs**: rb-12 (sec-01 §F, lines ~519-529) creates the `docs/2.0.0/` skeleton + full env-var `arguments/` coverage; rb-13 (lines ~531-541) creates usage/migration/feature-adoption docs. Section 02 doc-01…doc-05 create the *same* `docs/2.0.0/` tree, the same arguments pages (doc-02/doc-03 explicitly cover the `MongoDBConfigurations_EnvLoader` vars and secrets vars that rb-12 covers), the same `migration.md`, `usage/*`, `components/*`. doc-01 `depends_on: [core-2.0-migration]` (=rb-07 per PLAN §10) and rb-12 `depends_on: [rb-10]` — neither sees the other. Both touch `docs/2.0.0/README.md`, `docs/2.0.0/migration.md`, `docs/2.0.0/arguments/**`.
- **expl/docker**: rb-14 (sec-01, lines ~543-553) creates `expl/environment/*.env.example` + `expl/README.md` rewrite + a docker *decision* ("either gains a template or a documented decision to keep deferring"). Section 02 expl-01 creates the same expl files and docker-01 *already decided* to build `docker/java-21/` — rb-14's fallback option contradicts the decided plan and both write `expl/environment/` and `expl/README.md`.
- **tests**: rb-07 (sec-01 §C, lines ~214-231) owns "all 5 src/test files" import migration as its green gate; verify-01 (sec-02, lines ~464-476) again "fix existing tests for core 2.0 imports" on the same 5 files plus adds loader tests. Overlapping `touches`.
- PLAN.md wave table W4 (line 94) lists only "rb-11, doc-01…doc-05, expl-01, docker-01, verify-01" and **omits rb-12, rb-13, rb-14 entirely**, while sec-01's own wave summary assigns them to W4.

Required correction: orchestrator must dedupe before approval — assign docs/expl/docker ownership to exactly one section (natural split: sec-02 owns doc-*/expl-*/docker-*; sec-01 keeps rb-12/13/14 only as inputs or drops them), add the missing `depends_on` edges, fix the W4 row, and correct the total. The plans half-acknowledge this (sec-01 Q6 "flagged for orchestrator merge"; sec-02 uses the `core-2.0-migration` placeholder) but PLAN.md does not resolve it — as written, pub-01 would commit duplicated/conflicting artifacts.

### 2. BLOCKING (design gap) — `MongoDBConfgurations` → `MongoDBModule` conversion is under-specified with a questionable leaning

Sec-01 §D rb-09 table (lines ~269-273): the plan notes `MongoDBConfgurations` is "populated by `MongoDBConfigurations_EnvLoader`, so POJO + builder". Verified against source: `additional_modules/configs/MongoDBConfgurations.java:7-25` is a **static mutable holder** (`public static` fields + `WERE_LOADED` flag) written imperatively by the loader — there is no builder and no module registration producing it. A POJO+`LxBuildableInt` conversion requires a new `MongoDBModuleBuilder`, loader rewrite, registration, and rewriting **~51 static-field reads across 14 files** (32 of them inside the loader itself; readers include `MongoDBSetter.java:38-61` and one call each in 4 repository impls + 2 calls each in 4 services). The alternative — rename-only keeping the static-field shape — is cheaper but deviates from core's immutable-module convention and leaves `$ rb-modules` rebuild semantics undefined for it.

Required correction: rb-09 must state an explicit default decision (recommend: rename to `MongoDBModule` keeping the static-holder shape for this release, documented as a known deviation, OR commit to the full POJO conversion with the call-site blast radius listed in `touches`), instead of "verify which during implementation". Same clarification needed for whether `InfraPlanePerformanceModule`/`MongoDBModule` migrate from `getAdditionalModules("infra-plane-performance-config")` string keys to `addModule(Class,T)`/`requireModule(Class)` — the plan allows either (Q4) which is fine, but the MongoDB static-holder case should not be left open because it changes step size by ~an order of magnitude.

### 3. Minor — `CoreVersion` fallback behavior misstated

Sec-01 §B (lines ~163-166) says `InfraPlaneVersion` should "log a `ProcessingResult.error` fallback returning `"not-set"` if unreadable — match core's `CoreVersion` behavior exactly". Actual `sdks/core/core/.../core/CoreVersion.java:8-30`: returns the constant `"unknown"`, performs **no logging**, uses **no `ProcessingResult`**, reads `core-version.properties` key `core.version`. Correction: mirror `unknown` + silent fallback (or state the deliberate deviation); drop the `not-set`/error-log claim.

### 4. Minor — §E perf row conflates two different perf concepts

Sec-01 §E row (line ~317) lists "`PerformanceTuningModule`, `getPerfModule()`, `$ prf-stats`, `$ gc`, 35 `PERF_*` vars" as one feature. Verified: `ModuleManager.getPerfModule()` returns `LxPerfModuleInt` (runtime perf facade, ModuleManager.java ~line 521) while `PerformanceTuningModule` is the env-built config module whose builder parses the 35 `PERF_*` vars (`builders/env/modules/PerformanceTuningModuleBuilder.java`, accessor `getPerformanceTuningModule()`). `$ prf-stats`/`$ gc` are registered in `CommandSetterModule.java:85,119`. Since docs (rb-12/13, doc-*) will tell operators which env vars to set, the plan should name `PerformanceTuningModule`/`PERF_*` precisely and not imply `getPerfModule()` is the config accessor.

### 5. Minor — `TerminalProgressRunnerModule` usage phrasing

Sec-01 rb-05 table (line ~199) writes `TerminalProgressRunnerModule.processing("l2-bootstrap", 4, "...", task)` as if static. Verified: it is an instance method — SDK canonical is `new TerminalProgressRunnerModule(progressController).processing("l1-bootstrap", 6, task)` (`L1AppStarter.java:53-55`), and the 4-arg overload with description does exist (`TerminalProgressRunnerModule.java:72`). Harmless but should be written as constructor+call to avoid an implementer guessing.

### 6. Minor — `LogOutputModule` access pattern unspecified

rb-05 `L1HelpCommand` row says `tools.debugging.LogOutput` → `LogOutputModule` (`printCommandOutput` kept, LogOutputModule.java:160). Verified `printCommandOutput` is an instance method reached via `LogOutputModule.getInstance()` (SDK `L1HelpCommand.java:42`), not a static call like the old `LogOutput.printCommandOutput`. One-line clarification prevents a compile-error round-trip.

## Verified correct (evidence spot-checks — no action needed)

- **API renames all confirmed** against `sdks/core` @ `035aeac`: `CoreBootstrapModule.builder().appVersion().environment(LxEnvironmentInt).startTerminal(false).build().start()` (CoreBootstrapModule.java:23-44, `start()` returns `ProcessingResult<Boolean>`); `ModuleManager` in `core.core` with `getMainModule()`/`getNetworkModule()`/`getVaultModule()`/`getClientsModule()`/`getSecretManager()→LxSecretStoreInt`/`getTerminalProgressController()→LxProgressControllerInt`/`getBuilderRegistry()`/`getModuleFactoryRegistry()`/`addModule(Class,T)`/`requireModule`/`getAdditionalModules`/`existAdditionalModules`/`getCustom|Default|TrustEveryOneHttpClient` (ModuleManager.java:76-457); `NetworkModule.APP_PORT` exists (NetworkModule.java:9) and env `MAIN_MODULE_APP_PORT` is parsed by `NetworkModuleBuilder.java:63` — plan's `getNetworkModule().APP_PORT` is correct despite the `MAIN_MODULE_` env prefix; `LxDataLoadControllerInt` = four `ProcessingResult<Boolean> load*()` (matches infra-plane's four `*WithResult` twins in `AdditionalDataLoadController_Impl.java`); `LxSecretStoreInt` covers `exist/put/remove/use` + nested `SecretAction` (all used by infra-plane loaders); `VaultServerAdapterModule.fetchSecrets(HttpClient, LxSecretStoreInt, String, String)` signature confirmed (VaultServerAdapterModule.java:25-30); `LxBuildableInt<T>.build()` → `ProcessingResult<T>`; `LxTerminalInt.placeCommand/replaceCommand` → `ProcessingResult<Boolean>` (LxTerminalInt.java:13-18); `EnvironmentModule.of(Map)` exists (EnvironmentModule.java:43); `ShutdownControllerModule`, `TerminalModule`, `LogOutputModule` all exist at claimed packages; `LxAppStarterInt.processing()` still `void`.
- **13 core env renames** confirmed verbatim in `docs/2.0.0/migration.md` §6 (7 `DEBUGGING_MODULE_*` + 4 `MAIN_MODULE_*` + 2 `PERFORMANCE_MODULE_*`); app-owned vars (`MONGO_DB_*`, `ADDITIONAL_VAULT_*`, `INFRA_PLANE_*`) correctly identified as unaffected.
- **Pom machinery** versions verified verbatim vs `sdks/core/core/pom.xml` (enforcer 3.7.0, resources 3.5.0, compiler 3.16.0 `-Xlint:all -Werror`, surefire 3.6.1, jacoco 0.8.16, central-publishing 0.12.0, source 3.4.0, javadoc 3.12.0 `doclint=none`, gpg 3.2.8); keeping `spring-boot-starter-parent:4.2.0` for a deployable app is a sound, justified deviation from core's BOM-import library shape.
- **rb-01 worktree approach justified**: `git status` in `sdks/core` confirms uncommitted `ExecutionManagerModule.java` + test changes on `dev` and untracked `AGENTS.md`/`orch/`; `main`=`035aeac` is the tip — matches "latest core version of main".
- **Repo parity complete vs user task**: core root file set = infra-plane's + `AGENTS.md` + `NOTICE` (no CODEOWNERS anywhere in core/SDK — correctly absent); `LICENSE` GPLv2 and `CODE_OF_CONDUCT.md` already present; `.github` gap analysis (ci.yml main-only trigger, dead jacoco step, PR-template `-f core/pom.xml` stale path) all verified against actual files; `Universal_Controller.java:23` "TEMPORALY NO SECURE LAYERS" comment confirmed and properly escalated as OQ-6 security finding.
- **Feature adopt/defer decisions sound**: execution engine + per-task logging deferral justified (infra-plane has only interactive terminal commands, no `LxWorkloadInt` units); `BuilderRegistry` adoption + `$ rb-modules`/`$ log-sessions`/`$ exe-*`/`$ env*` free-via-bootstrap claims verified in `CommandSetterModule.java:85-138` and `CoreStarterModule.java:184`; `NetworkRequestSenderModule` deferral justified (only HTTP path is `VaultServerAdapterModule.fetchSecrets` fed by the three `get*HttpClient()` accessors, all still present).
- **infra-plane inventory matches plan**: ~70 main + 5 test Java files; `MongoDBConfgurations` typo, `AdditionalVautlSecrets_EnvLoader` typo, `additional_modules/` umbrella with singular `command/` + `additional/entities/{list,reload,purge}` subpackages all confirmed; command strings `$ ls-*`/`$ rl-*`/`$ pg-*`/`$ help` confirmed in `setters/L1CommandSetter.java:26-53`; SDK canonical layout (`main/`, `modules/`, `builders/env/modules/`, `loaders/`, `setters/`, `commands/`) confirmed as the rb-08/09/10 target.
- **Verification commands are real** (CI line: `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`; `-Prelease -Dgpg.skip=true` mirrors core RELEASING.md); no invented commands.

## Open questions / unverified assumptions

- Whether `docs/2.0.0/` depth should mirror core's ~196-file tree or the leaner service-domain tree in sec-02 §A.2 — sec-01 Q6 flags possible double-booking; resolved by finding 1's dedupe.
- `MongoDBModule` static-holder vs POJO decision (finding 2) is the only place where step sizing is genuinely uncertain.
- OQ-2 (`MONGO_DB_USE=false` boot) remains empirically pending — correctly deferred to verify-02.

## Required before re-review

1. Dedupe the docs/expl/docker/tests ownership between sec-01 (rb-12/13/14, rb-07 test touches) and sec-02 (doc-01…05, expl-01, docker-01, verify-01); fix PLAN.md step count and W4 row.
2. Make the `MongoDBModule` (and `InfraPlanePerformanceModule`) shape decision explicit in rb-09 with blast radius.
3. Apply minor corrections 3-6 (CoreVersion fallback, perf-module naming, runner instantiation, LogOutputModule.getInstance()).
