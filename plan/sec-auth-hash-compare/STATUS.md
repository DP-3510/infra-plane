# sec-auth-hash-compare — STATUS

Initiative: constant-time auth hash comparison + null-hash guard in
`SecurityController.isServiceAuthorized` (timing-leak fix, DP-3510 invariant:
secrets compared in constant time).

Work type: `sec`. Purpose branch: `dev` (repo rule: dev first, main only after
green CI).

Target root (write): `/home/main/Projects/Repositories/own/apps/infra-plane`.
Authorized read-only roots: none beyond target (core sources consulted
read-only at `/home/main/Projects/Repositories/own/sdks/core` for
`ProcessingResult`/`Parse.toSha256` semantics only).

## Steps

| Step | Stage | State | Agent | Review | Notes |
|------|-------|-------|-------|--------|-------|
| sec-01 | IMPLEMENTATION | IMPLEMENTED | implementer | APPROVED | AuthHashSupport.compareAuthHashes + SecurityController null guard & constant-time call site; `mvn -q compile` clean; review: reviews/sec-01-review.md |
| sec-02 | TESTS | IMPLEMENTED | implementer | APPROVED | AuthHashSupportTest +8 (17 total), new SecurityControllerTest +10; reviewer re-ran `mvn -q test`: 128 tests 0 failures; jcstress N/A; review: reviews/sec-02-review.md |
| verify | VERIFY | DONE | orchestrator | — | mvn clean verify 128 tests 0 fail; jar built; check-docs exit 0; jcstress N/A (no shared state) |
| pub | PUBLICATION | DONE | orchestrator | — | a1d8855 fix + e4f3cbc tests on dev; CI green; PR #13 merged to main 7bfc062 |

## Design decisions (from intake/spec)

- New `AuthHashSupport.compareAuthHashes(storedHash, requestHash)` →
  `ProcessingResult<Boolean>`; compares UTF-8 bytes of the two SHA-256 hex
  strings via `MessageDigest.isEqual` (both sides produced by
  `Parse.toSha256` → canonical lowercase hex; comparing hex-string bytes
  avoids decoder edge cases — documented in code).
- Null/empty on either side → `ProcessingResult.error(LogStatus.SECURITY, ...)`.
- `SecurityController.isServiceAuthorized`: explicit null/empty check on
  `service.getAuthHashKey()` logging `LogStatus.SECURITY` → false (same style
  as existing `authHashKey == null` check); mismatch path keeps existing
  denial log.
- Tests seed `SavedServices` static cache (`SavedServices.add`/`deleteAll`,
  precedent: `SavedEntityStoreAdaptersTest`); new
  `security/SecurityControllerTest.java`; helper tests in `AuthHashSupportTest`.

## Evidence log

- sec-02 implementer: added 8 `compareAuthHashes` branch tests to
  `tools/AuthHashSupportTest.java` (identical/different/real-hash, null or
  empty on either side, different-length, non-hex equal-length) and new
  `security/SecurityControllerTest.java` with 10 `isServiceAuthorized`
  tests seeding `SavedServices` (`@AfterEach` → `SavedServices.deleteAll()`
  + `ModuleManager.resetForTests()`). `cd infra-plane && mvn -q test`
  exit 0; surefire totals: AuthHashSupportTest 17/17, SecurityControllerTest
  10/10, suite-wide 128 tests, 0 failures, 0 errors. `git status` shows
  only test files + plan/ (the two `M` main files are sec-01's
  uncommitted work). jcstress: N/A — the change adds no shared mutable
  state (`MessageDigest.isEqual` on local byte arrays); existing
  `jcstress/` scenarios cover Saved* caches and the perf module only.
- sec-02 review (round 1): full read of both test files; all acceptance
  branches verified non-vacuous; `ModuleManager.resetForTests()` confirmed at
  core `ModuleManager.java:165`; surefire single-fork sequential (no parallel
  config in `infra-plane/pom.xml`), only `SavedEntityStoreAdaptersTest`
  registers `Services_RepositoryInt` and resets in tearDown — no isolation
  leak found; reviewer ran `mvn -q test` itself: 128 tests, 0 failures,
  0 errors, 0 skipped (SecurityControllerTest 10/10, AuthHashSupportTest
  17/17). `git diff` on the test file is +87/-0; no production edits in this
  step. Verdict APPROVED — `reviews/sec-02-review.md`.
- sec-01 review (round 1): `git diff` inspected; `mvn -q compile -o` in
  `infra-plane/` exit 0; core `Parse.toSha256` verified lowercase hex
  (`sdks/core .../tools/Parse.java:285-304`); sibling-secret grep clean;
  `git status` shows only the two intended files. Verdict APPROVED —
  `reviews/sec-01-review.md`.
