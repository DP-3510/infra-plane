# Research — core + ecosystem lifecycle (agent b94f6e51)

Core @ 2.0.0-beta-01-SNAPSHOT; QRE + SDK read-only.

## ShutdownControllerModule — JVM-level only
- core/core/src/main/java/io/github/dp3510/core/lifecycle/ShutdownControllerModule.java
- shutdown(status) is once-per-JVM: static latch SHUTDOWN_LOCK/IN_PROGRESS/RESULT
  (:30-32); concurrent callers get WARNING, later get stored result (:85-136,153-156).
- Order (:246-319): drain execution workloads → perf monitor stop → perf module
  stop → FileLoggingControllerModule.stop() → SHUTDOWN_HANDLER.shutdown(status)
  (default System.exit, replaceable via setShutdownHandler :34-50).
- Suppression (:173-213): status!=0 suppressed when NEVER_TERMINATE_MODE=true,
  or FAILSAFE_MODE=true and bootstrap window open. status==0 never suppressed.
- Marks CoreLifecycleState SHUTTING_DOWN→TERMINATED — latches state machine.
- CONCLUSION: cannot bounce Spring; would exit JVM + latch TERMINATED.
  No core mechanism exists for runtime app-layer start/stop.
  Closest contracts: LxStartableInt/LxStoppableInt (interfaces/lifecycle/).

## Terminal threading
- TerminalModule.start() synchronized, NON-blocking: creates terminal-thread
  (daemon by default) and returns (TerminalModule.java:249-307); read loop on
  that thread (:383-430).
- Dispatch: invokeCommand → COMMAND_CONTROLLER.startCommand spawns dedicated
  terminal-command-<name> thread per invocation
  (TerminalCommandControllerModule.java:106-148). Commands run fine while main
  thread is inside SpringApplication.run (failsafe scenario proves it).
- Command thread daemon flag inherits terminal construction-time setting
  (:33,119; docs/core/terminal/README.md:40-49). initTerminal(false) or
  ensureNonDaemon() (TerminalModule.java:363-380) keeps JVM alive.
- Interactive vs non-interactive: one LxCommandInt input-consuming command at a
  time; LxNonInteractiveCommandInt bypasses latch, always concurrent
  (TerminalCommandControllerModule.java:97-128; README:205-210). Long
  close()/run() commands should be LxNonInteractiveCommandInt (QRE $ g-stop
  precedent) or LxInterruptibleCommandInt.

## Command registration
- placeCommand/replaceCommand/removeCommand → RegistryModule store
  core-terminal-command-registry; comment: "command registration legitimately
  continues after the core bootstrap window closes" (TerminalModule.java:28-33,
  137-210). Resolved at invoke time → runtime registration first-class;
  invokeCommand callable programmatically without start() (README:266-275).
- placeCommand = put-if-absent; replaceCommand = update-only; both return
  ProcessingResult<Boolean>.
- Built-ins in core setters/CommandSetterModule.java:83-139; layers register in
  *CommandSetter.processing() (QRE convention).

## $ start/$ stop / LxAppActivityInt
- Only toggles business-activity flag IS_APP_ACTIVE via
  AppActivityControllerModule.changeAppActivity — synchronous listener notify,
  listeners must be non-blocking; daemon app-activity-watchdog polls
  (AppActivityControllerModule.java:179-327). NOT lifecycle. Dedicated
  $ spring-* commands are cleaner.

## Context handle location
- ModuleManager additional-modules registry (ModuleManager.java:549-589):
  addAdditionalModule (add-only), replaceAdditionalModule (update-only),
  removeAdditionalModule, getAdditionalModules (Object, cast),
  requireAdditionalModule(key, Class). $ mod-stats lists keys.
- QRE precedent: "infra-plane-adapter", "simulation-performance-config".
- RECOMMENDATION: small holder/adapter module (e.g. "spring-context-adapter")
  holding volatile ConfigurableApplicationContext + lock, not raw static.

## QRE precedent
- $ g-stop (commands/lifecycle/GracefulStopCommand.java): LxNonInteractiveCommandInt,
  cooperative stop flag → per-handle requestStop() → bounded await
  (SAFE_POINT_TIMEOUT_MS=120_000) → per-workspace report →
  ShutdownControllerModule.shutdown(0). Drain/safe-point discipline to copy;
  NO restart precedent in ecosystem.
- SDK: no ApplicationContext handling.
- Core docs: docs/core/bootstrap-and-lifecycle.md,
  docs/core/terminal/README.md, docs/core/bootstrap/ShutdownControllerModule.md.

## Implementation implications
1. $ spring-stop calls context.close() directly — never ShutdownControllerModule.
2. Register in Lx*CommandSetter.processing() after terminal null-check;
   placeCommand safe anytime incl. post-start().
3. Commands as LxNonInteractiveCommandInt (or LxInterruptibleCommandInt).
4. One lock/synchronized around stop/start inside holder (commands run on
   separate terminal-command-* threads, can race).
5. JVM-liveness: initTerminal(false) or dedicated non-daemon supervisor thread.
6. Context handle as additional module, kebab-case key.
7. springBootStart must launch app.run() so start() returns / command returns;
   infra-plane currently runs it on main thread before terminal.start().
