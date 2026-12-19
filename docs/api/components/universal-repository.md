# Universal repository — arbitrary-namespace operations

`Universal_RepositoryInt` / `Universal_RepositoryImpl`
(`repositories/interfaces/Universal_RepositoryInt.java`,
`repositories/implementations/Universal_RepositoryImpl.java`) is infra-plane's
generic MongoDB escape hatch: every method accepts a caller-supplied
`(dataBase, collection)` pair and operates on raw `org.bson.Document` bodies —
no entity model, no fixed namespace. It backs the ten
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
| Document `_id` | write bodies (`place`, `placeMany`, `replaceById`, `replaceManyById`) must contain a non-empty string `_id`; `place`/`replaceById` check the single body, `replaceManyById` validates **all** bodies up front and names the failing index, `placeMany` performs **no** `_id` validation |
| Duplicate handling | `place` pre-checks `find(_id)` → `WARNING` on duplicate; `placeMany` does no pre-check — duplicate `_id`s surface as bulk-write errors |
| Existence semantics | `checkExistanceById`/`fetchById` return `success=false` at `LogStatus.INFO` for missing documents (quirk shared with `ServiceReports_RepositoryImpl`); `removeById`/`replaceById` on missing ids succeed silently |
| Return payloads | `place`/`placeMany`/`replace*`/`remove*` return `ProcessingResult<String>` with `null` data on success; `checkExistanceManyById` returns `HashMap<String, Boolean>`; `fetchManyById` returns `List<Document>` in **unspecified order** |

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

## Security posture

`Universal_Controller.java:23` carries the literal comment
`// TEMPORALLY NO SECURE LAYERS`. In practice every operation still routes
through `SecurityController.hasPermittionForActionInCollection` with the
**caller-supplied** `dataBaseName`/`collectionName`, so the caller's
`Service_Model.dataBases` permission map must explicitly grant the matching
`Permissions_Model` on that exact namespace — arbitrary namespaces are
reachable only where the service document grants them. The full granular-access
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

**Last verified:** 2.0.0-beta-01 — 2026-12-19
