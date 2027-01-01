# Review — sdk-02 (SDK contract tests for time-range scan builders)

- Step: sdk-02 — RequestsBuilderContractTest coverage for both new builder methods
- Stage: tests (review round 1)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `PLAN.md` §10 step sdk-02 (goal, touches, acceptance) and `sections/sdk-surface.md` §3
  (test plan) in `plan/universal-api-expansion/`.
- `STATUS.md` implementer note for sdk-02.
- Diff: `infra-plane-integration-sdk/src/test/java/.../request_builders/RequestsBuilderContractTest.java`
  — `git diff --numstat`: **+185 / −0**, purely additive; no existing test touched.
- Supporting source (read-only context, owned by approved sdk-01):
  `AnyDataRequestsBuilder.java` new `fetchIdsByTimeRange`/`fetchDocsByTimeRange`
  (POST via `buildJsonPostRequest`, `request.toString()` body, `encodeQueryParam` on
  db/collection, try/catch → `ProcessingResult.error(EXCEPTION,...)`);
  `EndPointModule.java:33-34` constants `/fetch-ids-by-time-range`,
  `/fetch-docs-by-time-range` under `ROOT_END_POINT="/infra-plane"` +
  `UNIVERSAL_ROOT_ENDPOINT="/universal"`; `BaseRequestsBuilder.java:58-59,86`
  sets `Request-Maker-Id`/`Auth-Clear-Key`/`Content-Type: application/json`.
- `git status`: branch `main-dev`, no commits; dirty files are the test file
  (this step), the three sdk-01 main-source files (already APPROVED), and the
  pre-existing unrelated `AGENTS.md` edit — none swept by this step.
- `git diff --check`: clean.
- Reviewer-run verification:
  `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk &&
  mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test -Dtest=RequestsBuilderContractTest`
  → **BUILD SUCCESS, Tests run: 19, Failures: 0, Errors: 0, Skipped: 0**.
  (The NPE stack trace in the log is the expected error-path output of the
  null-request / missing-secret tests, not a failure.)

## Assertion coverage vs sdk-surface.md §3 / PLAN sdk-02

Both happy-path tests (`fetchIdsByTimeRangeUsesPostWithEncodedParamsAndScanBody`,
`fetchDocsByTimeRangeUsesPostWithEncodedParamsAndScanBody`) assert:

- HTTP method `POST` — line 347/379.
- URI contains `ROOT_END_POINT + UNIVERSAL_ROOT_ENDPOINT + <endpoint constant>`
  (lines 349-353, 381-385) — i.e. `/infra-plane/universal/fetch-*-by-time-range`.
- URL-encoded params with names requiring encoding: `dataBaseName=my+db%26x%3D1`,
  `collectionName=col%3F%2F`, plus `assertFalse(uri.contains("my db"))` — lines
  354-356, 386-388.
- Serialized body equals `request.toString()`, read back from the
  `HttpRequest.bodyPublisher()` via the new `readBody` Flow.Subscriber helper —
  line 360/392.
- Headers: `Request-Maker-Id` = `mainModule.APP_NAME`,
  `Auth-Clear-Key` = `test-clear-key`, `Content-Type` = `application/json` —
  lines 357-359, 389-391 (matches `BaseRequestsBuilder` header names verbatim).

Both missing-secret tests (`...MissingClearKeyPropagatesSecurityLogStatus`) assert
`getSuccess()==false` and `LogStatus.SECURITY` — lines 396-431, mirroring the
existing `missingClearKeyPropagatesSecurityLogStatus` regression test.

Both null-request tests (`nullJsonNodeTimeRangeIds/DocsRequestReturnsErrorResultInsteadOfThrowing`)
assert error-result-not-throw on `(JsonNode) null` — lines 433-459, mirroring
`nullJsonNodeIdReturnsErrorResultInsteadOfThrowing`.

Helpers `timeRangeRequest` (builds the §2 `TimeRangeScanRequest` JSON shape:
`timeField/fromInclusive/toExclusive/limit/cursor`) and `readBody` are test-local
and appropriate. Style: 4-space indent, `// regression:` comments consistent with
the file's existing conventions; imports grouped per file convention.

## Findings

None blocking.

## Non-blocking observations

- The URI-path assertions are constant-relative (they compose `EndPointModule`
  constants), so a wrong constant *value* would not be caught here — but that is
  exactly the established pattern in this file (e.g. `replaceManyById` test at
  line 114) and the literal path strings were already verified byte-identical to
  `api-and-security.md` §1 in the sdk-01 review. Consistent; no change required.
- `readBody` uses `orElseThrow()` + `Flow.Subscriber<ByteBuffer>` — a test-only
  idiom, acceptable per the plan's "mirror existing tests / no new deps" rule.

## Re-review required?

No — no changes requested.
