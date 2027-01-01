# MongoDB Data Models

**Source:** `io.github.dp3510.infra_plane.models.*` (Java models) and
`io.github.dp3510.infra_plane.repositories.implementations.*` (BSON
serialization)
**API surface:** internal — models are exchanged over HTTP as JSON by the
controllers and persisted as `org.bson.Document`; see
[../api/](../api/) for the endpoint contracts (docs-09a)
**Audience:** contributors, integrators, operators inspecting the MongoDB
namespace

## Purpose

infra-plane persists four kinds of entities in MongoDB: **services** (the
callers), **configs**, **service reports**, and **tokens**. Every model in
`models/**` is a plain Java POJO; repositories do **not** use a POJO codec,
Gson, or Jackson for persistence — each `*_RepositoryImpl` hand-builds an
`org.bson.Document` field by field. This page documents the actual BSON wire
shape stored in MongoDB, which intentionally differs from the Java field
names for nested structures (e.g. `dataBases` → `dataBaseList`).

The same model classes also travel over HTTP as JSON request/response bodies;
the JSON shape follows the Java getters, not the BSON shape documented here.

## Namespace resolution

All four dedicated collections live in a single database whose name comes from
`INFRASTRUCTURE_DATA_BASE_NAME`; each collection name is its own env var. The
values are parsed by `MongoDBModule_EnvLoader.tryToLoad()` into the static
fields of `io.github.dp3510.infra_plane.modules.MongoDBModule`, then read
**per call** by each repository's private `collection()` resolver through
`MongoDBSetter.MongoCollectionFactory.getCollection(dataBaseName, collectionName)`.
Because resolution is lazy, a namespace created after boot — or a
`MongoDBModule` static refreshed by `$ rb-modules`/`$ spring-restart` —
becomes reachable without a code change; each call pays a live database +
collection existence probe (see
[../api/components/mongo-collection-factory.md](../api/components/mongo-collection-factory.md)).

| Env var | `MongoDBModule` field | MongoDB role | Parsed in |
|---------|----------------------|--------------|-----------|
| `MONGO_DB_USE` | `MONGO_DB_USE` | master switch — when `false` all dependent vars are skipped and cleared | `loaders/env/MongoDBModule_EnvLoader.java` |
| `MONGO_DB_HOST` / `MONGO_DB_PORT` | `MONGO_DB_HOST` / `MONGO_DB_PORT` | server address for `MongoClients.create(...)` in `MongoDBSetter.mongoClient()` | same |
| `MONGO_DB_AUTH` | `MONGO_DB_AUTH` | enables SCRAM credential when the three auth secrets exist | same |
| `INFRASTRUCTURE_DATA_BASE_NAME` | `INFRASTRUCTURE_DATA_BASE_NAME` | database holding all four dedicated collections | same |
| `SERVICES_COLLECTION_NAME` | `SERVICES_COLLECTION_NAME` | services documents | same |
| `CONFIGS_COLLECTION_NAME` | `CONFIGS_COLLECTION_NAME` | config documents | same |
| `SERVICES_REPORTS_COLLECTION_NAME` | `SERVICES_REPORTS_COLLECTION_NAME` | service report documents | same |
| `TOKENS_COLLECTION_NAME` | `TOKENS_COLLECTION_NAME` | token documents | same |

- Every variable above is **required when `MONGO_DB_USE=true`** and has **no
  default** — `tryToLoad()` fails the whole load if any parse fails, and
  `validate()` rejects null fields. See the per-variable pages under
  [../2.0.0/arguments/](../2.0.0/arguments/) for the verified contract.
- `MONGO_DB_AUTH=true` additionally requires the secrets
  `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`, loaded
  as `char[]` by `loaders/env/MongoDBSecrets_EnvLoader.java` into core's
  `LxSecretStoreInt`; env loading is skipped when Vault is enabled
  (`VaultModule.VAULT_USE`) or auth is disabled.
- `MongoCollectionFactory.getCollection()` **never creates** a namespace: it
  verifies the database and collection exist via `listDatabaseNames()` /
  `listCollectionNames()` and returns an error result otherwise
  (`setters/MongoDBSetter.java`). Namespaces are normally provisioned out of
  band; the single in-band exception is
  `MongoCollectionFactory.createCollection()`, reachable only through the
  env-allowlist-gated `POST /infra-plane/universal/create-collection`
  endpoint (`INFRA_PLANE_ADMIN_DATABASES` — see
  [../api/components/universal-repository.md](../api/components/universal-repository.md#collection-provisioning--createcollection)).
- The `Universal_RepositoryImpl` is the exception: it resolves **any**
  caller-supplied `dataBaseName`/`collectionName` pair through the same
  factory, so infra-plane can read/write arbitrary databases the deployment
  has granted it — bounded by the per-service `dataBaseList` permission grant
  described below.

## Collections overview

| MongoDB namespace | Repository | Java model | Write guard |
|-------------------|------------|------------|-------------|
| `<INFRASTRUCTURE_DATA_BASE_NAME>.<SERVICES_COLLECTION_NAME>` | `Services_RepositoryImpl` | `models/service/Service_Model.java` | `Service_Model.validate()` — all fields non-null |
| `<INFRASTRUCTURE_DATA_BASE_NAME>.<CONFIGS_COLLECTION_NAME>` | `Configs_RepositoryImpl` | `models/config/Config_Model.java` | `Config_Model.validate()` — `id`, `owners`, `content` non-null |
| `<INFRASTRUCTURE_DATA_BASE_NAME>.<SERVICES_REPORTS_COLLECTION_NAME>` | `ServiceReports_RepositoryImpl` | `models/service_report/ServiceReport_Model.java` | `ServiceReport_Model.validate()` — `id`, `owners`, `content` non-null |
| `<INFRASTRUCTURE_DATA_BASE_NAME>.<TOKENS_COLLECTION_NAME>` | `Tokens_RepositoryImpl` | `models/token/Token_Model.java` | `Token_Model.validate()` — `id`, `owners`, `allowedServicesMap` non-null |
| any existing `<db>.<collection>` | `Universal_RepositoryImpl` | `org.bson.Document` | body must be non-empty and contain a non-empty `_id` string |

`place` rejects duplicate `_id` where the repository checks first (configs,
service reports); services and tokens rely on the `_id` uniqueness constraint.

## Serialization rules

- Documents are built with `new Document().append(...)`; lookups always use
  `_id` (`eq("_id", id)`), so every document has a **string `_id`** — no
  ObjectId is ever generated.
- `Permissions_Model` (`models/service/Permissions_Model.java`) is an enum
  with exactly `READ`, `WRITE`, `DELETE`; it is persisted as its `toString()`
  name and restored with `Permissions_Model.valueOf(...)`.
- `content` fields (`Config_Model`, `ServiceReport_Model`) are
  `Map<String, Object>` stored as embedded documents of arbitrary shape.
- `Service_Model.authHashKey` and `Token_Model.id` are annotated
  `@Sensitive` (`io.github.dp3510.core.tools.security.Sensitive`) — the token
  `_id` is a hash, not the raw token.
- Nested collections in the Java models (`List<DataBase_Model>`,
  `Map<String, AllowedEndPoints_Model>`, `List<Report_Model>`) are **not**
  stored as typed subdocuments — they are flattened into embedded documents
  keyed by name/id (see each schema below).
- **Indexes and sharding:** none. No repository calls `createIndex`,
  `Indexes.*`, or any sharding helper — the only index is MongoDB's implicit
  unique `_id` index. All reads are `_id` lookups, so no secondary index is
  needed by the code as written.

## Document schemas

### Services collection — `Service_Model`

Source: `models/service/Service_Model.java`, serialized by
`Services_RepositoryImpl.place`/`replaceById`/`fetchById`.

| BSON field | BSON type | Required | Purpose | Example |
|------------|-----------|----------|---------|---------|
| `_id` | string | yes (`validate()`) | service identifier; also the `requestMakerId` used in auth checks | `"market-data-collector"` |
| `isActive` | bool | always written | service must be active for `isServiceAuthorized` | `true` |
| `authHashKey` | string | yes (`validate()`) | shared secret hash presented by the caller; `@Sensitive` | `"9f86d0…"` |
| `ownedConfigs` | array of string | yes (`validate()`); empty array written when null/empty | ids of `Config_Model` documents this service owns | `["app-settings"]` |
| `ownedServiceReports` | embedded document | yes (`validate()`); `{}` when none | map `reportId → [permission strings]` granting this service access to reports it owns | `{"nightly-stats": ["READ","WRITE"]}` |
| `ownedTokens` | array of string | yes (`validate()`); empty array written when null/empty | ids of `Token_Model` documents this service owns | `["tok-7f3a"]` |
| `dataBaseList` | embedded document | yes (`validate()`); `{}` written on replace | map `dataBaseName → {collectionList: {collectionName → [permission strings]}}` — the granular READ/WRITE/DELETE grant evaluated by `ValidateAction.serviceToCollection` | `{"app_db": {"collectionList": {"prices": ["READ","WRITE"]}}}` |

Note the two-level keying: `dataBaseList` keys are database names, each value
holds a `collectionList` subdocument keyed by collection name whose values are
permission-string arrays. Databases or collections with empty names are skipped
on write.

### Configs collection — `Config_Model`

Source: `models/config/Config_Model.java`, serialized by
`Configs_RepositoryImpl`.

| BSON field | BSON type | Required | Purpose | Example |
|------------|-----------|----------|---------|---------|
| `_id` | string | yes (`validate()`) | config identifier | `"app-settings"` |
| `isActive` | bool | always written | inactive configs fail `hasAccessForConfig` | `true` |
| `owners` | array of string | yes (`validate()`) | service ids allowed to access; checked by `SecurityController.approveConfigOwnerShip` (must also appear in the service's `ownedConfigs`) | `["market-data-collector"]` |
| `content` | embedded document | yes (`validate()`) | arbitrary key/value payload, `Map<String, Object>` | `{"retries": 3, "endpoint": "/v1"}` |

### Service reports collection — `ServiceReport_Model`

Source: `models/service_report/ServiceReport_Model.java`, serialized by
`ServiceReports_RepositoryImpl`.

| BSON field | BSON type | Required | Purpose | Example |
|------------|-----------|----------|---------|---------|
| `_id` | string | yes (`validate()`) | report identifier | `"nightly-stats"` |
| `isActive` | bool | always written | inactive reports fail `hasAccessForServiceReport` | `true` |
| `owners` | array of string | yes (`validate()`) | service ids allowed to access; checked by `approveServiceReportOwnerShip` (must also appear in the service's `ownedServiceReports`) | `["reporter-svc"]` |
| `content` | embedded document | yes (`validate()`) | arbitrary key/value payload, `Map<String, Object>` | `{"rows": 1024}` |

### Tokens collection — `Token_Model`

Source: `models/token/Token_Model.java`, serialized by
`Tokens_RepositoryImpl`.

| BSON field | BSON type | Required | Purpose | Example |
|------------|-----------|----------|---------|---------|
| `_id` | string | yes (`validate()`) | token hash (the `@Sensitive` id), not the raw token | `"b5bb9d…"` |
| `isActive` | bool | always written | inactive tokens fail `isAuthorizedTokenUsage` | `true` |
| `owners` | array of string | yes (`validate()`) | service ids allowed to use the token; checked by `approveTokenOwnerShip` (must also appear in the service's `ownedTokens`) | `["gateway-svc"]` |
| `allowedServices` | embedded document | yes (`validate()`); `{}` when empty | map `serviceId → {allowedEndPoints: ...}` — which calling services may use this token and on which endpoints; evaluated by `isAuthorizedTokenUsage` | `{"market-data-collector": {"allowedEndPoints": ["GET /v1/status"]}}` |

**Serialization caveat (verified against source):** on `place`/`replaceById`,
`Tokens_RepositoryImpl` appends the `AllowedEndPoints_Model` **instance**
itself under each service's `allowedEndPoints` key
(`allowedServiceDocument.append("allowedEndPoints", allowedServicesToEndPointsMap.get(key))`),
while `fetchById` decodes `allowedServices.<serviceId>.allowedEndPoints` as a
`List<String>` via `getList`. The intended stored shape is therefore
`{"allowedEndPoints": ["<endpoint>", ...]}` per service entry, matching the
example above; whether the model-instance write path round-trips correctly
depends on BSON codec resolution and is not covered by repository tests —
treat it as an open question before relying on token writes.

## Embedded (non-document) models

These classes never appear as top-level collections; they exist only inside
the documents above.

| Java class | Role | BSON representation |
|------------|------|---------------------|
| `models/service/Permissions_Model.java` | enum `READ`/`WRITE`/`DELETE` | string name inside permission arrays |
| `models/service/Report_Model.java` | `id` + `List<Permissions_Model>` | key + permission-array value inside `ownedServiceReports` |
| `models/service/DataBase_Model.java` | `dataBaseName` + `List<Collection_Model>` | key (db name) + `{collectionList: {...}}` value inside `dataBaseList` |
| `models/service/Collection_Model.java` | `collectionName` + `List<Permissions_Model>` | key (collection name) + permission-array value inside `collectionList` |
| `models/token/AllowedEndPoints_Model.java` | `List<String> allowedEndPoints` | intended `allowedEndPoints` array inside each `allowedServices.<serviceId>` entry — see caveat above |

## Relations

Ownership is **bidirectional by convention, not by foreign keys**: the
service document lists owned entity ids, and each owned document lists its
owner service ids in `owners`. `SecurityController` (`approveConfigOwnerShip`,
`approveServiceReportOwnerShip`, `approveTokenOwnerShip`) requires both sides
to agree before granting access. Collection-level access is granted by the
service's own `dataBaseList` permission map, not by the target collection.

```mermaid
erDiagram
    SERVICES ||--o{ CONFIGS : "ownedConfigs to _id"
    CONFIGS ||--o{ SERVICES : "owners to _id"
    SERVICES ||--o{ TOKENS : "ownedTokens to _id"
    TOKENS ||--o{ SERVICES : "owners to _id"
    SERVICES ||--o{ SERVICE_REPORTS : "ownedServiceReports to _id"
    SERVICE_REPORTS ||--o{ SERVICES : "owners to _id"
    SERVICES ||--o{ GRANTED_DATABASES : "dataBaseList embedded"
    GRANTED_DATABASES ||--o{ GRANTED_COLLECTIONS : "collectionList embedded"
    TOKENS ||--o{ ALLOWED_SERVICES : "allowedServices embedded"
    ALLOWED_SERVICES ||--o{ ALLOWED_ENDPOINTS : "allowedEndPoints embedded"

    SERVICES {
        string _id PK
        bool isActive
        string authHashKey
        string ownedConfigs
        string ownedServiceReports
        string ownedTokens
        string dataBaseList
    }
    CONFIGS {
        string _id PK
        bool isActive
        string owners
        string content
    }
    TOKENS {
        string _id PK
        bool isActive
        string owners
        string allowedServices
    }
    SERVICE_REPORTS {
        string _id PK
        bool isActive
        string owners
        string content
    }
    GRANTED_DATABASES {
        string dataBaseName
        string collectionList
    }
    GRANTED_COLLECTIONS {
        string collectionName
        string permissions
    }
    ALLOWED_SERVICES {
        string serviceId
        string allowedEndPoints
    }
    ALLOWED_ENDPOINTS {
        string endpoint
    }
```

`GRANTED_*` and `ALLOWED_*` are embedded subdocuments inside `SERVICES` and
`TOKENS` respectively — they are not separate collections. `UNIVERSAL`
access goes through `Universal_RepositoryImpl` against arbitrary
caller-named namespaces and has no dedicated document schema beyond a
required `_id`.

## Behavior notes

- Every repository method returns `ProcessingResult<T>`; `place`/`replaceById`
  run the model's `validate()` first and abort with the validator's `WARNING`
  log on failure. `isActive` is a primitive boolean and is never validated —
  it is always written.
- Reads tolerate missing optional subdocuments (`getList`/`get` null checks in
  `fetchById`), so older documents lacking e.g. `dataBaseList` still decode.
- Writes are full-document `insertOne`/`replaceOne` on `_id`; there is no
  partial update path.
- Successful writes also update the in-memory `Saved*` bounded caches
  (`tools/saved_entities/`) — see
  [../architecture/saved-entities.md](../architecture/saved-entities.md).

## Related

- [../api/](../api/) — REST endpoint reference (docs-09a)
- [../architecture/request-flow.md](../architecture/request-flow.md) — HTTP →
  controller → service → authz → repository → MongoDB path these documents
  serve
- [../architecture/saved-entities.md](../architecture/saved-entities.md) —
  the `Saved*` caches updated on every write
- [security-model.md](security-model.md) — how `dataBaseList`, `owners`, and
  `allowedServices` are enforced (docs-08b)
- [../2.0.0/arguments/collections/](../2.0.0/arguments/collections/) — per-variable
  namespace contract
- Source: `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/`,
  `.../repositories/implementations/`, `.../setters/MongoDBSetter.java`

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
