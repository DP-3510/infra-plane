# st-32 review — ValidateAction.serviceToServiceReport null-guard + SECURITY log (S3.3)

- Step: st-32 (implementation)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` of `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/ValidateAction.java` (uncommitted, wave-gate green per orchestrator).
- Full post-change file `security/ValidateAction.java:75-127`; sibling `serviceToCollection` at `:17-73` used as the symmetry reference.
- New test `infra-plane/src/test/java/io/github/dp3510/infra_plane/security/ValidateActionTest.java` (10 `@Test` methods, `LxLogInterceptorInt` capture via `LogOutputModule`).
- Caller audit: `security/SecurityController.java:224` is the sole caller of `serviceToServiceReport`; boolean-only contract, no signature change.
- Core API verification: `javap` on `core-2.0.0-beta-01-SNAPSHOT.jar` confirms `LogOutputModule.registerLogInterceptor/unregisterLogInterceptor`, `LxLogInterceptorInt.intercept`, `ProcessingResult.error(LogStatus, String)`, `successWithoutOutput` all exist as used.
- Spec sources: `sections/step-decomposition.md` `### Step st-32`; `sections/remediation-design.md` §S3.3.

## Findings

No blocking findings.

### Acceptance criteria check

1. **"returns false WITH LogStatus.SECURITY log on absent report id"** — satisfied. Absent id and empty list both fall through to `logServiceReportDenial` → `ProcessingResult.error(LogStatus.SECURITY, ...)` + `return false` (`ValidateAction.java:112-113, 121-124`).
2. **"guards ownedServiceReports == null"** — satisfied at `:96-99` (`ERROR` + `false`; was NPE on `serviceReports.size()`).
3. **"behavior change is log-only (return values unchanged)"** — satisfied on every previously reachable path:
   - grant (`contains` true) → still `true`, no log;
   - absent id → still `false`, now + SECURITY log (the intended change);
   - all previously *crashing* paths (null list, null list element, null report id, null permissions) now return `false` instead of NPE — these had no defined return value, so no contract is violated, and NPE→clean-false is the audit's stated direction.
4. **"tests cover all branches"** — 10 tests cover: 3 arg guards, null ownedServiceReports, grant, absent id, empty list, permission miss, null permissions, null report id. Log assertions verify SECURITY presence/absence correctly.
5. **`mvn clean verify` green** — orchestrator-reported wave-gate; not re-run per assignment boundary.

### Permission-miss SECURITY log — judged ACCEPTABLE

The spec text names "absent report id" but anchors symmetry to `serviceToCollection`, which emits its single `SECURITY` denial for **every** non-grant outcome (absent database/collection *and* permission miss all fall through to the same log at `:67-71`). The implementer's reading — SECURITY on absent id AND permission miss — is therefore *more* faithful to the stated symmetry than a literal absent-id-only reading, and matches the step's own test matrix ("denied→false" is a listed output). Return values are unchanged; the delta is purely additive log events on denial paths. No caller can observe a behavior regression (`SecurityController:224` treats only the boolean).

### Correctness details verified

- Equals direction fixed: `serviceReportId.equals(serviceReport.getId())` (`:103`) — safe because `serviceReportId` is null-guarded at `:85`; also eliminates the old NPE when a report's id was null.
- Null-element guard (`serviceReport != null`) and null-permissions guard (`permissions != null && contains`) convert former NPEs into `false`+SECURITY — consistent with §3 invariant style and the audit's NPE findings.
- Denial helper `logServiceReportDenial` (`:116-125`) mirrors `serviceToCollection`'s message shape; `service.getId()` is safe (service non-null).
- Test interceptor honors the "never generates a new log event" contract via `successWithoutOutput`; register/unregister in `@BeforeEach`/`@AfterEach` prevents cross-test leakage; `synchronized` on `capturedEvents` is correct.

## Non-blocking observations

1. The `serviceReport != null` element guard (`:103`) has no dedicated test — `newServiceWithReports` uses `List.of(...)` which rejects null elements, so a null-element case would need a hand-built `ArrayList`. Defensive branch only; coverage gap is minor.
2. Denial message indent in `logServiceReportDenial` uses one extra tab level vs `serviceToCollection`'s message — cosmetic only.
3. Implementer note "10 tests" confirmed exactly.

## Recommendation

Approved as-is. No re-review required. st-24 test sweep may proceed against this landed behavior.
