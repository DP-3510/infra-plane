# Review — rb-modules-app (runtime-resilience)

- Step: `rb-modules-app` — `$ rb-modules` app overlay
- Stage: implementation review, round 1
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

Files read in full/diff:

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/modules/InfraPlaneBuildModulesCommand.java` (new)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java` (diff — `rebuildConfigurationModules`, `refreshDataLoadControllersIfNeeded`, ctor changes; restart/getBean portions belong to already-approved spring-restart/status-commands steps)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` (diff — `resetPerformanceConfig`, volatile field at line 52)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/Saved{Configs,Services,ServiceReports,Tokens}.java` (diffs — `public static synchronized resetPerformanceConfig()`)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java` (diff — `setModulesCommands` group)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/main/L1HelpCommand.java` (diff — "Configuration" group)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/L2DataLoadController.java`, `loaders/env/MongoDBSecrets_EnvLoader.java`, `loaders/env/MongoDBModule_EnvLoader.java` (fill-if-absent + VAULT_USE gating confirmed)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`, `main/L2AppStarterImpl.java` (boot path, env capture audit)
- Core (read-only): `core/terminal/TerminalModule.java` (ctor places built-ins via `CommandSetterModule.setBuildInCommands`; `replaceCommand` semantics at ~line 163), `core/setters/CommandSetterModule.java:137` (`placeCommand("$ rb-modules", new BuildModulesCommand())`), `core/terminal/available_commands/modules_secrets_management/BuildModulesCommand.java` (void `processing()`, own printed section)

Commands run by reviewer:

- `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (independent re-run, not reused)

Plan inputs: PLAN.md §11 `rb-modules-app` acceptance list; design-decisions.md §5–§8; STATUS.md evidence log.

## Verification against acceptance criteria

1. **Ordering core-rebuild → loadEnvData → clear→reseed→clear** — PASS. Command step 1 delegates `new BuildModulesCommand().processing()` verbatim; step 2 calls `SpringRuntimeModule.get().rebuildConfigurationModules()` which under `synchronized (lifecycleLock)` runs `refreshDataLoadControllersIfNeeded()` → `l2DataLoadController.loadEnvData()` → `clearSecrets()` → `reseedSecrets()` → `clearSecrets()`. `loadEnvData` failure returns before any clearing ("the secret store was left untouched").
2. **VAULT_USE gating / no duplication** — PASS. `rebuildConfigurationModules` reuses the existing private `reseedSecrets()`/`clearSecrets()`; no new loader or gating logic. `MongoDBSecrets_EnvLoader.processing()` still skips on `vaultModule.VAULT_USE` and fill-if-absent (`exist()` checks) is why the pre-clear is required — both confirmed in source.
3. **Env-identity refresh scope** — PASS. `controllersEnvironment` identity check rebuilds only `DataLoadControllerModule` + `L2DataLoadController`. Audit claim verified: `L2AppStarterImpl.environment` and `Main.springBootStart(environment)` are boot-only one-shot uses; all other env consumers (`MongoDBModule_EnvLoader`, `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`, `InfraPlanePerformanceModuleBuilder`) are constructed per-call inside `loadEnvData`/`loadEnvSecrets` from the (refreshed) controller's captured env. `MongoDBModule` statics are fully overwritten by its env loader; `InfraPlanePerformanceModule` is rebuilt+upserted by the same `loadEnvData` call. No other long-lived stale captures found.
4. **Perf-cache invalidation on every rebuild incl. failure paths, correct locks** — PASS. `invalidatePerformanceCaches(springRuntime)` is invoked before the `rebuildResult` success check, so it runs on failure paths too; the four `Saved*` resets are `static synchronized` on the same class monitor as `performanceConfig()`/`tryToClear()`; the bean reset is guarded by `isRunning()` + null-safe `getBean` and logs WARNING if unavailable. `Universal_RepositoryImpl.performanceConfig` is `volatile` (line 52).
5. **replaceCommand actually overrides** — PASS. Verified in core: `TerminalModule` ctor calls `CommandSetterModule.setBuildInCommands(this)` which `placeCommand("$ rb-modules", new BuildModulesCommand())` (putIfAbsent) at module construction; `L1CommandSetter` runs later inside `L2AppStarterImpl.processingWithResult()` (after `ModuleManager.initTerminal(false)` in `Main.main`), so `terminal.replaceCommand("$ rb-modules", ...)` hits the `exists` pre-check and replaces. Caveat: core `replaceCommand` reports success unconditionally even when absent — harmless here because placement order is guaranteed.
6. **No secrets logged** — PASS. All new messages name secret keys at most (e.g. none do); `clearSecrets` logs only "cleared". No `char[]` material touched by this step.
7. **Honest error states** — PASS. envData failure aborts pre-clear with explicit "secret store was left untouched"; reseed failure states "secret store may be partially empty, re-run [$ rb-modules] or [$ spring-start]"; trailing-clear failure states stale-value risk + recovery; command prints a generic error only after the specific inner result already logged.
8. **Style / compile** — PASS. `ProcessingResult<T>` discipline, `) {` on own line, section comments, no streams/lambdas/Optional/enhanced-for, English messages with periods. `mvn compile` exit 0 re-verified by reviewer.
9. **Diff scope** — PASS. Step files match the plan `touches` list exactly. The shared-file diffs (`SpringRuntimeModule`, `L1CommandSetter`, `L1HelpCommand`) also contain spring-restart/status-commands changes already APPROVED in prior rounds; no out-of-scope edits attributable to this step.

## Non-blocking observations

- `Universal_RepositoryImpl.resetPerformanceConfig()` is an unsynchronized write to a `volatile` field. A concurrent reader could theoretically repopulate the field with the pre-reset module in a narrow window; impact is a stale-but-valid immutable config until the next reset/restart. Acceptable; not worth churn.
- `refreshDataLoadControllersIfNeeded` would replace test-injected fake controllers if a real `LxEnvironmentInt` is registered while `controllersEnvironment == null` (3-arg ctor). Only reachable in tests that register an environment; `ModuleManager.resetForTests()` tests have none, so fakes are preserved as claimed.
- `launchInitial` does not call `refreshDataLoadControllersIfNeeded` — correct, it is the boot path where the environment cannot have changed yet.
- When `SpringRuntimeModule.get()` returns null the command returns before cache invalidation; without the module there is no rebuild to invalidate for, so this is coherent.

## Follow-up

No further review pass required for this step. Tests coverage is deferred to `tests-commands` (depends_on includes this step) per the wave plan.
