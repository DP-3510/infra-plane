# Review — step `tests` (spring-lifecycle-commands)

- Step: `tests` — stage `tests`, review round 1
- Date: 2026-12-19
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java` (558 lines, 13 `@Test` methods)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringLifecycleCommandsTest.java` (197 lines, 6 `@Test` methods)
- `plan/spring-lifecycle-commands/sections/verification.md` required-case list (lines 64–100)
- Production code under test: `modules/SpringRuntimeModule.java`, `modules/SpringApplicationRunnerInt.java`, `modules/SpringBootApplicationRunner.java`, `commands/lifecycle/SpringStopCommand.java`, `commands/lifecycle/SpringStartCommand.java`
- Core contracts (read-only): `LxDataLoadControllerInt` (4 methods returning `ProcessingResult<Boolean>`), `LxSecretStoreInt` (`put`/`exist`/`remove`)
- Reviewer-produced evidence: `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 147, Failures: 0, Errors: 0, Skipped: 0` (output shows `Tests run: 13` in `SpringRuntimeModuleTest` and `Tests run: 6` in `SpringLifecycleCommandsTest`); jacoco report generated; jar repackaged.

## Required-case coverage map (verification.md §Unit test coverage)

| # | Required case | Test method (file:line) | Verdict |
|---|---------------|--------------------------|---------|
| 1 | `stop()` never-started → WARNING, context null, no exception | `SpringRuntimeModuleTest.java:88` `stopOnNeverStartedHolderReturnsWarningAndStillRunsCleanup` — asserts `getSuccess()`=true, `LogStatus.WARNING`, `getData()`=FALSE, `isRunning()`=false, plus stale-module cleanup | COVERED |
| 2 | `stop()` on active → `isActive()` false, 4 repo modules removed, `isRunning()` false | `:101` `stopOnActiveContextClosesItAndRemovesRepositoryModules` — `context.isActive()` asserted false after stop; `assertStaleRepositoryModulesRemoved()` uses `ModuleManager.getModule(X)==null` on all four `Configs_/Services_/ServiceReports_/Tokens_RepositoryInt`; asserts `LogStatus.MESSAGE`/`TRUE` | COVERED |
| 3 | `stop()` twice benign | `:122` `stopTwiceIsBenign` — second stop WARNING/FALSE, no double-close error | COVERED |
| 4 | `start()` when running → rejection, runner NOT invoked, no secret reload | `:139` `startWhenAlreadyRunningIsRejectedWithoutReseedOrRelaunch` — `runCount` and `loadCalls.size()` compared before/after | COVERED |
| 5 | `start()` happy path: BOTH-layer reseed order core env → core remote → L2 env → L2 remote BEFORE `runner.run`; secrets cleared for the five keys; context stored | `:156` `startReloadsBothSecretLayersInBootOrderBeforeLaunchAndClearsSecrets` — asserts exact 5-element call sequence `[core:envSecrets, core:remoteSecrets, l2:envSecrets, l2:remoteSecrets, runner:run]` via shared `CopyOnWriteArrayList`; seeds all 5 keys via `ModuleManager.getSecretManager().put` and asserts `exist()==false` after; `isRunning()` proves context stored+active | COVERED |
| 6 | `start()` secret-reload failure at EACH of the four load steps → runner not invoked, stays STOPPED | `:180` `startAbortsBeforeLaunchWhenAnyReseedStepFails` — all four phases in one test: each `fail*` flag flip asserts `runner.getRunCount()==0`, correct call-prefix length, `isRunning()`=false, `getSuccess()`=false | COVERED |
| 7 | `launchInitial(args)` → runner invoked, NO secret reload, context+args stored | `:230` `launchInitialPerformsNoSecretReloadAndStoresArgs` — `loadCalls` contains only `runner:run`; `runner.getLastArgs()` content asserted | COVERED |
| 7b | Edge: null `args` → stored as empty | `:250` `launchInitialWithNullArgsLaunchesWithEmptyArgs` — asserts `getLastArgs().length==0` (matches production `launch()` `args==null → new String[0]`, `SpringRuntimeModule.java:224`) | COVERED |
| 8 | Runner throw/null → ERROR, context stays null, retryable; `removeStaleRepositoryModules()` ran; subsequent `start()` sees fresh registrations | `:260` `throwingRunnerRunsStaleModuleCleanupAndStaysRetryable` and `:286` `nullContextRunnerRunsStaleModuleCleanupAndStaysRetryable` — pre-register all four repo modules, assert `getModule()==null` after failure, assert `ModuleManager.addModule(Configs_RepositoryInt.class, …)` returns true (no putIfAbsent residue), then successful `start()` retry | COVERED |
| 8b | `stop()` on already-stopped holder → idempotent `removeModule`×4 cleanup (heals failed-start residue), WARNING, no exception | Covered by case-1 test `:88` which pre-registers stale modules before `stop()` and asserts removal — exactly the heal path | COVERED |
| 9 | Concurrency: N threads race `start()`/`stop()` → serialized; consistent final state | `:330` `concurrentStartAndStopTransitionsAreSerialized` — 6 threads × 3 ops, `runDelayMillis=5` widens the race window, asserts `errors.isEmpty()`, `runner.getMaxConcurrentRuns()==1` (all `runner.run` invocations serialized on `lifecycleLock`), final `stop()` leaves `isRunning()`=false | COVERED (see note N1) |
| 10 | Commands with no `"spring-runtime"` module → ERROR log, no exception escapes `processing()` | `SpringLifecycleCommandsTest.java:65` and `:76` — call `processing()` directly with nothing registered, assert module still absent and (for start) `runCount==0`; happy/failure paths also covered at `:87–137` | COVERED |
| 11 | `clearSecrets()` removes exactly the five keys, tolerates absent entries | `SpringRuntimeModuleTest.java:305` `clearSecretsRemovesAllFiveKeysAndToleratesEmptyStore` — empty-store call first, then seeded-store call, all five `exist()==false` | COVERED |

All 12 required cases (incl. 8b and edge inputs) are covered. No missing case found.

## Real-behavior assertion quality

- Reseed order is asserted via a shared recording `List<String>` across two distinct `LxDataLoadControllerInt` fakes plus the runner — a real sequence assertion, not a tautology (`SpringRuntimeModuleTest.java:169–174`).
- Repository-module removal is asserted via `ModuleManager.getModule(Class)==null`, matching verification.md's prescribed technique (`:386–391`).
- Context lifecycle asserted via real `GenericApplicationContext.isActive()`/`close()` — no mocks.
- `DEFAULT_PROPERTIES` pin asserted against the real public static map (`:324–327`); production field is `public` (`SpringBootApplicationRunner.java:19`) — verification.md's "package-private" guess was wrong but immaterial.
- Command tests exercise the real `SpringRuntimeModule.get()` → `getAdditionalModules(ADDITIONAL_MODULE_KEY)` path by registering the holder via `ModuleManager.addAdditionalModule` — no shortcut around production lookup.

## Test isolation

- `ModuleManager.resetForTests()` in both `@BeforeEach` and `@AfterEach` of both test classes (`SpringRuntimeModuleTest.java:64,84`; `SpringLifecycleCommandsTest.java:44,61`).
- `@AfterEach` closes every `GenericApplicationContext` the fake runner created before resetting — no leaked Spring contexts or `ModuleManager` state between tests.
- Fakes are per-test instances; shared state is `CopyOnWriteArrayList`/synchronized counters — safe under the concurrency test.
- No Mockito anywhere; hand-rolled `RecordingDataLoadController`, `AlwaysSuccessDataLoadController`, and two `FakeSpringApplicationRunner` implementations match repo style (plain `new`, no DI).
- JUnit 5 (`org.junit.jupiter.api`) throughout.

## Scope / conventions

- `git status` shows the step's footprint is exactly the two new test files; all other modified/untracked files belong to already-reviewed steps (holder-module, main-wiring, commands).
- No production file was touched by this step; no assertion was weakened — assertions are strict equality on log status, payload booleans, call sequences, and module presence.
- Style: 4-space indent, section comments, one-class-per-file, imports grouped under `// java`/`// mvn`/`// core`/`// own` (JUnit imports sit under `// own` — cosmetic only). `ProcessingResult`-returning fallible helpers are used where appropriate; test-local helpers are plain voids, which is correct since tests aren't operational code paths.

## Non-blocking observations

- **N1** — Concurrency test asserts serialization via `maxConcurrentRuns==1` plus `errors.isEmpty()`; it does not literally count `context.close()` invocations per active context as verification.md phrases it. The lifecycle lock makes double-close structurally impossible for the launch path, and `GenericApplicationContext.close()` is idempotent, so the asserted invariant (serialized transitions, consistent final state) is the meaningful one. Acceptable.
- **N2** — Command null-holder tests assert "no exception escapes" + module still absent rather than capturing the ERROR log line; log capture is not available in this repo's test infra, and `ProcessingResult.error` constructs the log — acceptable per verification.md's "ERROR log, no exception escapes" being the contract.
- **N3** — `startAbortsBeforeLaunchWhenAnyReseedStepFails` packs all four failure phases into one `@Test`. All four are asserted independently with fresh call-list clears; splitting into four tests would be marginally cleaner for failure isolation but is not required.

## Verdict

**APPROVED.** Every required case from `sections/verification.md` is covered by a real-behavior assertion; isolation is correct; no Mockito; reviewer independently ran `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS, 147 tests, 0 failures/errors. No further review pass required.
