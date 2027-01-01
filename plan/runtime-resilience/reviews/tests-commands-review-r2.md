# Review — step `tests-commands` (runtime-resilience), round 2

- Step: `tests-commands` (stage: tests)
- Review round: 2 (re-review of round-1 CHANGES_REQUESTED rework)
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

All three round-1 blocking findings are closed with real behavioral
assertions, verified against the production contract in
`modules/SpringRuntimeModule.java`. Reviewer-run suite is green.

## Evidence inspected

- Reworked test file:
  `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java`
  (now 19 `@Test` methods, 1116 lines; new fakes `RecordingSecretStore`,
  `RecordingEnvironment`, extended `RecordingDataLoadController` hooks).
- Production contract re-read:
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java`
  — `rebuildConfigurationModules()` (lines 222-261),
  `refreshDataLoadControllersIfNeeded()` (270-286), `reseedSecrets()`
  (359-385), `clearSecrets()` (195-216), `restart()`/`start()`/`stop()`
  lock usage (96-182).
- Core contracts verified in the read-only SDK root:
  `core/core/ModuleManager.java` (`getEnvironment` :255,
  `setEnvironment` :259 → `storeModule(LxEnvironmentInt.class)` upsert,
  `replaceModule` :518, `removeModule` :526, `getSecretManager` :592),
  `core/core/ModuleManagerModule.java` (`resetForTests` seeds
  `EnvironmentModule.system()` + `SecretManagerModule` at :791/:798;
  `replaceModule` is an upsert at :315+),
  `core/interfaces/environment/LxSecretStoreInt.java` (full method set —
  the fake implements every member including `use`/`useAndClear`).
- Reviewer-run verification:
  - `cd infra-plane && mvn -B -ntp test -Dtest=SpringRuntimeModuleTest`
    → **Tests run: 19, Failures: 0, Errors: 0 — BUILD SUCCESS**
    (2026-12-19, ~3s).
  - `cd infra-plane && mvn -B -ntp test` → **Tests run: 217, Failures: 0,
    Errors: 0, Skipped: 0 — BUILD SUCCESS** (2026-12-19, ~13s).
    Independently reproduces the implementer's 217/0 claim.
- Production-touch check: `find infra-plane/src/main -name '*.java'
  -newer plan/runtime-resilience/reviews/tests-commands-review.md` →
  empty; the only file newer than the round-1 verdict is the test file
  itself. Test-only rework confirmed.

## Round-1 findings — resolution check

### Finding 1 — env-refresh positive case: CLOSED

`envRefreshRebuildsDataLoadControllersOnEnvironmentSwap`
(SpringRuntimeModuleTest.java:459-501) registers a `RecordingEnvironment`
fake via `ModuleManager.setEnvironment(envA)` (real upsert into the typed
module store — verified `setEnvironment` → `storeModule(LxEnvironmentInt.class)`,
ModuleManager.java:259-265), invokes `rebuildConfigurationModules()`, and
asserts via reflection on the private fields:

- both injected fakes replaced by `instanceof L2DataLoadController` /
  `DataLoadControllerModule` real controllers (`assertNotSame` +
  `assertTrue(instanceof)`), matching
  `refreshDataLoadControllersIfNeeded` lines 277-279;
- the shared call log stays empty — the fakes are genuinely no longer
  invoked (the rebuild ran the REAL controllers);
- `envA.getInvocationCount() > 0` proves the rebuilt controllers actually
  consult the new environment instance, not just that fields changed;
- same-identity second rebuild keeps both instances (`assertSame`) —
  pins the `currentEnvironment == controllersEnvironment` skip at
  SpringRuntimeModule.java:274;
- swap to envB rebuilds again (`assertNotSame` both fields,
  `envB.getInvocationCount() > 0`).

The assertion targets the real contract (identity-based swap), not just
the method name. `RecordingEnvironment` implements all `LxEnvironmentInt`
methods with benign parses; the rebuild's secret clear/reseed/clear runs
against the real seeded `SecretManagerModule` and succeeds (test green).

### Finding 2 — rebuild ordering / trailing clear / failure exits: CLOSED

`RecordingSecretStore` (test :731-820) implements the full
`LxSecretStoreInt` contract and records `secret:put:<key>` /
`secret:remove:<key>` into the SAME ordered `loadCalls` log the
`RecordingDataLoadController` writes `layer:call` entries into — one
total-order log makes the end-to-end sequence assertable.

`rebuildConfigurationModulesOrdersEnvDataClearReseedAndTrailingClear`
(:504-542) asserts the EXACT expected list:

```
l2:envData
→ 5× secret:remove (MONGO_DB_AUTH_DATA_BASE, _USER, _PWD,
   KEY_STORE_PWD, TRUST_STORE_PWD — same order as clearSecrets
   SpringRuntimeModule.java:204-209)
→ core:envSecrets → core:remoteSecrets → l2:envSecrets
→ secret:put:MONGO_DB_AUTH_USER   (marker put inside the fake's
   loadEnvSecrets, :710-711)
→ l2:remoteSecrets
→ 5× secret:remove                (trailing clearSecrets)
```

This pins envData → clear → core env/remote → l2 env/remote → clear
exactly as the acceptance bullet requires. The trailing-clear proof is
sound: the marker `MONGO_DB_AUTH_USER` is one of the five fixed keys
`clearSecrets` removes, the fake puts it during the reseed (after the
pre-clear already removed it), and the final `assertFalse(exist(...))`
loop over all five keys plus the exact call-list equality (two full
remove rounds, nothing else) prove the SECOND clear ran — without it the
marker would survive in the store.

Failure exits:

- `...OnReseedFailureReturnsHonestErrorWithRecoveryAdvice` (:544-581):
  `failRemoteSecrets` on the L2 fake fails the LAST reseed step; asserts
  `LogStatus.ERROR` and the message contains "partially empty",
  "rb-modules", "spring-start" — verbatim substrings of the production
  message at SpringRuntimeModule.java:249. The expected call list ends
  at `l2:remoteSecrets` with NO second remove round, proving the
  trailing clear is unreachable after reseed failure; the store-empty
  assertion documents the honest partially-empty state the message
  describes.
- `...OnEnvDataFailureAbortsBeforeAnySecretOperation` (:583-603):
  asserts exactly ONE call (`l2:envData`) and all five secrets still
  `exist` in the recording store — abort before the first clearSecrets,
  matching production lines 233-235.
- `...OnPreReseedClearFailureAbortsBeforeReseed` (:605-627):
  `throwOnRemove` throws inside the first `remove`; the fake records the
  call BEFORE throwing (:776-779), so the log shows `l2:envData` +
  exactly one `secret:remove`, and all five secrets remain — proving the
  clear failure aborts before any reseed step (production :243-245 via
  `clearSecrets`' catch → error result).

All four `rebuildConfigurationModules` exit branches are now covered
(envData fail, pre-clear fail, reseed fail, happy path incl. trailing
clear). The trailing-clear-failure branch itself remains untested, but
it is symmetric to the pre-clear failure already proven and was not an
explicit round-1 ask.

### Finding 3 — restart lock-serialization: CLOSED

`concurrentRestartStartStopAndRebuildAreSerialized` (:400-455): 8 threads
× 3 iterations, actors `t%4` ∈ {restart, start, stop,
rebuildConfigurationModules}. `runner.setRunDelayMillis(5)` widens the
overlap window; `FakeSpringApplicationRunner` counts
`activeRuns`/`maxConcurrentRuns` around `run()` (:1032-1069), and the
assertion `maxConcurrentRuns == 1` witnesses that every `runner.run`
invocation — reachable only via `performStart→launch` under
`lifecycleLock` (verified: start :98, restart :117, launchInitial :153)
— was serialized. `restart()` genuinely composes
`performStop()`+`performStart()` (:133-139), so restart actors exercise
the full stop+reseed+launch sequence under contention alongside
start/stop/rebuild actors; `errors` must be empty and `runCount >= 1`.
Not vacuous: a broken lock would produce `maxConcurrentRuns > 1` given
the 5ms sleep inside `run()`.

`rebuildConfigurationModules` actors cannot invoke `runner.run`, so
their serialization is not directly witnessed by the counter — but they
share the same `synchronized (lifecycleLock)` block (production :224),
and the restart/start/stop mix is the acceptance-required coverage.
Non-blocking note only.

## Non-blocking observations

- The concurrency test's serialization witness (`maxConcurrentRuns`)
  can only observe `runner.run` callers; rebuild actors' lock
  participation is implicit. Adequate per acceptance text.
- `RecordingSecretStore.put` stores `secret.clone()` but `remove`
  zeroes via `Arrays.fill` — faithful to the real store's hygiene;
  `get`/`use`/`useAndClear` are implemented though unused by these
  tests (required by the interface).
- Test style conforms: anonymous `Runnable`/fake classes (no lambdas),
  JUnit5, `ModuleManager.resetForTests()` in setUp/tearDown, reflection
  limited to reading the two controller fields for identity assertions.

## Re-review requirement

None — all acceptance items for this step are now covered and the
suite is green. Step is ready for the orchestrator to mark
`tests-commands` complete; `docs-registry`/`docs-narrative` proceed per
the wave plan.
