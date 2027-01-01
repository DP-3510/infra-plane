# st-32 review r2 — ValidateAction.serviceToServiceReport null-guard + SECURITY log (S3.3)

- Step: st-32 (implementation)
- Review round: 2 (re-verification; round-1 verdict in `st-32-review.md` was APPROVED)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected (all produced by this reviewer)

- `git diff` of `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/ValidateAction.java` — unchanged since round 1: null-guard on `ownedServiceReports` (`:96-99`), null-safe element/id/permissions checks (`:101-110`), `logServiceReportDenial` helper emitting `LogStatus.SECURITY` (`:116-125`).
- Full post-change file read (`ValidateAction.java:75-127`); sibling `serviceToCollection` (`:17-73`) re-compared for symmetry — it emits its single SECURITY denial for EVERY non-grant outcome including permission miss.
- New test `infra-plane/src/test/java/io/github/dp3510/infra_plane/security/ValidateActionTest.java` read in full — 10 `@Test` methods, `LxLogInterceptorInt` capture via `LogOutputModule`.
- Caller audit: `SecurityController.java:300` is the sole caller of `serviceToServiceReport` (line shifted vs round-1's `:224` due to other in-flight steps; still boolean-only contract).
- Constructor signatures verified: `Service_Model(String,String,boolean,List,List,List,List)` and `Report_Model(String,List)` match test usage.
- Spec sources re-read: `sections/step-decomposition.md` `### Step st-32`; `sections/remediation-design.md` S3 item 3 (`:165-170`); `research/api-security-audit.md` §3.3 (`:343-347`).
- Own verification run: `javac` (JDK 21) compiled `ValidateAction.java` + `ValidateActionTest.java` cleanly against `/tmp/st15a-cp.txt` + `/tmp/junit-cp.txt`; JUnit 6.1.3 `junit-platform-launcher` run of `ValidateActionTest` — **10 tests found, 10 successful, 0 failed**. (Full `mvn test-compile` not attempted per assignment note about in-flight steps; targeted javac+launcher is the sanctioned fallback.)

## Acceptance criteria check

1. **"returns false WITH LogStatus.SECURITY log on absent report id"** — satisfied: absent id and empty list fall through to `logServiceReportDenial` → `ProcessingResult.error(LogStatus.SECURITY, ...)` + `return false` (`:112-113`).
2. **"guards ownedServiceReports == null"** — satisfied at `:96-99` (ERROR + false; previously NPE on `serviceReports.size()`).
3. **"behavior change is log-only (return values unchanged)"** — satisfied on every previously reachable path: grant still `true` with no log; absent id still `false` now with SECURITY log (the intended change). Formerly crashing inputs (null list, null element, null report id, null permissions) now return `false` — they had no defined return value before, so no contract is violated.
4. **"tests cover all branches"** — 10 tests cover the 3 arg guards, null ownedServiceReports, grant, absent id, empty list, permission miss, null permissions, null report id; log assertions verify SECURITY presence/absence correctly. Reviewer-ran: 10/10 PASS.
5. **`mvn clean verify` green** — wave-gate obligation, deferred to orchestrator per pipeline; targeted compile+test evidence produced here is green.

## Permission-miss SECURITY log — still ACCEPTABLE

Spec text names "absent report id" but anchors symmetry to `serviceToCollection`, which logs SECURITY for every non-grant outcome including a found-collection/permission-miss. The implementer's SECURITY-on-permission-miss is therefore faithful to the stated symmetry, matches the step's "denied→false" test output, and changes only log output — the sole caller observes only the boolean.

## Findings

No blocking findings.

### Non-blocking observations

1. The `serviceReport != null` element guard (`:103`) has no dedicated test — `newServiceWithReports` builds via `List.of(...)` which rejects null elements. Defensive branch only; minor coverage gap (same as round 1).
2. Denial-message indent in `logServiceReportDenial` uses one extra tab level vs `serviceToCollection`'s message — cosmetic only.
3. Round-1 verdict file `st-32-review.md` remains valid; this r2 file supersedes it only as the latest review record.

## Recommendation

Approved as-is; no further review pass required. st-24/st-35 test sweeps may proceed against this landed behavior.
