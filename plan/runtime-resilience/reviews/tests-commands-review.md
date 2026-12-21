# Review — step `tests-commands` (runtime-resilience), round 1

- Step: `tests-commands` (stage: tests)
- Review round: 1
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: CHANGES_REQUESTED

The delivered tests are high quality where they exist — real behavior
assertions, faithful JDK-proxy fakes, clean statics hygiene, and a
reviewer-verified green suite — but two explicit acceptance bullets and
one sub-bullet are not covered by any test in the repository.

## Evidence inspected

- New test files (all under `infra-plane/src/test/java/io/github/dp3510/infra_plane/`):
  - `commands/lifecycle/SpringRestartCommandTest.java` (5 tests, 321 lines)
  - `commands/status/MongoStatusCommandTest.java` (8 tests, 695 lines)
  - `commands/status/InfraPlanePerformanceStatsCommandTest.java` (3 tests, 145 lines)
  - `commands/modules/InfraPlaneBuildModulesCommandTest.java` (3 tests, 233 lines)
  - `commands/L1CommandRegistrationTest.java` (3 tests, 88 lines)
- Modified: `modules/SpringRuntimeModuleTest.java`,
  `commands/lifecycle/SpringLifecycleCommandsTest.java` (setUp-only
  `ModuleManager.removeModule(LxEnvironmentInt.class)` + comment; verified
  via `git diff` — no assertion or test-body changes).
- Production code read for contract verification:
  `modules/SpringRuntimeModule.java` (restart/performStop/performStart/
  rebuildConfigurationModules/refreshDataLoadControllersIfNeeded),
  `commands/status/MongoStatusCommand.java`,
  `commands/modules/InfraPlaneBuildModulesCommand.java`,
  `commands/status/InfraPlanePerformanceStatsCommand.java`,
  `commands/lifecycle/SpringRestartCommand.java`,
  `setters/L1CommandSetter.java`, `commands/main/L1HelpCommand.java`,
  `setters/MongoDBSetter.java` (MongoCollectionFactory probes),
  `tools/saved_entities/SavedConfigs.java` (performanceConfig cache),
  core `tools/Output.java:isSensitiveName` (redaction semantics),
  core `core/ModuleManager.java` (addModule/replaceModule/getModule/
  removeModule/resetForTests), core `terminal/TerminalModule.java:129`
  (`fetchCommand`).
- Reviewer-run verification: `cd infra-plane && mvn -B -ntp test` →
  **Tests run: 211, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS**
  (2026-12-19, ~12s). Independently reproduced the implementer's claim.

## Acceptance-criteria check (PLAN.md §11 `tests-commands`)

| Acceptance item | Status |
|---|---|
| restart: running→old closed+new launched same args | COVERED (`springRestartCommandOnRunningHolderClosesOldContextAndRelaunchesWithSameArgs` asserts 2 runner invocations, first context `!isActive`, second active, arg-array equality) |
| restart: stopped→start semantics | COVERED (`...OnStoppedHolderDegradesToStart`) |
| restart: stop-failure aborts | COVERED (`...OnStopFailureKeepsContextAndAborts` — JDK-proxy context whose `close()` throws; asserts 1 runner call, still running) |
| restart: relaunch failure honest state | COVERED (extra: `...OnRelaunchFailureLeavesHonestStoppedState`) |
| restart: secret reseed order | PARTIAL — exercised via shared `performStart→reseedSecrets` (order itself pinned by `startReloadsBothSecretLayersInBootOrderBeforeLaunchAndClearsSecrets` in SpringRuntimeModuleTest); restart-specific order not separately asserted. Acceptable in substance. |
| restart: serialized under lock (extend concurrency test) | **NOT COVERED** — `SpringRuntimeModuleTest.concurrentStartAndStopTransitionsAreSerialized` covers start/stop only; no test runs `restart()` concurrently. |
| env-refresh: env module replaced → controllers rebuilt | **NOT COVERED** — no test anywhere registers an `LxEnvironmentInt` and asserts the two data-load controllers are rebuilt (identity swap → `controllersEnvironment` updated → injected fakes replaced). |
| env-refresh: env absent → injected fakes preserved | COVERED — every 3-arg-ctor test now removes the seeded system env in setUp, exercising the `currentEnvironment == null → skip refresh` path continuously. |
| rebuild: call order envData→clear→core env/remote→l2 env/remote→clear via recording fakes | **NOT COVERED** — `RecordingDataLoadController` records all four call types per layer, but the only assertions are `getCallCount("envData") == 1`; no ordering assertion, and the secret-store clear/reseed/clear steps are invisible to the recording fakes (they return success without touching `ModuleManager.getSecretManager()`). |
| rebuild: assert the TRAILING clearSecrets | **NOT COVERED** — no test seeds a secret, runs a successful rebuild, and asserts the five keys are absent afterwards. |
| rebuild: reseed-failure path → honest error + recovery advice | **NOT COVERED** — no fake can fail `loadEnvSecrets`/`loadRemoteSecrets`; the "secret store may be partially empty, re-run [$ rb-modules] or [$ spring-start]" branch is untested. |
| rebuild: perf caches reset asserted | COVERED (behaviorally, `SavedConfigs` maxSize 1→10 swap proves `resetPerformanceConfig()` ran on success AND on envData failure; the other 4 `Saved*` + `Universal_RepositoryImpl` resets are covered by tests-runtime-hardening's `PerformanceConfigResetTest`). |
| commands: null-holder no-throw | COVERED ×3 (`SpringRestartCommand`, `MongoStatusCommand` implicit via no-context, `InfraPlaneBuildModulesCommand`; iperf-stats has no holder dependency) |
| mongo-status: with/without factory + client-down UNKNOWN/SKIPPED never MISSING | COVERED — 8-test matrix: disabled→SKIPPED, null statics, no context→UNKNOWN, running-no-bean→UNKNOWN, clientless factory→UNKNOWN, failing client→CLIENT_AVAILABLE=true/CONNECTION=FAILED/collections UNKNOWN, healthy→EXISTS/MISSING, plus `assertFalse(output.contains("<redacted>"))` guards |
| iperf-stats: registration/ARE_SET/knobs | COVERED — NOT_REGISTERED, REGISTERED with explicit knobs, default module ARE_SET=false + default knob values |
| help: `fetchCommandText()` contains new rows + overlay note | COVERED (`L1CommandRegistrationTest.helpCommandListsNewCommandsAndOverlayNote`) |
| `mvn clean verify` passes | `mvn -B -ntp test` → 211/0/0 BUILD SUCCESS (reviewer-run; `clean verify` not re-run — test phase is the binding gate here and jacoco report ran clean) |

## Blocking findings

1. **env-refresh positive direction untested** (acceptance: "env module
   replaced → controllers rebuilt"). `refreshDataLoadControllersIfNeeded()`
   (`SpringRuntimeModule.java:270-286`) rebuilds `DataLoadControllerModule`
   and `L2DataLoadController` when `ModuleManager.getEnvironment()` returns
   a different `LxEnvironmentInt` instance than `controllersEnvironment`.
   No test registers an environment module (1-arg ctor or
   `ModuleManager.addModule(LxEnvironmentInt.class, ...)` /
   `setEnvironmentVariable`) and asserts the swap. The implementer
   explicitly removed the seeded env in every setUp to keep the negative
   path — correct fix for the fallout — but the positive path, which is
   the entire point of the env-refresh feature landed in rb-modules-app,
   has zero coverage. Required: a test that constructs the holder against
   env instance A (or registers A then swaps to B via
   `ModuleManager.setEnvironmentVariable`/`removeModule`+`addModule`),
   invokes `start()`/`restart()`/`rebuildConfigurationModules()`, and
   asserts the injected fakes were replaced by real controllers built on
   the new env (e.g. recording fake env, or asserting
   `loadEnvData` reaches the NEW environment's values).

2. **rebuild ordering + trailing clear + reseed-failure untested**
   (acceptance: "call order envData→clear→core env/remote→l2 env/remote→
   clear secrets via recording fakes (assert the TRAILING clearSecrets
   too); reseed-failure path asserts honest error + recovery advice").
   `SpringRuntimeModule.rebuildConfigurationModules()`
   (`SpringRuntimeModule.java:222-261`) has four distinct failure exits —
   envData failure (tested only for secret-preservation, not ordering),
   clearBeforeReseed failure, reseedSecrets failure (error message:
   "the secret store may be partially empty, re-run [$ rb-modules] or
   [$ spring-start] to recover."), and trailing-clear failure — plus the
   happy-path ordering itself. None are asserted. The existing
   `RecordingDataLoadController` already records `layer:call` strings;
   extending it (or adding a recording secret store) to assert the full
   sequence `l2:envData → clear → core:envSecrets → core:remoteSecrets →
   l2:envSecrets → l2:remoteSecrets → clear` and a failing-reseed variant
   asserting the honest error is exactly what the acceptance bullet asks
   for. Note the clear steps are observable via
   `ModuleManager.getSecretManager()` seed/exist checks, as the
   envData-failure test already demonstrates.

3. **restart lock-serialization not extended** (acceptance: "serialized
   under lock (extend concurrency test)"). `restart()` takes
   `lifecycleLock` (`SpringRuntimeModule.java:117`) and composes
   `performStop()`+`performStart()`; the existing
   `concurrentStartAndStopTransitionsAreSerialized` exercises only
   `start()`/`stop()`. A concurrent `restart()` vs `start()`/`stop()`/
   `rebuildConfigurationModules()` scenario (or at minimum a comment-level
   justification for why the shared-lock argument suffices) is required
   by the acceptance text.

## Non-blocking observations

- `SpringRestartCommandTest.java:35-36` comment claims "secret reseed
  order … covered by SpringRuntimeModuleTest/tests-runtime-hardening" —
  SpringRuntimeModuleTest contains no `restart()` test; the claim holds
  only via the shared `performStart→reseedSecrets` helper. Substance is
  fine; the comment overstates.
- `MongoStatusCommandTest` correctly pins the post-fix spaced-label rows
  (`"SERVICES COLLECTION"` etc.) and the `<redacted>` absence guards.
  Verified against core `Output.isSensitiveName`
  (`core/src/main/java/io/github/dp3510/core/tools/Output.java:497+`):
  spaced names take the token-equals path, `"tokens" != "token"`, so the
  row renders its real value. Current test file matches current
  `MongoStatusCommand.COLLECTION_KEYS`/`resolveCollectionName` exactly.
- Proxy fakes are faithful for the seams used: `MongoClient.
  listDatabaseNames()/getDatabase()/close()`, `MongoDatabase.
  listCollectionNames()/getName()`, `MongoIterable.into()` (the only
  terminal `checkConnection`/`collectionExistenceCheck` call), with the
  `ListCollectionNamesIterable` subinterface correctly proxied for the
  driver-signature cast (`MongoStatusCommandTest.java:513-524`).
- Statics hygiene is good: `MongoStatusCommandTest` snapshots/restores
  all 10 `MongoDBModule` statics; `InfraPlaneBuildModulesCommandTest`
  resets all 5 `Saved*` caches + `performanceConfig` in setUp/tearDown
  (required — they survive `resetForTests()`); contexts closed in
  tearDown.
- `InfraPlaneBuildModulesCommandTest` passes a `null` runner to the
  3-arg ctor — safe because no launch path is exercised and
  `invalidatePerformanceCaches` early-returns on `!isRunning()`.
- The noisy core `BuildModulesCommand` FAILED sections in the
  null-environment rebuild test are the documented, by-design behavior
  (overlay does not gate on core outcome).
- Test style conforms: no Mockito, anonymous `Runnable`/`LxDataLoadControllerInt`
  fakes (no lambdas), JUnit5, `ModuleManager.resetForTests()` discipline.

## Scope check

- This step touched test files only. The `MongoStatusCommand` row-key
  rename to spaced labels was the orchestrator-approved fix cycle
  (recorded in STATUS.md deviation log under status-commands fix) — the
  tests were updated to match and the match was verified line-by-line
  against current production. No production file is attributable to this
  step.

## Re-review requirement

Yes — after the implementer adds (a) the env-refresh positive test,
(b) rebuild ordering/trailing-clear/reseed-failure assertions, and
(c) restart concurrency coverage (or a documented justification), a
focused re-review of the new/changed test code is required. The existing
green suite and all covered acceptance items do not need re-work.
