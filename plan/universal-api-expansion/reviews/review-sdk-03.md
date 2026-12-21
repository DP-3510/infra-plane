# Review — sdk-03 (SDK changelog + API docs)

- Step: sdk-03, stage: docs
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

### Files changed by this step (SDK repo, branch `main-dev`, uncommitted)

- `CHANGELOG.md` — new Unreleased `### Added` entry (+25 lines).
- `docs/api/components/EndPointModule.md` — +2 constants in contract block, universal group row updated, footer → 2026-12-21.
- `docs/api/components/RequestBuilders.md` — +2 builder names in signature block, arg list `id|ids|request|document|documents`, scan-endpoint note linking `InfraPlaneAdapter.md#time-range-scan-methods`, footer → 2026-12-21.
- `docs/api/components/InfraPlaneAdapter.md` — +2 contract signatures, new "Time-range scan methods" section, footer → 2026-12-21.

Pre-existing dirty `AGENTS.md` and sdk-01/sdk-02 source/test changes are outside this step's scope; no commits made (`git status` shows only working-tree modifications on `main-dev`).

### Reviewer-produced verification (run by me, not reused)

1. `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues / 156 files, links OK with 1 pre-existing known violation in frozen `docs/2.0.0/`, mermaid OK, freshness OK).
2. `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test` → BUILD SUCCESS, **Tests run: 109, Failures: 0, Errors: 0, Skipped: 0** — confirms the CHANGELOG "suite runs 109 tests in total" claim.
3. `git diff --check` → clean (ran at start of review).
4. `git diff` of all four docs/CHANGELOG files — inspected in full.

### Code cross-check (read-only)

- `modules/EndPointModule.java:33-34` — `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT = "/fetch-ids-by-time-range"`, `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT = "/fetch-docs-by-time-range"`; `ROOT_END_POINT = "/infra-plane"` + `UNIVERSAL_ROOT_ENDPOINT = "/universal"` ⇒ full paths `/infra-plane/universal/fetch-*-by-time-range`, matching docs/CHANGELOG verbatim.
- `AnyDataRequestsBuilder.java` (~lines 122-166) — both methods POST via `buildJsonPostRequest(uri, request.toString())` with URL-encoded `dataBaseName`/`collectionName` query params and try/catch → `ProcessingResult.error(EXCEPTION, ...)`; docs describe this accurately.
- `InfraPlaneAdapter.java` (~lines 291-341) — both methods return `ProcessingResult<JsonNode>`, skeleton `checkBeforeProcessing` → `validateInputArgs` (3 args) → `validateRequestBody(request,"request")` → builder → `sendRequest`; doc signature block matches exactly.
- infra-plane `models/universal/` (cross-repo read): `TimeRangeScanRequest` fields `timeField`/`fromInclusive`/`toExclusive`/`limit`/`cursor` (boxed `Long` bounds, `Integer` limit); `TimeRangeIdsPage` fields `ids`/`nextCursor`/`hasMore`; `TimeRangeDocumentsPage` fields `documents`/`nextCursor`/`hasMore`; `UniversalScanCursor` encodes Base64-url `"<lastTimeUs>:<lastId>"` — all matching the documented contract.
- Clamp: docs say "values above 10000 are clamped to the 10000 ceiling" attributed to the **server**; plan contract (api-and-security.md §3: `effectivePageSize = min(requestedLimitOrDefault, 10000)`, user decision §13.5 "Clamp per plan") confirms this is server-side behavior. SDK does no clamping and docs do not overclaim SDK-side clamping. Server impl (ip-03) not yet landed — docs describe the agreed wire contract the SDK emits, which is the correct scope for this repo.
- Transport caveat: doc/CHANGELOG wording matches api-and-security.md §9 (HTTP 4xx/5xx before the `ProcessingResult` envelope; quoted numerics Jackson-coerced; contract errors still arrive as `ProcessingResult` results).

## Findings

Blocking: none.

Non-blocking observations:

1. The "Time-range scan methods" section documents server-side validation details (`_id`, `..`, edge dots rejected; cursor `"<lastTimeUs>:<lastId>"` internals) that live in infra-plane, not the SDK. This is intentional per sdk-surface.md §4 ("request/response contract … cursor opacity, page-size ceiling 10000") and the implementer's recorded deviation; phrasing is contract-accurate and clearly framed as server behavior. No change needed.
2. `docs/api/interfaces.md` was checked by the implementer and correctly left untouched — no `Lx*Int` surface changed.
3. Footers updated to `2.0.0-beta-01-SNAPSHOT — 2026-12-21` on all three touched pages; freshness gate confirms accuracy.

## Conclusion

Every doc/CHANGELOG claim matches landed code and the agreed contract; test-count claim verified by an independent `mvn test` run (109 green); docs gate green under my own execution; scope limited to the four intended files; no commits. **APPROVED** — no further review pass required for this step.
