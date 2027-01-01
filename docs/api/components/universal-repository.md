# Universal repository — arbitrary-namespace operations

`Universal_RepositoryInt` / `Universal_RepositoryImpl`
(`repositories/interfaces/Universal_RepositoryInt.java`,
`repositories/implementations/Universal_RepositoryImpl.java`) is infra-plane's
generic MongoDB escape hatch: every method accepts a caller-supplied
`(dataBase, collection)` pair and operates on raw `org.bson.Document` bodies —
no entity model, no fixed namespace. It backs the twenty
`/infra-plane/universal/*` endpoints (see [endpoints.md](../interfaces/endpoints.md))
through `Universal_Service`, which adds the `SecurityController` permission
check on the requested namespace before delegating.

**Source:** `repositories/interfaces/Universal_RepositoryInt.java`,
`repositories/implementations/Universal_RepositoryImpl.java`,
`tools/BatchingSupport.java`, `modules/InfraPlanePerformanceModule.java`
**Audience:** contributors, SDK integrators

## Contract recap

The full signature table lives in
[repositories.md](../interfaces/repositories.md#universal_repositoryint--universal_repositoryimpl);
this page documents the operational semantics that table summarizes.

| Concern | Behavior (verified against source) |
|---------|-------------------------------------|
| Namespace resolution | `MongoCollectionFactory.getCollection(dataBase, collection)` on **every** call; factory failure (`INFO`-level error) is propagated unchanged |
| Document `_id` | write bodies (`place`, `placeMany`, `replaceById`, `replaceManyById`, `upsertById`) must contain a non-empty string `_id`; `place`/`replaceById`/`upsertById` check the single body, `replaceManyById` validates **all** bodies up front and names the failing index, `placeMany` performs **no** `_id` validation |
| Duplicate handling | `place` pre-checks `find(_id)` → `WARNING` on duplicate; `placeMany` does no pre-check — duplicate `_id`s surface as bulk-write errors |
| Existence semantics | `checkExistanceById`/`fetchById` return `success=false` at `LogStatus.INFO` for missing documents (quirk shared with `ServiceReports_RepositoryImpl`); `removeById`/`replaceById` on missing ids succeed silently |
| Return payloads | `place`/`placeMany`/`replace*`/`remove*` return `ProcessingResult<String>` with `null` data on success (`upsertById` returns the upserted id); `incrementField` returns `ProcessingResult<Long>` with the new field value; `checkExistanceManyById` returns `HashMap<String, Boolean>`; `fetchManyById` returns `List<Document>` in **unspecified order** |

## Batching — `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`

All five "many" operations (`checkExistanceManyById`, `fetchManyById`,
`placeMany`, `replaceManyById`, `removeManyById`) chunk their input with
`tools/BatchingSupport.chunkRanges(size, batchSize)`:

- `chunkRanges` splits `[0, size)` into `[start, end)` `int[]` pairs of at most
  `batchSize` elements; rejects negative `size` and non-positive `batchSize`
  with `ERROR`. It is a pure helper — no Spring, no Mongo imports.
- `batchSize` comes from
  `InfraPlanePerformanceModule.getUniversalBatchSize()`, resolved once and
  cached in the volatile `performanceConfig` field via
  `InfraPlanePerformanceModule.resolve()`; the `catch` fallback returns a
  default-constructed module (`UNIVERSAL_BATCH_SIZE = 1000`). The `$ rb-modules`
  overlay calls `resetPerformanceConfig()` on the live bean after every
  rebuild so the cached instance cannot pin stale knobs — see
  [performance-module.md](performance-module.md#consumer-caching-pattern).
- Env var: **`INFRA_PLANE_UNIVERSAL_BATCH_SIZE`**, default **`1000`**, parsed
  by `InfraPlanePerformanceModuleBuilder` (`parseInt`, must be `>= 1` —
  `0`/negative fails the whole module build and the loader falls back to
  defaults). See [performance-module.md](performance-module.md) and the
  [argument page](../../2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md).

Per chunk the implementation issues:

| Operation | Mongo call per chunk |
|-----------|----------------------|
| `checkExistanceManyById` | `find(in("_id", chunkIds))` → flips matching ids to `true` in the pre-seeded map |
| `fetchManyById` | `find(in("_id", chunkIds))` → `documents.addAll(chunk)` |
| `placeMany` | `bulkWrite(List<InsertOneModel>, BulkWriteOptions.ordered(false))` |
| `replaceManyById` | `bulkWrite(List<ReplaceOneModel>, BulkWriteOptions.ordered(false))` — filter `eq("_id", id)` per body |
| `removeManyById` | `deleteMany(in("_id", chunkIds))` → accumulates `deletedCount` for the success message |

Writes are **unordered** (`ordered(false)`), so a chunk continues past
individual document errors; the Mongo driver's `BulkWriteException` still
surfaces as `EXCEPTION` on transport-level failure.

## Time-range scan — lazy index ensure

`fetchIdsByTimeRange` and `fetchDocsByTimeRange` (both
`TimeRangeScanRequest` → page models under `models/universal/`) share ONE
private core, `scanByTimeRange(db, col, request, idsOnly)`
(`Universal_RepositoryImpl.java` `// TIME-RANGE SCAN` section). Unlike the
chunked "many" ops this is a **single bounded range query per page** —
deliberately not an execution-engine workload, because the result fits the
synchronous `ProcessingResult` contract.

- **Filter**: `timeField >= fromInclusive AND timeField < toExclusive`,
  plus — when `cursor` is present — the strictly-after resume predicate
  `(timeField > lastTimeUs) OR (timeField == lastTimeUs AND _id > lastId)`
  on the `(timeField, _id)` total order, so no document is returned twice
  across pages.
- **Sort**: compound `(timeField ASC, _id ASC)` (`Sorts.orderBy`) — the
  `_id` tiebreak makes the order total for equal timestamps.
- **Page probe**: `limit(pageSize + 1)`; the first `pageSize` documents form
  the page, `hasMore = fetched > pageSize`, and `nextCursor` encodes the
  LAST RETURNED document (never the probe document). `nextCursor` is
  `null` when `hasMore == false`.
- **Page size**: `min(limit, 10000)` where `limit` is the request field when
  present (`< 1` → `ERROR`) else
  `InfraPlanePerformanceModule.getUniversalScanPageSize()` — env var
  **`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`**, default **`1000`**, `>= 1`,
  all-or-nothing with the other `INFRA_PLANE_*` knobs (see
  [performance-module.md](performance-module.md)). The `10000` ceiling
  matches the consumer residency bound.
- **Cursor codec**: `UniversalScanCursor` — Base64-url of
  `"<lastTimeUs>:<lastId>"`, decoded by splitting on the FIRST `:` only
  (`_id` may itself contain `:`); malformed input → `ERROR`, never thrown.
  `extractTimeUs` resolves dotted `timeField` paths down nested documents
  and requires a numeric terminal value — a matched document without one
  makes the page `ERROR` (data anomaly surfaced, never a wrong cursor).
- **Validation**: null request, null/empty `timeField`, the regex
  `^[A-Za-z_][A-Za-z0-9_.]*$` plus explicit rejection of `_id`, `..`, and
  leading/trailing `.` (all `ERROR`); null `fromInclusive`/`toExclusive`
  (boxed `Long`) → `ERROR`; `from > to` → `ERROR` (equality is a legal
  empty page); `limit < 1` → `ERROR`.
- **Projection**: the docs variant returns full `Document`s unprojected;
  the ids variant projects `_id` **and** `timeField` (`_id` alone cannot
  encode `nextCursor`) and maps `getString("_id")` to `List<String>`.

### Index ensure semantics and limitations

Before the query runs, `ensureScanIndex` lazily creates the compound index
`Indexes.compoundIndex(ascending(timeField), ascending("_id"))` — it serves
the range predicate, the total-order sort, and the cursor resume predicate
without an in-memory sort. Whether the ensure actually issues `createIndex`
is gated **per call** by two env vars read through
`ModuleManager.getEnvironment()` (reload honored without restart):

- **`INFRA_PLANE_SCAN_INDEX_POLICY`** — `auto` preserves the historical
  always-create behavior; `allowlist` creates only for `timeField`s listed
  in `INFRA_PLANE_SCAN_INDEX_FIELDS`; `never` never creates; **unset/blank
  defaults to `allowlist`** (decision D6); any unrecognized value fails
  closed like `never`.
- **`INFRA_PLANE_SCAN_INDEX_FIELDS`** — comma-separated field paths matched
  verbatim (dotted paths like `meta.ts` supported).

A skipped ensure returns `SUCCESS` — the scan/count still runs **without**
the index (COLLSCAN at event-series volume is the operator's accepted
trade-off under `allowlist`/`never`) with a bounded **one-time** `WARNING`
per `(db, collection, timeField)` triple via the `warnedScanIndexSkips`
set. Ensures that do run are cached in a bounded set keyed
`dataBaseName + "." + collectionName + "." + timeField`, capped by
`INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` (default `1024`, `-1` unlimited);
**only successful `createIndex` calls are cached** — a failure returns
`EXCEPTION` and is retried by the next request. Cache overflow stops
recording new markers so the idempotent `createIndex` simply re-issues
next call (bounded RAM, honest retry). `countByTimeRange` shares the same
ensure, so a scan and a count on one triple cost a single create attempt.
Racy first-accesses may issue a benign duplicate `createIndex` — the
same-spec create is idempotent server-side.

Documented limitations:

- The ensured-index marker set is bounded by
  `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`, but the **policy/fields inputs
  are caller-influenceable only via env**, not per request — arbitrary
  caller-minted `(db, collection, timeField)` keys can still fill the
  marker set under `auto`/`allowlist` (overflow degrades to re-issuing the
  idempotent create, never unbounded RAM). Mongo caps ~64 indexes per
  collection, so index-count exhaustion surfaces as `EXCEPTION` on
  subsequent scans of that collection — prefer `allowlist`/`never` on
  shared namespaces.
- The first hit per key pays a **synchronous** index build bounded by
  collection size — trivial on the empty series databases this feature
  targets; on large pre-existing collections the first allowed scan of a
  `(db, collection, timeField)` triple pays the build cost once.
- `createIndex` is idempotent but a **dropped index is not re-created**
  while its key remains cached — clearing requires a process restart (or
  the bounded cache entry to be evicted/absent).

## Binary artifacts — GridFS

The five `*-binary` methods (`// BINARY (GridFS)` section) operate on
`com.mongodb.client.gridfs.GridFSBucket` instead of `MongoCollection` —
see [mongo-collection-factory.md](mongo-collection-factory.md)
for bucket resolution. Semantics verified against source:

- **Namespace**: bucket `<collectionName>_fs` inside `dataBaseName`; the
  target collection must exist (same `collectionExistenceCheck` as
  `getCollection`).
- **Id mapping**: `artifactId` lives in `metadata.artifactId`; every method
  resolves it via `bucket.find(eq("metadata.artifactId", id)).first()` —
  the GridFS `ObjectId` is never exposed to callers except inside the
  metadata document's `_id`.
- **placeBinaryArtifact**: rejects null/empty `artifactId` and null
  `content` (`ERROR`); rejects a declared `contentLength` above
  `getBinaryMaxBytes()` before streaming (`ERROR`); rejects an existing
  `artifactId` with `WARNING` unless `overwrite=true` (delete-then-upload);
  merges caller `metadataJson` (must parse as a JSON object — `Document.parse`,
  invalid → `ERROR`) with server-owned keys (`artifactId`, `collectionName`,
  `contentType`, `sha256` appended last so they always win); streams the
  `InputStream` through `GridFSUploadStream` in 64 KiB
  (`BINARY_COPY_BUFFER_SIZE`) chunks with a running byte counter —
  exceeding `getBinaryMaxBytes()` calls `uploadStream.abort()` (partial
  upload discarded) and returns `ERROR`; transport/parse failures abort
  best-effort and return `EXCEPTION`. Success returns the `artifactId`
  as data.
- **fetchBinaryArtifact**: missing artifact → `WARNING` ("No binary
  artifact found…"); success returns `BinaryArtifactDownload` wrapping
  the open `GridFSDownloadStream` — the caller owns closing it; `contentType`
  is read back from `metadata.contentType` (may be `null`).
- **fetchBinaryArtifactMetadata**: returns the file document shape —
  `_id` (internal `BsonValue` locator), `filename`, `length`, `chunkSize`,
  `uploadDate`, `metadata` — never a payload.
- **checkBinaryArtifactExistence**: `ProcessingResult<Boolean>` with
  `success=true` in both cases (unlike `checkExistanceById`'s
  `INFO`-level-false quirk).
- **removeBinaryArtifact**: missing artifact → `WARNING`; otherwise
  `bucket.delete(file.getId())` removes file doc + chunks.
- **Upload cap**: `InfraPlanePerformanceModule.getBinaryMaxBytes()` — env
  var **`INFRA_PLANE_BINARY_MAX_BYTES`**, default **`536870912`** (512 MiB),
  `>= 1`, all-or-nothing with the other `INFRA_PLANE_*` knobs (see
  [performance-module.md](performance-module.md) and the
  [argument page](../../2.0.0/arguments/infra-plane/INFRA_PLANE_BINARY_MAX_BYTES.md)).
  Downloads are uncapped.
- **No `Range` support** in v1 — `GridFSDownloadStream` always starts at
  offset 0.

## Atomic writes — `upsertById` / `incrementField`

The `// ATOMIC WRITES (Proposal C)` methods collapse the two-call
exist→place/replace and read-modify-write patterns into ONE server-side
atomic operation each — the TOCTOU fix for counter/registry consumers.
Like the scan core they are deliberately not execution-engine workloads:
single bounded round trips whose payload must return synchronously.

- **`upsertById`** validates the body exactly like `place`/`replaceById`
  (non-empty `Document` with a non-empty string `_id` → `ERROR`
  otherwise) then issues
  `replaceOne(eq("_id", id), body, new ReplaceOptions().upsert(true))`.
  The replacement is a **whole-document** replace — fields absent from
  the new body are dropped, never merged. Success returns the upserted id
  as `ProcessingResult<String>` data (the `place`/`replace*` null-data
  convention does not apply here).
- **`incrementField`** validates `id`/`field`/`delta` before any write:
  `field` must match the same path grammar the scan applies to
  `timeField` (`^[A-Za-z_][A-Za-z0-9_.]*$`, no `_id`, no `..`, no
  leading/trailing `.` — dotted paths like `stats.hits` are legal) and
  `delta` must be an integral `Byte`/`Short`/`Integer`/`Long` — a
  fractional delta is `ERROR` because the response contract is the new
  value as `Long`. It then issues
  `findOneAndUpdate(eq("_id", id), Updates.inc(field, delta),
  new FindOneAndUpdateOptions().upsert(true).returnDocument(AFTER))`:
  `$inc` is atomic under the server-side document lock, a missing
  document is created as `{_id, field: delta}` (cold counters need no
  place-then-increment race), and the post-update document's field value
  — resolved through the shared dotted-path numeric extractor
  `extractTimeUs` — is returned as `ProcessingResult<Long>`. A `null`
  update result is `WARNING`; a non-numeric terminal value is `ERROR`.
- **Concurrency proof.** `UniversalUpsertIncrementRepositoryTest` runs 8
  threads × 250 increments against the `WriteTestFakes` in-memory
  collection (atomic per-key `compute`, same contract as the server
  document lock) and asserts the exact sum plus exactly one
  `findOneAndUpdate` call per increment — a read-modify-write
  implementation would lose updates and fail.

## Collection provisioning — `createCollection`

The `// COLLECTION PROVISIONING` method backs
`POST /infra-plane/universal/create-collection`: idempotent physical
namespace creation for collections that have no `Service_Model` grant yet
(bootstrap/provisioning path — the grant list cannot name a collection that
does not exist). Semantics verified against source:

- **Validation first.** `dataBaseName`/`collectionName` must be non-empty
  (`ERROR` otherwise) and every index-spec entry is parsed into a driver
  `IndexModel` **before** the factory is touched — a malformed spec can
  never half-provision a namespace.
- **Index spec shape.** Each `indexSpecs` entry must be a `Document` with a
  non-empty `keys` `Document` (passed through verbatim — `1`/`-1`/`"text"`/
  `"2dsphere"`/`"hashed"`/... are the driver's own vocabulary);
  `name`/`unique`/`sparse` must be string/boolean/boolean and
  `expireAfterSeconds` must be numeric (mapped to
  `IndexOptions.expireAfter(seconds, SECONDS)`); unknown keys are ignored.
  `null`/empty spec → empty model list → plain collection creation.
- **Idempotency lives in the factory.** `MongoCollectionFactory.createCollection`
  calls `MongoDatabase.createCollection` and treats server error **48
  (`NamespaceExists`)** as success; `createIndexes` then runs unconditionally
  because same-spec index creation is idempotent server-side — so a re-create
  both succeeds and still converges the index set. Null client
  (`MONGO_DB_USE=false`) → clean `"Mongo client is not available."` `ERROR`.
- **Different gate.** `Universal_Service.createCollection` uses
  `SecurityController.hasPermittionToCreateCollection` (service authorization
  and the `INFRA_PLANE_ADMIN_DATABASES` env allowlist), not the
  per-collection ACL —
  see [security-model.md](../../service/security-model.md).

## Security posture

`Universal_Controller` once carried the literal comment
`// TEMPORALLY NO SECURE LAYERS` (removed). Every operation routes
through `SecurityController.hasPermittionForActionInCollection` with the
**caller-supplied** `dataBaseName`/`collectionName`, so the caller's
`Service_Model.dataBases` permission map must explicitly grant the matching
`Permissions_Model` on that exact namespace — arbitrary namespaces are
reachable only where the service document grants them. The single exception
is `createCollection`, which cannot use the per-collection ACL (the target
does not exist yet) and is instead gated by the `INFRA_PLANE_ADMIN_DATABASES`
env allowlist — see
[Collection provisioning](#collection-provisioning--createcollection). The
full granular-access
treatment is owned by the [security model](../../service/security-model.md) and the endpoint
caveat note in [endpoints.md](../interfaces/endpoints.md#universal-controller).

## Module registration

Unlike the four fixed repositories, `Universal_RepositoryImpl` does **not**
self-register into `ModuleManager`'s typed registry — it is reachable only
through Spring constructor injection into `Universal_Service`.

## Related

- [repositories.md](../interfaces/repositories.md) — contract table and
  shared conventions.
- [services.md](../interfaces/services.md#universal_service-service) —
  `Universal_Service` permission mapping.
- [performance-module.md](performance-module.md) — the knobs behind
  `batchSize`.
- [mongo-collection-factory.md](mongo-collection-factory.md) — per-call
  namespace resolution.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
