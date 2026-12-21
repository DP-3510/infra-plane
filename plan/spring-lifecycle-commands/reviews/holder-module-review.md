# Review — holder-module (round 1)

- Step: `holder-module` — SpringRuntimeModule + runner seam
- Stage: implementation
- Review round: 1
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

New files (all untracked, `git status` shows exactly these three — no scope creep):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringApplicationRunnerInt.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringBootApplicationRunner.java`

Verified against real APIs (read-only ecosystem roots):

- core `io.github.dp3510.core.loaders.DataLoadControllerModule`
  (`core/core/src/main/java/io/github/dp3510/core/loaders/DataLoadControllerModule.java`):
  FQCN correct; `DataLoadControllerModule(LxEnvironmentInt)` ctor exists (line 21);
  implements `LxDataLoadControllerInt` (`interfaces/environment/LxDataLoadControllerInt.java`,
  methods `loadEnvSecrets()`/`loadRemoteSecrets()` confirmed); covers
  `KEY_STORE_PWD`/`TRUST_STORE_PWD` via `NetworkSecretsEnvLoaderModule`
  (env, lines 47-60) and `NetworkSecretsLoaderModule` +
  `VaultSecretsEnvLoaderModule` (remote, lines 128-137).
- `L2DataLoadController(LxEnvironmentInt)` ctor confirmed
  (`loaders/L2DataLoadController.java:30`); `loadEnvSecrets` →
  `MongoDBSecrets_EnvLoader` covering `MONGO_DB_AUTH_*`.
- Repository interface FQCNs confirmed:
  `io.github.dp3510.infra_plane.repositories.interfaces.{Configs_,Services_,ServiceReports_,Tokens_}_RepositoryInt`.
- `ModuleManager.removeModule(Class<?>)` → `boolean`, idempotent-safe
  (`core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:526`);
  `getAdditionalModules(String)` → `Object` (line 560);
  `getSecretManager()` → `LxSecretStoreInt` (line 592);
  `LxSecretStoreInt.remove(String)` exists.
- `Main.java` current boot: `springBootStart` settings (banner OFF,
  `setLogStartupInfo(false)`, logging WARN) replicated verbatim in
  `SpringBootApplicationRunner.run`; `clearSecrets` wipes exactly the same
  5 keys (`Main.java:85-94`).
- Spring Boot version is 4.2.0 (`infra-plane/pom.xml:11`) — property names
  `server.shutdown=graceful` and `spring.lifecycle.timeout-per-shutdown-phase=30s`
  are valid for this line.

Commands run by reviewer:

- `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → **exit 0**, no output (independent evidence, not reused from implementer).

## Acceptance criteria check

1. **Both `LxDataLoadControllerInt` implementations correct** — PASS.
   `SpringRuntimeModule` ctor (lines 34-52) builds `DataLoadControllerModule(environment)`
   + `L2DataLoadController(environment)`; both FQCNs/ctors verified. Reseed order in
   `reseedSecrets()` (lines 192-218): core `loadEnvSecrets` → core `loadRemoteSecrets`
   → L2 `loadEnvSecrets` → L2 `loadRemoteSecrets`, aborting on first failure — before
   `runner.run` in `launch()`. Matches boot order.
2. **`removeStaleRepositoryModules`** — PASS. `ModuleManager.removeModule` ×4 for the
   correct interface types (lines 253-274). Runs unconditionally in `stop()` even when
   `wasRunning == false` (line 140 executes before the not-running return at 147-148),
   and on every `launch` failure path: null-context branch (line 232) and exception
   branch (line 247).
3. **Thread safety** — PASS. All transitions under `synchronized (lifecycleLock)`;
   `applicationContext` and `launchArgs` are `volatile`; `isRunning()` reads the
   volatile once and checks `isActive()` — no check-then-act race on the lock-protected
   fields; double-start/double-stop serialize correctly.
4. **`launchInitial`** — PASS. No reseed (lines 89-110), synchronized, returns
   `ProcessingResult`, catch-all `Exception` → error result; never throws under the
   repo's Exception-boundary convention. `Main` contract (`getSuccess()` check +
   `shutdown(1)`) is satisfiable.
5. **`clearSecrets`** — PASS. Wipes exactly the 5 keys Main wiped
   (`MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`,
   `KEY_STORE_PWD`, `TRUST_STORE_PWD`), null-guarded, `ProcessingResult` returns.
6. **`SpringBootApplicationRunner`** — PASS. Replicates `Main.springBootStart`
   (banner OFF, logStartupInfo false, root+springframework WARN) and pins
   `DEFAULT_PROPERTIES` with both required keys as `public static final Map`.
7. **DP-3510 style** — PASS. `ProcessingResult<T>` on all fallible methods, try/catch
   `Exception` → `ProcessingResult.error(..., e)`, `// SECTION` comments, member
   ordering (VARIABLES → CONSTRUCTORS → GETTERS & SETTERS → START/STOP/OTHER),
   param-per-line, no lambdas/streams/`var`/`Optional`, no Javadoc, no exceptions
   escaping module internals. Interface uses explicit `public` modifier matching
   core interface style.
8. **Deviations judged** — both preserve the contract:
   - Runner catches `Exception` → returns `null`; holder's `launch` treats null as a
     failure, runs `removeStaleRepositoryModules()`, returns error `ProcessingResult`.
     Net effect identical to exception propagation, cleanup still runs.
   - `stop()` captures `wasRunning` before `close()` so a real stop reports
     MESSAGE/true vs WARNING/false for already-stopped — improves accuracy, plan
     allows either; unconditional cleanup still runs.

## Non-blocking observations

- `stop()` close-exception path (lines 127-133) returns early WITHOUT
  `removeStaleRepositoryModules` and keeps `applicationContext` for retry. Defensible:
  the context may still be alive, and the plan only mandates cleanup post-close or
  when already-stopped. A retry of `stop()` will run cleanup once close succeeds.
- After `stop()`, `launchArgs` is nulled (line 145), so a later `start()` launches
  with empty args rather than the original boot args. Plan does not require arg
  preservation; noted for awareness.
- `clearSecrets()` logs the "secret manager is null" error twice (lines 174-175) —
  cosmetic double log.
- `// sdk` import-section header omitted in `SpringRuntimeModule` and
  `SpringBootApplicationRunner`; existing repo file `L2DataLoadController` also omits
  it, so this matches actual repo practice.
- `isRunning()` is unsynchronized but reads `volatile` + `isActive()` — consistent
  snapshot semantics; no race.

## Recommendation

Approve. Step is ready to feed wave 2 (`main-wiring`, `commands`); `tests` step in
wave 3 will exercise the recording-fake seams already exposed by the
`(coreController, l2Controller, runner)` ctor.
