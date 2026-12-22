# API surface + security coverage audit — infra-plane

**Mandate:** enumerate every REST endpoint, map the security model, find gaps
(missing checks, inconsistent enforcement, wrong granularity, missing input
validation, injection risks), identify API improvement opportunities
consistent with the universal REST design, and verify the integration SDK's
consumed surface against what infra-plane exposes.

**Scope:** target repo `/home/main/Projects/Repositories/own/apps/infra-plane`
(read-only except this artifact); read-only roots `sdks/core` (not needed beyond
confirming `NetworkModule`/`Parse` references), `sdks/infra-plane-integration-sdk`,
`apps/quant-research-engine`. All `path:line` references are relative to the
repo roots named. Facts vs inference are separated; unknowns are marked.

---

## 1. Mandate and scope

Single research artifact for initiative `infra-audit-hardening`. No code was
modified; no secrets/.env/vault files were read.

## 2. Confirmed facts

### 2.1 Endpoint inventory (47 mapped endpoints, 6 controllers — matches `docs/api/interfaces/endpoints.md`)

All paths are relative to `EndPointModule.ROOT_END_POINT = "/infra-plane"`
(`infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java:9`).
A grep for `@RestController|@Controller|@*Mapping` across `src/main/java`
returns exactly the six controller files below — no other HTTP surface exists
(no Spring Security, no filters, no interceptors, no `@ControllerAdvice`;
pom.xml has only `spring-boot-starter-web` + `mongodb-driver-sync`,
`infra-plane/pom.xml:99-104`).

#### Base_Controller — `GET /infra-plane/status` (1 endpoint)

| Method | Path | Auth | Permission check |
|--------|------|------|------------------|
| GET | `/infra-plane/status` | none | none — returns plain `String` (core version, app name, port) via `Base_Service.status()` (`controllers/Base_Controller.java:17-20`, `services/Base_Service.java:9-16`) |

#### Services_Controller — `/infra-plane/services` (5 endpoints)

| Method | Path | Auth | Permission check (in `Services_Service`) |
|--------|------|------|------------------------------------------|
| GET | `/exist-by-id?id=` | headers | READ on `SERVICES_COLLECTION_NAME` (`Services_Service.java:34`) |
| GET | `/fetch-by-id?id=` | headers | READ on services collection (`Services_Service.java:50`) |
| POST | `/place` (body `Service_Model`) | headers | WRITE on services collection (`Services_Service.java:67`) |
| PUT | `/replace-by-id` (body `Service_Model`) | headers | WRITE on services collection (`Services_Service.java:83`) |
| DELETE | `/remove-by-id?id=` | headers | DELETE on services collection (`Services_Service.java:100`) |

#### Configs_Controller — `/infra-plane/configs` (7 endpoints)

| Method | Path | Auth | Permission check (in `Configs_Service`) |
|--------|------|------|------------------------------------------|
| GET | `/exist-by-id?id=` | headers | READ on `CONFIGS_COLLECTION_NAME` (`Configs_Service.java:37`) |
| GET | `/fetch-by-id?id=` | headers | READ on configs collection (`Configs_Service.java:53`) |
| POST | `/place` (body `Config_Model`) | headers | WRITE on configs collection (`Configs_Service.java:70`) |
| PUT | `/replace-by-id` (body `Config_Model`) | headers | WRITE on configs collection (`Configs_Service.java:86`) |
| DELETE | `/remove-by-id?id=` | headers | DELETE on configs collection (`Configs_Service.java:103`) |
| GET | `/fetch-owned-by-id?id=` | headers | `hasAccessForConfig` — authorized + bidirectional ownership + config `isActive` (`Configs_Service.java:120`, `SecurityController.java:190-206`) |
| GET | `/fetch-owned-list` | headers | `isServiceAuthorized` + per-item ownership/`isActive` filter (`Configs_Service.java:135-148`) |

#### ServiceReports_Controller — `/infra-plane/service-reports` (8 endpoints)

| Method | Path | Auth | Permission check (in `ServiceReports_Service`) |
|--------|------|------|------------------------------------------------|
| GET | `/exist-by-id?id=` | headers | READ on `SERVICES_REPORTS_COLLECTION_NAME` (`ServiceReports_Service.java:39`) |
| GET | `/fetch-by-id?id=` | headers | READ on service-reports collection (`ServiceReports_Service.java:55`) |
| POST | `/place` (body `ServiceReport_Model`) | headers | WRITE on service-reports collection (`ServiceReports_Service.java:73`) |
| PUT | `/replace-by-id` (body `ServiceReport_Model`) | headers | WRITE on service-reports collection (`ServiceReports_Service.java:88`) |
| DELETE | `/remove-by-id?id=` | headers | DELETE on service-reports collection (`ServiceReports_Service.java:105`) |
| GET | `/fetch-owned-by-id?id=` | headers | `hasAccessForServiceReport` READ (`ServiceReports_Service.java:122`) |
| GET | `/fetch-owned-list` | headers | `isServiceAuthorized` + per-item filter — **always returns error payload (bug, §3.4)** (`ServiceReports_Service.java:132-156`) |
| PUT | `/replace-content-by-id?id=` (body `Map<String,Object>`) | headers | `hasAccessForServiceReport` WRITE (`ServiceReports_Service.java:165`) |

#### Tokens_Controller — `/infra-plane/tokens` (6 endpoints)

| Method | Path | Auth | Permission check (in `Tokens_Service`) |
|--------|------|------|------------------------------------------|
| GET | `/exist-by-id` | headers + **`id` in header** | READ on `TOKENS_COLLECTION_NAME` (`Tokens_Service.java:34`) |
| GET | `/fetch-by-id` | headers + **`id` in header** | READ on tokens collection (`Tokens_Service.java:50`) |
| POST | `/place` (body `Token_Model`) | headers | WRITE on tokens collection (`Tokens_Service.java:67`) |
| PUT | `/replace-by-id` (body `Token_Model`) | headers | WRITE on tokens collection (`Tokens_Service.java:83`) |
| DELETE | `/remove-by-id` | headers + **`id` in header** | DELETE on tokens collection (`Tokens_Service.java:100`) |
| GET | `/approve-access-to-end-point?endPoint=` | headers + `Token-Owner` + `Id` headers (`Id` is SHA-256-hashed server-side, `Tokens_Controller.java:112-116`) | `isAuthorizedTokenUsage` (`Tokens_Service.java:119`, `SecurityController.java:234-270`) |

#### Universal_Controller — `/infra-plane/universal` (20 endpoints)

Class comment `// TEMPORALLY NO SECURE LAYERS`
(`controllers/Universal_Controller.java:37`) is stale — every method does route
through `SecurityController` in `Universal_Service` (§2.3). All take headers
`Request-Maker-Id` + `Auth-Clear-Key`, query params `dataBaseName` +
`collectionName`, and (except the binary/no-body variants) a JSON body.

| Method | Path | Body | Required permission (`Universal_Service`) |
|--------|------|------|--------------------------------------------|
| POST | `/exist-by-id` | `String` id | READ (`Universal_Service.java:43`) |
| POST | `/exist-many-by-id` | `List<String>` | READ (`:60`) |
| POST | `/fetch-by-id` | `String` id | READ (`:78`) |
| POST | `/fetch-many-by-id` | `List<String>` | READ (`:96`) |
| POST | `/fetch-ids-by-time-range` | `TimeRangeScanRequest` | READ (`:114`) |
| POST | `/fetch-docs-by-time-range` | `TimeRangeScanRequest` | READ (`:132`) |
| POST | `/place` | `Document` (needs `_id`) | WRITE (`:151`) |
| POST | `/place-many` | `List<Document>` | WRITE (`:169`) |
| PUT | `/replace-by-id` | `Document` (needs `_id`) | WRITE (`:188`) |
| PUT | `/replace-many-by-id` | `List<Document>` | WRITE (`:206`) |
| POST | `/upsert-by-id` | `Document` (needs `_id`) | WRITE (`:228`) |
| POST | `/increment-field` | `IncrementFieldRequest` | WRITE (`:249`) |
| POST | `/create-collection` | optional `CreateCollectionRequest{indexes}` | `hasPermittionToCreateCollection` — service auth + `INFRA_PLANE_ADMIN_DATABASES` env allowlist, **no `Permissions_Model`** (`:410`, `SecurityController.java:37-82`) |
| POST | `/remove-by-id` | `String` id | DELETE (`:269`) |
| POST | `/remove-many-by-id` | `List<String>` | DELETE (`:287`) |
| POST | `/place-binary` | raw `application/octet-stream` stream + query `id`, `contentType?`, `sha256?`, `metadata?`, `overwrite` | WRITE (`:314`) |
| GET | `/fetch-binary` | — | READ (`:332`) — the one GET; non-2xx JSON error contract via `binaryErrorResponse` (`Universal_Controller.java:398-414`) |
| POST | `/fetch-binary-metadata` | — (query `id`) | READ (`:350`) |
| POST | `/exist-binary-by-id` | — (query `id`) | READ (`:368`) |
| POST | `/remove-binary` | — (query `id`) | DELETE (`:386`) |

### 2.2 Security model

**Authentication.** Every secured endpoint requires two headers:
`Request-Maker-Id` (service id) and `Auth-Clear-Key` (cleartext credential).
Each controller hashes the clear key once via
`AuthHashSupport.hashAuthClearKey` → core `Parse.toSha256`, lowercase hex
(`tools/AuthHashSupport.java:18-34`), and passes only the `authHashKey` into
the service layer. `SecurityController.isServiceAuthorized`
(`security/SecurityController.java:149-177`) then:

1. rejects null `authHashKey`;
2. resolves the service via `QuickEntitiesAccess.fetchService(id)`
   (`tools/QuickEntitiesAccess.java:34-50` — `SavedServices` bounded cache →
   `Services_RepositoryInt.fetchById` → MongoDB);
3. requires `service.isActive`;
4. requires non-empty stored `authHashKey`;
5. compares hashes via `AuthHashSupport.compareAuthHashes` —
   `MessageDigest.isEqual` constant-time compare
   (`AuthHashSupport.java:55-79`, called at `SecurityController.java:170`).

**Authorization layers** (all static, service-layer only — no transport layer):

- `hasPermittionForActionInCollection(id, hash, db, collection, Permissions_Model)`
  → `isServiceAuthorized` + `ValidateAction.serviceToCollection`
  (`SecurityController.java:179-188`, `security/ValidateAction.java:17-73`).
  `serviceToCollection` walks `service.dataBases[].collections[]` for exact
  `dataBaseName`/`collectionName` match and checks `permissions.contains(req)`.
  `Permissions_Model` = `{READ, WRITE, DELETE}` only.
- `hasAccessForConfig` / `hasAccessForServiceReport` — authorized +
  **bidirectional ownership** (`service.owned* ∋ id` AND `target.owners ∋
  serviceId`, `SecurityController.java:84-147`) + target `isActive`; the
  report variant additionally requires the per-report `Report_Model`
  permission grant via `ValidateAction.serviceToServiceReport`
  (`ValidateAction.java:75-103`).
- `hasPermittionToCreateCollection` — `isServiceAuthorized` +
  `INFRA_PLANE_ADMIN_DATABASES` env allowlist read **per call** through
  `ModuleManager.getEnvironment()`; entries `*`, `dbName`, or
  `dbName.collectionName`; unset/empty/unmatched denies (fail-closed)
  (`SecurityController.java:35-82`).
- `isAuthorizedTokenUsage` — `isServiceAuthorized(requestMakerId)` +
  `approveTokenOwnerShip(tokenOwnerId, tokenId)` + token `isActive` +
  `token.allowedServices[requestMakerId].allowedEndPoints ∋ requestedEndPoint`
  (`SecurityController.java:234-270`). Consumed **only** by
  `Tokens_Service.approveAccessToEndPoint` — it is an approval oracle; no
  data endpoint requires a token.

**"Security tools" that exist:** the `SecurityController`/`ValidateAction`
static guard facade; `AuthHashSupport` (SHA-256 + constant-time compare);
`QuickEntitiesAccess` + bounded `Saved*` caches
(`tools/saved_entities/SavedServices.java` — synchronized, TTL
`SAVED_ENTITIES_IDLE_TTL_MS` default 600000 ms, size cap
`SAVED_ENTITIES_MAX_SIZE` default 10000, `-1` = unlimited;
`modules/InfraPlanePerformanceModule.java:42-46,55-69`); env allowlist for
collection creation; request validation inside `Universal_RepositoryImpl`
(field-path regex `TIME_FIELD_PATTERN` `^[A-Za-z_][A-Za-z0-9_.]*$` at
`Universal_RepositoryImpl.java:82`, applied to `timeField` `:715-721` and
`incrementField.field` `:474-481`; page-size ceiling 10000 `:81,735`;
binary upload cap `INFRA_PLANE_BINARY_MAX_BYTES` default 512 MiB
`InfraPlanePerformanceModule.java:62`, enforced pre- and mid-stream
`Universal_RepositoryImpl.java:905-942`).

**Tools that do NOT exist:** Spring Security dependency, servlet filters,
interceptors, `@ControllerAdvice`/`@ExceptionHandler`, rate limiting,
request-size limits, security headers, TLS enforcement at app layer
(`SpringBootApplicationRunner.DEFAULT_PROPERTIES` sets only graceful
shutdown, `modules/SpringBootApplicationRunner.java:19-22`; TLS comes from
core `NetworkModule.SSL_ENABLED` per docs — not verified in core).

### 2.3 Permission enforcement coverage

Every endpoint except `GET /infra-plane/status` performs at least
`isServiceAuthorized` before touching a repository. All `Universal_Service`
methods route through `hasPermittionForActionInCollection` against the
**caller-supplied** `dataBaseName`/`collectionName` params; `createCollection`
routes through the env allowlist instead (justified in code comments,
`Universal_Service.java:396-401`). Fixed-collection services hardcode
`MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` + their collection static per
call (statics read at call time → `$ rb-modules` reload honored).

### 2.4 Input validation and injection surface

- Mongo access is always `eq`/`in`/`gte`/`lt`/`gt`/`and`/`or` driver filters —
  no string-concatenated queries anywhere; **no NoSQL injection vector found**
  in query construction.
- `dataBaseName`/`collectionName` request params reach
  `MongoCollectionFactory.getCollection` → `client.getDatabase(db)
  .getCollection(name)` (`setters/MongoDBSetter.java:272-293`). Validation is
  null-check only (`MongoDBSetter.java:277-278`); **no charset/length
  validation**. Mongo itself rejects illegal names server-side (→ EXCEPTION
  result), so this is robustness, not injection. However
  `collectionExistenceCheck` (`MongoDBSetter.java:253-270`) runs
  `listDatabaseNames()` + `listCollectionNames()` **on every universal
  call** — O(#dbs + #collections) metadata round-trips per request (perf
  note, not a vuln).
- `_id` values are used only inside `eq("_id", ...)` — safe.
- `timeField`/`field` paths are regex-gated against operator injection
  (`$`, `..`, leading/trailing `.` rejected, `_id` rejected for
  `incrementField`; `_id` also rejected for `timeField` because sort key
  must differ — `Universal_RepositoryImpl.java:474-481,715-721`).
- `IncrementFieldRequest.delta` restricted to integral types
  (`Universal_RepositoryImpl.java:489-493`); negative deltas allowed
  (decrement — semantic, not a bug).
- `CreateCollectionRequest.indexes[].keys` Document passed verbatim to
  `IndexModel` (`Universal_RepositoryImpl.java:586-621`); shape-validated,
  contents delegated to server-side `createIndexes` validation.
- Document bodies (`place`, `replace*`, `upsert`) validated only for
  non-empty + string `_id` (`Universal_RepositoryImpl.java:282-287,350-354,
  429-434`); no schema/size validation beyond container limits.
- `place-binary` `metadata` JSON parsed via `Document.parse`
  (`Universal_RepositoryImpl.java:1111-1115`); server-owned keys overwrite
  caller keys (`:1117-1124`) — good.
- `UniversalScanCursor.decode` is used for `cursor` — not inspected in
  depth (model file `models/universal/UniversalScanCursor.java`; treated as
  opaque token, decode failures → error result).

### 2.5 SDK ↔ server surface match

SDK `EndPointModule`
(`sdks/infra-plane-integration-sdk/.../modules/EndPointModule.java`) mirrors
the server constants **verbatim** for every endpoint the SDK calls; all
constructed URIs match server `@RequestMapping` paths (verified per-builder
in `request_builders/*.java`). `BaseRequestsBuilder.newRequestBuilder`
(`request_builders/BaseRequestsBuilder.java:47-66`) sends the same
`Request-Maker-Id` + `Auth-Clear-Key` headers; `APP_AUTH_CLEAR_KEY` is held
in `char[]` in the secret store but converted `new String(...)` into the
header (`:59`) — cleartext credential on the wire; transport secrecy depends
entirely on TLS being enabled in core `NetworkModule` (not verified here).

SDK adapter public surface (`InfraPlaneAdapter.java`): all 20 universal
endpoints, `configs/fetch-owned-by-id`,
`service-reports/fetch-owned-by-id`,
`service-reports/replace-content-by-id`,
`tokens/approve-access-to-end-point`. **Not called by the SDK:**
`/infra-plane/status`; all five `/services/*`; configs
`exist-by-id`/`fetch-by-id`/`place`/`replace-by-id`/`remove-by-id`/
`fetch-owned-list`; service-reports `exist-by-id`/`fetch-by-id`/`place`/
`replace-by-id`/`remove-by-id`/`fetch-owned-list`; tokens
`exist-by-id`/`fetch-by-id`/`place`/`replace-by-id`/`remove-by-id`.
(Management of services/configs/tokens/reports is therefore done by other
means — direct REST or DB tooling; **unknown** which.)

QRE (`apps/quant-research-engine`, read-only) consumes via
`InfraPlaneAdapter`: `existDocById(s)`, `fetchDocById`, `fetchDocsById`,
`fetchDocsByTimeRange`, `fetchOwnedConfigById`, `fetchOwnedReportById`,
`placeDoc(s)`, `replaceDocById`, `replaceDocsById`, `removeDocById`,
`replaceOwnedReportContentById` (grep over `quant-research-engine/src/main`).
QRE main sources show **no calls** to `upsertDocById`, `incrementDocField`,
`createCollection`, the five binary methods, `fetchIdsByTimeRange`, or
`approveAccessToEndPoint` (grep-verified; inference: those server endpoints
currently have no known in-repo consumer — the repo's own design notes cite
"QRE's IdCountersRepository" as the intended `increment-field` consumer,
`Universal_RepositoryImpl.java:413-417`, so usage may be planned or via a
different call path — **unresolved**).

## 3. Gaps, bugs, and risks (ranked)

### 3.1 HIGH — Privilege escalation through management-collection writes

`place`/`replace-by-id`/`remove-by-id` on `/services`, `/configs`,
`/service-reports`, `/tokens` are gated **only** by collection-level
`WRITE`/`DELETE` on the fixed infra collections — there is no per-document
ownership or admin check. Concretely, any service granted `WRITE` on the
services collection can (`Services_Service.java:61-91` →
`Services_RepositoryImpl.java:157-329`):

- `place` a brand-new `Service_Model` with arbitrary `dataBaseList`
  grants, `isActive=true`, and a self-chosen `authHashKey` (the stored value
  is just unsalted SHA-256 of a clear key the attacker picks) → mint a
  fully privileged service;
- `replace-by-id` **any other service's** document → rewrite its grants,
  `isActive`, or `authHashKey` → account takeover / lockout;
- same pattern lets `WRITE` on configs set arbitrary `owners` lists
  (`Configs_RepositoryImpl.java:113,149`) and `WRITE` on tokens mint tokens
  with arbitrary `allowedServices`/`allowedEndPoints`
  (`Tokens_RepositoryImpl.java:127-190`).

Whether any deployment actually grants `WRITE` on these collections to
non-admin services is config-dependent (**unknown** — service documents live
in Mongo, not in repo). The API itself provides no mitigation: there is no
"admin" permission tier and no self-protection (a service can even rewrite
its own grants). This is the single largest security gap.

### 3.2 HIGH — Credential transport and token-model weaknesses

- `Auth-Clear-Key` is sent **cleartext** in a header on every call
  (`BaseRequestsBuilder.java:56-59`); secrecy relies entirely on TLS being
  enabled via core `NetworkModule.SSL_ENABLED` — no app-layer enforcement or
  warning was found. Server stores only unsalted SHA-256 of the clear key
  (`Service_Model.authHashKey`, `models/service/Service_Model.java:15-16`);
  if the hash leaks it is offline-brute-forceable.
- `GET /services/fetch-by-id` returns the full `Service_Model` **including
  `authHashKey`** to any service with `READ` on the services collection
  (`Services_RepositoryImpl.java:80`). `@Sensitive` annotation exists on the
  field (`Service_Model.java:15`) but nothing strips it from the REST
  response — hash disclosure to peer services.
- `isAuthorizedTokenUsage` never authenticates `tokenOwnerId` — only the
  request maker is verified (`SecurityController.java:241-242`;
  `approveTokenOwnerShip(tokenOwnerId, tokenId)` checks the *claimed* owner's
  document lists the token). Documented quirk
  (`docs/service/security-model.md:130-134`) but still a real gap: any
  active service can probe/approve token usage for arbitrary
  `(tokenOwnerId, tokenId, endPoint)` triples it can guess.
- The token system is **advisory only**: `approveAccessToEndPoint` returns a
  boolean oracle; no endpoint requires token approval, so tokens currently
  enforce nothing.
- No replay protection, nonce, timestamp window, rate limiting, or lockout
  on auth failures anywhere.

### 3.3 MEDIUM — Functional bugs

- **`ServiceReports_Service.fetchOwnedList` always returns an error.** The
  authorized branch builds the filtered list but never returns it; control
  falls through to `ProcessingResult.error(LogStatus.SECURITY, "Access
  denied.")` (`ServiceReports_Service.java:132-156`). Confirmed bug,
  already documented in `docs/service/security-model.md:148-154`.
- **`fetchOwnedById` denies at `WARNING`, not `SECURITY`**
  (`ServiceReports_Service.java:125`) — inconsistent audit signal vs every
  other denial.
- **Token id transport/hash asymmetry:** `Tokens_Controller` fetch/exist/
  remove take the raw `id` **header** un-hashed
  (`Tokens_Controller.java:33-97`), while `approve-access-to-end-point`
  SHA-256-hashes the `Id` header before lookup
  (`Tokens_Controller.java:112-116`). If token `_id`s are stored hashed
  (the model comments `id // HASH`, `models/token/Token_Model.java:16`), the
  CRUD endpoints cannot find them; if stored raw, approve cannot. The
  intended convention is **unclear — unresolved** (no in-repo caller).
- `ValidateAction.serviceToServiceReport` returns `false` **silently** on an
  absent report id — no SECURITY log, asymmetric with
  `serviceToCollection` which always logs (`ValidateAction.java:97-102` vs
  `:67-71`). It also does not null-check `ownedServiceReports`
  (`:95-97`) — safe today only because `approveServiceReportOwnerShip`
  rejects null lists first.
- `Universal_Service.placeMany` does not validate per-document `_id`
  presence (unlike `place`/`replaceById`); documents without `_id` get
  server-generated `ObjectId`s — inconsistent identity semantics
  (`Universal_RepositoryImpl.java:301-336`). Bulk writes use
  `ordered(false)` — a `BulkWriteException` yields EXCEPTION after partial
  commits; no per-item results (ambiguous outcome, retry-unsafe).
- `removeById`/`replaceById`/`deleteOne` variants report success even when
  nothing matched (`Universal_RepositoryImpl.java:645-646,356-357`) —
  "removed successfully" on a no-op; same for fixed-collection repos that
  pre-check existence (configs/services do check; universal does not).

### 3.4 MEDIUM — Security-decision staleness

All authorization reads go through `QuickEntitiesAccess` → bounded
`Saved*` caches (`tools/QuickEntitiesAccess.java:18-32`). A service's
`isActive`, `authHashKey`, and grant lists are therefore served from a cache
with TTL (default 600 s) + size-bound eviction; revocation/deactivation
propagation depends on TTL expiry, cache eviction, or the explicit
reload/purge commands (`commands/entities/reload/*`,
`execution/SavedEntitiesReload*`). Writes through the REST repos do
write-through `SavedX.update/delete` for the touched id
(e.g. `Services_RepositoryImpl.java:236,322,345`), but `SavedServices.update`
no-ops for ids not already cached (`SavedServices.java:128-137`) and
`place` of a new service is never cached until first fetch — benign, but
the general staleness window for *other* writers (direct DB edits, another
infra-plane instance sharing the Mongo) is unbounded except TTL. There is
exactly **one** infra-plane process assumed; multi-instance deployment would
silently break cache coherence (**inference — deployment topology unknown**).

### 3.5 MEDIUM — Unbounded request payloads / DoS surface

- `*-many-by-id`, `place-many`, `replace-many-by-id` accept unbounded
  `List<String>`/`List<Document>` bodies; `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`
  (default 1000) chunks *processing*, not request size
  (`Universal_RepositoryImpl.java:61-78,144-161`). No `server.tomcat`
  max-http-form/post-size or Spring `server.max-http-request-header-size`
  tuning found; JSON bodies are fully materialized by Jackson.
- `fetch-many-by-id`/`fetch-docs-by-time-range` materialize full result
  lists per chunk (`Universal_RepositoryImpl.java:212-222,775-783`); page
  size ceiling 10000 bounds the scan but not `fetchManyById` total.
- `createCollection` index-spec list is unbounded (each spec → `IndexModel`).

### 3.6 LOW — Contract and consistency issues

- **HTTP status contract:** every endpoint returns HTTP 200 with a
  `ProcessingResult` body except `fetch-binary`, which maps
  `LogStatus`→HTTP status (SECURITY→403, WARNING→404, ERROR→400,
  EXCEPTION→500, `Universal_Controller.java:398-414`). Missing required
  headers/params still produce Spring's default 400/500 error shapes —
  three different error envelopes on one API.
- `Tokens_Controller` uses `@RequestHeader("id")` where every other
  controller uses `@RequestParam("id")` — inconsistent transport
  (`Tokens_Controller.java:37,50,90` vs e.g. `Configs_Controller.java:30`).
- `GET /infra-plane/status` is unauthenticated and leaks core version, app
  name, and port (`Base_Controller.java:17-20`).
- `Universal_Controller.java:37` comment `// TEMPORALLY NO SECURE LAYERS` is
  stale/misleading (docs already flag it,
  `docs/api/interfaces/endpoints.md:213-220`).
- Doc drift: `docs/service/security-model.md:171-176` claims hash compare is
  plain `String.equals` at `SecurityController.java:101` — the code now uses
  constant-time `AuthHashSupport.compareAuthHashes`
  (`SecurityController.java:170`); the `sec-auth-hash-compare` plan landed
  but the doc was not updated (**docs-gate issue for the docs step**).
- HTTP verbs: universal DELETEs are POST (deliberate bulk-safe design,
  documented) while fixed-collection deletes are real DELETE — acceptable
  but worth noting in any API-unification work.
- `Configs_Service.fetchOwnedList` / `ServiceReports_Service.fetchOwnedList`
  return full unbounded lists — no pagination anywhere except the
  time-range cursor scan.

## 4. API improvement opportunities (consistent with the universal design)

1. **Close the management-write escalation** (§3.1): either introduce an
   admin-tier permission (e.g. new `Permissions_Model` value or a dedicated
   infra-collection ACL bypass list) or restrict `place`/`replace-by-id` on
   services/tokens to ownership-scoped operations; at minimum strip
   `authHashKey` from `Service_Model` REST responses and add self-write
   guards.
2. **Unify the error contract**: a `@ControllerAdvice` mapping
   `ProcessingResult.logStatus` → HTTP status for all endpoints (the
   `binaryErrorResponse` logic already exists as precedent,
   `Universal_Controller.java:398-414`), keeping the `ProcessingResult`
   envelope.
3. **Add missing CRUD/query coverage to the universal surface** (the
   "universal" pattern already exists — extend, don't fork):
   - `count-by-time-range` / `count-by-id-set` (cheap `countDocuments`
     equivalents) — currently consumers must fetch ids to count;
   - generic `query` endpoint is deliberately absent; if added it needs a
     strict filter DSL (the `timeField` regex precedent shows the pattern)
     plus the same per-collection ACL;
   - `fetch-ids-by-time-range` exists but QRE doesn't call it — verify
     intended consumer before expanding.
4. **Pagination gaps**: `fetch-owned-list` endpoints and `fetch-many-by-id`
   have no paging; a `limit`/`cursor` variant consistent with
   `TimeRangeScanRequest`/`UniversalScanCursor` would fit the existing
   cursor design.
5. **Tokens surface cleanup**: normalize `id` transport (header vs param),
   resolve the hash-vs-raw `_id` convention, and either enforce token usage
   on real endpoints or document the oracle-only status.
6. **Input hardening**: charset/length validation for `dataBaseName`/
   `collectionName`; max-cardinality caps for `*-many` lists (env knob per
   §7 conventions); per-doc `_id` validation in `place-many`; existence
   pre-check or matched-count reporting for `remove-by-id`.
7. **Observability**: `collectionExistenceCheck` does two full
   `list*Names()` calls per universal request (`MongoDBSetter.java:253-270`)
   — a cached namespace-existence check (bounded, same pattern as
   `ensuredScanIndexes`) would cut metadata round-trips.
8. **Security tooling candidates** (per mandate "every API must be covered
   by present security or gain the needed security tools"): transport-layer
   auth filter/interceptor to replace the 47× copy-pasted hash block;
   rate limiting on auth failures; `@Sensitive`-aware response sanitizer
   for `authHashKey`; optional mTLS/token layer aligned with core
   `LxModuleSecInt` policy hooks already present in
   `InfraPlanePerformanceModule`.

## 5. Contradictions, risks, and open questions

- **Doc drift (confirmed):** `docs/service/security-model.md:171-176`
  describes non-constant-time compare; code is constant-time. Also the
  endpoints doc's "47 endpoints" count matches the grep (verified).
- **Unresolved:** intended `_id` convention for token documents (raw vs
  SHA-256) — code paths disagree (§3.3).
- **Unresolved:** which actor performs management-collection writes in
  practice (no SDK coverage, no in-repo caller found) — determines real-world
  exposure of §3.1.
- **Unresolved:** whether any deployment grants `WRITE` on the four infra
  collections to non-admin services — service grants live in Mongo, not the
  repo.
- **Unresolved:** core `NetworkModule.SSL_ENABLED` semantics and whether
  deployments actually run TLS — determines severity of cleartext
  `Auth-Clear-Key`.
- **Unresolved:** QRE's intended use of `upsert-by-id`/`increment-field`/
  `create-collection`/binary endpoints (repo comments cite QRE as consumer;
  no call sites found in QRE main sources).
- **Risk:** `INFRA_PLANE_ADMIN_DATABASES=*` disables the create-collection
  gate entirely for any authorized service — operator footgun, documented
  in `docs/2.0.0/arguments/infra-plane/INFRA_PLANE_ADMIN_DATABASES.md`
  (not read in full).
- **Risk:** `Saved*` caches assume a single writer/instance; multi-instance
  infra-plane deployments would serve stale grants (§3.4) — deployment
  topology unknown.

## 6. Sources inspected

infra-plane (`/home/main/Projects/Repositories/own/apps/infra-plane`):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` —
  all 6 controllers (Base, Services, Configs, ServiceReports, Tokens,
  Universal) — every mapping read in full.
- `.../modules/EndPointModule.java` (all path constants),
  `.../modules/MongoDBModule.java`, `.../modules/InfraPlanePerformanceModule.java`,
  `.../modules/SpringBootApplicationRunner.java`,
  `.../modules/SpringRuntimeModule.java` (partial).
- `.../security/SecurityController.java`, `.../security/ValidateAction.java` —
  full.
- `.../services/` — Base, Universal, Configs, Services, Tokens,
  ServiceReports — full.
- `.../repositories/implementations/` — Universal (full, 1166 lines),
  Services, Configs (full); Tokens/ServiceReports grepped for `_id`/append
  patterns.
- `.../setters/MongoDBSetter.java` (full — factory, GridFS, SSL context).
- `.../tools/AuthHashSupport.java`, `.../tools/QuickEntitiesAccess.java`,
  `.../tools/saved_entities/SavedServices.java` (full).
- `.../models/` — Service_Model, Token_Model, Config_Model (validate
  sections), TimeRangeScanRequest, IncrementFieldRequest,
  CreateCollectionRequest.
- `infra-plane/pom.xml` (dependencies).
- `docs/api/interfaces/endpoints.md`, `docs/service/security-model.md`.
- `plan/infra-audit-hardening/STATUS.md`.

infra-plane-integration-sdk
(`/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`):

- `.../modules/EndPointModule.java` (full).
- `.../tools/adapters/infra_plane/InfraPlaneAdapter.java` (method inventory,
  auth preconditions).
- `.../tools/adapters/infra_plane/request_builders/BaseRequestsBuilder.java`,
  `AdditionlRequestsBuilder.java` (header construction, token endpoint).
- Endpoint-usage grep across all `request_builders/*.java`.

quant-research-engine
(`/home/main/Projects/Repositories/own/apps/quant-research-engine`):

- grep inventory of `InfraPlaneAdapter` method calls in
  `quant-research-engine/src/main` (read-only; AGENTS.md rules noted).

core (`/home/main/Projects/Repositories/own/sdks/core`): referenced only
indirectly (`Parse.toSha256`, `NetworkModule.SSL_ENABLED`,
`ModuleManager`, `LxSecretStoreInt`); not audited — out of mandate depth.
