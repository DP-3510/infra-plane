# Review — ip-08 (service/controller/perf-module tests)

- Step: ip-08 — Coverage for service gate, controller auth path, knob builder
- Stage: tests
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

Files read in full:

- NEW `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceScanTest.java` (7 tests)
- NEW `infra-plane/src/test/java/io/github/dp3510/infra_plane/controllers/UniversalControllerScanTest.java` (7 tests)
- `git diff` of `modules/InfraPlanePerformanceModuleTest.java` (+5), `builders/env/modules/InfraPlanePerformanceModuleBuilderTest.java` (+3 + 2 assertions), `commands/status/InfraPlanePerformanceStatsCommandTest.java` (+4 assertions)

Production code cross-checked:

- `services/Universal_Service.java:103-136` — both scan methods run
  `SecurityController.hasPermittionForActionInCollection(..., Permissions_Model.READ)`
  and return `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` on denial.
- `controllers/Universal_Controller.java:93-120` — both endpoints hash
  `Auth-Clear-Key` via `AuthHashSupport.hashAuthClearKey` and return
  `ProcessingResult.error(authHashResult.getLog())` BEFORE calling the service;
  class `@RequestMapping(EndPointModule.ROOT_END_POINT + EndPointModule.UNIVERSAL_ROOT_ENDPOINT)`.
- `modules/EndPointModule.java:9,65,73-74` — constants `/infra-plane`,
  `/universal`, `/fetch-ids-by-time-range`, `/fetch-docs-by-time-range`.
- `modules/InfraPlanePerformanceModule.java` — full ctor matrix verified:
  `()` defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE = 1000`/`ARE_SET=false`;
  3-arg delegates with `1000`; 4-arg-int delegates to 5-arg; 4-arg
  `LxSecurityPolicyInt` preserved and delegates with `1000`; 5-arg is the single
  full ctor (`ARE_SET=true`, null-policy → `OpenSecurityPolicyModule`).
- `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:45,64` —
  `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` parsed via `parseInt(..., 1000)` and
  range-checked `>= 1` in the all-or-nothing chain.
- `commands/status/InfraPlanePerformanceStatsCommand.java:34` —
  `outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize())`.
- `security/SecurityController.java:88-124` + `tools/QuickEntitiesAccess.java:34-50`
  — `SavedServices` RAM-cache hit short-circuits before any repository module;
  cache miss with no repo module returns null → denial. Test seeding approach is sound.
- `repositories/RepositoryTestFakes.java` — `RecordingCollectionFactory`
  provides `setFindResults`/`getFindCalls`/`getIndexSpecs`; used read-only.

Commands run by this reviewer:

- `mvn -B -ntp -f infra-plane/pom.xml test` → **BUILD SUCCESS, Tests run: 278,
  Failures: 0, Errors: 0, Skipped: 0** (16.1 s). Per-class counts match the
  implementer claim exactly: UniversalServiceScanTest 7,
  UniversalControllerScanTest 7, InfraPlanePerformanceModuleTest 9,
  InfraPlanePerformanceModuleBuilderTest 11, InfraPlanePerformanceStatsCommandTest 3
  (= 37 targeted), plus ip-07's UniversalScanRepositoryTest 29 green.

## Acceptance criteria check

- "denial path returns `LogStatus.SECURITY`; success path reaches repo via
  fakes" — SATISFIED. Service tests assert SECURITY "Access denied." for
  unregistered service (both methods), ungranted collection, and hash mismatch,
  each with `assertRepositoryUntouched()` (empty `findCalls` AND `indexSpecs` —
  proves zero repo traffic including the index-ensure path). Success tests
  assert scripted page contents AND non-empty `findCalls`, plus exactly-once
  index ensure on the ids path. Repo validation ERROR (null request) propagates
  unchanged through the gate.
- Controller tests prove auth-hash short-circuit BEFORE service — SATISFIED.
  Empty AND null `Auth-Clear-Key` on both endpoints return `LogStatus.ERROR`
  (the `ProcessingResult.error(authHashResult.getLog())` re-wrap) with factory
  untouched; had the service been reached the outcome would be SECURITY or
  SUCCESS. Wrong-but-hashable clear key correctly reaches the service and is
  denied as SECURITY with zero repo traffic — the ERROR-vs-SECURITY distinction
  is sound. Wiring test pins `@PostMapping` values to the `EndPointModule`
  constants, constants to the literal contract strings, and class-level
  `@RequestMapping` to `/infra-plane/universal` — all match the actual
  annotations in `Universal_Controller.java:25,93,107`.
- ip-01 acceptance via module/builder/stats tests — SATISFIED. Full ctor matrix
  incl. the preserved 4-arg `LxSecurityPolicyInt` policy overload
  (`assertSame` policy injection on both policy ctors), default 1000 across
  every overload, `ARE_SET` semantics, `resolve()` fallback; env parse → 42,
  default 1000, `0`/`-3`/non-numeric each fail the whole build
  (`success=false`, `data=null`); stats row absent/configured-42/default-1000.
- Only test files touched by this step — SATISFIED. `git status` shows the new
  test files plus additive diffs in the three existing test files; the
  `RepositoryTestFakes.java` modification and `UniversalScanRepositoryTest.java`
  are ip-06/ip-07 work, untouched by this step (verified the new tests only
  consume its public API).
- Style — files follow repo conventions (package layout, comment-block
  headers, JUnit 5, `ModuleManager.resetForTests()` + `SavedServices` cleanup in
  tearDown). No mocking framework exists in the pom; the real-chain approach is
  the plan-sanctioned fallback ("if `Universal_Service` can't be faked, test
  through real service+repo+fakes chain").

## Findings

None blocking.

## Non-blocking observations

- The ungranted-collection and docs-endpoint denial coverage is exercised on
  the ids path / unregistered-service path respectively; both service methods
  share the identical gate shape (`Universal_Service.java:111,129`), so the
  marginal value of duplicating every denial variant across both methods is
  low. Acceptable as-is.
- `AUTH_HASH`/`OTHER_HASH` are literal hex strings rather than produced by
  `AuthHashSupport` in the service test (the controller test does produce the
  real hash). Since `compareAuthHashes` compares stored-vs-supplied hash
  strings, the literals are sufficient; noted only for completeness.

## Conclusion

All acceptance criteria are met with independently reproduced green evidence
(278/278). **APPROVED.** No further review pass required for ip-08.
