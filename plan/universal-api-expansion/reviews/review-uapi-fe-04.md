# Review — uapi-fe-04 (round 1)

- Step: uapi-fe-04 — SDK-gated: InfraPlaneGateway delegation + live e2e
- Stage: implementation
- Date: 2026-12-21 (review round 1)
- Verdict: **APPROVED**

## Evidence inspected

1. `feature-engine/feature-engine/src/main/java/io/github/dp3510/feature_engine/tools/gateways/InfraPlaneGateway.java:235-257` — new `fetchIdsByTimeRange` override; `git diff` on this file vs HEAD is purely additive (+24/−0, single hunk after `removeDocsById`). No other hunks in the file.
2. `feature-engine/.../interfaces/UniversalDocumentsGatewayInt.java:78-84` — default method signature `fetchIdsByTimeRange(JsonNode request, String dataBaseName, String collectionName)` → `ProcessingResult<JsonNode>`; the override matches EXACTLY (parameter names, types, return type, `@Override` present and compiles).
3. SDK side (read-only evidence): `sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/src/main/java/.../InfraPlaneAdapter.java:291-315` — `fetchIdsByTimeRange(JsonNode,String,String)` → `ProcessingResult<JsonNode>` exists with the standard `checkBeforeProcessing` → `validateInputArgs` → `validateRequestBody` → builder → `sendRequest` skeleton.
4. `AbstractSeriesDataLoader.scanCandidateDocumentIdsByTimeRange` (lines ~145-225) — emits `{timeField, fromInclusive, toExclusive, limit, cursor?}` and consumes `{ids, nextCursor, hasMore}` verbatim per api-and-security.md §2-§3; no field-name alignment needed (implementer claim confirmed by reading).
5. Reviewer-run verification: `cd feature-engine/feature-engine && mvn -B -ntp clean verify` → **BUILD SUCCESS, Tests run: 698, Failures: 0, Errors: 0, Skipped: 0** (2026-12-21T19:12). Compiling `adapter.fetchIdsByTimeRange(...)` against the locally installed SDK SNAPSHOT proves the new method is in the installed jar — a stale jar would fail compilation.
6. `git status --porcelain` / `git branch --show-current` → branch `main-dev`, change uncommitted; the repo carries a large pre-existing dirty state plus the concurrent in-flight uapi-fe-03 edits, none attributable to this step.
7. STATUS.md uapi-fe-04 entry (lines ~879-938): SDK `clean install` BUILD SUCCESS; live curl evidence recorded — `fetch-many-by-id` → HTTP 200 (auth + grant proven), `fetch-ids-by-time-range` → HTTP 404 with explanation that provider step ip-05 has not landed and the deployed infra-plane predates it; ready-made curl procedure recorded for re-verification.

## Acceptance criteria check

- Override follows the existing gateway pattern: `checkBeforeProcessing("fetchIdsByTimeRange")` → `validateDocumentArgs(request,"request",dataBaseName,collectionName)` → `adapter.fetchIdsByTimeRange(request, dataBaseName, collectionName)` → try/catch `ProcessingResult.error(EXCEPTION, ...)`. Verified line-by-line against siblings `fetchDocsById`/`removeDocsById` (lines 122-138, 216-233): identical structure, identical error strings pattern ("Cannot proceed." / "Wrong input args."), adapter arg order `(request, dataBaseName, collectionName)` matches the SDK signature. PASS.
- `mvn -B -ntp clean verify` green against the new SDK SNAPSHOT: PASS (698 tests, reviewer-produced).
- Live check: plan clause is "Live check (manual, evidence in STATUS.md): ... OR an equivalent curl-level verification of the endpoint ... if live infra is unavailable, record the deferral explicitly." The implementer went further than bare deferral: proved live infra reachable, proved auth+grant via an existing endpoint (HTTP 200), and proved the 404 is purely "endpoint not yet deployed" (ip-05 still IMPLEMENTING, grep confirms no mapping in `Universal_Controller.java`). This is the maximum evidence obtainable at this stage and is explicitly recorded with a re-runnable procedure. Deferral ACCEPTED — the endpoint cannot exist before provider ip-05 lands and infra-plane is redeployed; the follow-up is owned by the orchestrator per the step note.
- Touch domain: only `InfraPlaneGateway.java` touched by this step (git diff confirms single additive hunk). PASS.

## Findings

No blocking findings.

## Non-blocking observations

1. The gateway-level comment block (lines 235-239) documents the request/page contract and opaque-cursor passthrough — consistent with the file's existing lowercase `// SECTION` comment style; informative, not required.
2. Live-e2e re-verification remains an open follow-up: once ip-05 lands and infra-plane is redeployed, the recorded curl should be re-run (and ideally a loader-level `loadSeries` run for `trades`/`bookTicker`). Recommend the orchestrator track this as a verify-stage evidence item rather than folding it into a later consumer step.
3. Build caveat for future reviewers: during this review a concurrent `clean verify` collided with the in-flight uapi-fe-03 implementer's edits to `dev_tests/SeriesDataLoaderDevTest.java` (mid-edit missing helper → testCompile failure, then success on retry once the edit completed). Not a defect of this step; noted so a transient red build is not misattributed.

## Re-review

Not required — no changes requested.
