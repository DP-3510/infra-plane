# st-23 review — Paginated fetch-owned-list variants (A3)

- Step: st-23 (implementation, review round 1)
- Date: 2026-12-21 (session date per repo timeline)
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` / `git status` on the four touched main files:
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Configs_Controller.java`
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/ServiceReports_Controller.java`
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Configs_Service.java`
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/ServiceReports_Service.java`
- Full reads of `Configs_Service.java` (352 lines) and the st-23 region of
  `ServiceReports_Service.java` (`fetchOwnedListPage` + cursor helpers +
  `OwnedListPage`, ~lines 168-360).
- `models/universal/UniversalScanCursor.java` (codec contract: Base64-url
  `"<long>:<id>"`, decode rejects malformed input with clean ERROR, lastId
  guaranteed non-empty/non-null on success).
- All 4 new test files (801 lines total):
  `ConfigsServiceOwnedListPageTest` (8 tests),
  `ServiceReportsServiceOwnedListPageTest` (9),
  `ConfigsControllerOwnedListPaginationTest` (4),
  `ServiceReportsControllerOwnedListPaginationTest` (3).
- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-23`.
- Commands run by reviewer:
  - `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='*OwnedListPage*,*OwnedListPagination*'`
    — FAILED at test-compile on UNRELATED untracked file
    `repositories/UniversalPlaceAtomicRepositoryTest.java:371`
    (`InsertOneResult.acknowledged()` arity — another in-flight step's file,
    not st-23). Not a st-23 defect; noted for orchestrator.
  - Fallback evidence (same method prior reviewers used): javac of the 4 new
    test files against `target/classes` + `/tmp/st15a-cp.txt` +
    `/tmp/junit-cp.txt` — clean; JUnit 6.1.3 launcher run —
    **35/35 PASS**: ConfigsServiceOwnedListPageTest 8/8,
    ServiceReportsServiceOwnedListPageTest 9/9,
    ConfigsControllerOwnedListPaginationTest 4/4,
    ServiceReportsControllerOwnedListPaginationTest 3/3,
    plus regressions ServiceReportsServiceOwnedListTest 8/8 and
    ServiceReportReplaceContentTest 3/3. Matches implementer's 35/35 claim.

## Findings

No blocking findings. Acceptance criteria verified:

1. **BC safety — VERIFIED.** Both controllers dispatch to the untouched
   `fetchOwnedList` (bare `List` under `ProcessingResult.data`) when
   `limit == null && (cursor == null || cursor.isBlank())`;
   `Configs_Service.fetchOwnedList` is byte-identical to HEAD (diff shows
   only additions). Any param present → `fetchOwnedListPage` →
   `OwnedListPage {items,nextCursor,hasMore}`. `ProcessingResult<?>`
   return type produces identical JSON envelope. Controller test proves
   `data instanceof List` on the legacy path.
2. **Pagination correctness — VERIFIED.** Window = `[start, min(size,
   start+limit))` over the owned-id list; `hasMore = end < size`;
   `nextCursor` non-null iff `hasMore`. Cursor anchors on last non-empty id
   in the consumed window; next start = anchor+1, so id-bearing entries
   are covered disjointly exactly once on a stable list; trailing id-less
   entries are harmlessly re-scanned (they can never produce items).
   Long-overflow-safe (`(long) start + limit.longValue()`). Cursor round-trip
   proven by page1→page2→page3 exhaustion test.
3. **Auth ordering — VERIFIED.** `isServiceAuthorized` is the first
   statement in both `fetchOwnedListPage` methods, before limit validation
   and all paging work; per-item filter identical to legacy
   (`getIsActive()` + `approveConfigOwnerShip`/`approveServiceReportOwnerShip`).
   Denial tests cover mismatched hash and unknown service on both services.
4. **Edge cases — VERIFIED in code + tests.** `limit < 1` → WARNING;
   blank cursor → page 1; malformed base64 → clean ERROR via
   `UniversalScanCursor.decode` (never exception); syntactically valid but
   unresolvable cursor → honest WARNING ("restart pagination from the
   first page"), no silent restart/loop; empty/null owned list → empty
   page; null service → SECURITY; `encodeOwnedListCursor` WARNING when a
   consumed window carries no id. Concurrent mutation: exact `(index,id)`
   fast path, `indexOf(id)` fallback, else WARNING — documented in-code.
5. **Envelope consistency — VERIFIED.** Both services expose identical
   nested `OwnedListPage` shape (items/nextCursor/hasMore, same getters/
   setters, same wire property names).
6. **ServiceReports null-tolerance — VERIFIED.** `service == null` →
   SECURITY; `ownedServiceReports == null` → empty page (tested);
   `Report_Model` element null or `getId()` null/empty → null id in
   `ownedReportIds`, skipped per-item; parallel index alignment between
   `ownedReportIds` and `ownedServiceReports` preserved.
7. **Test coverage — VERIFIED.** 24 new tests + 2 regression suites =
   35/35 PASS (reviewer-run). Branches covered: disjoint walk, short
   pages, no-limit remainder, null owned list, both SECURITY denials,
   non-positive limit, malformed cursor, stale cursor, controller
   dispatch both shapes, auth-before-dispatch.
8. **Style — VERIFIED.** ProcessingResult/LogStatus discipline, exceptions
   contained at method boundary, honest WARNING/ERROR statuses, DP-3510
   comment-block conventions, no new files outside touches.

## Non-blocking observations

- `?limit=abc` (non-numeric) → Spring type-mismatch → 400 via
  `TransportErrorAdvice` (st-21) — acceptable, no code needed.
- A cursor is caller-forgeable (Base64, unauthenticated), but it only
  repositions within the caller's OWN owned list which they can already
  enumerate fully — no new authorization surface. Consistent with A3.
- `encodeOwnedListCursor` failure (window of only id-less entries while
  `hasMore`) returns WARNING and discards the fetched items — honest,
  documented; acceptable.
- Implementer's noted follow-up confirmed as docs-scope, NOT a defect:
  `expl/downstream/rest-api.example.http` fetch-owned-list entries could
  document `?limit=&cursor=` — belongs to the docs step (st-26), outside
  st-23 touches.
- Per-service nested `OwnedListPage` classes duplicate the envelope;
  a shared generic page model would need a models/ step — recorded as
  implementer follow-up, fine for this step.

## Environment note for orchestrator

`mvn test` currently fails test-compile on untracked
`UniversalPlaceAtomicRepositoryTest.java:371` (`InsertOneResult.acknowledged()`
missing `BsonValue` arg) — belongs to another in-flight step, not st-23.
Wave-gate `clean verify` was reported green before this file appeared;
the owning step must fix it before the next gate.

## Re-review required?

No — APPROVED as-is.
