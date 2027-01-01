# Review — step `status-commands` (runtime-resilience), round 1

- Step id: `status-commands`
- Stage: implementation
- Review round: 1
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

- `commands/status/MongoStatusCommand.java` (new, 151 lines) — full read.
- `commands/status/InfraPlanePerformanceStatsCommand.java` (new, 41 lines) — full read.
- `modules/SpringRuntimeModule.java` — `git diff` (getBean hunk) + surrounding context; `get()`/`isRunning()` verified at lines 55, 166.
- `setters/L1CommandSetter.java` — `git diff`; new `setStatusCommands` group wired into the registration chain after `setSpringCommands`.
- `commands/main/L1HelpCommand.java` — `git diff`; new "Status" LinkedHashMap group with `$ mongo-status` / `$ iperf-stats` rows.
- `setters/MongoDBSetter.java:204-270` — `MongoCollectionFactory` contract (`isClientAvailable`, `checkConnection`, `collectionExistenceCheck`, `getCollection`).
- `modules/MongoDBModule.java` — all statics confirmed (flags/names only; no secret fields exist on the module).
- `modules/InfraPlanePerformanceModule.java:95-104` — `getAreSet`, `getSavedEntitiesIdleTtlMs`, `getSavedEntitiesMaxSize`, `getUniversalBatchSize` all exist.
- Core `ModuleManager.getModule(Class)` (`core/.../ModuleManager.java:522`) and `Output.printSection(String, Object)` (`core/.../Output.java:90`) signatures verified.
- Sibling command pattern: `commands/entities/list/SavedEntitiesListCommandBase.java` uses the same `LinkedHashMap` + `Output.printSection` shape.
- Plan inputs: PLAN.md §11 step `status-commands` acceptance, `sections/design-decisions.md` §8 (and §3 residual note re: `getBean` landing here).
- Commands run by reviewer: `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → **exit 0** (pom configures `-Xlint:all -Werror`, so clean compile = no warnings). Reuses implementer evidence only for test runs (none exist yet — tests-commands owns them, wave 5).

## Verification results (assignment checklist)

1. **No secrets printed** — PASS. `$ mongo-status` prints only `MONGO_DB_USE`, `WERE_LOADED`, `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH` (flag), `INFRASTRUCTURE_DATA_BASE_NAME`, CLIENT_AVAILABLE, CONNECTION, and per-collection status strings. `MongoDBModule` has no secret-bearing fields; `$ iperf-stats` prints registration/ARE_SET/three numeric knobs. No `secretManager`/`char[]` material touched.
2. **UNKNOWN/SKIPPED/EXISTS/MISSING semantics** — PASS with one noted deviation (below). `mongoEnabled = MONGO_DB_USE==TRUE && WERE_LOADED` gates everything: disabled/unloaded → all collection rows `SKIPPED`. Enabled but probe undetermined (no factory, null client, failed `checkConnection`, null names, exception) → `UNKNOWN`. `EXISTS`/`MISSING` only after client-available + `checkConnection` success + non-null names. The headline invariant — client-down never reads as collection-missing — holds.
3. **Never throws** — PASS. `processing()` bodies are try/catch → `ProcessingResult.error(EXCEPTION)`; `fetchCollectionFactory`, `resolveCollectionStatus`, `resolveCollectionName` each have their own try/catch returning degraded values; `iperf-stats` fully wrapped. `ModuleManager.getModule`/`Output.printSection` internally catch as well.
4. **`getBean` safe** — PASS. Null `beanType` → ERROR; null/inactive context → ERROR; `context.getBean(beanType)` inside try/catch → EXCEPTION on wrong type (`BeansException`) or race with `close()`. Returns `ProcessingResult<T>` per repo discipline (design §8's "error/null" phrasing resolved correctly — implementer noted this; rb-modules-app consumes via `getSuccess()`/`getData()`).
5. **Command contract = sibling pattern** — PASS. Both implement `LxNonInteractiveCommandInt`, single `public void processing()`, thin adapters over `Output.printSection`, matching `SavedEntitiesListCommandBase`/lifecycle-command shape.
6. **Registration/help correct** — PASS. `$ mongo-status` and `$ iperf-stats` via `terminal.placeCommand` in new `setStatusCommands`, invoked from the main registration method with the standard null/`getSuccess()` guard; `L1HelpCommand` gains a "Status" group with both rows.
7. **Style/-Werror** — PASS. `ProcessingResult` discipline, `// SECTION` comments, one-param-per-line signatures, `} catch` on new line, single-statement `if`s without braces, kebab-case commands, no streams/lambdas/var/Optional. `mvn -q compile` exit 0 under `-Xlint:all -Werror`.
8. **Diff scope** — PASS. This step's footprint is exactly the 5 declared touches: 2 new command files, `getBean` in `SpringRuntimeModule` (other hunks in that file's diff belong to already-approved spring-restart), `L1CommandSetter`, `L1HelpCommand`. Other modified files in `git status` belong to prior approved steps sharing the uncommitted `dev` working tree.

## Findings

### Blocking

None.

### Non-blocking observations

1. **Design §8 wording vs implementation (UNKNOWN vs SKIPPED for absent factory).** Design §8 says "absent context/factory → ... collection checks reported as skipped"; the implementation reports `UNKNOWN` whenever mongo is enabled but the factory/context is unavailable (SKIPPED is reserved for `!mongoEnabled`). UNKNOWN is the more conservative choice — "cannot determine" rather than "not applicable" — and the binding acceptance criterion permits either ("UNKNOWN/SKIPPED when it is not [available]"), and the tests-commands acceptance only requires "UNKNOWN/SKIPPED (not MISSING)". The never-MISSING invariant is fully preserved. Recorded as a deliberate-looking, safe-direction deviation; no change required, but docs steps should describe the actual mapping (SKIPPED = mongo disabled/not loaded; UNKNOWN = enabled but probe impossible).
2. **Narrow MISSING-on-probe-exception window.** `MongoCollectionFactory.collectionExistenceCheck` swallows exceptions into `false` (`MongoDBSetter.java:242-245`), so a Mongo failure occurring between the successful `checkConnection()` and an existence check would print `MISSING`. The window is small (probe just passed) and the boolean factory contract was approved in mongo-setter-hardening; the command cannot distinguish "absent" from "probe failed" without a factory signature change — out of this step's scope. Worth a docs/known-limitation mention at most.
3. **Minor style nit.** `COLLECTION_KEYS` display labels + `resolveCollectionName` if-chain could have been a single ordered `LinkedHashMap<String,String>`-style table, but the chosen form is readable, order-stable, and consistent with the file's plain style. No action.
4. **`getBean` double-log idiom** (`ProcessingResult.error(...)` then `return ProcessingResult.error(...)`) matches the repo's validator/log-then-return convention seen throughout; consistent, not a defect.

## Re-review required?

No. All acceptance criteria are satisfied with reviewer-produced compile evidence; remaining items are observations for the docs/tests steps, not corrections.
