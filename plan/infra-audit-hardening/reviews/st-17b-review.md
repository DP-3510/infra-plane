# st-17b review — Management-writer allowlist on universal writes

- Step: st-17b (plan amendment, D1 extension)
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` — full file read; st-17b additions isolated: `isManagementNamespace` (L674-688), `matchesConfiguredCollection` (L690-695), `managementWriteViolation` (L716-728), and 11 gate call sites (L209, 234, 263, 287, 319, 347, 374, 399, 436, 529, 560).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceManagementWriteGateTest.java` — full file read (392 lines, 8 tests).
- `Universal_Controller.java` endpoint census: 20 endpoints total — 11 mutating (place, place-many, replace-by-id, replace-many-by-id, upsert-by-id, increment-field, create-collection, remove-by-id, remove-many-by-id, place-binary, remove-binary) + 9 reads (exist-by-id x2, fetch-by-id x2, time-range x2, fetch-binary, fetch-binary-metadata, exist-binary). Every public service method cross-checked against `universalRepository.*` call sites — no mutating path ungated.
- `SecurityController.java` — `isServiceInManagementWriters` (L73-96), `MANAGEMENT_WRITERS_ENV_KEY`, `hasPermittionToCreateCollection` (L113-127). SecurityController diff belongs to st-17 (already approved); st-17b correctly needed no change there.
- `MongoDBConfig.java` / `MongoDBModule.config()` — config() never null; four collection-name getters confirmed.
- `git status`/`git diff` — st-17b scope is Universal_Service.java + the new test file only.

## Verification performed (reviewer-produced)

- `mvn -o compile` — clean.
- `mvn -o test -Dtest=UniversalServiceManagementWriteGateTest` — blocked by unrelated in-flight breakage (`UniversalBinaryRepositoryTest.java:431` missing `ScriptedGridFS`, another step's pending work — expected per orchestrator note).
- Fallback: `javac` compiled the test + transitive test fakes cleanly; JUnit Platform Launcher 6.1.3 run of `UniversalServiceManagementWriteGateTest` — **8/8 tests PASS** (206 ms).

## Checklist results

1. **Endpoint census** — PASS. All 11 write/provisioning endpoints call `managementWriteViolation` inside the permission block before `namespaceViolation` and the st-12 caps. All 9 READ endpoints untouched. `checkExistance*`/`fetch*` confirmed read-only. No missed mutating path.
2. **isManagementNamespace correctness** — PASS. Requires BOTH `getInfrastructureDataBaseName().equals(dataBaseName)` AND one of the four configured collection names; same-name-other-db excluded (proven by test `nonManagementNamespacesAreUnaffectedByUnsetAllowlist` writing `OTHER_DB.services`). Null-safe: null config fields or null request names can never match (exact `equals` on non-null configured side). Unloaded config matches nothing — honest pre-load answer, identical semantics to the approved st-18b `isServicesNamespace`.
3. **Precedence** — PASS. Gate sits inside `hasPermittionForActionInCollection`/`hasPermittionToCreateCollection`, BEFORE `namespaceViolation` (WARNING) and st-12 caps — denied callers get SECURITY, consistent with st-12/13 contract. Collection grant still required upstream; test `collectionGrantIsStillRequiredOnManagementNamespaces` proves the allowlist does not rescue a grant-less caller.
4. **SecurityController reuse** — PASS. `isServiceInManagementWriters` re-reads `INFRA_PLANE_MANAGEMENT_WRITERS` via `ModuleManager.getEnvironment()` per call, fail-closed on unset/blank/unmatched/null-env/exception; test `environmentRefreshIsHonoredPerCall` proves mid-test env flip flips the verdict.
5. **st-18b interplay** — PASS. Orthogonal: `isManagementNamespace`/`managementWriteViolation` touch only write paths; the st-18b sanitize/redact block is read-only and untouched. No shared mutable state.
6. **Tests prove the contract** — PASS. Deny tests assert `LogStatus.SECURITY` on all 11 endpoints across all 4 management collections AND `factory.getCalls().isEmpty()` + `store.size()==0` (zero repo/GridFS calls). Allow test exercises place/upsert/increment/binary/create round-trip. Reads-on-management-collections test proves reads unaffected.
7. **Bypass analysis** — PASS. `createCollection` is gated (closes the `INFRA_PLANE_ADMIN_DATABASES="*"` drop-and-recreate hole noted in STATUS). Binary writes resolve through the same (db, collection) namespace → gated. No alias/case-folding path: Mongo namespace matching is exact-string, same as the config comparison. Non-management DBs never match the infra-db check.
8. **Style** — PASS. ProcessingResult discipline, `private` helpers, comment blocks documenting rationale/precedence, no new env knobs (reuses existing `INFRA_PLANE_MANAGEMENT_WRITERS` — no stats-command/reload obligation triggered).

## Findings

None blocking.

## Non-blocking observations

1. `isManagementNamespace` re-implements the infra-db match that `isServicesNamespace` also performs; a shared `isInfrastructureNamespace(db)` helper could deduplicate — cosmetic only, both are already-approved shapes.
2. `managementWriteViolation` logs the detailed denial then returns the generic "Access denied." — mirrors the `hasPermittionForManagementWrite` two-stage shape; consistent, noted for completeness.
3. Pre-existing typo `chekExistanceById` untouched (out of scope).

## Re-review required?

No — approval stands unless a later step changes the touched contract.
