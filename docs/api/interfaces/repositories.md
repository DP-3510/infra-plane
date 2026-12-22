# Repository contracts

Internal contract reference for infra-plane's persistence layer: the five
`*_RepositoryInt` interfaces under
`io.github.dp3510.infra_plane.repositories.interfaces` and their Spring
`@Repository` implementations under `repositories/implementations/`. These are
**not** HTTP endpoints — they are the Java contracts the `@Service` layer calls
after `SecurityController` authorization succeeds. REST callers never see them
directly; see [endpoints.md](endpoints.md) for the HTTP surface.

**Source:** `repositories/interfaces/*_RepositoryInt.java`,
`repositories/implementations/*_RepositoryImpl.java`,
`setters/MongoDBSetter.java`, `modules/MongoDBModule.java`
**Audience:** contributors, SDK integrators embedding infra-plane modules

## Shared contract conventions

- Every method returns `io.github.dp3510.core.tools.debugging.ProcessingResult<T>`.
  `place`/`replaceById`/`removeById` return `ProcessingResult<String>` whose
  `data` payload is `null` on success — only the log message carries
  information.
- Repositories perform **no authorization**. Permission checks live one layer
  up in the `@Service` classes; see [services.md](services.md).
- Every repository stores the `MongoDBSetter.MongoCollectionFactory` as a
  `private final` field and resolves the `MongoCollection<Document>` **per
  call** through `FACTORY.getCollection(...)` — the fixed repositories via a
  private `collection()` helper that captures the immutable
  `MongoDBModule.config()` snapshot once per call, `Universal_RepositoryImpl`
  with the caller-supplied namespace.
  Per-call resolution is self-healing: a namespace created after boot (or
  the configuration snapshot republished by `$ rb-modules`) resolves without
  rebuilding the beans. Positive namespace-existence results are cached in a
  bounded TTL/size-limited map (`INFRA_PLANE_COLLECTION_CACHE_TTL_MS` /
  `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE`), so repeat calls skip the
  `listDatabaseNames`/`listCollectionNames` catalog scan; negatives are
  never cached. See
  [mongo-collection-factory.md](../components/mongo-collection-factory.md).
- Four of the five implementations self-register into core's typed module
  registry in their constructor:
  `ModuleManager.addModule(X_RepositoryInt.class, this)` — this is how
  `QuickEntitiesAccess` resolves them without Spring injection. A failed
  registration logs `LogStatus.ERROR` but does not abort construction.
  `Universal_RepositoryImpl` does **not** self-register.
- Write-through cache ordering (audit hardening): `replaceById`/`removeById`
  **evict** the `Saved*` entry *before* the Mongo op and again after commit
  (closing the read-through re-warm hole) — the next `QuickEntitiesAccess`
  fetch repopulates from the DB, so a failed write self-heals instead of
  serving stale data. `place` keeps write-then-`Saved*.update`, which
  replaces an already-cached entry and no-ops for uncached ids — a placed
  entity is **not** pre-warmed into the cache. Every write path is honest:
  the unique `_id` index is the atomic guard (`DuplicateKeyException` →
  `WARNING`, no find-then-insert pre-check), and `replaceOne`/`deleteOne`
  matched/deleted counts of `0` return `WARNING` instead of false success.

## Fixed-collection repositories

All four fixed repositories target the database named by
`MongoDBModule.config().getInfrastructureDataBaseName()` and the per-resource collection
constant (`SERVICES_COLLECTION_NAME`, `CONFIGS_COLLECTION_NAME`,
`SERVICES_REPORTS_COLLECTION_NAME`, `TOKENS_COLLECTION_NAME`), populated
by `MongoDBModule_EnvLoader` at boot and re-populated on every `$ rb-modules`
rebuild. BSON field shapes are documented in
[data models](../../service/data-models.md).

### `Configs_RepositoryInt` → `Configs_RepositoryImpl`

Collection: `CONFIGS_COLLECTION_NAME`.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String id)` | `Boolean` | `true` if a document with `_id == id` exists; `false` otherwise (both `success`, `INFO`). `null`/empty id → `ERROR`. |
| `fetchById` | `(String id)` | `Config_Model` | Maps `_id`, `isActive`, `owners`, `content`. Missing document → `WARNING` error `"doesn`t exist."`. `null`/empty id → `ERROR`. |
| `fetchByIds` | `(List<String> ids)` | `List<Config_Model>` | Chunked `find(in("_id", …))` per `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`; missing ids are simply absent. `null`/empty → `ERROR`. |
| `place` | `(Config_Model config)` | `String` (null data) | `null` model → `ERROR`; `config.validate()` failure propagates its `ProcessingResult` log; **no existence pre-check** — the unique `_id` index is the atomic guard, `DuplicateKeyException` → `WARNING`; else `insertOne` + `SavedConfigs.update` (write-then-cache; uncached ids are not pre-warmed). |
| `replaceById` | `(Config_Model config)` | `String` (null data) | Same validation; `SavedConfigs.delete` evicts **before** the write and again after commit; `replaceOne` matched-count `0` → `WARNING` (no false success). |
| `removeById` | `(String id)` | `String` (null data) | `null`/empty id → `ERROR`; `SavedConfigs.delete` evicts before/after; `deleteOne` deleted-count `0` → `WARNING`. |

### `Services_RepositoryInt` → `Services_RepositoryImpl`

Collection: `SERVICES_COLLECTION_NAME`. Document shape is the richest: nested
`dataBaseList` → `collectionList` permission maps and `ownedServiceReports`
are decoded into `DataBase_Model`/`Collection_Model`/`Report_Model` objects on
read and re-encoded on write.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String id)` | `Boolean` | Same shape as configs: `true`/`false` on `INFO` success; `null`/empty id → `ERROR`. |
| `fetchById` | `(String id)` | `Service_Model` | `isActive` defaults to `false` when the BSON field is absent (`getBoolean("isActive", false)`). Missing document → `WARNING`. Only `null` id is rejected — an **empty** string passes validation and simply reports "doesn't exist". |
| `fetchByIds` | `(List<String> ids)` | `List<Service_Model>` | Same chunked batch fetch; missing ids absent from the result. |
| `place` | `(Service_Model service)` | `String` (null data) | `null` model → `WARNING` (not `ERROR` — inconsistent with siblings); `validate()` failure propagates; **no duplicate-`_id` pre-check** — `DuplicateKeyException` → `WARNING`. |
| `replaceById` | `(Service_Model service)` | `String` (null data) | Same validation; evict-before/post-commit `SavedServices.delete`; `replaceOne` matched-count `0` → `WARNING`. |
| `removeById` | `(String id)` | `String` (null data) | Only `null` id rejected (empty string passes); evict-before/post-commit `SavedServices.delete`; `deleteOne` deleted-count `0` → `WARNING`. |

### `ServiceReports_RepositoryInt` → `ServiceReports_RepositoryImpl`

Collection: `SERVICES_REPORTS_COLLECTION_NAME`.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String id)` | `Boolean` | **Quirk:** the not-found branch returns `ProcessingResult.error(LogStatus.INFO, …, false)` — `success=false` at `INFO` level, not a `success(false)`. Callers must check `getSuccess()`, not the log level. `null`/empty id → `ERROR`. |
| `fetchById` | `(String id)` | `ServiceReport_Model` | Maps `_id`, `isActive`, `owners`, `content`. Missing → `WARNING`; `null`/empty id → `ERROR`. |
| `fetchByIds` | `(List<String> ids)` | `List<ServiceReport_Model>` | Same chunked batch fetch; missing ids absent from the result. |
| `place` | `(ServiceReport_Model serviceReport)` | `String` (null data) | `null` → `ERROR`; `validate()` propagates; `DuplicateKeyException` → `WARNING`; `insertOne` + `SavedServiceReports.update`. |
| `replaceById` | `(ServiceReport_Model serviceReport)` | `String` (null data) | Same validation; evict-before/post-commit `SavedServiceReports.delete`; matched-count `0` → `WARNING`. |
| `removeById` | `(String id)` | `String` (null data) | `null`/empty → `ERROR`; evict-before/post-commit `SavedServiceReports.delete`; deleted-count `0` → `WARNING`. |

### `Tokens_RepositoryInt` → `Tokens_RepositoryImpl`

Collection: `TOKENS_COLLECTION_NAME`. Like its siblings it resolves the
collection per call through the factory — the former `private static
COLLECTION` handle (which could outlive a closed spring context) is gone.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String tokenId)` | `Boolean` | Same `true`/`false`-on-`INFO` shape; `null`/empty → `ERROR`. |
| `fetchById` | `(String tokenId)` | `Token_Model` | Decodes `allowedServices` embedded document into `Map<String, AllowedEndPoints_Model>`. Missing → `WARNING`; only `null` id rejected. |
| `fetchByIds` | `(List<String> ids)` | `List<Token_Model>` | Same chunked batch fetch; missing ids absent from the result. |
| `place` | `(Token_Model token)` | `String` (null data) | `null` → `ERROR`; `validate()` propagates; **no duplicate-`_id` pre-check** — `DuplicateKeyException` → `WARNING`. Writes each `AllowedEndPoints_Model` instance under the `allowedEndPoints` key — see the documented write/read asymmetry in [data models](../../service/data-models.md) (Tokens collection section). |
| `replaceById` | `(Token_Model token)` | `String` | `validate()` propagates; evict-before/post-commit `SavedTokens.delete`; `replaceOne` matched-count `0` → `WARNING`; success returns `success(INFO, "Token replaced by id successfully.")` — the former `error(INFO)` false-failure was fixed. |
| `removeById` | `(String tokenId)` | `String` (null data) | `null`/empty → `ERROR`; evict-before/post-commit `SavedTokens.delete`; deleted-count `0` → `WARNING`. |

## `Universal_RepositoryInt` → `Universal_RepositoryImpl`

Arbitrary-namespace contract: every method takes caller-supplied
`(String dataBase, String collection, …)` and resolves the collection per call
through `MongoCollectionFactory.getCollection`. A missing database/collection
propagates the factory's `ProcessingResult` error (`LogStatus.INFO`,
`"Collection […] doesn't exist."`). Bodies are raw `org.bson.Document` — there
is no model validation. Full operational detail (batching, `_id` rules,
endpoint mapping) is on [universal-repository.md](../components/universal-repository.md);
the contract surface is:

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String dataBase, String collection, String id)` | `Boolean` | `true`/`false` on `INFO`; **not-found returns `error(INFO, false)`** — same quirk as `ServiceReports_RepositoryImpl`. |
| `checkExistanceManyById` | `(String dataBase, String collection, List<String> ids)` | `HashMap<String, Boolean>` | Pre-seeds every id → `false`, then flips found ids → `true` via chunked `in("_id", …)` queries. `null`/empty `ids` → `ERROR`. |
| `fetchById` | `(String dataBase, String collection, String id)` | `Document` | Missing document → `error(INFO, "No data found.")` — `success=false` at `INFO`. |
| `fetchManyById` | `(String dataBase, String collection, List<String> ids)` | `List<Document>` | Chunked `in` queries concatenated; **order is not guaranteed** to match the input `ids` order. |
| `fetchIdsByTimeRange` | `(String dataBase, String collection, TimeRangeScanRequest request)` | `TimeRangeIdsPage` (`ids`, `nextCursor`, `hasMore`) | One indexed range query per page over a validated numeric `timeField`; `_id`+`timeField` projection; shares `scanByTimeRange` with the docs variant. See [universal-repository.md](../components/universal-repository.md#time-range-scan--lazy-index-ensure). |
| `fetchDocsByTimeRange` | `(String dataBase, String collection, TimeRangeScanRequest request)` | `TimeRangeDocumentsPage` (`documents`, `nextCursor`, `hasMore`) | Same scan core, unprojected full `Document`s. |
| `countByTimeRange` | `(String dataBase, String collection, TimeRangeScanRequest request)` | `Long` | `countDocuments` over the same validated `gte(fromInclusive)`/`lt(toExclusive)` filter (shared `resolveTimeRangeBounds`); shares the lazy scan-index ensure; `limit`/`cursor` ignored. |
| `place` | `(String dataBase, String collection, Document body)` | `String` (null data) | `null`/empty body or missing `_id` → `ERROR`; **no find pre-check** — the single `insertOne` is the atomic guard, `DuplicateKeyException` → `WARNING`. |
| `placeMany` | `(String dataBase, String collection, List<Document> bodies)` | `String` (null data) | Per-doc `_id` validation up front (whole-request `WARNING` with offender count, zero writes on reject); chunked **ordered** `bulkWrite` of `InsertOneModel`s — an all-duplicate-key failure reports `WARNING` with the honest committed prefix, mixed/generic failures `EXCEPTION`. |
| `replaceById` | `(String dataBase, String collection, Document body)` | `String` (null data) | Requires `_id` in body; `replaceOne` with no existence check. |
| `replaceManyById` | `(String dataBase, String collection, List<Document> bodies)` | `String` (null data) | Validates **every** body has a non-empty `_id` up front (`ERROR` naming the offending index), then chunked **ordered** `bulkWrite` of `ReplaceOneModel`s with committed-prefix reporting on partial failure. |
| `upsertById` | `(String dataBase, String collection, Document body)` | `String` (the upserted id) | Single atomic `replaceOne({_id}, body, {upsert: true})` — whole-document replace-or-insert with no exist-check pre-pass; same `_id` validation as `place`/`replaceById`. See [universal-repository.md](../components/universal-repository.md#atomic-writes--upsertbyid--incrementfield). |
| `incrementField` | `(String dataBase, String collection, String id, String field, Number delta)` | `Long` (the new field value) | Single atomic `findOneAndUpdate({_id}, {$inc}, {upsert: true, returnDocument: AFTER})`; integral `delta` only; `field` is a validated BSON path (no `_id`, no `..`/edge dots); missing doc created as `{_id, field: delta}`. |
| `removeById` | `(String dataBase, String collection, String id)` | `String` (null data) | `deleteOne`; deleted-count `0` → `WARNING` naming the unmatched id. |
| `removeManyById` | `(String dataBase, String collection, List<String> ids)` | `String` (null data) | Chunked ordered `deleteMany(in("_id", …))`; partial failure reports the completed-chunk ids with an unknown-outcome caveat; success message includes the total deleted count. |
| `placeBinaryArtifact` | `(String dataBase, String collection, String artifactId, String contentType, String sha256, String metadataJson, boolean overwrite, Long contentLength, InputStream content)` | `String` (artifact id) | GridFS upload into bucket `<collection>_fs`; `artifactId`→`metadata.artifactId` resolution; duplicate → `WARNING` unless `overwrite`; `INFRA_PLANE_BINARY_MAX_BYTES` cap on declared length + streamed bytes; streams via `GridFSUploadStream` (O(chunk) RAM). See [universal-repository.md](../components/universal-repository.md#binary-artifacts--gridfs). |
| `fetchBinaryArtifact` | `(String dataBase, String collection, String artifactId)` | `BinaryArtifactDownload` | Open `GridFSDownloadStream` + length/contentType; missing → `WARNING`; caller owns closing the stream. |
| `fetchBinaryArtifactMetadata` | `(String dataBase, String collection, String artifactId)` | `Document` | GridFS file doc (`_id` locator, `filename`, `length`, `chunkSize`, `uploadDate`, `metadata`) — no payload; missing → `WARNING`. |
| `checkBinaryArtifactExistence` | `(String dataBase, String collection, String artifactId)` | `Boolean` | `success=true` with the boolean in both cases (no `INFO`-false quirk). |
| `removeBinaryArtifact` | `(String dataBase, String collection, String artifactId)` | `String` (null data) | `bucket.delete` of file + chunks; missing → `WARNING`. |
| `createCollection` | `(String dataBase, String collection, List<Document> indexSpecs)` | `String` (null data) | Idempotent namespace provisioning: validates names + index-spec shape (`{"keys":{...},"name"?,"unique"?,"sparse"?,"expireAfterSeconds"?}` per entry → `IndexModel`s), then delegates to `MongoCollectionFactory.createCollection` (`NamespaceExists` = success, `createIndexes` idempotent). See [universal-repository.md](../components/universal-repository.md#collection-provisioning--createcollection). |

## Wiring and module registration

```mermaid
flowchart LR
    subgraph Spring["Spring context"]
        F["MongoDBSetter.MongoCollectionFactory<br/>(@Bean, wraps MongoClient)"]
        R1["Configs_RepositoryImpl<br/>@Repository"]
        R2["Services_RepositoryImpl<br/>@Repository"]
        R3["ServiceReports_RepositoryImpl<br/>@Repository"]
        R4["Tokens_RepositoryImpl<br/>@Repository"]
        R5["Universal_RepositoryImpl<br/>@Repository"]
    end
    F --> R1 & R2 & R3 & R4 & R5
    R1 & R2 & R3 & R4 -.->|"ModuleManager.addModule(Int.class, this)"| MM["ModuleManager typed registry"]
    MM --> QEA["QuickEntitiesAccess<br/>fetchService/fetchConfig/<br/>fetchServiceReport/fetchToken"]
    SVC["@Service classes<br/>(constructor-injected Impl)"] --> R1 & R2 & R3 & R4 & R5
```

- The four fixed repositories self-register under their `*_RepositoryInt.class`
  key; `QuickEntitiesAccess` resolves them via `ModuleManager.requireModule`.
- `Universal_RepositoryImpl` is only reachable through Spring injection into
  `Universal_Service` — it has no typed-registry entry.
- Collection handles come from `MongoCollectionFactory.getCollection`, which
  verifies database **and** collection existence on every call and never
  creates namespaces; a null client or missing namespace propagates as a
  `ProcessingResult` error, not an exception. See
  [mongo-collection-factory.md](../components/mongo-collection-factory.md).

## Related

- [services.md](services.md) — the `@Service` layer that authorizes before
  calling these contracts.
- [endpoints.md](endpoints.md) — the REST surface that reaches the services.
- [universal-repository.md](../components/universal-repository.md) — batching
  and namespace-resolution detail for the universal contract.
- [Data models](../../service/data-models.md) — BSON shapes and the
  `allowedEndPoints` write/read asymmetry open question.
- [Saved entities](../../architecture/saved-entities.md) — the `Saved*` stores
  the repositories update on writes.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
