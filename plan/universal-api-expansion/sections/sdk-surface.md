# Section — SDK surface (infra-plane-integration-sdk side)

Scope owned by this section: SDK builder/adapter additions, backward-compatibility
analysis, and the SDK test plan. The server contract is fixed by
`sections/api-and-security.md` — implement against it verbatim. Evidence base:
`research/sdk-surface.md`.

Repo/module: `/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`,
buildable module `infra-plane-integration-sdk/` (no root pom), GAV
`io.github.dp-3510:infra-plane-integration-sdk:2.0.0-beta-01-SNAPSHOT`, Java 21,
Jackson 3 (`tools.jackson.databind`).

## 1. Additions (all additive, zero signature changes)

### `modules/EndPointModule.java`

Add two constants in the UNIVERSAL block (after `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT`):

```java
public static final String UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT = "/fetch-ids-by-time-range";   // new
public static final String UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT = "/fetch-docs-by-time-range"; // new
```

Must mirror the server-side constants added in infra-plane's `EndPointModule`
(api-and-security.md §1) — same path strings.

### `tools/adapters/infra_plane/request_builders/AnyDataRequestsBuilder.java`

Add two methods following the established pattern exactly (try/catch →
`ProcessingResult.error(EXCEPTION, "Exception while building http request, uri [" + uri + "]", e)`,
`buildServerUrl(ROOT + UNIVERSAL_ROOT + <constant> + "?dataBaseName=" + encode + "&collectionName=" + encode)`,
`buildJsonPostRequest(uri, body.toString())`):

```java
public ProcessingResult<HttpRequest> fetchIdsByTimeRange(
    JsonNode request, String dataBaseName, String collectionName)
public ProcessingResult<HttpRequest> fetchDocsByTimeRange(
    JsonNode request, String dataBaseName, String collectionName)
```

- POST-shaped (convention: all universal calls except replace are POST; bodies carry
  payloads — research §2, §5).
- `request` is the `TimeRangeScanRequest` JSON object
  (`{"timeField","fromInclusive","toExclusive","limit","cursor"}`); serialize via
  `request.toString()` like the other document-body methods.
- No changes to `BaseRequestsBuilder` — GET/POST/PUT coverage is sufficient.

### `tools/adapters/infra_plane/InfraPlaneAdapter.java`

Add two public methods in the ANY DATA section (after `fetchDocsById`, ~line 289),
following the established skeleton:

```java
public ProcessingResult<JsonNode> fetchIdsByTimeRange(
    JsonNode request, String dataBaseName, String collectionName)
public ProcessingResult<JsonNode> fetchDocsByTimeRange(
    JsonNode request, String dataBaseName, String collectionName)
```

Each: `checkBeforeProcessing("<name>")` → `validateInputArgs(args, "<name>")` over
`{request, dataBaseName, collectionName}` → `validateRequestBody(request, "request")`
→ `anyDataRequestsBuilder.<method>(...)` → `sendRequest(...)`. Return type stays
`ProcessingResult<JsonNode>` like every other adapter method — the page JSON
(`ids`/`documents`, `nextCursor`, `hasMore`) is parsed by the consumer; do NOT invent a
typed page DTO in the SDK (no existing adapter method returns a typed model).

Naming note: server calls them "fetch-*-by-time-range"; SDK method names
`fetchIdsByTimeRange` / `fetchDocsByTimeRange` match the existing `fetchDocsById`
pluralization convention.

## 2. Backward-compatibility analysis

- **Purely additive**: new constants, new builder methods, new adapter methods. No
  existing signature, constant, or behavior changes. Existing consumers unaffected.
- No japicmp/baseline gate exists yet for the SDK (deferred until first published
  `2.0.0-beta-01` tag — RELEASING.md per research §3); additions are BC-safe regardless.
- `-Xlint:all -Werror` is on (pom.xml:140-144) — no warnings tolerated; match existing
  style exactly (4-space indent, `// SECTION` comments, SECTION comment placement).
- Version stays `2.0.0-beta-01-SNAPSHOT`; no version bump (not a release).
- Public-repo rule: all work on `dev` branch; never `main`.

## 3. Test plan (mirror `RequestsBuilderContractTest`)

Extend `infra-plane-integration-sdk/src/test/java/.../RequestsBuilderContractTest.java`
(same package-mirrored location as existing) with cases for both new builder methods:

- Assert HTTP method `POST`, URI contains `/infra-plane/universal/fetch-ids-by-time-range`
  (resp. `fetch-docs-by-time-range`) and `?dataBaseName=<enc>&collectionName=<enc>`
  with URL-encoding verified (use names needing encoding, per existing tests).
- Assert the request body equals the serialized `JsonNode` request object.
- Assert headers `Request-Maker-Id` / `Auth-Clear-Key` present (existing helper
  patterns; `APP_AUTH_CLEAR_KEY` put as `char[]` in `SecretManagerModule` per lines
  37-41 of the test).
- Error path: builder returns `ProcessingResult.error` (never throws) when secret
  missing → `SECURITY` status propagation, per existing assertions (lines ~243-258).

No `InfraPlaneAdapter` unit test exists today and none is required — adapter methods
are thin delegations covered by the builder contract tests + `L1AppStarterTest`
presence checks (research §4). Do NOT add Mockito or new test deps.

## 4. Docs & changelog (same repo, docs gate applies)

- `CHANGELOG.md`: add entries under the Unreleased SNAPSHOT section — new
  `EndPointModule` constants, `AnyDataRequestsBuilder` methods,
  `InfraPlaneAdapter.fetchIdsByTimeRange`/`fetchDocsByTimeRange`. Update the recorded
  test count if the convention requires it (changelog records counts, e.g. "96 tests").
- `docs/api/components/InfraPlaneAdapter.md` (or the actual adapter doc page — verify
  path): document both methods, request body shape, response page fields
  (`ids`/`documents`, `nextCursor`, `hasMore`), cursor opacity, page-size ceiling 10000.
- Check `docs/api/interfaces.md` unused-contract registry for relevance.
- Document the transport boundary caveat (api-and-security.md §9): malformed request
  JSON / wrong JSON types produce HTTP 4xx/5xx BEFORE the `ProcessingResult` envelope —
  SDK consumers must tolerate HTTP-level failures in addition to `success=false`
  payloads; quoted numerics are Jackson-coerced and acceptable.
- Every touched evergreen `docs/` page needs an accurate `**Last verified:**` footer.
- Gate: `bash tools/docs/check-docs.sh` must stay green (markdownlint + link check +
  mermaid + freshness). Frozen `docs/<digit>*/` trees are exempt — do not edit them.

## 5. Verify commands (from repo AGENTS.md / research §6)

```bash
cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify
bash tools/docs/check-docs.sh
git diff --check
```

Prerequisite: core SNAPSHOT already installed locally (per orchestrator note); if the
build fails resolving `io.github.dp3510.core:core:2.0.0-beta-01-SNAPSHOT`, install core
first (`mvn -B -ntp -f <core>/core/pom.xml clean install -DskipTests`).
