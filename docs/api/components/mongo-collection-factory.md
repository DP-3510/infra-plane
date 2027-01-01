# MongoCollectionFactory — collection resolution

`MongoDBSetter.MongoCollectionFactory` is a `public static` nested class inside
`io.github.dp3510.infra_plane.setters.MongoDBSetter` (a Spring `@Configuration`).
It is the single point through which every repository obtains its
`MongoCollection<Document>` handle. This page covers the factory contract and
the `MongoClient` bean it wraps; connection parameters (host, port, auth, TLS)
are owned by the configuration docs.

**Source:** `setters/MongoDBSetter.java`
(`MongoCollectionFactory` at lines 204–270, `mongoClient()` at 36–99,
`mongoCollectionFactory()` bean at 191–202)
**Audience:** contributors

## Beans

| Bean | Type | Produced by | Notes |
|------|------|-------------|-------|
| `mongoClient` | `com.mongodb.client.MongoClient` | `MongoDBSetter.mongoClient()` (`@Bean`) | **degraded mode:** returns `null` (after logging `ERROR`, never throws) when `MongoDBModule.wereLoaded()` is false, `MONGO_DB_USE` is not `true`, host/port are null, the SSL context cannot be built (SSL/mTLS enabled but trust/key store or password missing/failing), `MONGO_DB_AUTH=true` but any of the three auth secrets is absent (`LogStatus.SECURITY`), or the credential cannot be built. Otherwise builds `MongoClientSettings` from `MONGO_DB_HOST`/`MONGO_DB_PORT`, enables SSL when core `NetworkModule.SSL_ENABLED`, loads trust/key stores for TLS/mTLS, and attaches `MongoCredential` when `MONGO_DB_AUTH` is true and all three secrets exist. Secret `char[]` material is wiped after use (`Arrays.fill(…, '\0')` in the SSL-context builder). |
| `mongoCollectionFactory` | `MongoDBSetter.MongoCollectionFactory` | `MongoDBSetter.mongoCollectionFactory(ObjectProvider<MongoClient>)` (`@Bean`) | wraps `mongoClientProvider.getIfAvailable()` — an absent or `null` client yields a factory with `client == null`, so the context still launches in degraded mode; injected into all five repository constructors. |

## `MongoCollectionFactory` contract

| Method | Signature | Behavior |
|--------|-----------|----------|
| `isClientAvailable` | `()` → `boolean` | `true` iff the wrapped `MongoClient` is non-null. Cheap probe used by `$ mongo-status`. |
| `checkConnection` | `()` → `ProcessingResult<Boolean>` | `ERROR` when the client is null; otherwise runs `client.listDatabaseNames()` as a live probe — `success(true)` on pass, `EXCEPTION` error on transport failure. |
| `collectionExistenceCheck` | `(String dataBaseName, String collectionName)` → `boolean` | `false` on null client/args or any exception; otherwise lists **all** database names (`client.listDatabaseNames()`), then all collection names in the matched database (`listCollectionNames()`), and returns `true` only when both are present. Never creates anything. |
| `getCollection` | `(String dataBaseName, String collectionName)` → `ProcessingResult<MongoCollection<Document>>` | `ERROR` when the client is null or either name is null; runs the existence check per call; on success returns the handle (`successWithoutOutput`, `INFO` — no per-request log spam); on a missing namespace returns `ProcessingResult.error(LogStatus.WARNING, "Collection […] in data base […] doesn't exist.")` — **`WARNING`**, upgraded from the previous `INFO`. |
| `getGridFSBucket` | `(String dataBaseName, String collectionName)` → `ProcessingResult<GridFSBucket>` | `ERROR` when the client is null or either name is null; `WARNING` on a missing namespace (same existence check as `getCollection`); on success lazily ensures the **unique** index `metadata_artifactId_unique` on `<collectionName>_fs.files` `metadata.artifactId` (cached per `dataBase.collection` in `ensuredGridFSIndexes` — only successful ensures are cached, failures retry next call) and returns `GridFSBuckets.create(db, "<collectionName>_fs")`. Backs the five universal `*-binary` endpoints — see [universal-repository.md](universal-repository.md#binary-artifacts--gridfs). |
| `createCollection` | `(String dataBaseName, String collectionName, List<IndexModel> indexModels)` → `ProcessingResult<Boolean>` | `ERROR` when the client is null or either name is null/empty; calls `MongoDatabase.createCollection` treating server error **48 (`NamespaceExists`)** as success (idempotent re-create), then `createIndexes(indexModels)` when the list is non-empty (same-spec index creation is idempotent). Used only by the env-allowlist-gated `POST /universal/create-collection` — see [universal-repository.md](universal-repository.md#collection-provisioning--createcollection). |

## How repositories use it

- **All five repositories** keep the factory as a `private final` field and
  resolve the collection **per call** — the fixed repositories
  (`Configs_`, `Services_`, `ServiceReports_`, `Tokens_RepositoryImpl`)
  through a private `collection()` helper that captures the
  `MongoDBModule.config()` snapshot once per call and calls
  `FACTORY.getCollection(config.getInfrastructureDataBaseName(),
  <collection>)`;
  `Universal_RepositoryImpl` calls `getCollection(dataBaseName,
  collectionName)` per operation with the caller-supplied namespace. Every
  call propagates the factory's `ProcessingResult` error verbatim on
  failure — a null client, unloaded config, or absent namespace surfaces as
  a clean error result, never a `NullPointerException`.
- **Self-healing:** because resolution is per call, a namespace created
  after boot (or the `MongoDBModule` configuration republished by a
  `$ rb-modules` rebuild) becomes usable without reconstructing the
  repository beans.
  Cost: the first probe of a namespace pays the factory's live existence
  check (two metadata round-trips); positive results are then cached in a
  bounded TTL/size map (`MongoCollectionFactory`'s namespace cache, knobs
  `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` default `300000` /
  `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` default `4096`, `-1` unlimited,
  `0` disables) so repeat calls skip the catalog scan. Only
  **verified-existing** namespaces are cached — misses and probe
  exceptions are never cached, so a deleted-then-recreated collection
  re-probes after the TTL. See
  [universal-repository.md](universal-repository.md).
- `Tokens_RepositoryImpl` no longer caches a `static COLLECTION` — the
  former process-static handle that could outlive a closed context is gone.

## Behavioral notes

- **Existence check is positive-cached.** `getCollection` still verifies a
  namespace live on first sight (and after cache expiry), but repeat calls
  within the TTL hit the bounded cache instead of re-listing — a namespace
  created after boot becomes resolvable without restart either way.
- **Namespace creation exists but is allowlist-gated.** `createCollection`
  (added for `POST /universal/create-collection`) is the only creation path;
  it is reachable solely through `Universal_Service.createCollection`, which
  requires the `INFRA_PLANE_ADMIN_DATABASES` env allowlist match in addition
  to service authorization — and, when the target is a configured management
  namespace, `INFRA_PLANE_MANAGEMENT_WRITERS` membership as well. Every other repository method still treats a
  missing namespace as an error result.
- **MongoDB unavailable is a degraded run mode, not a boot failure.** With
  `MONGO_DB_USE=false` (or any client-build failure) `mongoClient()` returns
  `null`, the factory bean still exists with a null client, repository beans
  construct normally, and every mongo-backed call fails per-request with a
  `ProcessingResult` error. `$ mongo-status` reports the state
  (`CLIENT_AVAILABLE`/`CONNECTION`/per-collection rows); `$ rl-*` reloads
  refuse up front. See
  [../../operations/known-issues.md](../../operations/known-issues.md).

## Related

- [repositories.md](../interfaces/repositories.md) — the consumers.
- [universal-repository.md](universal-repository.md) — per-call namespace
  resolution and batching.
- [Data models](../../service/data-models.md#namespace-resolution) — the env
  vars that populate `MongoDBModule` and the namespace table.
- Configuration reference for `MONGO_DB_*` vars:
  [reference/configuration/](../../reference/configuration/) /
  [arguments pages](../../2.0.0/arguments/mongodb/MONGO_DB_HOST.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
