# Review — sdk-01 (SDK endpoint constants, builder methods, adapter methods)

- Step: sdk-01 — stage: implementation — review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected (produced by this reviewer)

Repo: `/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`
(branch `main-dev`, uncommitted changes; `git status`, `git diff`, `git diff --check`).

- `git diff --check` → clean (no whitespace errors).
- `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean compile -DskipTests`
  → BUILD SUCCESS, 24 source files, Java 21, `-Xlint:all -Werror` clean
  (forced clean recompile, not incremental).
- `git diff` of the three touched files + full reads of
  `AnyDataRequestsBuilder.java`, `InfraPlaneAdapter.java`, `EndPointModule.java`,
  and `BaseRequestsBuilder.java` (helpers `buildServerUrl`, `encodeQueryParam`,
  `buildJsonPostRequest` exist at lines 35/41/120).
- Contract sources: `PLAN.md` step sdk-01, `sections/sdk-surface.md` §1–§2,
  `sections/api-and-security.md` §1.

## Findings

None blocking. All acceptance criteria verified:

1. **Endpoint constants** — `EndPointModule.java:33-34` adds
   `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT = "/fetch-ids-by-time-range"` and
   `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT = "/fetch-docs-by-time-range"`,
   byte-identical to api-and-security.md §1 table and placed after
   `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT` exactly as sdk-surface.md §1 prescribes
   (including the file's `// new` annotation convention).
2. **Builder methods** — `AnyDataRequestsBuilder.java:122-166`: both methods POST
   via `buildJsonPostRequest(uri, request.toString())`; URI =
   `ROOT_END_POINT + UNIVERSAL_ROOT_ENDPOINT + <constant> +
   "?dataBaseName=" + encodeQueryParam(dataBaseName) +
   "&collectionName=" + encodeQueryParam(collectionName)` — identical construction
   to siblings (`fetchManyById` :99-120, `place` :168-189). try/catch →
   `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building http
   request, uri [" + uri + "]", e)` — errors never throw.
3. **Adapter methods** — `InfraPlaneAdapter.java:291-341`: signatures
   `fetchIdsByTimeRange(JsonNode, String, String)` /
   `fetchDocsByTimeRange(JsonNode, String, String)` returning
   `ProcessingResult<JsonNode>`; skeleton matches siblings verbatim:
   `checkBeforeProcessing("<name>")` → `validateInputArgs(args[3], "<name>")` →
   `validateRequestBody(request, "request")` → builder → `sendRequest`. Placed in
   the ANY DATA section immediately after `fetchDocsById` (:265-289) as planned.
4. **BC** — purely additive: `git diff` shows only `+` lines in the three files;
   no existing signature, constant, or behavior touched. Public Apache-2.0 repo —
   safe.
5. **Style** — 4-space indent, parameters one-per-line, `// SECTION`-style lower
   comments (`// input args validation`, `// processing`), no Java idioms outside
   the established file conventions; mirrors sibling code character-for-character
   in structure.
6. **Branch/workflow** — on `main-dev`, no commits made.

## Non-blocking observations

- `AGENTS.md` is also modified in the working tree (dev-branch rule wording:
  `dev` → `main-dev`). Confirmed unrelated to this step — pre-existing dirty
  state, left untouched by the implementer as reported. Must NOT be swept into
  the sdk-01 commit at publication time.
- The new constants sit under the file's pre-existing `// GET` section comment,
  though the endpoints are POST. This is the established (if loose) grouping of
  the file — all universal fetch/place/remove constants are organized by
  read/write/delete semantics, not HTTP verb — and matches the plan's mandated
  placement. No action.
- Server-side constants (ip-05) not yet landed; SDK strings were verified against
  the contract-fixed paths in api-and-security.md §1, which ip-05 must mirror.

## Follow-up

No re-review required for sdk-01. sdk-02 (contract tests) and sdk-03 (changelog/
docs) remain pending per plan.
