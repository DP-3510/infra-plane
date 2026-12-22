# st-24b review — Null-guards on ownership/authz derefs (plan amendment)

- Step: st-24b (stage: implementation, plan amendment)
- Review round: 2 (round 1: CHANGES_REQUESTED — one blocking test-coverage gap)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Round-2 re-check

- Implementer added `approveServiceReportOwnerShipSkipsNullReportElements`
  (SecurityControllerOwnershipMethodsTest.java:253–268).
- Verified the test genuinely exercises the null-element path: it hand-builds
  an `ArrayList<Report_Model>` (correctly noting `List.of` rejects nulls),
  adds a `null` element followed by a real `Report_Model(REPORT_ID, ...)`,
  seeds mutual ownership (`ServiceReport_Model` owners = SERVICE_ID), and
  asserts `assertTrue` — proving the guard *skips* the null element and still
  honors the real match (stronger than a deny-only assertion; a regression
  that dropped null elements entirely or NPE'd would both fail).
- Reviewer-ran `mvn -B -ntp -f ./infra-plane/pom.xml test
  -Dtest='SecurityControllerOwnershipMethodsTest,ValidateActionTest'
  -DfailIfNoTests=false` → **77/77 PASS** (52 + 25), 0 failures/errors —
  matches the implementer's claim.

## Round-1 evidence (carried forward, still valid)

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/SecurityController.java` (full file)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/ValidateAction.java` (full file)
- `SecurityControllerOwnershipMethodsTest.java` / `ValidateActionTest.java` (full files)
- Model null-tolerance: `DataBase_Model`, `Collection_Model`,
  `AllowedEndPoints_Model` constructors accept nulls; `getIsActive()` is
  primitive `boolean` on all four entity models (no unboxing NPE).
- Spec: `sections/step-decomposition.md` `### Step st-24b`; flagged paths
  from `reviews/st-24-review.md`.

## Trace verification (round 1, unchanged)

- Every flagged deref path denies cleanly: `approveConfigOwnerShip` (:173–175),
  `approveServiceReportOwnerShip` (:195–207), `approveTokenOwnerShip`
  (:231–233), `hasAccessForConfig`/`hasAccessForServiceReport` re-fetch guards
  (:296, :316 — correct layer for cache eviction), `isAuthorizedTokenUsage`
  (:343–381 — token re-fetch, null map → SECURITY, null maker entry, null
  endpoints list → endpoint-denial branch). No remaining unguarded deref on
  malformed models.
- `ValidateAction.serviceToCollection` equals-flip is semantics-preserving
  (required args provably non-null; both-sides-null unreachable); null
  permissions falls through to SECURITY denial mirroring
  `serviceToServiceReport`.
- Denial shapes consistent with `approveServiceReportOwnerShip`/entity-missing
  silent-`false` precedent; SECURITY logging preserved where siblings log.
- Well-formed behavior unchanged — all guards fire only on null.

## Findings

### Blocking

None. The round-1 blocking finding (missing null-element test) is resolved.

### Non-blocking observations (carried from round 1)

1. `hasAccessForConfig`/`hasAccessForServiceReport` re-fetch null guards cover
   a cache-eviction race window not deterministically testable through the
   `Saved*`/`QuickEntitiesAccess` seam — defensible as defensive.
2. Theoretical `containsKey(null)` caveat if `allowedServices` were ever a
   `ConcurrentHashMap` — unreachable in practice (requestMakerId survives
   `isServiceAuthorized` first; field is HashMap-deserialized).

## Recommendation

Approve. No further review pass required. Step is complete: all flagged NPE
paths deny cleanly, well-formed behavior unchanged, and every new guard now
has a test.
