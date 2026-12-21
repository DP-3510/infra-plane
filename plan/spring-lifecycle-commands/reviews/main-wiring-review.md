# Review — main-wiring (round 1)

- Step: `main-wiring` — "Wire holder into Main and keep JVM alive via non-daemon terminal"
- Stage: implementation (wave 2, parallel with `commands`)
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

- Diff: `git diff infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`
  (only file touched by this step; `git status` confirms the other modified/new
  files belong to `holder-module`/`commands` steps).
- Full file: `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`.
- Core API (read-only root `/home/main/Projects/Repositories/own/sdks/core`):
  - `core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:564`
    — `public static boolean addAdditionalModule(String key, Object moduleObject)`
    returns `boolean` (the boolean precondition check in Main.java:83 is the
    correct usage; the implementer's deviation note is accurate).
  - `ModuleManager.java:1130-1143` — `initTerminal(boolean daemonThread)`;
    `initTerminal()` delegates with `true` (:1126-1128). Doc comment at
    :1123-1125 explicitly documents `initTerminal(false)` as the intended
    keep-alive call.
  - `CoreBootstrapModule.java:39-48` — with `startTerminal(false)` the core
    bootstrap does NOT call `initTerminal` at all, so Main.java:42 is the
    first and only terminal init; the `false` flag genuinely produces a
    non-daemon terminal thread (previously `initTerminal()` → daemon).
- Holder module (holder-module output):
  `modules/SpringRuntimeModule.java` — `ADDITIONAL_MODULE_KEY = "spring-runtime"`
  (:22); `launchInitial(String[])` performs NO secret reseed and returns
  `ProcessingResult` without throwing (:89-110); `clearSecrets()` wipes all
  five keys incl. `KEY_STORE_PWD`/`TRUST_STORE_PWD` (:169-190);
  static `get()` reads `ModuleManager.getAdditionalModules(ADDITIONAL_MODULE_KEY)`
  (:159-167) — identical key source as Main's registration, so the `commands`
  step's `SpringRuntimeModule.get()` resolves the holder Main registers.
  `modules/SpringBootApplicationRunner.java` — owns the moved
  `SpringApplication`/`Banner`/log-suppression/`setDefaultProperties` logic
  (:29-39), preserving the old `springBootStart` body.
- Plan inputs: PLAN.md §11 step `main-wiring` (:349-371),
  `sections/architecture-lifecycle.md` boot-failure contract (:100-114, :268).
- Commands-step interplay: `commands/lifecycle/SpringStartCommand.java:16` and
  `SpringStopCommand.java:16` both resolve via `SpringRuntimeModule.get()`.

## Verification run by reviewer

- `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, no output (quiet),
  zero warnings under `-Xlint:all -Werror`. (Reviewer-produced evidence.)

## Acceptance-criteria check

1. `initTerminal(false)` present — Main.java:42, positioned exactly where the
   old `initTerminal()` was (after core start, before L2). Non-daemon
   terminal pins JVM after Tomcat threads die on `$ spring-stop`. PASS.
2. Holder bootstrap — `new SpringRuntimeModule(environment)` (:81),
   `ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, holder)`
   (:83) boolean-checked → error `ProcessingResult` on `false`; `launchInitial(args)`
   (:89) result checked; `!getSuccess()` → error `ProcessingResult` (:91). PASS.
3. Boot-failure contract — `springBootStart` returns `ProcessingResult<Boolean>`;
   main() checks it at :55-59 and on failure logs ERROR +
   `ShutdownControllerModule.shutdown(1)` + `return` — identical fail-fast to
   the core/L2 bootstrap checks (:34-38, :47-51) and to the old
   exception→catch→shutdown(1) path. `clearSecrets()` runs only after launch
   success (:93-95) and is owned by the holder — no duplicate wipe in Main.
   Boot path performs NO secret reseed (`launchInitial` wraps `launch` with
   neither reseed nor clear — architecture-lifecycle.md:100-106). PASS.
4. Cleanup — old void `springBootStart` body and private `clearSecrets()`
   removed; `Banner`, `SpringApplication`, `LxSecretStoreInt` imports dropped;
   `SpringRuntimeModule` import added. `main()` otherwise unchanged:
   core bootstrap → initTerminal → L2 starter → springBootStart → terminal
   null-check → `terminal.start()` → catch→`ProcessingResult.error(EXCEPTION)`
   → `shutdown(1)`. PASS.
5. Style — DP-3510 conventions observed: one param per line with `) {` on its
   own line, `catch` on new line, single-statement `if` without braces where
   the body is a single return/log, `// SECTION`-consistent comments,
   `ProcessingResult<T>` for all fallible ops, messages end with periods,
   values in `[...]`, no exceptions escape (`springBootStart` wraps body in
   try/catch → EXCEPTION result). PASS.

## Findings

None blocking.

## Non-blocking observations

- On `springBootStart` failure the holder remains registered under
  `"spring-runtime"` before `shutdown(1)` exits the JVM — harmless (process
  exits; and a registered-but-failed holder is exactly what `$ spring-stop`
  cleanup semantics anticipate on the restart path).
- `springBootStart` now emits a success `ProcessingResult` log
  ("The spring application context was launched.") where the old void method
  logged nothing at that point — a benign, arguably desirable addition.
- Deviation logged in STATUS.md (signature `void` → `ProcessingResult<Boolean>`,
  shutdown check moved into `main()`, `addAdditionalModule` boolean check) is
  accurate against the real APIs and preserves the documented boot-failure
  contract; no user sign-off required for internal structure.

## Follow-up review

Not required for this step. The `tests` step (wave 3) should cover the
boot-failure → `shutdown(1)` path only insofar as the holder's
`launchInitial` error contract; Main itself is not unit-tested per repo
convention.
