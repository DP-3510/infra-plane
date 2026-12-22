# st-01 review — ServiceReports owned-list success return + SECURITY denial levels

- Step: st-01 (implementation stage), review round 2 (re-verification after later steps landed on the same file)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff infra-plane/src/main/java/io/github/dp3510/infra_plane/services/ServiceReports_Service.java` (st-01 hunk: fetchOwnedById denial WARNING→SECURITY at `:133`; fetchOwnedList rewrite at `:140-170`)
- `ServiceReports_Service.java:123-170` (current post-later-steps state — fetchOwnedList/fetchOwnedById unchanged by st-23 pagination, which added a separate `fetchOwnedListPage` method below)
- `ServiceReports_Service.java:176-360` (st-23 `fetchOwnedListPage` + cursor helpers + `OwnedListPage` — confirmed additive; unpaginated `fetchOwnedList` wire shape preserved)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/ServiceReportsServiceOwnedListTest.java` (8 tests, allow + deny paths)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/ServiceReportsServiceOwnedListPageTest.java` (st-23 pagination tests — not st-01 scope, spot-checked only)
- `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-01`; `sections/remediation-design.md` §S3.1–S3.2
- Prior round-1 verdict (this file, overwritten) — findings re-verified against current code
- Verification I produced myself: `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=ServiceReportsServiceOwnedListTest` → `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` (surefire report)

## Findings

No blocking findings.

### Non-blocking observations

1. `ServiceReports_Service.java:155` — `ownedServiceReports.get(i).getId()` still dereferences list elements without a null check, so a null `Report_Model` element inside `ownedServiceReports` yields NPE→EXCEPTION on the authorized path. The st-23 page variant guards this (`reportRef == null ? null : reportRef.getId()`); the unpaginated method does not. This is a malformed-data edge outside st-01's spec (which only required the null-guard on `fetchService(requestMarketId)` before `getOwnedServiceReports()`), and every denial/absent-service path is clean. Worth a one-line consistency fix in a future sweep, but it does not hold st-01.
2. `ServiceReports_Service.java:146-148` — the `service == null` guard is effectively unreachable: `SecurityController.isServiceAuthorized` already fails closed when `QuickEntitiesAccess.fetchService(id)` yields null. Harmless defensive code, consistent with the spec's explicit null-guard requirement.
3. `ServiceReports_Service.java:153-163` — null `ownedServiceReports` returns empty-list `success(INFO)`, consistent with `approveServiceReportOwnerShip` treating null ownership as "owns nothing"; acceptance only mandates SECURITY for unauthorized/absent-service paths.
4. Test count is 8, not the 9 recorded in the earlier implementer/STATUS note; the suite still covers every spec path (see below). Cosmetic discrepancy only.

## Correctness vs spec (re-verified on current code)

- Authorized path returns `ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available service report list", serviceReports)` (`:164`) with the owned ∩ active ∩ bidirectional filter (`:157-160`) — the always-deny fallthrough to `error(SECURITY)` is gone.
- `fetchOwnedById` denial is `LogStatus.SECURITY` (`:133`); authorized path (`:130-131`) unchanged.
- All denial paths return `SECURITY`, no NPE→EXCEPTION on absent service / wrong hash / null hash / inactive service (denial lives in `SecurityController.isServiceAuthorized` / `hasAccessForServiceReport`; the extra null-service guard is defensive).
- No regression from later steps: st-23 added `fetchOwnedListPage` as a separate method and left `fetchOwnedList` byte-identical to the st-01 shape; st-02's repository-fresh-copy change touched `replaceContentOfOwnedById`, not the owned-list paths; st-04/st-12 config migrations do not alter this logic.
- No scope creep in st-01's own diff: the owned-list hunk touches only this service class plus the new test.

## Test quality

- `fetchOwnedListReturnsExactlyTheOwnedActiveBidirectionalReports` seeds four reports exercising all exclusion reasons (inactive, wrong bidirectional owner, unowned, absent) and asserts `success` + `INFO` + exactly `rep-ok` — fails on the old always-deny code.
- Four denial tests (unknown service, mismatched hash, null hash, inactive service) all assert `LogStatus.SECURITY`; `fetchOwnedByIdDeniesUnownedReportWithSecurityStatus` fails on the old `WARNING` level.
- `fetchOwnedListToleratesNullOwnedServiceReports` covers the null-ownership-list guard.
- Tests run against real `SecurityController`/`QuickEntitiesAccess` with seeded `SavedServices`/`SavedServiceReports` caches — real logic, not mocks of the code under test; hermetic via `ModuleManager.resetForTests()` + store clears.

## Verification

- Self-produced: `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=ServiceReportsServiceOwnedListTest` → 8/8 pass.
- Wave-gate `mvn clean verify` green previously reported by orchestrator (401+ tests); not re-run (full gate is a wave/orchestrator concern).

## Verdict rationale

All st-01 acceptance criteria remain satisfied on the current tree: authorized owned-list fetch returns success with exactly the owned∩active∩bidirectional reports; all denial paths return `SECURITY` with no NPE→EXCEPTION; `fetchOwnedById` denial level is consistent; the test suite covers allow and deny and passes. Another review pass is not required.
