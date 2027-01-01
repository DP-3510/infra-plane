# REST endpoint reference

Complete enumeration of every HTTP endpoint served by infra-plane, verified
against `io.github.dp3510.infra_plane.controllers.*` and the
`io.github.dp3510.infra_plane.modules.EndPointModule` path constants. There are
**48 mapped endpoints across 6 controllers** (the plan estimate of ~43 was
high; the grep-verified count was 37 before the two universal time-range
scan endpoints, the five universal GridFS binary endpoints, the
universal `create-collection` endpoint, the two universal atomic-write
endpoints (`upsert-by-id`, `increment-field`), and the universal
`count-by-time-range` endpoint were added).

**Source:** `io.github.dp3510.infra_plane.controllers`,
`io.github.dp3510.infra_plane.modules.EndPointModule`,
`io.github.dp3510.infra_plane.services`, `io.github.dp3510.infra_plane.security`
**Audience:** SDK consumers, integrators, operators
**Transport:** embedded Spring Boot web server on core's network port
(`MAIN_MODULE_APP_PORT`, default `8080`); no servlet context path — all routes
are mounted under the `/infra-plane` base path
(`EndPointModule.ROOT_END_POINT`). TLS/mTLS settings come from core
`NetworkModule`.

## Conventions shared by every endpoint

### Authentication headers

Every controller except `Base_Controller` requires the same two headers on
every call:

| Header | Meaning |
|--------|---------|
| `Request-Maker-Id` | id of the calling service (resolved via `QuickEntitiesAccess.fetchService` → `SecurityController.isServiceAuthorized`) |
| `Auth-Clear-Key` | the caller's clear credential; the controller SHA-256-hashes it via `AuthHashSupport.hashAuthClearKey` (core `Parse.toSha256`, lowercase hex) and only the resulting `authHashKey` reaches the service layer |

One endpoint carries extra credential material:

- `GET /infra-plane/tokens/approve-access-to-end-point` additionally requires
  headers `Token-Owner` and `Id` plus query param `endPoint`. The `Id` header
  carries the **raw (clear) token id** — it is *not* hashed server-side
  (token documents are stored under their raw `_id`; the earlier hashing was
  the id-asymmetry bug, fixed under decision D5). A null/empty `Id` is
  rejected `ERROR` before the service runs.

All `/infra-plane/tokens/*` id-taking endpoints (`exist-by-id`, `fetch-by-id`,
`remove-by-id`) take the target id as an `?id=` **query param**
(`@RequestParam`), matching every other controller — they previously used an
`id` header.

`Base_Controller` (`GET /infra-plane/status`) takes no headers and performs no
authorization; it returns a plain `String` body, not a `ProcessingResult`.

### Response envelope

All secured endpoints return `io.github.dp3510.core.tools.debugging.ProcessingResult<T>`
serialized as the JSON response body with HTTP status `200` — there is no
`@ResponseStatus` or exception mapping, so application-level failures are
`success=false` payloads, not HTTP error codes. The serialized object carries
`success`, `createdAt`, `logStatus`, `message`, `log`, `stackTrace`, and `data`
fields (`ProcessingResult` getters). `logStatus` values seen on this surface:
`INFO` (success), `SECURITY` (authorization denial — `"Access denied."`),
`WARNING`, `ERROR` (bad input, e.g. empty `Auth-Clear-Key`), `EXCEPTION`
(caught throwable).

HTTP-level errors are normalized by `TransportErrorAdvice`
(`controllers/advice/`): transport/binding failures that never reach a
controller — missing required header/query param or path variable, malformed
JSON body, media-type 415/406, wrong method 405, unmapped path 404, and
unexpected throwables 500 — return a JSON `TransportErrorEnvelope` carrying
the same `ProcessingResult`-shaped fields (`success`, `logStatus`,
`message`, `stackTrace`, `data`) at the transport-appropriate status.
Client-input rejections are logged server-side at `ERROR`; unexpected
failures at `EXCEPTION` with a captured stack trace. There is deliberately
no `LogStatus`→HTTP-status mapping — the envelope status codes are Spring's
own transport semantics.

### Required permissions

Authorization happens in the `@Service` layer before any repository call; a
denial returns `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")`
(with one documented exception noted below). Permission names refer to
`Permissions_Model.READ` / `WRITE` / `DELETE` checked through
`SecurityController`:

- **Collection CRUD** — `hasPermittionForActionInCollection(requestMakerId,
  authHashKey, dataBaseName, collectionName, <action>)` against the service's
  fixed collection (`MongoDBModule.config().getInfrastructureDataBaseName()` + the
  per-resource collection env var).
- **Owned-resource access** — `hasAccessForConfig` /
  `hasAccessForServiceReport` (service authorization + ownership approval +
  target `isActive`).
- **Owned lists** — `isServiceAuthorized` plus per-item ownership/`isActive`
  filtering via `QuickEntitiesAccess`.
- **Token usage** — `isAuthorizedTokenUsage` (service authorization + token
  ownership + token `isActive` + endpoint listed in the token's
  `allowedServices[requestMakerId].allowedEndPoints`).
- **Management-write allowlist** — every `place`/`replace-by-id`/`remove-by-id`
  on the four fixed collections (services, configs, service-reports, tokens)
  additionally requires the caller's service id in the
  `INFRA_PLANE_MANAGEMENT_WRITERS` env allowlist (fail closed when unset);
  `Services_Service` self-targeting replace/remove additionally requires
  allowlist membership. The same allowlist gates universal writes and
  `create-collection` when the target is a configured management namespace —
  see the [security model](../../service/security-model.md).

## Endpoint groups

```mermaid
flowchart LR
    subgraph Base
        B1["GET /infra-plane/status<br/>unauthenticated, plain String"]
    end
    subgraph Services["/infra-plane/services — Services_Controller"]
        S1["GET exist-by-id / fetch-by-id"]
        S2["POST place / PUT replace-by-id"]
        S3["DELETE remove-by-id"]
    end
    subgraph Configs["/infra-plane/configs — Configs_Controller"]
        C1["GET exist-by-id / fetch-by-id / fetch-owned-*"]
        C2["POST place / PUT replace-by-id"]
        C3["DELETE remove-by-id"]
    end
    subgraph Reports["/infra-plane/service-reports — ServiceReports_Controller"]
        R1["GET exist-by-id / fetch-by-id / fetch-owned-*"]
        R2["POST place / PUT replace-by-id / PUT replace-content-by-id"]
        R3["DELETE remove-by-id"]
    end
    subgraph Tokens["/infra-plane/tokens — Tokens_Controller"]
        T1["GET exist-by-id / fetch-by-id / approve-access-to-end-point<br/>(id via header)"]
        T2["POST place / PUT replace-by-id"]
        T3["DELETE remove-by-id"]
    end
    subgraph Universal["/infra-plane/universal — Universal_Controller"]
        U1["POST exist/fetch (+many variants) /<br/>count-by-time-range"]
        U2["POST place(+many) / PUT replace(+many)-by-id"]
        U3["POST remove(+many)-by-id"]
        U4["GridFS binary: POST place-binary / GET fetch-binary /<br/>POST fetch-binary-metadata / exist-binary-by-id / remove-binary"]
        U5["POST create-collection (env-allowlist gated)"]
        U6["Atomic writes: POST upsert-by-id / increment-field"]
    end
```

## Base controller

`Base_Controller` — `@RequestMapping("/infra-plane")`. Source:
`controllers/Base_Controller.java`, `services/Base_Service.java`.

| Method | Path | Params | Body | Response | Permission |
|--------|------|--------|------|----------|------------|
| GET | `/infra-plane/status` | — | — | `String` (plain text: core version, app name, port) | none |

## Services controller

`Services_Controller` — `@RequestMapping("/infra-plane/services")`. Source:
`controllers/Services_Controller.java`, `services/Services_Service.java`.
Collection: `SERVICES_COLLECTION_NAME` in `INFRASTRUCTURE_DATA_BASE_NAME`.

| Method | Path | Params | Body | Response (`ProcessingResult<…>`) | Permission |
|--------|------|--------|------|-----------------------------------|------------|
| GET | `/infra-plane/services/exist-by-id` | `id` (query) | — | `Boolean` | READ on services collection |
| GET | `/infra-plane/services/fetch-by-id` | `id` (query) | — | `Service_Model` | READ on services collection |
| POST | `/infra-plane/services/place` | — | `Service_Model` JSON | `String` (placed id) | WRITE on services collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| PUT | `/infra-plane/services/replace-by-id` | — | `Service_Model` JSON | `String` | WRITE on services collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| DELETE | `/infra-plane/services/remove-by-id` | `id` (query) | — | `String` | DELETE on services collection **+ allowlist** |

## Configs controller

`Configs_Controller` — `@RequestMapping("/infra-plane/configs")`. Source:
`controllers/Configs_Controller.java`, `services/Configs_Service.java`.
Collection: `CONFIGS_COLLECTION_NAME` in `INFRASTRUCTURE_DATA_BASE_NAME`.

| Method | Path | Params | Body | Response (`ProcessingResult<…>`) | Permission |
|--------|------|--------|------|-----------------------------------|------------|
| GET | `/infra-plane/configs/exist-by-id` | `id` (query) | — | `Boolean` | READ on configs collection |
| GET | `/infra-plane/configs/fetch-by-id` | `id` (query) | — | `Config_Model` | READ on configs collection |
| POST | `/infra-plane/configs/place` | — | `Config_Model` JSON | `String` | WRITE on configs collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| PUT | `/infra-plane/configs/replace-by-id` | — | `Config_Model` JSON | `String` | WRITE on configs collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| DELETE | `/infra-plane/configs/remove-by-id` | `id` (query) | — | `String` | DELETE on configs collection **+ allowlist** |
| GET | `/infra-plane/configs/fetch-owned-by-id` | `id` (query) | — | `Config_Model` | `hasAccessForConfig` — service authorized + caller owns the config + config `isActive` |
| GET | `/infra-plane/configs/fetch-owned-list` | optional `limit`, `cursor` (query) | — | `List<Config_Model>` with neither param; `OwnedListPage` `{"items":[...],"nextCursor":"...","hasMore":bool}` when either is present | `isServiceAuthorized`; response filtered to configs the caller owns and that are `isActive`. `limit` bounds the owned-id window consumed per page (pages may be short/empty while `hasMore=true`); `cursor` is the opaque `nextCursor` from a previous page |

## Service reports controller

`ServiceReports_Controller` —
`@RequestMapping("/infra-plane/service-reports")`. Source:
`controllers/ServiceReports_Controller.java`,
`services/ServiceReports_Service.java`. Collection:
`SERVICES_REPORTS_COLLECTION_NAME` in `INFRASTRUCTURE_DATA_BASE_NAME`.

| Method | Path | Params | Body | Response (`ProcessingResult<…>`) | Permission |
|--------|------|--------|------|-----------------------------------|------------|
| GET | `/infra-plane/service-reports/exist-by-id` | `id` (query) | — | `Boolean` | READ on service-reports collection |
| GET | `/infra-plane/service-reports/fetch-by-id` | `id` (query) | — | `ServiceReport_Model` | READ on service-reports collection |
| POST | `/infra-plane/service-reports/place` | — | `ServiceReport_Model` JSON | `String` | WRITE on service-reports collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| PUT | `/infra-plane/service-reports/replace-by-id` | — | `ServiceReport_Model` JSON | `String` | WRITE on service-reports collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| DELETE | `/infra-plane/service-reports/remove-by-id` | `id` (query) | — | `String` | DELETE on service-reports collection **+ allowlist** |
| GET | `/infra-plane/service-reports/fetch-owned-by-id` | `id` (query) | — | `ServiceReport_Model` | `hasAccessForServiceReport` READ — service authorized + ownership + report `isActive`; denial logged as `SECURITY` |
| GET | `/infra-plane/service-reports/fetch-owned-list` | optional `limit`, `cursor` (query) | — | `List<ServiceReport_Model>` with neither param; `OwnedListPage` envelope when either is present (same pagination contract as configs) | `isServiceAuthorized` + per-item ownership/`isActive` filter |
| PUT | `/infra-plane/service-reports/replace-content-by-id` | `id` (query) | `Map<String, Object>` JSON (new `content`) | `String` | `hasAccessForServiceReport` WRITE |

## Tokens controller

`Tokens_Controller` — `@RequestMapping("/infra-plane/tokens")`. Source:
`controllers/Tokens_Controller.java`, `services/Tokens_Service.java`. Collection:
`TOKENS_COLLECTION_NAME` in `INFRASTRUCTURE_DATA_BASE_NAME`. The target `id`
travels as an `?id=` query param on the CRUD endpoints (normalized under
decision D5); only `approve-access-to-end-point` still uses headers for the
token identity (`Token-Owner`, raw `Id`).

| Method | Path | Params | Body | Response (`ProcessingResult<…>`) | Permission |
|--------|------|--------|------|-----------------------------------|------------|
| GET | `/infra-plane/tokens/exist-by-id` | `id` (query) | — | `Boolean` | READ on tokens collection |
| GET | `/infra-plane/tokens/fetch-by-id` | `id` (query) | — | `Token_Model` | READ on tokens collection |
| POST | `/infra-plane/tokens/place` | — | `Token_Model` JSON | `String` | WRITE on tokens collection **+ `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist** |
| PUT | `/infra-plane/tokens/replace-by-id` | — | `Token_Model` JSON | `String` | WRITE on tokens collection **+ allowlist** |
| DELETE | `/infra-plane/tokens/remove-by-id` | `id` (query) | — | `String` | DELETE on tokens collection **+ allowlist** |
| GET | `/infra-plane/tokens/approve-access-to-end-point` | headers `Token-Owner`, `Id` (raw clear token id — **not** hashed); query `endPoint` | — | `Boolean` (`true` = approved) | `isAuthorizedTokenUsage` — service authorized + token ownership + token `isActive` + `endPoint` present in the token's allowed-endpoints for the caller. Advisory approval oracle only — grants no data access |

## Universal controller

`Universal_Controller` — `@RequestMapping("/infra-plane/universal")`. Source:
`controllers/Universal_Controller.java`, `services/Universal_Service.java`,
`repositories/implementations/Universal_RepositoryImpl.java`. Unlike the fixed
collections above, every call carries caller-supplied `dataBaseName` and
`collectionName` query params targeting an arbitrary MongoDB namespace, and all
verbs that elsewhere are GET/DELETE are `POST` here (bulk-safe design); bodies
carry raw `org.bson.Document` JSON or plain id strings.

> **Security note:** the stale `// TEMPORALLY NO SECURE LAYERS` comment has
> been removed — every operation routes through
> `SecurityController.hasPermittionForActionInCollection` against the
> caller-supplied `dataBaseName`/`collectionName`, so the caller's service
> document must grant the matching permission on that namespace. Write and
> provisioning endpoints targeting a configured management namespace
> (infra database + services/configs/service-reports/tokens collections)
> additionally require `INFRA_PLANE_MANAGEMENT_WRITERS` membership, and
> Document-returning READs on the services collection get `authHashKey`
> redacted from the response. Full treatment of the granular-access model is
> owned by the [security model](../../service/security-model.md).

Write bodies (`place`, `place-many`, `replace-by-id`, `replace-many-by-id`,
`upsert-by-id`) must contain an `_id` field; bulk variants are chunked by
`INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default `1000`). Request cardinalities
are capped server-side after the permission gate: id lists at
`INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` (default `10000`), document
lists at `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` (default `1000`),
and `create-collection` index specs at `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES`
(default `64`) — over-cap requests are rejected `WARNING` before any
repository call. `dataBaseName`/`collectionName` are validated (non-blank,
≤ 120 chars, no control characters) inside the permission gate on every
endpoint.

| Method | Path | Params | Body | Response (`ProcessingResult<…>`) | Permission |
|--------|------|--------|------|-----------------------------------|------------|
| POST | `/infra-plane/universal/exist-by-id` | `dataBaseName`, `collectionName` (query) | `String` id (raw JSON string) | `Boolean` | READ on the named collection |
| POST | `/infra-plane/universal/exist-many-by-id` | `dataBaseName`, `collectionName` (query) | `List<String>` ids | `HashMap<String, Boolean>` (id → exists) | READ on the named collection |
| POST | `/infra-plane/universal/fetch-by-id` | `dataBaseName`, `collectionName` (query) | `String` id | `Document` | READ on the named collection |
| POST | `/infra-plane/universal/fetch-many-by-id` | `dataBaseName`, `collectionName` (query) | `List<String>` ids | `List<Document>` | READ on the named collection |
| POST | `/infra-plane/universal/fetch-ids-by-time-range` | `dataBaseName`, `collectionName` (query) | `TimeRangeScanRequest` JSON | `TimeRangeIdsPage` — `{"ids":[...],"nextCursor":"...","hasMore":bool}` | READ on the named collection |
| POST | `/infra-plane/universal/fetch-docs-by-time-range` | `dataBaseName`, `collectionName` (query) | `TimeRangeScanRequest` JSON | `TimeRangeDocumentsPage` — `{"documents":[...],"nextCursor":"...","hasMore":bool}` | READ on the named collection |
| POST | `/infra-plane/universal/count-by-time-range` | `dataBaseName`, `collectionName` (query) | `TimeRangeScanRequest` JSON | `Long` — document count over the whole `[fromInclusive, toExclusive)` range | READ on the named collection |
| POST | `/infra-plane/universal/place` | `dataBaseName`, `collectionName` (query) | `Document` (must contain `_id`) | `String` | WRITE on the named collection |
| POST | `/infra-plane/universal/place-many` | `dataBaseName`, `collectionName` (query) | `List<Document>` | `String` | WRITE on the named collection |
| PUT | `/infra-plane/universal/replace-by-id` | `dataBaseName`, `collectionName` (query) | `Document` (must contain `_id`) | `String` | WRITE on the named collection |
| PUT | `/infra-plane/universal/replace-many-by-id` | `dataBaseName`, `collectionName` (query) | `List<Document>` | `String` | WRITE on the named collection |
| POST | `/infra-plane/universal/upsert-by-id` | `dataBaseName`, `collectionName` (query) | `Document` (must contain `_id`) | `String` (the upserted id) | WRITE on the named collection |
| POST | `/infra-plane/universal/increment-field` | `dataBaseName`, `collectionName` (query) | `IncrementFieldRequest` JSON (`{"id","field","delta"}`) | `Long` (the new field value) | WRITE on the named collection |
| POST | `/infra-plane/universal/remove-by-id` | `dataBaseName`, `collectionName` (query) | `String` id | `String` | DELETE on the named collection |
| POST | `/infra-plane/universal/remove-many-by-id` | `dataBaseName`, `collectionName` (query) | `List<String>` ids | `String` | DELETE on the named collection |
| POST | `/infra-plane/universal/place-binary` | `dataBaseName`, `collectionName`, `id`, optional `contentType`, `sha256`, `metadata` (JSON object string), `overwrite` (query); body = raw `application/octet-stream` bytes | streamed binary body | `String` (artifact id) | WRITE on the named collection |
| GET | `/infra-plane/universal/fetch-binary` | `dataBaseName`, `collectionName`, `id` (query) | — | streamed `application/octet-stream` body — **see binary section for the non-2xx JSON error contract** | READ on the named collection |
| POST | `/infra-plane/universal/fetch-binary-metadata` | `dataBaseName`, `collectionName`, `id` (query) | — | `Document` (GridFS file doc — see binary section) | READ on the named collection |
| POST | `/infra-plane/universal/exist-binary-by-id` | `dataBaseName`, `collectionName`, `id` (query) | — | `Boolean` | READ on the named collection |
| POST | `/infra-plane/universal/remove-binary` | `dataBaseName`, `collectionName`, `id` (query) | — | `String` | DELETE on the named collection |
| POST | `/infra-plane/universal/create-collection` | `dataBaseName`, `collectionName` (query) | optional `CreateCollectionRequest` JSON (`{"indexes":[...]}`) | `String` | **env allowlist** `INFRA_PLANE_ADMIN_DATABASES` — see provisioning section |

### Binary artifact endpoints (GridFS)

The five `*-binary` endpoints store arbitrary binary payloads (model zips,
artifacts) in MongoDB GridFS instead of BSON documents, so payloads are not
bound by the 16 MB document ceiling. Storage layout: each logical collection
`<collectionName>` gets its own GridFS bucket `<collectionName>_fs` inside the
caller-supplied `dataBaseName` (its `*.files`/`*.chunks` collections are created
lazily by the driver on first upload). Like every other universal endpoint the
target collection must already exist and the caller's service document must
grant the matching `Permissions_Model` action on `(dataBaseName,
collectionName)`.

**Id mapping.** The caller-facing artifact id (the `id` query param, e.g.
`ma-<kind>-<seq>`) is stored in the GridFS file's `metadata.artifactId`;
the GridFS file `_id` (`ObjectId`) is the internal locator only. Every
endpoint resolves `?id` through `metadata.artifactId`. `place-binary`
rejects an existing id with a `WARNING` result unless `overwrite=true` is
passed, in which case the old file is deleted before the new upload; a
**unique** index on `files.metadata.artifactId` is ensured at bucket setup
(`MongoCollectionFactory.getGridFSBucket`) so concurrent duplicate places
fail atomically at file-insert time.

**`place-binary`.** `POST` with `Content-Type: application/octet-stream`;
the request body streams into `GridFSUploadStream` in 64 KiB chunks — RAM
stays O(chunk), never O(payload). Optional query params: `contentType`,
`sha256`, `metadata` (a JSON object string whose fields merge into the file
metadata — server-owned keys `artifactId`, `collectionName`, `contentType`,
`sha256` always win), `overwrite` (default `false`). The upload is capped
server-side by `INFRA_PLANE_BINARY_MAX_BYTES` (default 512 MiB): a declared
`Content-Length` above the cap is rejected up front and the streaming byte
counter aborts the upload otherwise. Success returns
`ProcessingResult<String>` carrying the artifact id.

**`fetch-binary`.** `GET` — the one deliberate exception to the all-POST
universal convention (binary download is a read where GET + streamed
`application/octet-stream` is the correct REST shape). Pinned semantics:

- Success → HTTP `200`, `Content-Type: application/octet-stream`,
  `Content-Length` set, body = the raw GridFS bytes streamed through
  `GridFSDownloadStream` (no `Range` support in v1).
- Any failure → a **non-2xx** status with a JSON `ProcessingResult`-shaped
  error body (the same envelope the SDK already parses):
  `SECURITY` → `403`, `WARNING` (artifact/namespace not found) → `404`,
  `ERROR` (bad input) → `400`, `EXCEPTION`/other → `500`.

**`fetch-binary-metadata`.** `POST` → `ProcessingResult<Document>` carrying
the GridFS file document — `_id` (internal `ObjectId` locator), `filename`,
`length`, `chunkSize`, `uploadDate`, `metadata` — never the payload.

**`exist-binary-by-id`** → `ProcessingResult<Boolean>`;
**`remove-binary`** → `ProcessingResult<String>` (missing artifact →
`WARNING`, nothing deleted).

**Stream-failure honesty (audit hardening).** The file document is resolved
eagerly before the HTTP 200 commits, but the chunk cursor opens lazily on
first read; a mid-stream read failure is logged `EXCEPTION` and rethrown so
the container aborts the response rather than reporting a clean EOF, and a
concurrent `remove-binary` during a download can still fault the stream —
there is no delete-during-read consistency (documented residual; version
your artifact ids for immutability).

**Degraded mode.** With `MONGO_DB_USE=false` the Mongo client bean is absent
and every binary endpoint returns a clean `ProcessingResult` error
(`"Mongo client is not available."`) — same shape as the document endpoints.

### Collection provisioning endpoint

`POST /infra-plane/universal/create-collection?dataBaseName&collectionName`
provisions the physical MongoDB namespace on demand — the bootstrap path for
collections that have no `Service_Model` grant yet (the grant list cannot
name a collection that does not exist). It is **idempotent**: re-creating an
existing collection returns success (`NamespaceExists` is treated as
success), and the optional index pass still runs because `createIndexes` is
itself idempotent for same-spec indexes.

**Security model (Q-IP-2 resolution).** This is the one universal endpoint
that does **not** gate on `hasPermittionForActionInCollection` — there is no
permission enum value for namespace administration and the per-collection
ACL cannot match a not-yet-existing collection. Instead
`SecurityController.hasPermittionToCreateCollection` requires BOTH:

1. `isServiceAuthorized(requestMakerId, authHashKey)` — the caller is an
   active registered service with a matching auth hash (same as every other
   endpoint), AND
2. the `(dataBaseName, collectionName)` pair matches the
   **`INFRA_PLANE_ADMIN_DATABASES`** env allowlist: comma-separated entries
   where `*` permits everything, `dbName` permits every collection in that
   database, and `dbName.collectionName` permits exactly one collection.
   Unset/empty/unmatched denies — the endpoint fails closed. See
   [the argument page](../../2.0.0/arguments/infra-plane/INFRA_PLANE_ADMIN_DATABASES.md).

**Optional index spec.** The request body is an optional
`CreateCollectionRequest` — `{"indexes": [ {"keys": {...}, "name"?,
"unique"?, "sparse"?, "expireAfterSeconds"?} ]}`. Each entry's `keys` must be
a non-empty document passed through verbatim to `createIndexes` (values
`1`/`-1`/`"text"`/`"2dsphere"`/`"hashed"`/... are the driver's vocabulary);
`name`/`unique`/`sparse`/`expireAfterSeconds` (seconds) map onto
`IndexOptions`, unknown keys are ignored, and a missing/empty body creates
the collection with no extra indexes. Malformed specs fail with `ERROR`
before the factory is touched. Success returns `ProcessingResult<String>`;
with `MONGO_DB_USE=false` the call returns the standard
`"Mongo client is not available."` error.

### Atomic write endpoints

`upsert-by-id` and `increment-field` are the single-round-trip variants
that fix the exist→place/replace double calls and read-modify-write
races of the two-call patterns (Proposal C). Both are `POST`, gated by
the same per-collection `WRITE` ACL as `place`/`replace-*`, and issue
exactly one MongoDB operation per call.

**`upsert-by-id`.** Body is a full `Document` that must contain a
non-empty string `_id` (same validation as `place`/`replace-by-id`). The
repository runs `replaceOne({_id: id}, body, {upsert: true})` — the whole
document is replaced when the id exists and inserted when it does not,
with no exist-check pre-pass, so concurrent upserts of the same id cannot
interleave a stale read. Success returns
`ProcessingResult<String>` carrying the upserted id. Use this instead of
`exist-by-id` + `place`/`replace-by-id` pairs.

**`increment-field`.** Body is `IncrementFieldRequest` —
`{"id": "<document _id>", "field": "<field path>", "delta": <number>}`.
`field` is a BSON field path (top-level or dotted, e.g. `"counter"` or
`"stats.hits"`) validated against the same grammar as the scan
`timeField` — `_id`, `..`, and leading/trailing `.` are rejected. `delta`
must be an **integral** number (`Byte`/`Short`/`Integer`/`Long`); a
fractional delta is `ERROR` because the response contract is the new
value as a `Long`. The repository runs
`findOneAndUpdate({_id: id}, {$inc: {field: delta}}, {upsert: true,
returnDocument: AFTER})` — `$inc` is applied atomically under the
document lock, a missing document is created as `{_id, field: delta}`
(cold counters start correctly with no place-then-increment race), and
the post-update document's field value is returned as
`ProcessingResult<Long>`. N concurrent increments always land the exact
sum — proven by `UniversalUpsertIncrementRepositoryTest`.

### Time-range scan and count endpoints

`fetch-ids-by-time-range` and `fetch-docs-by-time-range` are the bounded,
cursor-paged scan pair, and `count-by-time-range` is their unpaged
cardinality sibling for event-keyed series (documents whose `_id` is not
time-ordered). Both take the same `TimeRangeScanRequest` JSON body
(`models/universal/TimeRangeScanRequest.java`):

| Field | Type | Required | Semantics |
|-------|------|----------|-----------|
| `timeField` | string | yes | Top-level field path holding the event time as a **BSON numeric** value (string timestamps never match the numeric range bounds). Validated against `^[A-Za-z_][A-Za-z0-9_.]*$` and additionally rejects `_id`, paths containing `..`, and leading/trailing `.` |
| `fromInclusive` | long | yes | `timeField >= fromInclusive`; boxed `Long` — an absent field is `ERROR`, never a silent epoch-0 |
| `toExclusive` | long | yes | `timeField < toExclusive`; `fromInclusive == toExclusive` yields an empty page, `fromInclusive > toExclusive` is `ERROR` |
| `limit` | integer | no | Page size; absent → `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (default `1000`); `< 1` → `ERROR`; values above `10000` are clamped to `10000` |
| `cursor` | string | no | Opaque `nextCursor` from a previous page; absent/empty → first page; malformed → `ERROR` |

The ids variant returns `{"ids":[...],"nextCursor":"...","hasMore":bool}`
(`_id` strings, projected `_id`+`timeField` server-side so the cursor can be
encoded); the docs variant returns full BSON documents under `documents`.
`nextCursor` is opaque — Base64-url of `"<lastTimeUs>:<lastId>"` — pass it
back verbatim; it is `null` when `hasMore` is `false`. Consumers MUST page
until `hasMore == false`; one call never materializes a whole window.

Each page is a single indexed range query: filter
`timeField >= fromInclusive AND timeField < toExclusive` plus a
strictly-after resume predicate on `(timeField, _id)` when a cursor is
present, sorted `(timeField ASC, _id ASC)`, fetching `pageSize + 1`
documents as the `hasMore` probe.

**`count-by-time-range`** runs `countDocuments` over the identical
`gte(fromInclusive)`/`lt(toExclusive)` filter through the same shared range
validator — `limit` and `cursor` are paging-only fields and do **not**
narrow the count; the result always covers the whole range. It shares the
scan's lazy index ensure, so a scan and a count on the same triple cost
one `createIndex` attempt total.

Before the first scan/count of a `(dataBaseName, collectionName, timeField)`
triple the repository lazily ensures a compound `(timeField ASC, _id ASC)`
index — see
[universal-repository.md](../components/universal-repository.md#time-range-scan--lazy-index-ensure)
for the ensure semantics and limitations. Index creation is gated per call
by `INFRA_PLANE_SCAN_INDEX_POLICY`/`INFRA_PLANE_SCAN_INDEX_FIELDS`
(default `allowlist`; `auto` restores always-create, `never`/unrecognized
values fail closed) — a skipped ensure lets the query run **unindexed**
with a one-time `WARNING`, while a `createIndex` failure under an allowed
policy returns `EXCEPTION` and is never cached, so the next request
retries.

Error semantics: request validation failures return `ERROR`, permission
denials `SECURITY`, unexpected throwables `EXCEPTION` — all inside the
HTTP-200 `ProcessingResult` envelope. Two boundary caveats apply:

- Spring deserializes `@RequestBody TimeRangeScanRequest` **before** the
  controller runs: malformed JSON or wrong JSON types (e.g.
  `"fromInclusive": "abc"`) surface as an HTTP 4xx/5xx transport error, NOT
  an envelope payload. Consumers must tolerate HTTP-level failures in
  addition to `success=false` results.
- Failures propagated via `ProcessingResult.error(result.getLog())` surface
  `logStatus=ERROR` in the response envelope regardless of the inner status
  (`ProcessingResult.error(String)` always emits `ERROR`; the true inner
  status is still written to the log at construction time). This is the
  repo-wide propagation idiom shared by every universal endpoint, not a
  scan-specific behavior.

## Related

- [Request flow](../../architecture/request-flow.md) — the shared
  controller → auth-hash → service → `SecurityController` → repository →
  MongoDB path every endpoint above takes.
- [Data models](../../service/data-models.md) — BSON shapes of the documents
  returned by `fetch-*` endpoints and accepted by `place`/`replace-*` bodies.
- [Security model](../../service/security-model.md) — granular access, token
  usage chain, permission matrix.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
