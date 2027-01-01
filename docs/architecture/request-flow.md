# Request flow — HTTP to MongoDB

How one REST call travels through infra-plane: embedded web server →
`@RestController` → auth-hash → `@Service` → `SecurityController`
authorization → `@Repository` → MongoDB, with `ProcessingResult` propagation
back to the caller. Endpoint-by-endpoint reference lives in
[../api/interfaces/endpoints.md](../api/interfaces/endpoints.md); this page
covers the shared path every endpoint takes.

**Source:** `controllers/**`, `services/**`, `security/**`,
`repositories/**`, `tools/AuthHashSupport.java`, `tools/QuickEntitiesAccess.java`
**Audience:** contributors, SDK consumers

## Path overview

```mermaid
flowchart TD
    A["HTTP request under /infra-plane/*<br/>(embedded server, core NetworkModule port/SSL)"] --> B["@RestController handler<br/>binds Request-Maker-Id + Auth-Clear-Key headers, params/body"]
    B --> C{"AuthHashSupport.hashAuthClearKey(authClearKey)<br/>SHA-256 via core Parse.toSha256"}
    C -->|"null/empty or parse failure"| ERR1["ProcessingResult.error → response body"]
    C -->|"authHashKey"| D["@Service method(requestMakerId, authHashKey, ...)"]
    D --> E{"SecurityController check<br/>(per operation type)"}
    E -->|"collection CRUD: hasPermittionForActionInCollection"| G1["isServiceAuthorized + ValidateAction.serviceToCollection"]
    E -->|"config: hasAccessForConfig"| G2["isServiceAuthorized + approveConfigOwnerShip + config isActive"]
    E -->|"service report: hasAccessForServiceReport"| G3["isServiceAuthorized + approveServiceReportOwnerShip + report isActive + ValidateAction.serviceToServiceReport"]
    E -->|"token use: isAuthorizedTokenUsage"| G4["isServiceAuthorized + approveTokenOwnerShip + token isActive + allowedServices/allowedEndPoints"]
    G1 --> H{"authorized?"}
    G2 --> H
    G3 --> H
    G4 --> H
    H -->|"no"| ERR2["ProcessingResult.error(LogStatus.SECURITY, 'Access denied.')"]
    H -->|"yes"| I["@Repository method → MongoCollection&lt;Document&gt; CRUD"]
    I --> J[("MongoDB")]
    I --> K["ProcessingResult&lt;T&gt; serialized as response body"]
    ERR1 --> K
    ERR2 --> K
```

## Step details

### 1. Transport

The embedded server is core's network layer: port from
`NetworkModule.APP_PORT` (env `MAIN_MODULE_APP_PORT`), TLS/mTLS from core
`NetworkModule` SSL settings. All controllers are mounted under
`EndPointModule.ROOT_END_POINT = "/infra-plane"`.

### 2. Controller

Every **secured** handler — all endpoints under the five entity controllers
(`Services_Controller`, `Configs_Controller`, `Tokens_Controller`,
`ServiceReports_Controller`, `Universal_Controller`) — binds the same two
headers: `Request-Maker-Id` (the calling service's id) and `Auth-Clear-Key`
(the caller's clear credential), plus `@RequestParam`/`@RequestBody` payloads.
The first statement of each such handler is:

```java
ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
if (!authHashResult.getSuccess())
    return ProcessingResult.error(authHashResult.getLog());
```

`AuthHashSupport.hashAuthClearKey` SHA-256-hashes the clear key via core
`Parse.toSha256` (lowercase hex); only the hash (`authHashKey`) travels into the
service layer. A hashing failure short-circuits before any service call.

Exception: `Base_Controller.status()` (`GET /infra-plane/status`) is an
unauthenticated health endpoint — it binds no headers and calls
`Base_Service.status()` directly, returning core/app name, version, and port.

### 3. Service authorization (`security/SecurityController`)

Services call the static `SecurityController` facade first and return
`ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` on denial. Four
authorization shapes exist:

| Shape | Entry point | Checks (in order) |
|-------|-------------|-------------------|
| Collection CRUD (services, universal) | `hasPermittionForActionInCollection(id, authHashKey, dataBase, collection, Permissions_Model.READ/WRITE/DELETE)` | `isServiceAuthorized` → `ValidateAction.serviceToCollection` walks `Service_Model.dataBases → collections → permissions` |
| Config ownership | `hasAccessForConfig` | `isServiceAuthorized` → `approveConfigOwnerShip` (bidirectional `ownedConfigs`/`owners`) → config `isActive` |
| Service report | `hasAccessForServiceReport` | `isServiceAuthorized` → `approveServiceReportOwnerShip` → report `isActive` → `ValidateAction.serviceToServiceReport` |
| Token usage | `isAuthorizedTokenUsage` (via `Tokens_Service.approveAccessToEndPoint`) | `isServiceAuthorized` → `approveTokenOwnerShip` → token `isActive` → `token.allowedServices[requestMakerId].allowedEndPoints` contains the endpoint |

`isServiceAuthorized` resolves the caller through
`QuickEntitiesAccess.fetchService(id)` (saved-entities cache →
`Services_RepositoryInt.fetchById` → MongoDB on miss), requires
`service.getIsActive()` and a non-empty stored `authHashKey`, and compares
the stored hash to the presented hash in **constant time** via
`AuthHashSupport.compareAuthHashes` (`MessageDigest.isEqual`).

`Universal_Service` routes every operation through
`SecurityController.hasPermittionForActionInCollection` against the
caller-supplied `dataBaseName`/`collectionName` — write/provisioning calls
on configured management namespaces additionally require
`INFRA_PLANE_MANAGEMENT_WRITERS` membership, and Document-returning READs on
the services collection get `authHashKey` redacted. The granular-access
model is documented with the
[security model](../service/security-model.md).

### 4. Repository → MongoDB

Each `@Repository` resolves its `MongoCollection<Document>` **per call** via a
private `collection()` helper that captures the `MongoDBModule.config()`
snapshot and calls
`MongoDBSetter.MongoCollectionFactory.getCollection(
config.getInfrastructureDataBaseName(), <collection>)` — an unloaded config
or a failed probe yields an error result, never an NPE, and a namespace
created after boot (or refreshed by `$ rb-modules`/`$ spring-restart`)
becomes reachable without restart. CRUD uses
`find`/`insertOne`/`replaceOne`/`deleteOne` with `eq("_id", id)` filters;
`Universal_RepositoryImpl` chunks bulk ids/bodies with
`BatchingSupport.chunkRanges(size, batchSize)` where `batchSize` comes from
`InfraPlanePerformanceModule.UNIVERSAL_BATCH_SIZE` (default `1000`). Models are
hand-mapped between `Document` and the `*_Model` POJOs inside each repository.

### 5. `ProcessingResult` propagation

- Controllers return `ProcessingResult<T>` directly; Spring serializes it as
  the response body. No `@ResponseStatus`/exception mapping exists — denials
  and failures are `success=false` payloads whose `LogStatus` was already
  emitted to the log (`SECURITY` for authz denials, `ERROR` for failed
  preconditions, `WARNING` for not-found, `EXCEPTION` for caught throwables).
- Every service/repository method wraps its body in try/catch and converts
  exceptions to `ProcessingResult.error(LogStatus.EXCEPTION, ..., e)` —
  exceptions do not escape module internals.
- Cache side effects: entity reads for authorization go through
  `QuickEntitiesAccess` (see [saved-entities.md](saved-entities.md)); writes
  update or delete the matching `Saved*` entry.

## Related

- [module-orientation.md](module-orientation.md) — package map and Spring wiring.
- [saved-entities.md](saved-entities.md) — the `Saved*`/`QuickEntitiesAccess` cache on the read path.
- [boot-sequence.md](boot-sequence.md) — how `MongoDBSetter` and repositories come up.
- API endpoint reference: [api/interfaces/endpoints.md](../api/interfaces/endpoints.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
