# infra-plane-integration-sdk — adapter & request-builder surface (research)

Repo: `/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`
Module: `infra-plane-integration-sdk/` (pom at `infra-plane-integration-sdk/pom.xml`)
GAV: `io.github.dp-3510:infra-plane-integration-sdk:2.0.0-beta-01-SNAPSHOT` (pom.xml:7-9), Java 21, Apache-2.0.
Depends on `io.github.dp3510.core:core:2.0.0-beta-01-SNAPSHOT` and `tools.jackson.core:jackson-databind` (Jackson 3 — all `JsonNode` types are `tools.jackson.databind.JsonNode`).

## 1. Public adapter surface — `InfraPlaneAdapter`

File: `infra-plane-integration-sdk/src/main/java/io/github/dp3510/infra_plane_integration_sdk/tools/adapters/infra_plane/InfraPlaneAdapter.java` (604 lines, concrete class — no interface).

Wiring: registered by `L1AppStarter` under the `ModuleManager` additional-module key `"infra-plane-adapter"` (`main/L1AppStarter.java:102-107`); consumers fetch it via `(InfraPlaneAdapter) ModuleManager.getAdditionalModules("infra-plane-adapter")`.

Every public method: `checkBeforeProcessing("<name>")` (lines 76-125 — validates HTTP clients, `mainModule`, `infrastructureModule`, `IS_CONNECTED_TO_INFRASTRUCTURE`, and presence of `APP_AUTH_CLEAR_KEY` + `APP_ACCESS_TOKEN` secrets) → `validateInputArgs` (null checks, lines 161-183) → optional `validateRequestBody` (lines 153-159) → builder call → `sendRequest` (lines 127-151, executes through `HttpClientsFallbackHandler.executeWithFallback` + `NetworkRequestSenderModule.trySend`, then `ResponseHandler.handle`).

### ANY DATA (universal CRUD) — all take `(JsonNode bodyOrId, String dataBaseName, String collectionName)`

| Method | Line | Builder call | HTTP | Endpoint path |
|---|---|---|---|---|
| `existDocById(id,db,col)` | 187 | `anyDataRequestsBuilder.checkExistanceById` | POST | `/infra-plane/universal/exist-by-id?dataBaseName=&collectionName=` |
| `existDocsById(ids,db,col)` | 213 | `checkExistanceManyById` | POST | `…/exist-many-by-id?…` |
| `fetchDocById(id,db,col)` | 239 | `fetchById` | POST (id in body) | `…/fetch-by-id?…` |
| `fetchDocsById(ids,db,col)` | 265 | `fetchManyById` | POST | `…/fetch-many-by-id?…` |
| `placeDoc(document,db,col)` | 291 | `place` | POST | `…/place?…` |
| `placeDocs(documents,db,col)` | 317 | `placeMany` | POST | `…/place-many?…` |
| `replaceDocById(document,db,col)` | 343 | `replaceById` | PUT | `…/replace-by-id?…` |
| `replaceDocsById(documents,db,col)` | 369 | `replaceManyById` | PUT | `…/replace-many-by-id?…` |
| `removeDocById(id,db,col)` | 395 | `removeById` | POST (id in body) | `…/remove-by-id?…` |
| `removeDocsById(ids,db,col)` | 421 | `removeManyById` | POST | `…/remove-many-by-id?…` |

Note: even fetch/exist/remove are POST (id(s) travel in the JSON body); only `replace*` uses PUT. There is no query/filter API — by-id only.

### OWNED ENTITIES

| Method | Line | Endpoint |
|---|---|---|
| `fetchOwnedConfigById(String id)` | 449 | GET `/infra-plane/configs/fetch-owned-by-id?id=` |
| `fetchOwnedConfigById()` | 467 | same, id = `infrastructureModule.REMOTE_CONFIG_NAME`; gates on `HAS_REMOTE_CONFIG` |
| `fetchOwnedReportById(String id)` | 480 | GET `/infra-plane/service-reports/fetch-owned-by-id?id=` |
| `fetchOwnedReportById()` | 498 | same, id = `REMOTE_SERVICE_REPORT_NAME`; gates on `HAS_REMOTE_SERVICE_REPORT` |
| `replaceOwnedReportContentById(String id, JsonNode content)` | 512 | PUT `/infra-plane/service-reports/replace-content-by-id?id=` |
| `replaceOwnedReportContentById(JsonNode content)` | 536 | same, id = `REMOTE_SERVICE_REPORT_NAME` |

### ADDITIONAL

- `approveAccessToEndPoint(String tokenId, String tokenOwner, String endPoint)` — line 563. GET `/infra-plane/tokens/approve-access-to-end-point?endPoint=` with headers `Token-Owner` + `Id`. Returns `ProcessingResult<Boolean>` (only non-JsonNode return).

Endpoint constants: `modules/EndPointModule.java` (lines 6-41). Roots: `/infra-plane`, `/configs`, `/tokens`, `/service-reports`, `/universal`. The `// new` comments mark the `-many` variants added on the 1.5.x→2.0 line.

## 2. Request-builder layer — `tools/adapters/infra_plane/request_builders/`

- `BaseRequestsBuilder.java` — abstract base; holds `MainModule`, `InfrastructureModule`, `LxSecretStoreInt` (lines 19-32). Shared tools:
  - `buildServerUrl(endPoint)` (35): `infrastructureModule.INFRASTRUCTURE_SERVER_ADDR + endPoint`.
  - `encodeQueryParam(value)` (41): `URLEncoder.encode(..., UTF_8)` — mandatory for every query param.
  - `newRequestBuilder(uri)` (47): injects headers `Request-Maker-Id: mainModule.APP_NAME` and `Auth-Clear-Key: <APP_AUTH_CLEAR_KEY secret>`; secret fetched as `char[]` then `new String(...)`. Failure → `SECURITY` status.
  - `buildRequest(uri, builder, method, body, headerNames, headerValues)` (68): supports GET/POST/PUT only (line 90-97 — **no DELETE support**; a true DELETE endpoint would need this method extended); adds `Content-Type: application/json` for POST/PUT; extra headers passed as parallel arrays.
  - Convenience wrappers `buildGetRequest` / `buildJsonPostRequest` / `buildJsonPutRequest` (106-148).
- `AnyDataRequestsBuilder.java` — 10 methods (listed above). Pattern per method: `String uri=null; try { uri = buildServerUrl(ROOT + UNIVERSAL_ROOT + <endpoint> + "?dataBaseName="+encode+"&collectionName="+encode); return buildJson<Post|Put>Request(uri, jsonBody); } catch(Exception e){ return ProcessingResult.error(EXCEPTION, ...) }`. Single-arg bodies serialize via `id.asString()`; array/document bodies via `.toString()`.
- `OwnedEntitesRequestsBuilder.java` (note the typo `Entites` — established name) — owned config/report calls, each re-checks `HAS_REMOTE_CONFIG`/`HAS_REMOTE_SERVICE_REPORT` and null id → `WARNING` error.
- `AdditionlRequestsBuilder.java` (typo `Additionl` also established) — `approveAccessToEndPoint`, demonstrates the extra-headers path via `buildRequest(..., headerNames, headerValues)`.
- `RequestBodyValidator.java` — rejects null, `isNull`/`isMissingNode`, empty containers, empty strings → `WARNING`.

**Convention for adding a new endpoint call:** add constant to `EndPointModule`, add a builder method on the right subclass (or a new subclass of `BaseRequestsBuilder`) using `buildServerUrl` + `encodeQueryParam` + `buildJson*Request`, all inside try/catch returning `ProcessingResult<HttpRequest>`; then a public adapter method doing `checkBeforeProcessing` → `validateInputArgs` → `validateRequestBody` → `sendRequest`. GET/POST/PUT only today.

**Secret-handling caveat:** `BaseRequestsBuilder.newRequestBuilder:59` converts the `char[]` secret to `String` for the header — pre-existing violation of the "char[]-only" invariant, worth noting if hardening is in scope.

## 3. Versioning / BC constraints

- Version `2.0.0-beta-01-SNAPSHOT`, coordinated in lockstep with core `2.0.0-beta-01-SNAPSHOT` (RELEASING.md:67-80).
- **No japicmp/baseline gate yet** — explicitly deferred until the first published `2.0.0-beta-01` tag (RELEASING.md:90-93: "core runs a japicmp baseline check… The SDK defers the equivalent japicmp gate").
- BC conventions from CHANGELOG.md: additive API additions preferred (e.g. `processingWithResult()` added while `processing()` delegates, 1.5.1 notes); renames/moves are documented as consumer-visible breaks in `docs/MIGRATION_MAP.md`; the 2.0.0 line already carries acknowledged breaks (new GAV, Jackson 3 in public signatures, `tools.infra_plane.*` → `tools.adapters.infra_plane.*` package move).
- Release: manual maintainer process, `RELEASING.md`; `-Prelease` profile (sources/javadoc/GPG, pom.xml:238-291), Central Portal plugin inert, CycloneDX SBOM always on. CHANGELOG kept in Keep-a-Changelog style with Unreleased SNAPSHOT section.
- Surefire excludes `@Tag("slow","concurrency","integration")` by default; profiles `slow-tests`, `concurrency-tests`, `integration-tests`, `all-tests` re-include them (pom.xml:52, 297-323).

## 4. Test conventions

- JUnit 5, package-mirrored under `infra-plane-integration-sdk/src/test/java/io/github/dp3510/infra_plane_integration_sdk/…` (13 classes moved into mirrored packages per changelog; ~20 test files exist).
- No live HTTP: request-builder tests are pure request-shape contract tests. `RequestsBuilderContractTest.java` constructs `AnyDataRequestsBuilder`/`AdditionlRequestsBuilder`/`OwnedEntitesRequestsBuilder` directly with `new MainModule()`, a hand-built `InfrastructureModule` (see constructor shape lines 21-35), and `new SecretManagerModule()` with `APP_AUTH_CLEAR_KEY` put as `char[]` (lines 37-41); asserts method (`PUT`/`POST`), URI substring, URL-encoding, header order, and that failures return `ProcessingResult.error` (never throw) with propagated `LogStatus` (e.g. `SECURITY` for missing key, line 243-258).
- `RequestBodyValidatorTest`, `ResponseHandlerTest`, `HttpClientsFallbackHandlerTest`, `DocumentsRecoverTest` cover the rest of the pipeline. `ModuleManager.resetForTests()` used for global-state isolation. No `InfraPlaneAdapter` unit test exists (adapter needs registered `ModuleManager` state; covered indirectly via `L1AppStarterTest`).
- Baseline test count: changelog records 96 tests (line 43); current tree has 20 test classes.

## 5. Consumer usage (the three QREnet apps)

Adapter always resolved via `ModuleManager.getAdditionalModules("infra-plane-adapter")`.

- **feature-engine** — `tools/gateways/InfraPlaneGateway.java` wraps ALL any-data + owned methods: `existDocsById` (95), `fetchDocById` (114), `fetchDocsById` (133), `placeDocs` (152), `replaceDocById` (171), `replaceDocsById` (190), `removeDocById` (209), `removeDocsById` (228), `fetchOwnedConfigById` both overloads (242, 259), `fetchOwnedReportById` both (272, 289), `replaceOwnedReportContentById(content)` (306). Plus `processing/startup/ModuleManagerStartupProbe.java:79` presence-check.
- **market-data-collector** — `placeDocs` (DataHandler:623,736; StreamingClusterWriteSupport:235; DocumentWriteSupport:107), `fetchDocsById` (DataHandler:1036), `existDocsById` (ProcessingValidator:275), `replaceDocsById` (DocumentWriteSupport:168), `fetchOwnedConfigById` both overloads (RemoteConfigurationsSetter:140,164), `fetchOwnedReportById` + `replaceOwnedReportContentById` (RemoteReportSetter:183,253; DateHandler:228).
- **quant-research-engine** — heaviest user, ~15 repositories under `simulations/storage/repositories/` each doing `(InfraPlaneAdapter) ModuleManager.getAdditionalModules("infra-plane-adapter")`: `fetchDocById` everywhere, `placeDoc`, `replaceDocById`, `removeDocById` (ModelSearchRuns/ModelTrainingRuns/Checkpoints/Workspace/etc.), `existDocById` (InfraPlaneDocumentExistenceChecker:67), `fetchDocsById` (ChunkedFetchSupport:153, ArtifactsRepository, loaders), `placeDocs`/`replaceDocsById`/`existDocsById` for bulk artifact writes (async writer), `fetchOwnedConfigById` both (RemoteConfigurationsSetter:74,100), `fetchOwnedReportById`/`replaceOwnedReportContentById` (OwnRemoteReportRepository:47,175).
- `approveAccessToEndPoint` — **no app call sites found**; only SDK docs/examples.

## 6. Build / verify

```bash
# prerequisite: core SNAPSHOT installed
mvn -B -ntp -f <core>/core/pom.xml clean install -DskipTests
# SDK
mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify
# docs gate + whitespace
bash tools/docs/check-docs.sh
git diff --check
```

(RELEASING.md:97-113.) Compiler runs `-Xlint:all -Werror` (pom.xml:140-144) — warnings fail the build. JaCoCo report-only. No root pom; the `infra-plane-integration-sdk/` subdir is the module.

## Key takeaways for universal-api-expansion planning

- Adding endpoints is purely additive and BC-safe: new `EndPointModule` constant + builder method + adapter method; no signature changes needed.
- True `DELETE` or query-param-free bodies are unsupported by `BaseRequestsBuilder.buildRequest` today (GET/POST/PUT only) — extending it is additive but touches shared code.
- Any new "fetch by filter / list" capability must be POST-shaped (body payload) to fit existing conventions and the non-idempotent retry gate (single-attempt POST unless `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS=true`, CHANGELOG 2.0.0 notes).
- Tests to mirror: `RequestsBuilderContractTest` style (direct builder construction, assert method/URI/headers/encoding, error-not-throw); update test-count claims in CHANGELOG.
- Docs gate (`tools/docs/check-docs.sh`) must stay green; evergreen docs need `Last verified` footers; record API additions in `docs/api/components/InfraPlaneAdapter.md`, `docs/api/interfaces.md` unused-contract registry if relevant, and CHANGELOG Unreleased.
