# sec-02 review — TESTS (round 1)

- Step: sec-02 (TESTS) of initiative `sec-auth-hash-compare`
- Stage: TESTS — independent review
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/tools/AuthHashSupportTest.java`
  (full file, 183 lines; diff vs HEAD = +87 lines, zero deletions — pure additions).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/security/SecurityControllerTest.java`
  (new untracked file, 147 lines, 10 tests).
- Production code under test (sec-01, uncommitted):
  `tools/AuthHashSupport.java:55-79` (`compareAuthHashes`),
  `security/SecurityController.java:86-114` (`isServiceAuthorized`).
- `tools/QuickEntitiesAccess.java:28-44` — `fetchService` resolves
  `SavedServices` cache first, falls back to `Services_RepositoryInt` module.
- `tools/saved_entities/SavedServices.java` — static `HashMap` caches,
  synchronized methods, `deleteAll()` at :140.
- Core (read-only): `ModuleManager.resetForTests()` exists at
  `sdks/core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:165`
  (test-scoped registry reset); `ModuleManagerModule.requireModule` at :417
  returns a non-success `ProcessingResult` (no throw) when a module is absent.
- `modules/InfraPlanePerformanceModule.java:241-256` — `resolve()` falls back
  to defaults (TTL 600000 ms, maxSize 10000) when unregistered.
- `infra-plane/pom.xml:208-214` — surefire 3.7.0, no forkCount/reuseForks/
  parallel config → default single fork, `reuseForks=true`, sequential classes.
- Ran `cd infra-plane && mvn -q test` myself (exit 0). Surefire reports:
  19 test classes, **total=128, failures=0, errors=0, skipped=0**;
  `SecurityControllerTest` 10/10, `AuthHashSupportTest` 17/17.
  Matches the implementer's claim exactly.
- `git status`/`git diff --stat`: only the two test files changed/added under
  `src/test/`; the two `M` main files are sec-01's already-approved work.
  No production-code edits in this step.

## Acceptance-branch coverage

`compareAuthHashes` (8 new tests, all asserted non-vacuously):

- match → `getSuccess()` + `getData()==true` (`compareAuthHashesIdenticalHashesMatch`)
- mismatch → success + `FALSE` (`...DifferentHashesDoNotMatch`, uses real
  `hashAuthClearKey` outputs — good, exercises canonical hex)
- null stored / null request / empty stored / empty request → `!getSuccess()`
  + null data (4 tests; both-sides-null is subsumed by the first guard)
- different length → success + `FALSE` (`...DifferentLengthsDoNotMatch`)
- non-hex equal-length garbage → success + `FALSE`
  (`...NonHexStringsOfEqualLengthDoNotMatch`)

`isServiceAuthorized` (10 tests, all 9 required branches):

- null request hash → false; unknown id → false; inactive → false;
  null stored hash → false (NPE regression guard — the sec-01 fix);
  empty stored hash → false; match → true (literal hash + real
  `hashAuthClearKey`-produced hash); mismatch → false;
  different-length request → false; empty request → false.

## Test isolation assessment

- `@AfterEach` calls `SavedServices.deleteAll()` + `ModuleManager.resetForTests()`;
  `resetForTests` verified in core (`ModuleManager.java:165`) and is the
  established cleanup idiom (same as `SavedEntityStoreAdaptersTest:59`,
  `SavedEntitiesExecutorEngineTest:65`).
- Interference INTO this class: surefire runs one JVM sequentially; the only
  test class registering `Services_RepositoryInt` is
  `SavedEntityStoreAdaptersTest`, which resets the registry in its own
  `@AfterEach`. `SavedEntities*` tests register only
  `InfraPlanePerformanceModule` and clean up. Seeded ids (`svc-*`) cannot
  collide with other classes' fixtures; default cache bounds (10000 entries /
  600 s TTL) make accidental eviction of freshly seeded entries impossible.
- Interference OUT of this class: tearDown wipes `SavedServices` and the whole
  module registry after every test, so nothing leaks forward. One asymmetry:
  `SavedServices.performanceConfig` (static volatile) is not reset here, but
  `InfraPlanePerformanceModule.resolve()` degrades to defaults and other
  suites already tolerate this — non-blocking.
- Unknown-service test safety: with no `Services_RepositoryInt` registered,
  `fetchRequiredModule` → `requireModule` returns error result → `fetchService`
  returns null → `isServiceAuthorized` returns false. No flake vector found
  under current surefire config.

## jcstress claim

N/A is correct: the step adds only test code; sec-01's change uses
`MessageDigest.isEqual` on local byte arrays — no new shared mutable state.
Existing jcstress scenarios cover the `Saved*` caches and performance module.

## Findings

None blocking.

Non-blocking observations:

1. `isServiceAuthorizedRejectsUnknownService` implicitly depends on no other
   test class leaving a `Services_RepositoryInt` module registered. True today
   (all registerers reset in tearDown), but a future leaky test could flip it
   to the repository path. Acceptable as-is; a `@BeforeEach` asserting
   `ModuleManager.getModule(Services_RepositoryInt.class) == null` would make
   the precondition explicit — optional hardening, not required.
2. `SavedServices.performanceConfig` static holder is not reset by this class's
   tearDown (other suites reset it via reflection). Harmless because
   `resolve()` falls back to defaults; noted for completeness.

## Recommendation

Approved. Proceed to `verify` stage (orchestrator: `mvn verify` +
`check-docs.sh` + jcstress presence check).
