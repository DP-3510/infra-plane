# st-02 review — Stop mutating the live cached ServiceReport_Model in replaceContentOfOwnedById

- Step: st-02 (implementation, round 1)
- Date: 2026-12-21
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

- `git diff infra-plane/src/main/java/io/github/dp3510/infra_plane/services/ServiceReports_Service.java` — the st-02 hunk at `replaceContentOfOwnedById` (~lines 177-197) plus the concurrently-landed st-01 `fetchOwnedServiceReports` hunk and st-04 `MongoDBModule.config()` migrations in the same file.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/ServiceReports_RepositoryImpl.java:64-88` — `fetchById` constructs `new ServiceReport_Model()` and populates it field-by-field from the `Document`; no shared/cached state. Verified read-only (st-08 landed code).
- `ServiceReports_RepositoryImpl.java:135-180` — `replaceById` evict-before-write (`SavedServiceReports.delete` before `replaceOne`, st-14/C3), no re-warm on success; matched-count==0 → WARNING.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/ServiceReportReplaceContentTest.java` (new, 260 lines, 3 tests) — read in full.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/ServiceReports_RepositoryImpl.java:35` — constructor self-registers via `ModuleManager.addModule(ServiceReports_RepositoryInt.class, this)`, so `QuickEntitiesAccess.fetchServiceReport` read-through resolves the test repository after st-14 eviction.
- `QuickEntitiesAccess.fetchServiceReport` (`tools/QuickEntitiesAccess.java:73-91`) — confirmed it returns the live `SavedServiceReports` cached instance on hit.
- `grep -rn "setContent" infra-plane/src/main/java` — the only mutation of a fetched report is `ServiceReports_Service.java:193` on `fetchResult.getData()` (the repository-fresh copy). No `setContent` on any `QuickEntitiesAccess.fetch*` result remains in `src/main`.
- Core `ProcessingResult` API (`sdks/core .../ProcessingResult.java:195-216`, read-only): `error(LogStatus, String)` exists and is what the implementer used; there is no public factory that re-attaches an already-parsed stack-trace string.
- Acceptance grep for st-02: PASS — no cached-instance mutation path remains.

## Acceptance criteria check

1. **No `setContent` on `QuickEntitiesAccess.fetch*` result anywhere in src/main** — PASS. `replaceContentOfOwnedById` now calls `serviceReportsRepository.fetchById(id)`; `setContent`/`replaceById` run on the fresh copy only. The cached instance is never touched by this method.
2. **Test: simulated repository replaceById failure → cached model content unchanged** — PASS. `failedRepositoryWriteLeavesTheCachedModelUntouched` seeds the shared cached instance via `SavedServiceReports.add`, forces `replaceOne` failure through the recording proxy collection, and asserts the cached instance's content map is the same reference with `"original"` marker. On the old code this test fails (the cached instance would carry `"new"`).
3. **Fetch failure propagation / LogStatus semantics** — PASS. `!fetchResult.getSuccess()` returns `ProcessingResult.error(fetchResult.getLogStatus(), fetchResult.getMessage())`, preserving WARNING (miss), ERROR (null/empty id), EXCEPTION, or SECURITY status honestly; `getData()==null` → WARNING per spec. The outer `catch` still maps unexpected throws to EXCEPTION.
4. **No regression vs st-01** — PASS. The `fetchOwnedServiceReports` hunk (null-service SECURITY denial, null-safe owned-list, explicit success return) is intact and unrelated to the st-02 change.
5. **st-14 interplay** — PASS. `replaceById` evicts the cache entry before the Mongo op; the failure test tolerates this (guarded `served != null` check plus the forbidden-state assertion `"new"` never served), and the success test asserts read-through repopulation serves a repository-built instance (`assertNotSame`) with the new content while the old shared instance stays `"original"`.
6. **Test would fail on old code** — PASS (reasoned, not executed): old code mutated the seeded cached instance in place before `replaceById`; assertion `assertEquals("original", cachedReport.getContent().get("marker"))` and `assertSame(cachedContent, ...)` both break under that behavior.
7. **Wave-gate** — orchestrator-reported `mvn clean verify` GREEN; reviewer ran no build per assignment.

## Findings

No blocking findings.

## Non-blocking observations

1. `ProcessingResult.error(fetchResult.getLogStatus(), fetchResult.getMessage())` (ServiceReports_Service.java:188) drops the fetch failure's stack trace when the inner failure was EXCEPTION — `ProcessingResult` exposes `getStackTrace()` as a `String` but offers no public factory that re-attaches a pre-parsed trace (only `Throwable`-accepting variants, and the original `Throwable` is not retained on the result). Status and message — the contractually meaningful parts — are preserved; this is the best available propagation shape and matches the step spec. Noted for completeness only.
2. The `fetchResult.getData() == null` → WARNING branch is defensive dead code in practice: `ServiceReports_RepositoryImpl.fetchById` never returns `success` with null data (miss returns WARNING error). Harmless guard; no action needed.
3. Each `replaceContentOfOwnedById` call now costs one extra Mongo `find` versus the old cache read — inherent to the approved C1 design (fresh copy required); bounded, single-document read, acceptable.
4. Comment style (lowercase explanatory block citing F1) and the `"doesn`t exist."` wording match existing repository conventions.

## Verification evidence produced by this reviewer

- Static inspection only (git diff/status/grep/read); no builds or test runs — wave-gate `mvn clean verify` is orchestrator-reported GREEN and the assignment restricted reviewer to diff inspection.

## Follow-up

No further review pass required for st-02. Downstream consumers of this behavior (st-23 fetchOwnedList interplay already verified; st-24/st-26 docs/test sweeps) may proceed.
