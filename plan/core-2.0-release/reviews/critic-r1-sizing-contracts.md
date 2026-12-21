# Critic verdict — core-2.0-release

- Lens: (a) step sizing, (b) contract implementability, (c) dependency/wave correctness
- Reviewed: `PLAN.md` + `sections/01-repo-build-code.md` + `sections/02-docs-expl-verify-publish.md` (2026-12-15 draft, STATUS=IN_REVIEW)
- Evidence verified against: `sdks/core` working tree (`dev`, API-identical to `main`@`035aeac` for all cited surfaces — only `ExecutionManagerModule` differs, deferred anyway), `sdks/infra-plane-integration-sdk` (`main`), and the infra-plane tree (75 main + 5 test Java files, file list confirmed).

## Verdict: CHANGES

Three blocking findings (double-booked scope, an unachievable rb-09 goal, missing depends_on edges for post-rename docs), plus sizing corrections. All other assumed core 2.0 APIs were verified to exist with the signatures the plan assumes.

---

## Blocking findings

### 1. Double-booked docs/expl/verify scope — PLAN.md wave table silently drops section-01 steps rb-12…rb-15

- **Location:** `PLAN.md` §10 (wave table, "Total: 21 steps"); `sections/01-repo-build-code.md` §F steps rb-12/rb-13/rb-14/rb-15 (lines 519-572); `sections/02-docs-expl-verify-publish.md` §F doc-01…doc-05, expl-01, docker-01, verify-02.
- **Evidence:** Section-01 defines **15** steps (its own count line: "Step count: 15"). rb-12 = "docs/2.0.0 skeleton + full env-var arguments coverage" (touches `docs/**`), rb-13 = "REST API usage doc, migration note, feature-adoption docs" (touches `docs/2.0.0/**`), rb-14 = "expl/ env examples + docker decision" (`depends_on: []`, "can run any wave", touches `expl/**`, `docker/**`), rb-15 = "final verification sweep" (depends on rb-10…rb-14, writes STATUS.md). Section-02 defines 8 steps covering the identical scope: doc-01…doc-05 → `docs/2.0.0/**`, expl-01 → `expl/**`, docker-01 → `docker/**`, verify-02 → STATUS.md verification log. PLAN.md §10 lists only rb-01…rb-11 plus the section-02 ids — rb-12…rb-15 appear nowhere in the wave table and are excluded from the "21 steps" count (actual defined steps: 23, with 4 overlapping pairs).
- **Impact:** If both sets execute, rb-12/rb-13 collide head-on with doc-01…doc-05 on `docs/**`; rb-14 has `depends_on: []` and can be scheduled in W1, writing `expl/**`/`docker/**` in parallel with — or before — expl-01/docker-01 which depend on doc-02/doc-03; rb-15 and verify-02 both gate on STATUS.md. Section-01's own Q6 acknowledges the overlap "flagged for orchestrator merge," but PLAN.md never resolved it.
- **Correction:** Dedupe before approval. Recommended: descoping rb-12…rb-15 in section-01 (STATUS.md records section-02 as the docs/expl/verify/publish owner), then fixing PLAN.md's wave table and step count. Alternative: keep section-01's coarser steps and drop the finer section-02 steps — but section-02's decomposition is strictly better sized, so the former is preferred.

### 2. rb-09's stated goal is not implementable — `$ rb-modules` cannot rebuild infra-plane builders

- **Location:** `sections/01-repo-build-code.md` §D rb-09 (lines 273-281), §E BuilderRegistry row (line 322), step rb-09 goal (line 477: "its builders are rebuildable via `$ rb-modules`"); `PLAN.md` §2 line 23 and §9 line 82 repeat the claim.
- **Evidence:** Verified in core source. `BuilderRegistry.addBuilder(String, LxBuildableInt)` exists (`core/core/BuilderRegistry.java:46`) and accepts arbitrary keys — registration itself is possible. But the `$ rb-modules` command (`terminal/available_commands/modules_secrets_management/BuildModulesCommand.java:24-27`) calls `ModuleBuilderControllerModule.buildBasicModulesWithResult()`/`buildAdditionalModulesWithResult()`, which iterate the **fixed** lists `BASIC_MODULE_KEYS` (6 keys: debugging, file-logging, main, performance, performance-tuning, execution) and `ADDITIONAL_MODULE_KEYS` (3 keys: vault, network, clients) — `builders/ModuleBuilderControllerModule.java:52-66, 88-127, 401-430`. Nothing iterates `BuilderRegistry.getBuilderKeys()`; a builder registered under `infra-plane-performance` or `mongo-db` is never rebuilt. Even `placeBuiltModule` (:439-449) only stores by concrete class into the typed registry.
- **Impact:** rb-09's acceptance only greps for a registration call, so the step would pass while the advertised feature silently does nothing — a false-positive verification. The plan's own §E hedge ("register what it can; document the limitation") and OQ-2 partially acknowledge this for loaders, but the step goal and PLAN.md §2/§9 still claim rebuildability.
- **Correction:** Either (a) rescope rb-09's goal to "register infra-plane builders in `BuilderRegistry` for API alignment; document that `$ rb-modules` rebuilds only core's fixed module keys" — consistent with the existing hedge — or (b) explicitly add an infra-plane-owned rebuild command that invokes the registered builders' `build()` (new scope; needs orchestrator/user decision since it adds a command surface). Update PLAN.md §2/§9 wording to match whichever is chosen.

### 3. doc-04/doc-05/verify-01 depends_on edges miss the rename steps their content depends on

- **Location:** `sections/02-docs-expl-verify-publish.md` §F — doc-04 `depends_on: [doc-01, core-2.0-migration]` (line 411), doc-05 same (line 426), verify-01 `depends_on: [core-2.0-migration]` (line 469); PLAN.md §10 maps `core-2.0-migration` = rb-07.
- **Evidence:** doc-05's goal says "components/ pages documenting infra-plane's own classes **post-rename** (final names depend on section-01/02 outcomes)" and its acceptance is conditional ("no stale `*Configurations` names remain **if the rename landed**"). The renames land in rb-08 (package moves) and rb-09 (`*Configurations`→`*Module`), two waves after rb-07. verify-01's new loader tests are named "`MongoDBConfigurations_EnvLoaderTest` (or post-rename name)" — if scheduled by depends_on alone (before rb-08), the tests are written under `additional_modules/` paths and must be re-moved. PLAN.md's W3→W4 wave ordering happens to save this, but the depends_on edges — the machine-readable contract — do not encode it, and doc-05's conditional acceptance lets stale names pass.
- **Correction:** Add rb-08/rb-09 (or at minimum rb-10) to `depends_on` of doc-04, doc-05, and verify-01; make doc-05's acceptance unconditional on final names.

---

## Sizing findings (non-blocking but should be fixed in revision)

### 4. doc-04 is oversized for one fresh-context session

- **Location:** `sections/02-docs-expl-verify-publish.md` §F doc-04 (lines 406-419).
- **Evidence:** ~11 pages including `usage/rest-api.md` — a complete REST API reference across 5 controllers + `Universal_Controller` (≈33 endpoints per §A.5), plus terminal, configuration, operations, 4 integration pages, conventions, and 2 architecture pages. The planner itself flags "size: large — if implementer struggles, split."
- **Correction:** Split proactively: doc-04a = `usage/rest-api.md` (the genuinely large artifact, needs controller-by-controller extraction); doc-04b = the remaining usage/integration/conventions/architecture pages.

### 5. rb-12 oversized with undefined acceptance denominator (moot if finding 1 descopes it)

- **Location:** `sections/01-repo-build-code.md` §F rb-12 (lines 519-529).
- **Evidence:** Creates the entire `docs/2.0.0/` tree with per-env-var pages for all families; acceptance `find docs/2.0.0/arguments -name '*.md' | wc -l ≥ number of documented env vars` has no defined denominator.
- **Correction:** Resolve via finding 1; if retained, split by arguments group and define the var count from the §A.4 inventory.

### 6. rb-09 borderline sizing — recommend explicit bound or split

- **Location:** `sections/01-repo-build-code.md` §F rb-09 (lines 473-487).
- **Evidence:** Bundles: 3 class renames (+ conditional POJO-vs-constants decision for `MongoDBConfgurations`), builder conversion to `LxBuildableInt`, BuilderRegistry registration, typed-lookup migration across `tools/saved_entities`/`repositories`, and test updates. Two concerns (rename vs. registry/typed-registration) in one step.
- **Correction:** Either split (rb-09a renames, rb-09b builders/registry) or bound the typed-lookup migration explicitly ("where feasible," deviation log — partially present via Q4). Note finding 2 may shrink this step's scope anyway.

### 7. Minor: rb-06 touches/acceptance path inconsistency

- **Location:** `sections/01-repo-build-code.md` rb-06 — touches lists `loaders/env/...` "(paths pre-move; see rb-08)" while acceptance greps `additional_modules/loaders` and `additional_modules/setters/MongoDBSetter.java`; rb-05 touches similarly offers "or" alternative paths.
- **Correction:** Normalize to actual current paths (`additional_modules/...`) with a one-line note that rb-08 moves them — a fresh-context agent shouldn't have to resolve which path is canonical.

### 8. Minor: verify-01 duplicates rb-07's test-import scope

- **Location:** `sections/02-docs-expl-verify-publish.md` verify-01 (lines 464-476) vs section-01 rb-07 (line 446: "all 5 src/test files").
- **Evidence:** rb-07 already migrates the 5 existing test files' core imports; verify-01 re-lists "update the 5 existing test files' core imports" alongside its 4 new test classes.
- **Correction:** Tighten verify-01 to the new test classes only (loader tests + AuthHashSupportTest).

---

## Contract implementability — verified OK (no action needed)

All APIs the plan assumes exist at core `main`@`035aeac` with matching signatures:

- `LxDataLoadControllerInt` — exactly 4 methods returning `ProcessingResult<Boolean>` (`interfaces/LxDataLoadControllerInt.java:9-13`) — matches rb-05's "exactly four `load*()` overrides."
- `LxBuildableInt<T>.build()` → `ProcessingResult<T>` (`interfaces/LxBuildableInt.java:9`).
- `TerminalModule.placeCommand`/`replaceCommand` → `ProcessingResult<Boolean>` (`terminal/TerminalModule.java:113,132`; `interfaces/LxTerminalInt.java:13,18`).
- `VaultServerAdapterModule.fetchSecrets(HttpClient, LxSecretStoreInt, String, String)` → `ProcessingResult<JsonNode>` (`tools/adapters/VaultServerAdapterModule.java:25-30`).
- `LxSecretStoreInt` — nested `SecretAction` interface (:41), `use`/`useAndClear`/`remove`/`get` all present; `MongoDBSetter`'s nested `use(...)` pattern maps directly.
- `EnvironmentModule.of(Map)`/`system()`, `implements LxEnvironmentInt` with `parseString/parseInt/parsePort/parseBoolean` — matches test-migration guidance.
- `ModuleManager` accessors all confirmed: `getEnvironment()`→`LxEnvironmentInt` (:89), `getSecretManager()`→`LxSecretStoreInt` (:333, name kept), `getMainModule()` (:144; has `APP_NAME` **and** `CORE_VERSION` — covers `Base_Service.java:11`), `getNetworkModule()` (:157; `APP_PORT`, `SSL_*`, `KEY_STORE_*`, `TRUST_STORE_*`, `mTLS_ENABLED`, `SSL_CONTEXT_NAME` unchanged), `getVaultModule()`/`getClientsModule()` (:160/:164), `getBuilderRegistry()`/`getModuleFactoryRegistry()` (:80/:84), `getTerminal()`→`TerminalModule` (:833), `getTerminalProgressController()`→`LxProgressControllerInt` (:460), `getObjectMapper()` (:390), `getCustomHttpClient()`/`getDefaultHttpClient()`/`getTrustEveryOneHttpClient()` (:397-416), `addModule(Class,T)`/`requireModule(Class)`/`getAdditionalModules(String)`/`addAdditionalModule(String,Object)`/`existAdditionalModules`, `getScanner()`, `initTerminal()`, `initTerminalProgressController()`, `setEnvironmentVariable()`.
- `CoreBootstrapModule.builder().appVersion().environment(LxEnvironmentInt).startTerminal().build().start()` — exact shape confirmed (`core/CoreBootstrapModule.java:23-91`).
- `TerminalProgressRunnerModule(LxProgressControllerInt)` instance ctor + `processing(name, totalSteps, description, LxProgressTaskInt)` (:64-91); SDK canonical usage confirmed at SDK `main/L1AppStarter.java:48-58`.
- `ShutdownControllerModule.shutdown(int)` static → `ProcessingResult<Boolean>` (:50) — covers `Main.java`'s `ShutdownController.shutdown(1)` calls.
- `LogOutputModule.printCommandOutput` (:160); `HelpCommand.fetchCommandText()` (:78).
- `CommandSetterModule` registers every command PLAN §9 claims: `$ prf-stats` (:119), `$ log-sessions` (:125), `$ log-audit` (:126), `$ exe-stats` (:129), `$ exe-status` (:130), `$ env`/`$ env-var`/`$ env-edit` (:134-136), `$ rb-modules` (:138), `$ gc` (:85).
- `CoreStarterModule` auto-assembles perf module via `assemblePerfModuleWithResult` (:184) — ADOPT-BY-DEFAULT claim holds.
- SDK canonical consumer shapes all exist: `main/L1AppStarter.java`, `setters/L1CommandSetter.java` (`processing()` void + `processingWithResult()` + per-group `ProcessingResult<Boolean>` methods checking every place/replace result — exactly rb-10's target shape), `loaders/L1DataLoadController.java`, `builders/env/modules/InfrastructureModuleBuilder.java`, `modules/EndPointModule.java`.
- Env-var rename claims spot-verified: `APP_NAME`→`MAIN_MODULE_APP_NAME` (MainModuleBuilder:29), `APP_PORT`→`MAIN_MODULE_APP_PORT` (NetworkModuleBuilder:63 — note the var keeps the `MAIN_MODULE_` prefix though it feeds `NetworkModule.APP_PORT`; docs are consistent), `CORE_AUTO_START`→`MAIN_MODULE_CORE_AUTO_START`, `IS_APP_ACTIVE`→`MAIN_MODULE_IS_APP_ACTIVE`.
- Core pom: version `2.0.0-beta-01-SNAPSHOT`, `spring-boot.version` 4.2.0 — matches plan's parent-decision reasoning.
- `CoreVersion` fallback is `"unknown"` (not `"not-set"` as plan text loosely says) — plan already instructs "match core's `CoreVersion` behavior exactly, verify against source," so covered.

## Wave/dependency assessment (beyond finding 1)

- W1 parallelism is clean: rb-01 (external ~/.m2), rb-02 (.github/root files), rb-03 (root .md docs), rb-04 (pom + one new class) have no file overlap. rb-03 writes CHANGELOG/README describing post-refactor names before rb-08/rb-09 land — acceptable since pub-01 commits docs last, but worth a note.
- W2 red→green chain (rb-05→06→07) is sound: dep bump in rb-05, loaders in rb-06, sweep+gate in rb-07. Verified the rewrite surface is fully enumerated — the only `core.main.ModuleManager`/`core.tools.Environment` importers outside rb-05/rb-06's lists are the perf config/builder classes and repositories/services/tools/tests, all covered by rb-07's "any stragglers" clause plus its grep acceptance.
- W3 sequential rb-08→09→10 is correct (moves before renames before setter rewrite).
- rb-01's detached-worktree build at `main`@`035aeac` is justified — the `dev` tree has uncommitted `ExecutionManagerModule` changes (confirmed via `git status`).

## Open questions / unverified assumptions

- Whether infra-plane should get its own `$ rb-*` rebuild command (finding 2 option b) is a scope decision for the orchestrator/user.
- rb-09's `MongoDBConfgurations` POJO-vs-static decision is left conditional ("verify which during implementation") — acceptable given the env-loader evidence, but the step would benefit from a one-line pointer to `MongoDBConfigurations_EnvLoader` as the deciding evidence.
- Manual boot smoke (OQ-2, `MONGO_DB_USE=false`) remains empirically open — correctly deferred to verify-02.

## Required before re-review

1. Resolve the rb-12…rb-15 vs doc-*/expl-*/docker-*/verify-* double-booking (finding 1) and fix PLAN.md §10.
2. Correct rb-09's `$ rb-modules` claim (finding 2).
3. Fix depends_on edges for doc-04/doc-05/verify-01 (finding 3).
4. Address sizing items 4-6 (split doc-04; resolve rb-12 via finding 1; bound or split rb-09).
