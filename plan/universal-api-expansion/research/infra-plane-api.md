# infra-plane — Universal API expansion research

## 1. Universal REST surface inventory

Base path: `/infra-plane/universal` (`EndPointModule.ROOT_END_POINT` + `UNIVERSAL_ROOT_ENDPOINT`, `modules/EndPointModule.java:9,65`).

File: `controllers/Universal_Controller.java` — all endpoints take headers `Request-Maker-Id` + `Auth-Clear-Key`, and query params `dataBaseName` + `collectionName`. Payloads travel in `@RequestBody` (even for reads/deletes — everything except the two replaces is POST).

| HTTP | Path | Controller method (line) | Body | Service method | Permission |
|---|---|---|---|---|---|
| POST | `/exist-by-id` | `chekExistanceById` (:32-45) | `String id` | `ProcessingResult<Boolean>` | READ |
| POST | `/exist-many-by-id` | `checkExistanceManyById` (:46-59) | `List<String> ids` | `ProcessingResult<HashMap<String,Boolean>>` | READ |
| POST | `/fetch-by-id` | `fetchById` (:62-75) | `String id` | `ProcessingResult<Document>` | READ |
| POST | `/fetch-many-by-id` | `fetchManyById` (:76-89) | `List<String> ids` | `ProcessingResult<List<Document>>` | READ |
| POST | `/place` | `place` (:92-105) | `Document` | `ProcessingResult<String>` | WRITE |
| POST | `/place-many` | `placeMany` (:106-119) | `List<Document>` | `ProcessingResult<String>` | WRITE |
| PUT | `/replace-by-id` | `replaceById` (:121-134) | `Document` (must contain `_id`) | `ProcessingResult<String>` | WRITE |
| PUT | `/replace-many-by-id` | `replaceManyById` (:135-148) | `List<Document>` | `ProcessingResult<String>` | WRITE |
| POST | `/remove-by-id` | `removeById` (:151-164) | `String id` | `ProcessingResult<String>` | DELETE |
| POST | `/remove-many-by-id` | `removeManyById` (:165-178) | `List<String> ids` | `ProcessingResult<String>` (message embeds deletedCount) | DELETE |

Endpoint name constants: `EndPointModule.java:68-81` (the "many" constants carry `// new` comments). There is **no** query/filter/list/status endpoint on universal — class header says `// TEMPORALLY NO SECURE LAYERS` (line 23, stale — security exists).

## 2. Security path

- Controller hashes `Auth-Clear-Key` → SHA-256 hex via `AuthHashSupport.hashAuthClearKey` (`tools/AuthHashSupport.java:18-34`, wraps `Parse.toSha256`); hash failure → `ProcessingResult.error(log)` returned directly.
- Every service method calls `SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, permission)` (`services/Universal_Service.java`, e.g. :37, :109, :184). Denial → `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")`.
- `SecurityController.hasPermittionForActionInCollection` (`security/SecurityController.java:116-125`): `isServiceAuthorized` (fetches `Service_Model` via `QuickEntitiesAccess.fetchService`, checks `isActive`, non-empty stored hash, constant-time compare via `AuthHashSupport.compareAuthHashes` using `MessageDigest.isEqual`, :55-79) then `ValidateAction.serviceToCollection` (`security/ValidateAction.java:17-73`) walks `service.getDataBases()` → matching `DataBase_Model.getDataBaseName()` → `Collection_Model.getCollectionName()` → `getPermissions().contains(required)`.
- `Permissions_Model` = enum {READ, WRITE, DELETE} (`models/service/Permissions_Model.java:7-11`). No finer-grained (e.g. QUERY/LIST) permission exists.
- **No universal endpoint bypasses collection permissions** — all 10 go through `hasPermittionForActionInCollection`. Note auth is service-level (service doc `authHashKey`), not token-level; `isAuthorizedTokenUsage` (:171-207) is only for the tokens controller flow.

## 3. Repository layer

`repositories/implementations/Universal_RepositoryImpl.java` (`@Repository`, ctor takes `MongoDBSetter.MongoCollectionFactory`, :55-59). Mongo ops used: `find(eq("_id",...)).first()` (:74, :144, :205), `find(in("_id", chunk)).into(list)` (:113, :178), `insertOne` (:208), `bulkWrite(InsertOneModel[], ordered(false))` (:243), `replaceOne` (:272), `bulkWrite(ReplaceOneModel[], ordered(false))` (:315), `deleteOne` (:339), `deleteMany(in("_id", ...))` (:371).

- **No sort/limit/skip/projection/aggregation, no `createIndex` anywhere in `src/main`** (confirmed: only `Collections.sort` in `SavedEntitiesReloadWorkload.java:78`; docs/service/data-models.md:99 also states "no repository calls `createIndex`").
- Batch chunking: `BatchingSupport.chunkRanges(size, batchSize)`; batch size from `performanceConfig().getUniversalBatchSize()` — `InfraPlanePerformanceModule.UNIVERSAL_BATCH_SIZE`, env `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`, default 1000, must be >=1 (`modules/InfraPlanePerformanceModule.java:41,55,101`). Cache resolved once via `InfraPlanePerformanceModule.resolve()`, reset by `resetPerformanceConfig()` (:387-389) invoked from `$ rb-modules`.
- **Doc-id assumption: `_id` is always a `String`** — extracted with `bodyDocument.getString("_id")` (:201, :268, :294), required non-null/non-empty for place/replace; filters always `eq("_id", String)`.
- Long design note at :31-48 explains why "many" ops are synchronous chunked loops, not execution-engine workloads — keep that contract for new endpoints.
- Interface `repositories/interfaces/Universal_RepositoryInt.java` mirrors the 10 methods (:13-26); new ops must be added there too.

## 4. Error/response conventions

- All layers return `io.github.dp3510.core.tools.debugging.ProcessingResult<T>`; REST returns it raw (no HTTP status mapping — errors are 200-with-payload).
- LogStatus usage: `SECURITY` access denied; `WARNING` expected-but-unusual (e.g. place duplicate :206); `ERROR` validation failures (null/empty id, ids, bodies; missing `_id`); `INFO` success and "not found" (fetchById miss is `ProcessingResult.error(LogStatus.INFO,"No data found.")` :145); `EXCEPTION` wraps caught exceptions. Success carries `ProcessingResult.success(LogStatus.INFO, msg, data)` or message-only.
- **No pagination convention** exists anywhere (no skip/limit usage).

## 5. Test conventions

- Tests mirror packages under `infra-plane/src/test/java/io/github/dp3510/infra_plane/...`. Surefire 3.7.0, JUnit 5 (`pom.xml:208-215`).
- **There are NO dedicated tests for `Universal_Controller`/`Universal_Service`, and no functional tests of the universal repo ops** — guarantees-registry docs mark repository wiring "partial" (`docs/testing/guarantees-registry.md:76`). Existing coverage touching it: `repositories/PerformanceConfigResetTest.java` (perf-config cache reset, constructs `Universal_RepositoryImpl` with a fake factory), `modules/InfraPlanePerformanceModule*Test`, `tools/BatchingSupportTest`.
- Fakes: `repositories/RepositoryTestFakes.java` — `proxyCollection(Document)` returns a `java.lang.reflect.Proxy` `MongoCollection` whose `find` yields a proxied `FindIterable` (`first()` → canned doc, `into(target)` → returns target arg unchanged, fluent methods self-return, write ops return null) plus `RecordingCollectionFactory extends MongoDBSetter.MongoCollectionFactory` recording `db.collection` call strings and allowing scripted results (:163-206), plus `captureMongoDBStatics/restoreMongoDBStatics` for `MongoDBModule` public statics (:209-238). New repo tests should reuse these proxies — but note `into()` currently returns the *empty* target list, so chunked-list tests may need fake extension.
- `SecurityControllerTest`, `AuthHashSupportTest`, `LazyCollectionResolutionTest` show the established JUnit-5 + proxy-fake pattern; jcstress tests live in `src/test/.../jcstress/` and run only via `-Pjcstress`.

## 6. Existing "query-ish" capability elsewhere

- `Configs_Service.fetchOwnedList` (`services/Configs_Service.java:130-156`) and `ServiceReports_Service.fetchOwnedList` (:132-) back `/configs/fetch-owned-list` and `/service-reports/fetch-owned-list` — they enumerate a service's `getOwnedConfigs()`/`getOwnedServiceReports()` and filter active + ownership via `QuickEntitiesAccess`/`Saved*` RAM caches — **no Mongo filter query**, still per-id lookups from ownership lists.
- `SecurityController.approve*OwnerShip` + `isAuthorizedTokenUsage` show intended ownership/endpoint scoping model for API evolution.

## 7. Build/verify

- Module: `infra-plane/` (no root pom). Buildable command: `mvn -B -ntp -f infra-plane/pom.xml clean verify` (spring-boot-starter-parent 4.2.0, `maven.compiler.release=21`, version `2.0.0-beta-01-SNAPSHOT`, depends on `io.github.dp3510.core:core:2.0.0-beta-01-SNAPSHOT` — install core first).
- jcstress profile: `mvn -f infra-plane/pom.xml -Pjcstress verify` (optional `-Djcstress.iters=1 -Djcstress.time=50`), results → `target/jcstress-results` (pom.xml:255-310).
- Docs gate mentioned by sibling repos; check `tools/docs/check-docs.sh` presence before doc edits.

### Key caveats for planning
- `_id` string-only contract is baked into every layer (filter `eq("_id", String)`, `getString("_id")`); an expansion supporting non-string `_id` would be a BC break.
- Any new universal endpoint must: add constant in `EndPointModule`, method in `Universal_Controller` (same header/param/body pattern + `AuthHashSupport` pre-hash), service method gated by `hasPermittionForActionInCollection` (permissions are only READ/WRITE/DELETE — a "query" needs a mapping decision), and a method on `Universal_RepositoryInt` + impl honoring `BatchingSupport.chunkRanges` + `performanceConfig()` (use `resetPerformanceConfig` pattern, no `resolve()` per request).
- No sort/limit/projection/index infra exists — a query endpoint introduces the first generic filter path; `RepositoryTestFakes` `FindIterable.into()` stub likely needs extending to return canned lists.
