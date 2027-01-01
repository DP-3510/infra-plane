# Review — ip-05 (round 1)

- Step: ip-05 — Controller endpoints + EndPointModule constants
- Stage: implementation
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` on `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java`
  and `.../controllers/Universal_Controller.java` (branch `main-dev`, uncommitted, no commits).
- Full read of `Universal_Controller.java` (211 lines) — sibling patterns compared.
- `git diff` on `.../services/Universal_Service.java` — ip-04 methods verified as the
  delegation targets.
- SDK constants at `sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/src/main/java/io/github/dp3510/infra_plane_integration_sdk/modules/EndPointModule.java:33-34`.
- `Universal_RepositoryInt.java:21-22` — repo method signatures match service call order
  `(dataBaseName, collectionName, request)`.
- `models/universal/` — `TimeRangeScanRequest`, `TimeRangeIdsPage`, `TimeRangeDocumentsPage`,
  `UniversalScanCursor` all present (ip-02 landed).
- Reviewer-run verification: `mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests`
  → BUILD SUCCESS (clean compile, not incremental); `git diff --check` clean;
  `git status` shows only the expected step files modified, branch `main-dev`.

## Acceptance-criteria check

| Criterion | Result |
|---|---|
| Paths exactly `/fetch-ids-by-time-range`, `/fetch-docs-by-time-range` under `/infra-plane/universal` | PASS — constants byte-identical to SDK lines 33-34 (`"/fetch-ids-by-time-range"`, `"/fetch-docs-by-time-range"`); `ROOT_END_POINT="/infra-plane"` + `UNIVERSAL_ROOT_ENDPOINT="/universal"` + `@RequestMapping` on the controller gives the full path. |
| Auth-hash failure returns error result BEFORE service call | PASS — `AuthHashSupport.hashAuthClearKey` → `if (!getSuccess()) return ProcessingResult.error(authHashResult.getLog())` precedes the service call, identical ordering to all 8 sibling endpoints. |
| Body binds `TimeRangeScanRequest`; POST only | PASS — `@PostMapping` (not GET) on both; `@RequestBody TimeRangeScanRequest` matches the contract JSON fields (verified ip-02 model). |
| Same header/param binding style as `fetchManyById` | PASS — `@RequestHeader("Request-Maker-Id")`, `@RequestHeader("Auth-Clear-Key")`, `@RequestParam("dataBaseName")`, `@RequestParam("collectionName")`, same `ProcessingResult<T>` envelope. |
| Delegates to ip-04 service methods, correct arg order | PASS — `universalService.fetchIdsByTimeRange(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, request)` and `fetchDocsByTimeRange(...)` — signatures in `Universal_Service.java` match; service gates `Permissions_Model.READ` and calls repo `(dataBaseName, collectionName, request)`. |
| No security regression / no bypass | PASS — controller contains no permission logic; gate stays inside `Universal_Service` (`hasPermittionForActionInCollection(..., Permissions_Model.READ)` → SECURITY "Access denied."). `timeField` validation stays in repo (ip-03); controller adds no new surface beyond the two POST routes. |
| Compile green | PASS — `clean compile -DskipTests` BUILD SUCCESS (reviewer-run). |
| Style / no commits | PASS — 4-space indent, file's existing (non-SECTION) comment style preserved, constants placed in the READ block after `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT` with `// new` marker matching siblings; uncommitted on `main-dev`. |

## Findings

None blocking.

## Non-blocking observations

- Missing blank line between `fetchManyById`'s closing brace and the new
  `@PostMapping` (line 92→93) — cosmetic only; the file already has inconsistent
  spacing between endpoint pairs (e.g. lines 48/49, 78/79 have no blank line either).
  Matches the file's existing convention; no change requested.
- ip-08 will add controller tests covering the auth-hash short-circuit; correctly
  deferred to that step per PLAN §10.

## Re-review required?

No — no changes requested.
