# st-24 review — Security-layer unit tests (part 1: service/repo + security layer)

- Step: st-24 (stage: tests)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/security/SecurityControllerOwnershipMethodsTest.java` (new, 645 lines, 43 `@Test`)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/security/ValidateActionTest.java` (extended, 382 lines, 21 `@Test` — 10 pre-existing st-32 `serviceToServiceReport` tests + 11 new `serviceToCollection` tests)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/tools/QuickEntitiesAccessTest.java` (new, 249 lines, 16 `@Test`)
- Production sources verified against assertions: `security/SecurityController.java` (full file), `security/ValidateAction.java` (full file), `tools/QuickEntitiesAccess.java` (full file), model constructors (`Service_Model`, `Config_Model`, `ServiceReport_Model`, `Token_Model`, `Report_Model`, `Collection_Model`, `DataBase_Model`, `AllowedEndPoints_Model`), `tools/AuthHashSupport.java`, core `ModuleManager` (`addModule`/`removeModule`/`setEnvironment`/`resetForTests` all exist), `EnvironmentModule.of`, `execution/FakeServicesRepository.java` (fetchById error-on-miss + `place` semantics confirmed).
- `plan/infra-audit-hardening/STATUS.md` implementation-log entry for st-24 (line ~280) and Deviation log section (line 129).
- Step spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-24` (lines 555–567).

## Verification I produced myself

- `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='SecurityControllerOwnershipMethodsTest,ValidateActionTest,QuickEntitiesAccessTest' -DfailIfNoTests=false` — surefire reports confirm **43/43, 21/21, 16/16 PASS** (80/80, 0 failures/errors). Log output shows real SECURITY/ERROR/WARNING events flowing through the production log pipeline during the run.

## Findings

### Blocking

None.

### Coverage verification (acceptance: every public method ≥1 test per branch)

- `SecurityController`: `approveConfigOwnerShip` (happy + service-missing + config-missing + each one-sided ownership leg), `approveServiceReportOwnerShip` (happy + both entity-missing + explicit null `ownedServiceReports` guard + report-not-listed + reverse-ownership), `approveTokenOwnerShip` (same 5-branch matrix), `hasPermittionForActionInCollection` (grant match ×3 permissions, unauthorized hash + null hash, null permission/db/collection args, db-absent, collection-absent, permission-missing), `hasAccessForConfig` (happy, unauthorized, ownership-fail, inactive, missing), `hasAccessForServiceReport` (happy, unauthorized, ownership-fail, inactive, permission-missing, missing), `isAuthorizedTokenUsage` (happy + all 6 denial legs: maker unauthorized, token-ownership fail, token inactive, maker not in allowedServices, endpoint not allowed, token missing), `hasPermittionToCreateCollection` (unauthorized, unset/empty/unmatched allowlist, wildcard `*`, bare-db entry, `db.collection` entry, null/empty namespace parts). `isServiceAuthorized`, `hasPermittionForManagementWrite`, `isServiceInManagementWriters`, `hasPermittionForServiceSelfModify` are pinned by the pre-existing `SecurityControllerTest`/`SecurityControllerManagementWriteTest` suites — division of labor is coherent, not a gap.
- `ValidateAction`: `serviceToCollection` — all 4 arg guards (ERROR, asserted no-SECURITY-event), null `dataBases`, null `collections` on matching db, grant match/mismatch, db-absent, collection-absent, permission-missing, and a cross-db same-name non-leak case. `serviceToServiceReport` — 10 tests from st-32 already cover its full branch set.
- `QuickEntitiesAccess`: all 4 `fetch*` methods × {cache-hit-without-module, missing-module→null, repo-failure→null, repo-success→cache-populated (proven by unregistering the module and re-fetching from RAM)}.

### Quality checks

- **Real code paths**: tests exercise the production `SecurityController`/`ValidateAction`/`QuickEntitiesAccess` statics directly; only the repository boundary is faked (`Fake*Repository` in-memory doubles registered via `ModuleManager.addModule`), which is the designed seam. `QuickEntitiesAccessTest` cache-hit tests deliberately register no module, proving the cache probe precedes module resolution — a meaningful ordering assertion, not tautological.
- **Assertions are meaningful**: boolean deny/grant results plus `ValidateActionTest`'s `LxLogInterceptorInt` capture asserting `LogStatus.SECURITY` vs `ERROR` distinction and message fragments — this pins the st-32 logging contract, not just return values.
- **Fixtures verified**: all model constructor arg orders match production signatures; `AUTH_HASH`/`WRONG_HASH` exercise the real `AuthHashSupport.compareAuthHashes` path; `seedTokenUsageFixture` correctly isolates the three boolean legs.
- **Isolation**: `@AfterEach` does `Saved*.deleteAll()` ×4 + `ModuleManager.resetForTests()` in both new files; `ValidateActionTest` unregisters its interceptor. No static-state leakage into the wider suite.
- **Style**: matches Appendix A/repo conventions — section banner comments (`// TESTS —`, `// TOOLS`), descriptive camelCase test names, `ProcessingResult`-era logging untouched, no secrets as `String` in test scope (hash constants are public SHA-256 digests of "abc"/test values, not credentials).

### NPE findings — verified real in source

- `SecurityController.approveConfigOwnerShip:168` — `service.getOwnedConfigs().contains(...)` and `config.getOwners().contains(...)` dereference without null-checks → NPE on malformed cached model. **Confirmed.**
- `SecurityController.approveTokenOwnerShip:214` — same pattern on `getOwnedTokens()`/`token.getOwners()`. **Confirmed.**
- `SecurityController.approveServiceReportOwnerShip:187` — alone among the three in null-guarding `ownedServiceReports` (asymmetry confirmed; it still NPEs on null `serviceReport.getOwners()` and on null list elements — the deviation note's claim is accurate as stated).
- `ValidateAction.serviceToCollection:50,60` — NPE on null `DataBase_Model.dataBaseName` (`.equals` on null) and null `Collection_Model.permissions` (`.contains` on null). **Confirmed.**
- `SecurityController.isAuthorizedTokenUsage:329,337` via `approveTokenOwnerShip` — NPE on null `token.getAllowedServices()` / `getAllowedEndPoints()` / `getOwners()` (the owners deref fires inside `approveTokenOwnerShip`, which `isAuthorizedTokenUsage` calls first — so the claim holds for the call chain). **Confirmed.**

### Non-blocking observations

1. STATUS.md records the NPE observations in the **implementation log** entry (line ~280, clearly flagged "OBSERVED (not fixed — production code out of scope, flagged for planner/reviewer)") rather than the `## Deviation log` section (line 129, still "(append-only)"). Inline-in-log is the established pattern for prior steps (e.g. st-06's inline DEVIATION), and the information is durable and unambiguous — but the orchestrator should ensure these NPEs get a planner disposition (likely a new remediation step or D-ledger entry) since none of the existing steps own fixing `approveConfigOwnerShip`/`approveTokenOwnerShip`/`serviceToCollection`/`isAuthorizedTokenUsage` null-safety.
2. Minor count drift: STATUS says ValidateActionTest "+10 tests → 21 total"; actual delta is +11 (10 pre-existing + 11 new `serviceToCollection` tests = 21). Cosmetic only.
3. `serviceToCollectionRejectsNullCollectionsOnMatchingDataBase` exercises the `collections == null` ERROR guard; the symmetric `dataBases.get(i) == null` element-null and `collections.get(j) == null` element-null NPE paths remain untested — consistent with the recorded deviation scope.

## Recommendation

Approve. Another review pass is not required. Orchestrator should route the four verified NPE asymmetries to the planner for disposition (new step or decision-ledger entry) before/alongside the BLOCKED-step decisions, since they are production-code defects outside st-24's test-only scope.
