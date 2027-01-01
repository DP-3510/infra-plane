# Review — rb-05 (bootstrap / entry points migration to core 2.0)

- Step: rb-05 — bump core dep + migrate `Main`, `L2AppStarterImpl`, data-load controller, `L1CommandSetter`, `L1HelpCommand`
- Stage: implementation (Wave 2, red-by-design)
- Review round: 1
- Date: 2026-12-15
- Reviewer: independent reviewer subagent
- **Verdict: APPROVED**

## Evidence inspected (produced by this reviewer unless noted)

1. **Banned-import grep on the five migrated files** — ran own grep over
   `Main.java`, `additional_modules/L2AppStarterImpl.java`,
   `additional_modules/L2DataLoadController.java`,
   `additional_modules/setters/L1CommandSetter.java`,
   `additional_modules/command/main/L1HelpCommand.java` for
   `core.main`, `core.configs`, `core.tools.Environment`,
   `core.secrets.SecretManager`, `core.terminal.Terminal;`,
   `TerminalProgressRunner` (non-Module), `LxTerminalProgress`,
   `core.tools.debugging.LogOutput;` → **zero hits**. Only
   `core.terminal.TerminalModule` / `core.tools.progress.TerminalProgressRunnerModule`
   present (correct new classes).
2. **Pom** — `infra-plane/pom.xml:74` core dep is
   `io.github.dp-3510:core` `2.0.0-beta-01-SNAPSHOT`; artifact version line 17
   also `2.0.0-beta-01-SNAPSHOT`. Caveat: rb-04 state is uncommitted, so the
   "only that line changed vs rb-04" claim cannot be diffed directly; the
   pom diff vs HEAD shows exactly the rb-04 machinery plus this single dep
   line, consistent with the report.
3. **L2DataLoadController contract** — file
   `additional_modules/L2DataLoadController.java` (renamed from
   `AdditionalDataLoadController_Impl`, deviation logged in STATUS) has
   exactly four `@Override` methods returning `ProcessingResult<Boolean>`:
   `loadEnvData`, `loadRemoteData`, `loadEnvSecrets`, `loadRemoteSecrets`
   (:33,:61,:66,:76). Verified against core interface
   `/tmp/core-2.0-build/.../interfaces/LxDataLoadControllerInt.java` —
   signatures match exactly. Bodies are verbatim collapses of the old
   `*WithResult` twins (verified via `git show HEAD:` of the deleted file).
   `grep -rn "AdditionalDataLoadController_Impl" infra-plane/src` → no refs.
4. **`mvn -B -ntp -f infra-plane/pom.xml compile`** (own run) → BUILD FAILURE
   as designed. 192 javac error lines, ALL confined to non-rb-05 files:
   `setters/MongoDBSetter.java`, `loaders/remote/AdditionalSecrets_Loader.java`,
   `loaders/env/{MongoDBSecrets,AdditionalVautlSecrets,MongoDBConfigurations}_EnvLoader.java`,
   `configs/InfraPlanePerformanceConfigurations{,Builder}.java` (rb-09-owned),
   `services/Base_Service.java`, `tools/QuickEntitiesAccess.java`,
   `repositories/implementations/{Configs,ServiceReports,Services,Tokens}_RepositoryImpl.java`.
   **Zero errors in any of the five rb-05 files** (verified by grepping the
   error output for each filename).
5. **Diffs reviewed file-by-file** (`git diff` / `git show HEAD:`):
   - `Main.java`: `CoreBootstrap`→`CoreBootstrapModule`,
     `Environment`→`LxEnvironmentInt`, `ShutdownController`→`ShutdownControllerModule`,
     `SecretManager`→`LxSecretStoreInt`, `Terminal`→`TerminalModule`,
     `APP_VERSION` constant removed → `InfraPlaneVersion.get()`,
     `getMainConfigurations().APP_NAME`→`getMainModule().APP_NAME`.
     Matches §C table exactly.
   - `L2AppStarterImpl.java`: all `LxTerminalProgress*` types →
     `LxProgress*Int`; `TerminalProgressRunner`→`TerminalProgressRunnerModule`
     constructed with `progressController` then instance `processing(...)`
     called — canonical SDK shape (compared with SDK
     `main/L1AppStarter.java:53-55`).
   - `L1CommandSetter.java`: mechanical `core.main.ModuleManager`→
     `core.core.ModuleManager`, `Terminal`→`TerminalModule` only — correct
     per step scope (full rewrite is rb-10).
   - `L1HelpCommand.java`: `LogOutput`→`LogOutputModule.getInstance()` —
     matches spec.
6. **`git diff --check`** → clean.
7. **Style conformance**: import section comments (`// java // mvn // core
   // own`) preserved; `ProcessingResult` error/warning pattern, try/catch
   wrapping, `this.` field assignment, parameter-per-line formatting all
   conform to DP-3510 style. Anonymous `LxProgressTaskInt` matches SDK usage.
8. **Unrelated modifications**: `AdditionalSecrets_Loader.java` modification
   is the rb-04 `JsonNode.asText()`→`asString()` lint fix (verified in diff),
   not rb-05 scope creep. Other dirty files belong to rb-02/03/04.

## Findings

None blocking.

## Non-blocking observations

- `L2AppStarterImpl` calls the 4-arg `processing(name, steps, description,
  task)` overload; the spec note mentioned the SDK's 3-arg overload, but the
  pre-migration code already used the 4-arg form with a description and the
  overload exists in `TerminalProgressRunnerModule` (:72-77). Preserving it
  is the correct minimal migration.
- `L1CommandSetter` ignores the new `ProcessingResult<Boolean>` returns of
  `placeCommand`/`replaceCommand` (statements). Spec explicitly scoped rb-05
  to the mechanical fix with the decision deferred; rb-10 owns the
  grouped-setter rewrite with proper result handling. Acceptable.
- Step-schema file name `AdditionalDataLoadController_Impl.java` is stale;
  the class was renamed to `L2DataLoadController` (matches SDK `L1*`/`L2*`
  layer naming, package move still owned by rb-08). Deviation already logged
  in STATUS.md deviation log — intent fully satisfied.
- `loadRemoteData()` is implemented but never invoked by the starter —
  identical to pre-migration behavior; not a regression.

## Re-review required?

No. Step approved as-is.
