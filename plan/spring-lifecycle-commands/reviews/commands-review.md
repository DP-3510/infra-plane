# Review — step `commands` (spring-lifecycle-commands), round 1

- Step: `commands` (implementation)
- Stage: REVIEW
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

Files reviewed (actual working-tree contents, not the implementer report):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStopCommand.java` (new, 39 lines)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStartCommand.java` (new, 40 lines)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java` (modified)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/main/L1HelpCommand.java` (modified)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java` (read for the `get()`/`stop()`/`start()` contract; owned by the already-approved `holder-module` step)
- Core sources (read-only): `core/core/src/main/java/io/github/dp3510/core/interfaces/commands/LxNonInteractiveCommandInt.java`, `LxCommandInt.java`, `core/tools/debugging/ProcessingResult.java`, `core/core/ModuleManager.java`
- Specs: `plan/spring-lifecycle-commands/sections/commands.md`, `PLAN.md` §11, `STATUS.md`
- `git status --porcelain` / `git diff --stat`: only the four in-scope files plus `Main.java` (other step's file) and the three holder-module files are touched — no scope creep.

Verification I ran myself:

- `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` in `/home/main/Projects/Repositories/own/apps/infra-plane` → **exit 0, no output** (quiet), consistent with the implementer's reported clean compile under `-Xlint:all -Werror`.

## Checklist results

1. **Interface contract** — PASS. Both commands `implements io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt` (FQCN verified at `core/.../interfaces/commands/LxNonInteractiveCommandInt.java:17`, extends `LxCommandInt` whose `processing()` is `public void processing()`, `LxCommandInt.java:29`). Single `public void processing()` wrapped in try/catch; catch → `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [XCommand].", e)` (SpringStopCommand.java:35-37, SpringStartCommand.java:36-38). No exceptions escape.
2. **Holder resolution** — PASS. `SpringRuntimeModule.get()` (SpringRuntimeModule.java:159-167) does `(SpringRuntimeModule) ModuleManager.getAdditionalModules(ADDITIONAL_MODULE_KEY)` where `ADDITIONAL_MODULE_KEY = "spring-runtime"` (:22); `ModuleManager.getAdditionalModules` returns `registry().getModule(key)` which is null-safe (`ModuleManager.java:560-562`), and `get()` itself catches exceptions → null. Both commands null-check the holder, log ERROR "Cannot proceed, spring runtime module [spring-runtime] is not registered." and return — no NPE path.
3. **Result handling per spec** — PASS. `stop()`/`start()` results are null-checked and `!getSuccess()` → ERROR "Cannot proceed, failed to stop/start the spring application context." then return (SpringStopCommand.java:30-33, SpringStartCommand.java:31-34). Verified `ProcessingResult` semantics (`ProcessingResult.java:148-217`): `success(LogStatus.WARNING, ...)` keeps `success=true`, so the holder's already-stopped `success(WARNING, ..., false)` result (SpringRuntimeModule.java:148) passes through silently — holder's own WARNING log carries the state, exactly the commands.md:57-72 decision. Only `error(...)` results (success=false) escalate.
4. **L1CommandSetter wiring** — PASS. `setSpringCommands(terminal)` invoked in `processingWithResult()` at L1CommandSetter.java:53-57, after the purge group, with the identical `== null || !getSuccess()` → `ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 spring lifecycle commands.")` pattern. `setSpringCommands` (:195-214) places `$ spring-stop` then `$ spring-start` with per-command failure checks and returns `success(INFO, "L1 spring lifecycle commands were registered.", true)` / catch → `error(EXCEPTION, ...)`. Import `commands.lifecycle.*` added at :14; wildcard import style matches existing groups.
5. **L1HelpCommand** — PASS. `springCommands` LinkedHashMap at :43-45 with the two entries after `purgeCommands`, `commandGroups.put("Spring lifecycle", springCommands)` at :51 after "Purge entities" — matches commands.md:139-151 verbatim, including description strings.
6. **DP-3510 style** — PASS. 4 spaces, import header sections `// java // mvn // core // own` (empty sections kept), `@Override`, messages end with periods, `[...]` values, kebab-case `$ spring-stop`/`$ spring-start`, no Javadoc/Lombok/`var`/streams/lambdas/`Optional`/enhanced-for. Commands are thin adapters delegating to the holder — matches repo command pattern.
7. **Compile** — PASS, independently reproduced (exit 0).
8. **Works while Spring is stopped / no Spring bean dependency** — PASS. The command classes import only core interfaces/tools and `SpringRuntimeModule`; no `org.springframework.*` imports in either command file. They resolve the holder through `ModuleManager` additional-modules registry and call `stop()`/`start()`, which operate on plain Java state + core APIs — fully functional with the context closed.

## Findings

Blocking: none.

Non-blocking observations:

1. `SpringRuntimeModule.start()` returns `ProcessingResult.error(LogStatus.WARNING, "Spring application context is already running.")` for the already-running case (SpringRuntimeModule.java:66). Since `error(...)` fabricates carry `success=false` (`ProcessingResult.java:199-201`), `SpringStartCommand` then additionally logs ERROR "Cannot proceed, failed to start the spring application context." — a slightly misleading second line ("failed to start" when the real state is "already running"). This is the holder's approved behavior plus the spec-mandated command skeleton; the WARNING line itself is honest. Cosmetic only; not a commands-step defect.
2. The implementer's deviation note (holder resolved via `SpringRuntimeModule.get()` rather than a `ModuleManager.getAdditionalModules` cast in the command) is accurate — `commands.md:30` itself specifies `SpringRuntimeModule.get()`, so this is spec-conformant, not a deviation.
3. `stopResult == null` defensive checks in the commands go slightly beyond the spec skeleton but match the repo's caller pattern and cannot hurt.

## Re-review required

No. No fixes requested; step is accepted as implemented.
