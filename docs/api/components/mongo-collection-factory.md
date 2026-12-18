# MongoCollectionFactory — collection resolution

`MongoDBSetter.MongoCollectionFactory` is a `public static` nested class inside
`io.github.dp3510.infra_plane.setters.MongoDBSetter` (a Spring `@Configuration`).
It is the single point through which every repository obtains its
`MongoCollection<Document>` handle. This page covers the factory contract and
the `MongoClient` bean it wraps; connection parameters (host, port, auth, TLS)
are owned by the configuration docs.

**Source:** `setters/MongoDBSetter.java`
(`MongoCollectionFactory` at lines 152–181, `mongoClient()` at 36–69,
`mongoCollectionFactory()` bean at 147–150)
**Audience:** contributors

## Beans

| Bean | Type | Produced by | Notes |
|------|------|-------------|-------|
| `mongoClient` | `com.mongodb.client.MongoClient` | `MongoDBSetter.mongoClient()` (`@Bean`) | returns `null` (after logging `ERROR`) when `MongoDBModule.WERE_LOADED` is false; otherwise builds `MongoClientSettings` from `MONGO_DB_HOST`/`MONGO_DB_PORT`, enables SSL when core `NetworkModule.SSL_ENABLED`, loads trust/key stores for TLS/mTLS, and attaches `MongoCredential` only when `MONGO_DB_AUTH` is true **and** all three secrets (`MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`) exist in the `LxSecretStoreInt` secret manager. Secret `char[]` material is wiped after use (`Arrays.fill(…, '\0')` in the SSL-context builder). |
| `mongoCollectionFactory` | `MongoDBSetter.MongoCollectionFactory` | `MongoDBSetter.mongoCollectionFactory(MongoClient)` (`@Bean`) | thin wrapper holding the client; injected into all five repository constructors. |

## `MongoCollectionFactory` contract

| Method | Signature | Behavior |
|--------|-----------|----------|
| `collectionExistenceCheck` | `(String dataBaseName, String collectionName)` → `boolean` | `false` on `null` args; otherwise lists **all** database names (`client.listDatabaseNames()`), then all collection names in the matched database (`listCollectionNames()`), and returns `true` only when both are present. Never creates anything. |
| `getCollection` | `(String dataBaseName, String collectionName)` → `ProcessingResult<MongoCollection<Document>>` | Runs the existence check; on success returns the handle with `LogStatus.INFO`; on failure returns `ProcessingResult.error(LogStatus.INFO, "Collection […] in data base […] doesn't exist.")` — note **`INFO`, not `WARNING`/`ERROR`**, so a missing namespace surfaces as `success=false` at info level. |

## How repositories use it

- **Fixed repositories** (`Configs_`, `Services_`, `ServiceReports_`,
  `Tokens_RepositoryImpl`) call `getCollection` **once in the constructor**
  with `MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` + the per-resource
  collection constant, then cache the handle in a `MongoCollection<Document>`
  field. The constructor calls `.getData()` **without checking
  `getSuccess()`** — if the namespace does not exist at boot, `COLLECTION`
  is `null` and the first repository call throws `NullPointerException`,
  which the method-level try/catch converts to `LogStatus.EXCEPTION`.
- **`Universal_RepositoryImpl`** keeps the factory as a field and calls
  `getCollection(dataBaseName, collectionName)` **per operation**, propagating
  the factory's `ProcessingResult` error verbatim when the caller-supplied
  namespace is absent. See
  [universal-repository.md](universal-repository.md).

## Behavioral notes

- **Existence check is live, not cached.** `getCollection` re-lists database
  and collection names on every call, so a namespace created after boot
  becomes resolvable without restart — but each universal call pays two
  metadata round-trips.
- **No namespace creation.** There is no `createCollection` anywhere in the
  factory or repositories; missing namespaces are always an error result.
- **MongoDB is optional at the module level.** `MongoDBModule.WERE_LOADED`
  gates client creation; when MongoDB is disabled the `mongoClient` bean is
  `null` and repository beans would fail construction — in practice the L2
  boot fails earlier on the env-loader path.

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

**Last verified:** 2.0.0-beta-01 — 2026-12-18
