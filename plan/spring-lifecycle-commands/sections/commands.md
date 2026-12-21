# Command specs — spring-lifecycle-commands

Exact contract for the two new terminal commands, registration, and help
entries. Conventions verified against `commands/entities/purge/
PurgeSavedServicesCommand.java` and `setters/L1CommandSetter.java`.

## Package layout

New group package `io.github.dp3510.infra_plane.commands.lifecycle`
(mirrors QRE `commands/lifecycle/` precedent for lifecycle commands;
infra-plane groups so far are `main`, `entities/{list,reload,purge}`).

```
infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/
    SpringStopCommand.java
    SpringStartCommand.java
```

Both `implements LxNonInteractiveCommandInt` — long-running
`close()`/`run()` calls must not hold the interactive-input latch and must be
concurrent with other commands (ecosystem.md:30-34; QRE `$ g-stop` precedent).

## SpringStopCommand

```java
public class SpringStopCommand implements LxNonInteractiveCommandInt {
    @Override
    public void processing() {
        try {
            SpringRuntimeModule springRuntime = SpringRuntimeModule.get();
            if (springRuntime == null) {
                ProcessingResult.error(LogStatus.ERROR,
                    "Cannot proceed, spring runtime module [spring-runtime] is not registered.");
                return;
            }
            ProcessingResult<Boolean> stopResult = springRuntime.stop();
            if (!stopResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR,
                    "Cannot proceed, failed to stop the spring application context.");
                return;
            }
            // optional: Output.printSection summary rows (STATE=STOPPED)
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while processing [SpringStopCommand].", e);
        }
    }
}
```

- The heavy lifting (graceful close, module cleanup) lives in the holder;
  the command is a thin adapter — matches repo style (commands delegate to
  `SavedEntitiesExecutor` etc.).
- `stop()` blocks this `terminal-command-spring-stop` thread for the duration
  of the graceful shutdown — acceptable and intended.
- Already-stopped → holder returns WARNING result; command logs the
  "Cannot proceed…" ERROR only on `!getSuccess()` — WARNING results also
  carry `getSuccess()==false`? CHECK during implementation: `ProcessingResult`
  success flag semantics — WARNING-level results in this codebase are still
  `success(...)` with `LogStatus.WARNING` (see `L1CommandSetter.java:26`
  returns `ProcessingResult.success(LogStatus.WARNING, ...)`). So
  `stop()`-already-stopped should return `success(WARNING,...)` and the
  command prints its own INFO/WARNING summary; only hard failures return
  `error(...)`. Implementer must mirror this: holder returns
  `ProcessingResult.success(LogStatus.WARNING, "Spring application context is
  not running.", false)`-style payload `false`, command inspects
  `getData()` for the Boolean state when needed. Simplest consistent pattern:
  command treats `getSuccess()` as transport success and lets the holder's
  own log line carry the WARNING — command adds nothing on `false` payload.
  (Decision recorded: holder logs the state; command only escalates
  `!getSuccess()`.)

## SpringStartCommand

Same skeleton; calls `springRuntime.start()`:

- Already running → holder WARNING; command passes through.
- Secret reload failure → holder ERROR before any `run()`; Spring stays down.
  Reseed covers BOTH layers in boot order — core `DataLoadControllerModule`
  (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/Vault coordinates) then
  `L2DataLoadController` (`MONGO_DB_AUTH_*`) — per
  `architecture-lifecycle.md` `start()` step 3.
- `run()` failure (port in use, bean error) → holder ERROR AND the holder
  already ran `removeStaleRepositoryModules()` on the failure path, so a
  retry `start()` cannot inherit putIfAbsent-registered repositories bound to
  a dead `MongoClient`; context stays null; operator may retry
  `$ spring-start`.
- Success → new context active on the same port/SSL settings (SslSetterModule
  re-applies programmatically per context).

## Registration — L1CommandSetter

Add import `io.github.dp3510.infra_plane.commands.lifecycle.*;` and a fifth
group method following the existing pattern exactly:

```java
// in processingWithResult(), after purge group:
// spring lifecycle commands
ProcessingResult<Boolean> springCommandsResult = setSpringCommands(terminal);
if (springCommandsResult == null || !springCommandsResult.getSuccess())
    return ProcessingResult.error(LogStatus.ERROR,
        "Cannot proceed, failed to register L1 spring lifecycle commands.");
```

```java
private ProcessingResult<Boolean> setSpringCommands(
    TerminalModule terminal
) {
    try {
        ProcessingResult<Boolean> springStopCommandResult =
            terminal.placeCommand("$ spring-stop", new SpringStopCommand());
        if (springStopCommandResult == null || !springStopCommandResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR,
                "Failed to register the [$ spring-stop] command.");

        ProcessingResult<Boolean> springStartCommandResult =
            terminal.placeCommand("$ spring-start", new SpringStartCommand());
        if (springStartCommandResult == null || !springStartCommandResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR,
                "Failed to register the [$ spring-start] command.");

        return ProcessingResult.success(LogStatus.INFO,
            "L1 spring lifecycle commands were registered.", true);
    }
    catch (Exception e) {
        return ProcessingResult.error(LogStatus.EXCEPTION,
            "Exception while registering L1 spring lifecycle commands.", e);
    }
}
```

`placeCommand` (put-if-absent) is correct — these names are new. Registration
runs during L2 bootstrap before `terminal.start()`; runtime re-registration is
also safe per core (ecosystem.md:36-43) but not needed.

## Help — L1HelpCommand

In the constructor, after `purgeCommands` map:

```java
LinkedHashMap<String, Object> springCommands = new LinkedHashMap<>();
springCommands.put("[$ spring-stop]", "gracefully stops the embedded spring application context.");
springCommands.put("[$ spring-start]", "relaunches the embedded spring application context.");
```

and in `commandGroups`:

```java
commandGroups.put("Spring lifecycle", springCommands);
```

Descriptions must match `docs/operations/terminal.md` verbatim (docs gate +
terminal.md convention: "descriptions are verbatim from L1HelpCommand").

## Edge cases the commands must handle

- Holder not registered (e.g. command invoked in a test harness or before
  `springBootStart`): null → ERROR log, return. Cannot happen in production
  ordering (L2 bootstrap precedes terminal.start) but must not NPE.
- `springRuntime.stop()`/`start()` returning `ProcessingResult.error` →
  command logs "Cannot proceed…" and returns; no exception escapes.
- Concurrent `$ spring-stop` + `$ spring-start`: holder lock serializes;
  loser sees post-transition state → WARNING "already stopped/running".
- `$ spring-stop` during heavy HTTP load: blocks until drain or
  `timeout-per-shutdown-phase` (30s default) — the command thread waits;
  other commands unaffected (non-interactive commands are concurrent).

## Naming/style checklist for implementer

- Class names `SpringStopCommand` / `SpringStartCommand` (PascalCase + role
  suffix `Command`).
- `@Override public void processing()` with try/catch →
  `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing
  [XCommand].", e)`.
- Import header order: `// java`, `// mvn`, `// core`, `// sdk`, `// own`
  (empty sections kept as comments per repo files).
- No Javadoc, no lambdas/streams/`var`/`Optional`/enhanced-for.
- Messages: English sentence ending with period, `[...]` values.
