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
  private `collection()` helper that first null-checks the `MongoDBModule`
  statics, `Universal_RepositoryImpl` with the caller-supplied namespace.
  Per-call resolution is self-healing: a namespace created after boot (or
  statics repopulated by `$ rb-modules`) resolves without rebuilding the
  beans, at the cost of a live existence probe per call. See
  [mongo-collection-factory.md](../components/mongo-collection-factory.md).
- Four of the five implementations self-register into core's typed module
  registry in their constructor:
  `ModuleManager.addModule(X_RepositoryInt.class, this)` — this is how
  `QuickEntitiesAccess` resolves them without Spring injection. A failed
  registration logs `LogStatus.ERROR` but does not abort construction.
  `Universal_RepositoryImpl` does **not** self-register.
- On successful writes the fixed repositories mirror the change into the
  matching `Saved*` in-RAM store (`SavedConfigs.update`, `SavedServices.delete`,
  …). `Saved*.update` is a no-op when the id is not already cached — a placed
  entity is **not** pre-warmed into the cache.

## Fixed-collection repositories

All four fixed repositories target the database named by
`MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` and the per-resource collection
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
| `place` | `(Config_Model config)` | `String` (null data) | `null` model → `ERROR`; `config.validate()` failure propagates its `ProcessingResult` log; duplicate `_id` → `WARNING` error; else `insertOne` + `SavedConfigs.update`. |
| `replaceById` | `(Config_Model config)` | `String` (null data) | Same validation; missing `_id` → `WARNING` error; else `replaceOne` + `SavedConfigs.update`. |
| `removeById` | `(String id)` | `String` (null data) | `null`/empty id → `ERROR`; missing document → `WARNING` error; else `deleteOne` + `SavedConfigs.delete`. |

### `Services_RepositoryInt` → `Services_RepositoryImpl`

Collection: `SERVICES_COLLECTION_NAME`. Document shape is the richest: nested
`dataBaseList` → `collectionList` permission maps and `ownedServiceReports`
are decoded into `DataBase_Model`/`Collection_Model`/`Report_Model` objects on
read and re-encoded on write.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String id)` | `Boolean` | Same shape as configs: `true`/`false` on `INFO` success; `null`/empty id → `ERROR`. |
| `fetchById` | `(String id)` | `Service_Model` | `isActive` defaults to `false` when the BSON field is absent (`getBoolean("isActive", false)`). Missing document → `WARNING`. Only `null` id is rejected — an **empty** string passes validation and simply reports "doesn't exist". |
| `place` | `(Service_Model service)` | `String` (null data) | `null` model → `WARNING` (not `ERROR` — inconsistent with siblings); `validate()` failure propagates; **no duplicate-`_id` pre-check** — a duplicate hits MongoDB's `_id` index and surfaces as `EXCEPTION`. |
| `replaceById` | `(Service_Model service)` | `String` (null data) | Same validation; **no existence pre-check** — `replaceOne` on a missing `_id` silently matches nothing and still returns `INFO` success. |
| `removeById` | `(String id)` | `String` (null data) | Only `null` id rejected (empty string passes); **no existence pre-check** — `deleteOne` on a missing `_id` still returns `INFO` success. |

### `ServiceReports_RepositoryInt` → `ServiceReports_RepositoryImpl`

Collection: `SERVICES_REPORTS_COLLECTION_NAME`.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String id)` | `Boolean` | **Quirk:** the not-found branch returns `ProcessingResult.error(LogStatus.INFO, …, false)` — `success=false` at `INFO` level, not a `success(false)`. Callers must check `getSuccess()`, not the log level. `null`/empty id → `ERROR`. |
| `fetchById` | `(String id)` | `ServiceReport_Model` | Maps `_id`, `isActive`, `owners`, `content`. Missing → `WARNING`; `null`/empty id → `ERROR`. |
| `place` | `(ServiceReport_Model serviceReport)` | `String` (null data) | `null` → `ERROR`; `validate()` propagates; duplicate `_id` → `WARNING`; `insertOne` + `SavedServiceReports.update`. |
| `replaceById` | `(ServiceReport_Model serviceReport)` | `String` (null data) | Same validation; missing `_id` → `WARNING`; `replaceOne` + `SavedServiceReports.update`. |
| `removeById` | `(String id)` | `String` (null data) | `null`/empty → `ERROR`; missing → `WARNING`; `deleteOne` + `SavedServiceReports.delete`. |

### `Tokens_RepositoryInt` → `Tokens_RepositoryImpl`

Collection: `TOKENS_COLLECTION_NAME`. Like its siblings it resolves the
collection per call through the factory — the former `private static
COLLECTION` handle (which could outlive a closed spring context) is gone.

| Method | Signature | `ProcessingResult` payload | Semantics |
|--------|-----------|----------------------------|-----------|
| `checkExistanceById` | `(String tokenId)` | `Boolean` | Same `true`/`false`-on-`INFO` shape; `null`/empty → `ERROR`. |
| `fetchById` | `(String tokenId)` | `Token_Model` | Decodes `allowedServices` embedded document into `Map<String, AllowedEndPoints_Model>`. Missing → `WARNING`; only `null` id rejected. |
| `place` | `(Token_Model token)` | `String` (null data) | `null` → `ERROR`; `validate()` propagates; **no duplicate-`_id` pre-check** (same Mongo `_id` collision behavior as services). Writes each `AllowedEndPoints_Model` instance under the `allowedEndPoints` key — see the documented write/read asymmetry in [data models](../../service/data-models.md) (Tokens collection section). |
| `replaceById` | `(Token_Model token)` | `String` | **Quirk:** success returns `ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.")` — `success=false` at `INFO` level. No existence pre-check; `SavedTokens.update` still runs. |
| `removeById` | `(String tokenId)` | `String` (null data) | `null`/empty → `ERROR`; no existence pre-check; `deleteOne` + `SavedTokens.delete`. |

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
| `place` | `(String dataBase, String collection, Document body)` | `String` (null data) | `null`/empty body or missing `_id` → `ERROR`; existing `_id` → `WARNING`; else `insertOne`. |
| `placeMany` | `(String dataBase, String collection, List<Document> bodies)` | `String` (null data) | Chunked unordered `bulkWrite` of `InsertOneModel`s. Does **not** pre-check `_id` presence or duplicates. |
| `replaceById` | `(String dataBase, String collection, Document body)` | `String` (null data) | Requires `_id` in body; `replaceOne` with no existence check. |
| `replaceManyById` | `(String dataBase, String collection, List<Document> bodies)` | `String` (null data) | Validates **every** body has a non-empty `_id` up front (`ERROR` naming the offending index), then chunked unordered `bulkWrite` of `ReplaceOneModel`s. |
| `upsertById` | `(String dataBase, String collection, Document body)` | `String` (the upserted id) | Single atomic `replaceOne({_id}, body, {upsert: true})` — whole-document replace-or-insert with no exist-check pre-pass; same `_id` validation as `place`/`replaceById`. See [universal-repository.md](../components/universal-repository.md#atomic-writes--upsertbyid--incrementfield). |
| `incrementField` | `(String dataBase, String collection, String id, String field, Number delta)` | `Long` (the new field value) | Single atomic `findOneAndUpdate({_id}, {$inc}, {upsert: true, returnDocument: AFTER})`; integral `delta` only; `field` is a validated BSON path (no `_id`, no `..`/edge dots); missing doc created as `{_id, field: delta}`. |
| `removeById` | `(String dataBase, String collection, String id)` | `String` (null data) | `deleteOne`; no existence check — deleting a missing id still succeeds. |
| `removeManyById` | `(String dataBase, String collection, List<String> ids)` | `String` (null data) | Chunked `deleteMany(in("_id", …))`; success message includes the total deleted count. |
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

**Last verified:** 2.0.0-beta-01 — 2026-12-21
