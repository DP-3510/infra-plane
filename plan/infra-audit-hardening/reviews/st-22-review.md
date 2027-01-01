# st-22 review — `POST /universal/count-by-time-range` (A1)

- Step: st-22 — "new universal count endpoint with READ coverage"
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java` — diff: new constant `UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT = "/count-by-time-range"` alongside the other universal scan constants.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java` — diff: new `countByTimeRange` `@PostMapping` (~L132-148) with the identical `Request-Maker-Id`/`Auth-Clear-Key` headers, `dataBaseName`/`collectionName` `@RequestParam`s, `TimeRangeScanRequest` `@RequestBody`, `AuthHashSupport.hashAuthClearKey` short-circuit, hash-then-delegate. (The same file's GridFS mid-stream catch hunk belongs to st-29 — out of scope.)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` — diff: new `countByTimeRange` (~L199-222) inside the identical `hasPermittionForActionInCollection(..., READ)` gate + `namespaceViolation` guard as `fetchIdsByTimeRange`/`fetchDocsByTimeRange`, SECURITY "Access denied." on denial, EXCEPTION catch at the boundary. Bare `Long` payload — no Document redaction needed (correct: redaction only applies to Document-returning paths).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/interfaces/Universal_RepositoryInt.java` — diff: new seam `ProcessingResult<Long> countByTimeRange(...)` with a comment pinning the limit/cursor-ignored contract. Sole implementer is `Universal_RepositoryImpl` (grep-verified — no other `implements Universal_RepositoryInt`), so the "mirrored in test doubles" criterion is satisfied by the single impl + fakes.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` — diff + `git show HEAD:` comparison:
  - `resolveTimeRangeBounds` extraction is verbatim behavior-preserving: HEAD `scanByTimeRange` validation lines (request null → timeField null/empty → TIME_FIELD_PATTERN + `_id`/`..`/leading/trailing-dot rejections → required boxed `fromInclusive`/`toExclusive` → `from <= to`) moved unchanged into the helper; identical ERROR messages and order. Paging validation (limit ≥ 1, pageSize, cursor decode) correctly stays in `scanByTimeRange`. Collection fetch still precedes validation on both paths — ordering preserved.
  - `countByTimeRange` (~L304-330): factory → bounds → `ensureScanIndex` → `countDocuments(and(gte(timeField, from), lt(timeField, to)))` → `ProcessingResult.success(INFO, ..., count)`; EXCEPTION catch at boundary.
  - Count filter is byte-identical to the scan's base range predicate; the scan's cursor `$or` resume predicate is correctly absent.
  - `ensureScanIndex` (post-st-16) returns SUCCESS on policy skip, so count still runs unindexed — verified live: my test run logged `policy [allowlist] ... the scan runs without it` during the controller suite (which does not pin `INFRA_PLANE_SCAN_INDEX_POLICY`).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/RepositoryTestFakes.java` — diff: proxy records `countDocuments` via `recordCall` and returns scripted `countDocumentsResult`, defaulting to `documentsSnapshot().size()` (fixture cardinality — count==scan invariant). The MongoDBModuleState snapshot refactor in the same file belongs to another step (st-30/C2), not st-22.
- New tests read in full: `UniversalCountByTimeRangeRepositoryTest` (11), `UniversalServiceCountByTimeRangeTest` (6), `UniversalControllerCountByTimeRangeTest` (5) = 22.
- `expl/downstream/rest-api.example.http` — diff: section 15 documents the endpoint, the identical READ permission, and the limit/cursor-ignored contract.
- `plan/infra-audit-hardening/sections/step-decomposition.md` st-22 entry + `remediation-design.md` §A1.

## Verification produced by THIS reviewer

- `mvn -o dependency:build-classpath` → classpath; `javac` compile of `RepositoryTestFakes` + the 3 new test files against `target/classes`+`target/test-classes`: clean, exit 0.
- JUnit Platform launcher (6.1.3) run of all three new suites on current sources: **22/22 PASS, 0 failures** (repository 11, service 6, controller 5).
- Note: `target/surefire-reports` copies are stale relative to the st-16 follow-up env-pin edits; my launcher run is the current-source evidence.

## Findings

### Blocking

None.

### Checklist results

1. **Extraction behavior-preserving** — PASS. Verified line-by-line against `git show HEAD:`; identical rejections, messages, and ordering; scan retains its paging/cursor validation.
2. **Count predicate identical to scan filter** — PASS. Same `and(gte, lt)` on the same validated `timeField`/bounds; no cursor predicate; test asserts exact `$and`/`$gte`/`$lt` shape and absence of `$or`/cursor leakage.
3. **ensureScanIndex reuse + st-16 interplay** — PASS. Count shares the once-per-(db,collection,timeField) cache (scan+count → exactly 1 `createIndex`, tested); policy skip returns SUCCESS so count proceeds unindexed (observed live in test output); index-ensure failure propagates as error (tested).
4. **READ gate + namespace guard** — PASS. Identical `hasPermittionForActionInCollection(..., READ)` + `namespaceViolation` ordering as the scans; denials return SECURITY before any factory call (tested: zero `getFindCalls`/`getIndexSpecs`/`getCalls`).
5. **limit/cursor ignore** — PASS. Documented in the Int seam comment, repo method comment, controller comment, and expl §15; tested (`limitAndCursorDoNotNarrowTheCount`).
6. **Endpoint wiring** — PASS. Constant + `@PostMapping` under `/infra-plane/universal` root; headers/params/body mirror the sibling scan endpoints; mapping pinned by reflection test.
7. **RepositoryTestFakes scripting** — PASS. `countDocuments` recorded and scripted; default returns fixture cardinality so the count==scan acceptance invariant holds on fixtures.
8. **Test coverage** — PASS. All branches: null/invalid request (8 bad timeFields, missing/inverted bounds), happy-path query shape, scripted count, empty range, paging-ignore, shared index cache, index failure, factory error, throwing factory → EXCEPTION; service denials (unregistered/ungranted/hash-mismatch) + delegation + error propagation; controller hash short-circuit + contract path + real-chain + wrong-key SECURITY.
9. **Style** — PASS. `ProcessingResult` discipline, exceptions converted at the boundary, `TimeRangeBounds` is a private static final class (no records), DP-3510 comment style.

### Non-blocking observations

- `countByTimeRange` ignores `limit`/`cursor` entirely — including malformed values a scan would reject (e.g. `limit < 1`, undecodable cursor). This is the documented contract ("paging-only fields do not apply"), applied consistently; noted only so the asymmetry is a conscious choice, which the in-code comments confirm it is.
- The fake's default count is `documentsSnapshot().size()` (scripted doc count), not literally "page size" as the implementer note phrased it — semantically correct for the cardinality invariant.
- No dedicated test pins count-under-st-16-policy-skip; the behavior is inherited from the shared `ensureScanIndex` (covered by st-16's own tests) and was observed incidentally in this review's run.

## Re-review required

No — approval stands; no changes requested.
