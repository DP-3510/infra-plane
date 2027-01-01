# Review — docs-07 (architecture pages + mermaid)

- Step: `docs-07` — Architecture pages (the "graphs")
- Stage: docs | Review round: r1 | Date: 2026-12-18
- Reviewer: independent subagent
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

Artifacts (all new, untracked): `docs/architecture/{README,module-orientation,boot-sequence,request-flow,saved-entities}.md`. All five end with `**Last verified:** 2.0.0-beta-01 — 2026-12-18`.

Commands run by reviewer:
- `bash tools/docs/check-docs.sh` → **EXIT 0** (markdownlint 60 files 0 issues; check-links OK, 3 pre-existing KNOWN-VIOLATIONs unrelated to this step; check-mermaid OK — 6 blocks in 60 files; check-freshness OK).
- Source spot-checks against `infra-plane/src/main/java/io/github/dp3510/infra_plane/**` and core `ModuleManager` (read-only, `/home/main/Projects/Repositories/own/sdks/core`).

Claims verified ACCURATE (sample of ~15):
- `Main.main` bootstrap lines 27–40, `CoreBootstrapModule.builder().appVersion(InfraPlaneVersion.get()).environment(env).startTerminal(false)` chain, `ModuleManager.initTerminal()`, `springBootStart` banner/startup-info off + root/org.springframework WARN, `clearSecrets()` removing exactly `MONGO_DB_AUTH_{DATA_BASE,USER,PWD}` + `KEY_STORE_PWD` + `TRUST_STORE_PWD` (`Main.java:25-94`).
- `L2AppStarterImpl.processingWithResult`: `l2-bootstrap` session, 4 step units, both milestone messages, step order loadEnvData→loadEnvSecrets→loadRemoteSecrets→`L1CommandSetter` (`L2AppStarterImpl.java:36-89`).
- `L2DataLoadController.loadRemoteData()` is a successful no-op (`L2DataLoadController.java:73-75`); perf builder registered under `"infra-plane-performance"` via `BuilderRegistry`; build failure non-fatal → default module (`L2DataLoadController.java:48-65`); `loadRemoteSecrets` = `AdditionalVaultSecrets_EnvLoader` → `AdditionalSecrets_Loader` → `VaultServerAdapterModule.fetchSecrets`, vault coords self-removed (`AdditionalSecrets_Loader.java:83-107`).
- `MongoDBSetter.mongoClient()` `@Bean` returns `null` + `LogStatus.ERROR` when `MongoDBModule.WERE_LOADED` false (`MongoDBSetter.java:36-41`); `char[]` secret reads + `Arrays.fill` wipe confirmed.
- `SecurityController`: all four shapes verified with exact check order — `hasPermittionForActionInCollection` (isServiceAuthorized→ValidateAction.serviceToCollection), `hasAccessForConfig` (+approveConfigOwnerShip bidirectional + isActive), `hasAccessForServiceReport` (+approveServiceReportOwnerShip + isActive + serviceToServiceReport), `isAuthorizedTokenUsage` (+approveTokenOwnerShip + isActive + allowedServices/allowedEndPoints); `isServiceAuthorized` uses plain `String.equals` on `getAuthHashKey()` (`SecurityController.java:85-200`).
- `QuickEntitiesAccess.fetchX` pattern: `SavedX.contains/get` → `ModuleManager.requireModule(X_RepositoryInt.class)` → `fetchById` → `SavedX.add`; WARNING "... does not exist." + null on miss (`QuickEntitiesAccess.java:28-44`).
- `SavedServices` structure verified identical in shape: static `entities`/`lastActivity` HashMaps, volatile `performanceConfig` lazily resolved via `InfraPlanePerformanceModule.resolve()` (getModule → WARNING + defaults fallback, `InfraPlanePerformanceModule.java:66-82`); API surface `contains/get/keySet/lastActivityList/add/update/delete/deleteAll/reloadAll` all present; `update` no-ops on uncached ids (line 116); `reloadAll` = snapshot ids → `deleteAll` → re-fetch via `QuickEntitiesAccess` → `add` (lines 142-152); size eviction evicts oldest `lastActivity` + WARNING message matches.
- Defaults/env names: `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`=600000L, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`=10000 (-1 unlimited), `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`=1000 (`InfraPlanePerformanceModuleBuilder.java:40-44`, `InfraPlanePerformanceModule.java:29-31`); `UNIVERSAL_BATCH_SIZE` used by `Universal_RepositoryImpl` via `BatchingSupport.chunkRanges` (lines 85-86 etc.).
- `Permissions_Model` enum = READ/WRITE/DELETE; repos self-register via `ModuleManager.addModule(X_RepositoryInt.class, this)`; `factory.getCollection(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME, …)` + `fetchById` + `find/insertOne/replaceOne/deleteOne` with `eq("_id", id)` all confirmed.
- Counts: 6 `@RestController` files (incl. `Base_Controller`), 5 `@Repository` impls, 5 repo interfaces — match docs.
- `ModuleManager` accessor table entries all exist in core (`getBuilderRegistry`, `getEnvironment`, `getMainModule`, `getNetworkModule`, `getTerminal`, `getTerminalProgressController`, `getSecretManager`, `requireModule`, `initTerminal`, `initTerminalProgressController`).
- `L1CommandSetter` registers `replaceCommand("$ help")` + 5 `$ ls-*` + 5 `$ rl-*` + 5 `$ pg-*` commands; classes `Saved*ListCommand`/`SavedEntitiesListCommandBase`, `ReloadSaved*Command`, `PurgeSaved*Command` exist.
- Footers correct on all 5 pages; relative links resolve (link gate green); no `docs/2.0.0/` or `src/` edits attributable to this step.

## Blocking findings

1. **boot-sequence.md — false failure-propagation claim for the command-setter step.**
   Page states (Phase 1, step 4, ~line 93): "Each registration result is checked; any failure aborts the L2 layer" and the failure table (~line 129) claims "Any L2 loader/command-setter step → error `ProcessingResult` propagates; `Main` logs + `shutdown(1)`". Actual: `L2AppStarterImpl.java:74` calls `new L1CommandSetter().processing()`, which returns `void` and **discards** `processingWithResult()` (`L1CommandSetter.java:17-19`). Registration failures produce `ProcessingResult.error` logs inside the setter but do NOT propagate — the L2 layer still completes, logs the "LAYER LOGS ENDS HERE" milestone, and Spring starts. Fix the step-4 text and the failure-table row to describe actual semantics (failures are logged, non-fatal to bootstrap) — or flag the discarded result as a code defect for a follow-up step, but the doc must match the code as it is.

2. **request-flow.md — "every handler" auth-hash claim is false.**
   ~line 49: "Every handler binds the same two headers — `Request-Maker-Id` … `Auth-Clear-Key` … The first statement of every handler is `AuthHashSupport.hashAuthClearKey`". Counter-example: `Base_Controller.status()` (`controllers/Base_Controller.java:13-22`) is a `@GetMapping("/status")` handler with NO `@RequestHeader` params and no auth hash — it is the `GET /infra-plane/status` health endpoint. Fix: scope the claim to the five secured controllers (Services/Configs/Tokens/ServiceReports/Universal) and note the `/status` exception.

3. **module-orientation.md — `@Service` count wrong.**
   Package table (~line 29) lists `Base_Service` among services "all `@Service`", and Spring wiring (~line 95) says "`@Service` on the six services". Actual: only **five** `@Service` beans exist; `Base_Service` is a plain class exposing `static String status()` with no stereotype (`services/Base_Service.java:8`). Fix to "five `@Service` beans plus the unannotated `Base_Service` helper" (or equivalent accurate wording).

## Non-blocking observations

- request-flow.md quotes the in-source comment as `// TEMPORALY NO SECURE LAYERS`; the actual comment is `// TEMPORALLY NO SECURE LAYERS` (`controllers/Universal_Controller.java:23`). Fix the misquote while editing (the doc's "treat as stale" framing is otherwise fine).
- saved-entities.md correctly stays engine-agnostic ("the store contract … is independent of who triggers it") and does not document `execution/` internals. Note for docs-08c/10a: `execution/SavedTokensReload{Workload,Task,Executor}` now provides a non-command trigger path for `SavedTokens` refresh (`SavedTokensReloadTask.java:112-135` reimplements deleteAll→fetch→add); the page's "current command triggers" framing remains accurate for commands but the engine path should be cross-linked when those pages land. Non-blocking per step scope.
- Minor nuance: `Saved*.tryToClear()` only runs on the successful lookup/mutation paths (early `return` on null/missing id skips it), and `lastActivity` is also refreshed by `add`/`update`, not only `contains`/`get`. Doc phrasing is close enough; optional tightening.
- STATUS/implementer note said "5 mermaid blocks"; gate reports 6 mermaid blocks across the 60-file docs tree (4 live in `docs/architecture/`). Cosmetic discrepancy only.

## Scope / conventions check

- Touch domain respected: only `docs/architecture/**` added by this step; `docs/2.0.0/` and `src/` untouched by it (earlier renames belong to doc-01/02).
- Mermaid blocks are embedded ```mermaid and pass `check-mermaid.mjs`.
- Page structure, footer discipline, and link style conform to DOCUMENTATION_STANDARDS.md as enforced by the gate.

## Recommendation

CHANGES_REQUESTED — three small but real factual errors in a step whose acceptance criterion is "claims verified against source". All three are one-to-three-line doc fixes; no structural rework needed. After fixes, a focused re-review of the three corrected passages suffices (full re-verification unnecessary).

---

# Re-review r2 — 2026-12-18

- Verdict: **APPROVED**

## Evidence inspected (r2)

Re-read the corrected passages in `docs/architecture/{boot-sequence,request-flow,module-orientation,saved-entities}.md` and re-verified each against source:

1. **boot-sequence.md** — intro (lines 6–8), Phase 1 step 4 (lines 92–97), the post-step paragraph (lines 99–100), and the failure-semantics table row (line 134) now all state that `L1CommandSetter` registration failures are logged-only/non-fatal because `L2AppStarterImpl` invokes the `void` `processing()` that discards `processingWithResult()`, while loader failures still propagate to `shutdown(1)`. Matches `L1CommandSetter.java:17-19` and `L2AppStarterImpl.java:74` exactly. FIXED.
2. **request-flow.md** — the header/auth-hash claim is now scoped to "all endpoints under the five entity controllers" with an explicit documented exception: `Base_Controller.status()` (`GET /infra-plane/status`) is an unauthenticated health endpoint binding no headers and calling `Base_Service.status()` directly. Matches `controllers/Base_Controller.java:13-22` (`@RestController` + `@RequestMapping(ROOT_END_POINT)` + `@GetMapping("/status")`, no `@RequestHeader`). FIXED.
3. **module-orientation.md** — package table (line 29) now lists five `@Service` beans plus unannotated `Base_Service` with `static String status()`; Spring-wiring section (lines 94–97) corrected to "`@Service` on the five entity services"; mermaid node reads "@Service (x5)". Matches `grep -l "@Service" services/` = 5 (`Base_Service.java` has no stereotype). FIXED.
4. Nits also resolved: `// TEMPORALLY NO SECURE LAYERS` now matches `Universal_Controller.java:23` verbatim (request-flow.md line 90); saved-entities.md `tryToClear()` phrasing tightened to "successful lookup/mutation paths" matching the early-return behavior in `SavedServices.java:74-122`.

Reviewer re-ran `bash tools/docs/check-docs.sh` → **EXIT 0** (markdownlint 61 files 0 issues; check-links OK, 3 pre-existing KNOWN-VIOLATIONs unrelated; check-mermaid OK — 7 blocks; check-freshness OK).

No new issues introduced; docs-only diff, footers intact (freshness gate enforces). Step approved.
