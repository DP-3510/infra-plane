# Review — step `spring-restart` (runtime-resilience)

- Step id: spring-restart
- Stage: implementation
- Review round: 1
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

- `plan/runtime-resilience/PLAN.md` §11 step `spring-restart` (acceptance criteria),
  `sections/design-decisions.md` §4, `STATUS.md`.
- Full diff of `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java`
  (git diff vs HEAD), full file read (332 lines).
- New file `commands/lifecycle/SpringRestartCommand.java` (full read).
- Sibling contracts: `commands/lifecycle/SpringStartCommand.java`,
  `commands/lifecycle/SpringStopCommand.java` (full reads).
- `setters/L1CommandSetter.java` diff + surrounding `setSpringCommands` (lines ~190-220);
  import is wildcard `commands.lifecycle.*` (line 14) so the new command resolves.
- `commands/main/L1HelpCommand.java` diff — one `springCommands.put` row added.
- Independent verification run: `mvn -B -ntp -f ./infra-plane/pom.xml -q compile`
  → exit 0 (reviewer-produced, 2026-12-19).

## Acceptance criteria check

1. **`restart()` under `lifecycleLock`, args preserved** — PASS.
   `SpringRuntimeModule.java:79` holds `synchronized (this.lifecycleLock)` for the
   whole sequence; `:83` snapshots `this.launchArgs` BEFORE `performStop()` nulls it
   (`:232`). `performStart(args)` → `launch(args)` (`:276`) maps null → `new String[0]`,
   identical to `start()` semantics. The snapshot array is stored back as `launchArgs`
   on success, so args survive the round-trip.

2. **Prior start/stop semantics unchanged by refactor** — PASS (diff-verified).
   `performStart` (`:177-199`) is a verbatim move of the old `start()` inline body
   (reseed → launch → clearSecrets → MESSAGE success); `performStop` (`:201-242`) is a
   verbatim move of the old `stop()` inline body (graceful close with kept-context-on-
   exception, unconditional stale-module cleanup, null context/args, WARNING-not-
   running / MESSAGE-stopped). Public `start()`/`stop()` keep signatures, the
   already-running/already-stopped preconditions, the lock, and the outer
   try/catch → EXCEPTION. `launchInitial`, `launch`, `reseedSecrets`, `clearSecrets`,
   `removeStaleRepositoryModules` untouched except the added coupling comment.

3. **Edge cases** — PASS.
   - Restart while running: snapshot → graceful close → stale cleanup → reseed in
     boot order → relaunch with same args → MESSAGE "restarted".
   - Restart while stopped: `performStop` returns WARNING *success* → sequence
     proceeds → degrades to start (design §4-sanctioned).
   - Relaunch failure: `performStop` has already nulled `applicationContext`/
     `launchArgs` and removed stale repo modules → consistent STOPPED state;
     `performStart` error propagates as honest ERROR (`:93-94`). `launch()`'s own
     failure paths additionally clean stale modules (`:284`, `:299`).
   - Stop failure (close throws / stale-cleanup fails): aborts before relaunch;
     context field retained per the documented retry semantics.
   - Never-launched holder: null args → empty args, same as `start()`.

4. **Command matches sibling contract** — PASS. `SpringRestartCommand` is the same
   shape as `SpringStartCommand`/`SpringStopCommand`: `LxNonInteractiveCommandInt`,
   `SpringRuntimeModule.get()` null → ERROR + return, `restart()` result escalated
   only on real failure, try/catch → `ProcessingResult.error(LogStatus.EXCEPTION,
   "Exception while processing [SpringRestartCommand].", e)`. Thin adapter; all
   state logic stays in the module.

5. **Registration + help** — PASS. `$ spring-restart` `placeCommand` registered in
   `setSpringCommands` next to stop/start with the same null/result guard pattern
   (`L1CommandSetter.java:209-211`); `L1HelpCommand` `springCommands` LinkedHashMap
   gained `[$ spring-restart]` row.

6. **Style / compile** — PASS. Section comments (`// RESTART`, `// LIFECYCLE
   HELPERS`), `) {` param style, catch-on-new-line, `ProcessingResult<T>` discipline,
   English sentence-case messages with periods, fragile-coupling comment added in
   `removeStaleRepositoryModules` (`:307-311`) per design §4 / plan non-goal
   disposition. `mvn compile` exit 0 (no -Werror issues).

7. **Diff scope** — PASS for this step. Step touches exactly the 4 declared files
   (`SpringRuntimeModule.java`, `SpringRestartCommand.java`, `L1CommandSetter.java`,
   `L1HelpCommand.java`). Other dirty files in the worktree
   (`SavedEntitiesExecutor`, `MongoDBSetter`, repositories, services,
   `QuickEntitiesAccess`) belong to the parallel wave-1 steps
   (repos-lazy-collections, mongo-setter-hardening, saved-entities-guards), not this
   step. No commits made.

## Non-blocking observations

- A successful restart emits three log lines (`stopped`/`relaunched`/`restarted`)
  because each composed `ProcessingResult` logs on construction. Informative, not
  wrong; consistent with the "constructing one prints the log" convention.
- On a stopped holder, `restart()` returns MESSAGE "Spring application context was
  restarted." after the WARNING "not running" — the degrade-to-start is visible in
  the log trail; design §4 prescribes exactly this.
- `performStart`/`performStop` have their own try/catch, so an exception inside them
  now reports the helper's message rather than the public method's outer catch —
  messages are identical strings, so no observable change.

## Follow-up

No further review pass required for this step. `tests-commands` (wave 5) owns the
restart atomicity/args/serialization test coverage per PLAN §11.
