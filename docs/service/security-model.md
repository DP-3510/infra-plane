# Security Model — Granular Access Control

**Source:** `io.github.dp3510.infra_plane.security` (`SecurityController`,
`ValidateAction`), `io.github.dp3510.infra_plane.services.*`,
`io.github.dp3510.infra_plane.models.*`, `io.github.dp3510.infra_plane.tools.QuickEntitiesAccess`
**API surface:** [../api/interfaces/endpoints.md](../api/interfaces/endpoints.md),
[../api/interfaces/services.md](../api/interfaces/services.md),
[../api/components/security-controller.md](../api/components/security-controller.md)
(contract-level guard inventory — this page owns the model)
**Audience:** contributors, integrators provisioning services/tokens, operators
auditing access grants

## Purpose

infra-plane authorizes every REST call with a **granular, per-service access
model** persisted in MongoDB: each `Service_Model` document carries an
`authHashKey` credential, an `ownedConfigs`/`ownedServiceReports`/`ownedTokens`
list, and a `dataBaseList` map of `READ`/`WRITE`/`DELETE` grants per
collection. `SecurityController` is the single static facade that evaluates
these grants; the `@Service` layer calls it before every repository call and
returns `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` on
denial. This page documents the model end to end; the per-method contract
inventory lives in
[../api/components/security-controller.md](../api/components/security-controller.md).

## Credential chain

1. The caller sends `Request-Maker-Id` (its service id) and `Auth-Clear-Key`
   (clear credential) headers on every secured endpoint — see
   [../api/interfaces/endpoints.md](../api/interfaces/endpoints.md).
2. The controller hashes the clear key once via
   `AuthHashSupport.hashAuthClearKey` (SHA-256, lowercase hex — see
   [../api/components/auth-hash-support.md](../api/components/auth-hash-support.md));
   only the `authHashKey` travels into the service layer.
3. `SecurityController.isServiceAuthorized(id, authHashKey)` resolves the
   service through `QuickEntitiesAccess.fetchService(id)` (saved-entities
   cache → `Services_RepositoryInt.fetchById` → MongoDB on miss), requires
   `service.isActive`, and compares `service.authHashKey` to the presented
   hash (`SecurityController.java:101`).

All authorization entity reads go through `QuickEntitiesAccess`, so decisions
are served from the bounded `Saved*` caches whenever possible — see
[../api/components/quick-entities-access.md](../api/components/quick-entities-access.md)
and [../architecture/saved-entities.md](../architecture/saved-entities.md).
A cache/repository miss returns `null`, which every guard treats as denial
(the miss itself was already logged `WARNING` "does not exist" upstream).

## The `SecurityController` facade

Eight `public static boolean` methods (`security/SecurityController.java`);
`false` always means denied. Guards never throw and never mutate state.

| Method | Signature essentials | Check chain (in order) |
|--------|---------------------|------------------------|
| `isServiceAuthorized` | `(id, authHashKey)` | `authHashKey != null` → service fetchable → `isActive` → `authHashKey` equals stored hash |
| `hasPermittionForActionInCollection` | `(id, authHashKey, dataBase, collection, Permissions_Model)` | `isServiceAuthorized` → `ValidateAction.serviceToCollection` |
| `hasAccessForConfig` | `(serviceId, authHashKey, configId)` | `isServiceAuthorized` → `approveConfigOwnerShip` → config `isActive` |
| `hasAccessForServiceReport` | `(serviceId, authHashKey, serviceReportId, Permissions_Model)` | `isServiceAuthorized` → `approveServiceReportOwnerShip` → report `isActive` → `ValidateAction.serviceToServiceReport` — the strictest guard |
| `isAuthorizedTokenUsage` | `(requestMakerId, authHashKey, requestedEndPoint, tokenOwnerId, tokenId)` | `isServiceAuthorized(requestMakerId)` → `approveTokenOwnerShip(tokenOwnerId, tokenId)` → token `isActive` → `allowedServices` contains `requestMakerId` → its `allowedEndPoints` contains `requestedEndPoint` |
| `approveConfigOwnerShip` | `(serviceId, configId)` | both fetchable → `service.ownedConfigs ∋ configId` **and** `config.owners ∋ serviceId` (bidirectional) |
| `approveServiceReportOwnerShip` | `(serviceId, serviceReportId)` | both fetchable → `serviceReportId` ∈ `service.ownedServiceReports[].id` **and** `serviceReport.owners ∋ serviceId` |
| `approveTokenOwnerShip` | `(serviceId, tokenId)` | both fetchable → `service.ownedTokens ∋ tokenId` **and** `token.owners ∋ serviceId` |

`Permissions_Model` (`models/service/Permissions_Model.java`) is the enum
`{READ, WRITE, DELETE}` — the only permission vocabulary in the model.

### `ValidateAction` permission resolution

`security/ValidateAction.java`, two `public static boolean` helpers:

- **`serviceToCollection(service, permission, dataBase, collection)`** — walks
  `service.dataBases` → entry whose `dataBaseName` equals the target → its
  `collections` → entry whose `collectionName` equals the target → returns
  `permissions.contains(requiredPermission)`. Null arguments or null
  `dataBases`/`collections` lists log `ERROR`; reaching the end of the walk
  without a match logs `SECURITY` with the full context block
  (service/database/collection/permission).
- **`serviceToServiceReport(service, serviceReportId, permission)`** — scans
  `service.ownedServiceReports` for `id == serviceReportId` and returns
  `report.permissions.contains(requiredPermission)`. Null arguments log
  `ERROR`; a report id that is simply absent returns `false` **silently**
  (no `SECURITY` log — asymmetric with `serviceToCollection`).

## Permission matrix

Every fixed-collection service passes `MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME`
and its own `MongoDBModule.*_COLLECTION_NAME` static **per permission check**
(the statics are read at call time, so a `$ rb-modules`/`$ spring-restart`
reload is honored without rebuilding the service bean);
`Universal_Service` resolves the permission against the
**caller-supplied** `dataBaseName`/`collectionName` query params instead.

| Service | Method | Guard | Target | Required permission |
|---------|--------|-------|--------|---------------------|
| `Services_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `SERVICES_COLLECTION_NAME` | `READ` |
| `Services_Service` | `place`, `replaceById` | `hasPermittionForActionInCollection` | `SERVICES_COLLECTION_NAME` | `WRITE` |
| `Services_Service` | `removeById` | `hasPermittionForActionInCollection` | `SERVICES_COLLECTION_NAME` | `DELETE` |
| `Configs_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `CONFIGS_COLLECTION_NAME` | `READ` |
| `Configs_Service` | `place`, `replaceById` | `hasPermittionForActionInCollection` | `CONFIGS_COLLECTION_NAME` | `WRITE` |
| `Configs_Service` | `removeById` | `hasPermittionForActionInCollection` | `CONFIGS_COLLECTION_NAME` | `DELETE` |
| `Configs_Service` | `fetchOwnedById` | `hasAccessForConfig` | the named config document | ownership (bidirectional) + config `isActive`; no `Permissions_Model` |
| `Configs_Service` | `fetchOwnedList` | `isServiceAuthorized` + per-item `isActive` + `approveConfigOwnerShip` | service's `ownedConfigs` | ownership only; returns active, mutually-owned configs |
| `ServiceReports_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `SERVICES_REPORTS_COLLECTION_NAME` | `READ` |
| `ServiceReports_Service` | `place`, `replaceById` | `hasPermittionForActionInCollection` | `SERVICES_REPORTS_COLLECTION_NAME` | `WRITE` |
| `ServiceReports_Service` | `removeById` | `hasPermittionForActionInCollection` | `SERVICES_REPORTS_COLLECTION_NAME` | `DELETE` |
| `ServiceReports_Service` | `fetchOwnedById` | `hasAccessForServiceReport` | the named report | `READ` on the report grant + ownership + `isActive` (denial logged `WARNING` — quirk below) |
| `ServiceReports_Service` | `fetchOwnedList` | `isServiceAuthorized` + per-item `isActive` + `approveServiceReportOwnerShip` | service's `ownedServiceReports` | ownership only — **always returns an error payload** (quirk below) |
| `ServiceReports_Service` | `replaceContentOfOwnedById` | `hasAccessForServiceReport` | the named report | `WRITE` on the report grant + ownership + `isActive` |
| `Tokens_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `TOKENS_COLLECTION_NAME` | `READ` |
| `Tokens_Service` | `place`, `replaceById` | `hasPermittionForActionInCollection` | `TOKENS_COLLECTION_NAME` | `WRITE` |
| `Tokens_Service` | `removeById` | `hasPermittionForActionInCollection` | `TOKENS_COLLECTION_NAME` | `DELETE` |
| `Tokens_Service` | `approveAccessToEndPoint` | `isAuthorizedTokenUsage` | token usage approval | token `isActive` + caller ∈ `allowedServices` + `endPoint` ∈ `allowedEndPoints` |
| `Universal_Service` | `chekExistanceById`, `checkExistanceManyById`, `fetchById`, `fetchManyById`, `fetchIdsByTimeRange`, `fetchDocsByTimeRange`, `fetchBinaryArtifact`, `fetchBinaryArtifactMetadata`, `checkBinaryArtifactExistence` | `hasPermittionForActionInCollection` | caller-supplied `(dataBaseName, collectionName)` | `READ` |
| `Universal_Service` | `place`, `placeMany`, `replaceById`, `replaceManyById`, `upsertById`, `incrementField`, `placeBinaryArtifact` | `hasPermittionForActionInCollection` | caller-supplied `(dataBaseName, collectionName)` | `WRITE` |
| `Universal_Service` | `removeById`, `removeManyById`, `removeBinaryArtifact` | `hasPermittionForActionInCollection` | caller-supplied `(dataBaseName, collectionName)` | `DELETE` |
| `Universal_Service` | `createCollection` | `hasPermittionToCreateCollection` — `isServiceAuthorized` **plus** `INFRA_PLANE_ADMIN_DATABASES` env allowlist (`*` / `dbName` / `dbName.collectionName`; unset denies) | caller-supplied `(dataBaseName, collectionName)` | env allowlist — **no `Permissions_Model` value** (the target collection does not exist yet, so the per-collection ACL cannot apply) |
| `Base_Service` | `status()` | none | — | unauthenticated (`GET /infra-plane/status`) |

Notes on the matrix:

- `fetchOwnedList`/`fetchOwnedById` variants do **not** consult
  `dataBaseList` — access is ownership-based, filtered per item, and (for
  reports) additionally gated by the per-report `Report_Model.permissions`
  grant inside `hasAccessForServiceReport`.
- `approveAccessToEndPoint` is an **approval oracle**, not a data access:
  `Tokens_Service` returns `success(INFO, "Access approved.", true)` when
  `isAuthorizedTokenUsage` passes. The `requestedEndPoint` argument is the raw
  `endPoint` query-param string compared by `List.contains` — the caller
  declares which endpoint string it wants approved.
- The token-owner principal (`tokenOwnerId`, sent in the `Token-Owner`
  header) is **not** authenticated: `isAuthorizedTokenUsage` only verifies
  that `tokenOwnerId` owns the token via `approveTokenOwnerShip`; the owner's
  own `authHashKey` is never checked. Only the request maker
  (`requestMakerId` + `authHashKey`) must be a registered active service.

## Ownership approval flows

Configs, service reports, and tokens use **bidirectional ownership**: the
service document must list the target id (`ownedConfigs`,
`ownedServiceReports[].id`, `ownedTokens`) **and** the target document's
`owners` array must contain the service id. A one-sided link denies with a
`SECURITY` log naming both sides. Document schemas are in
[data-models.md](data-models.md); there are no foreign keys — consistency is
enforced at check time, not write time.

## Known quirks (verified against source)

- **`ServiceReports_Service.fetchOwnedList` always errors.** The authorized
  branch builds the filtered `serviceReports` list but contains no
  `return ProcessingResult.success(...)`; control always falls through to
  `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")`
  (`ServiceReports_Service.java:135-155`). The endpoint returns an error
  payload even for fully authorized callers. Tracked as an open question —
  not a documentation ambiguity.
- **`ServiceReports_Service.fetchOwnedById` denies at `WARNING`.** Every other
  service emits `LogStatus.SECURITY` on denial; this method returns
  `ProcessingResult.error(LogStatus.WARNING, "Access denied.")`
  (`ServiceReports_Service.java:128`).
- **`Universal_Controller` "TEMPORALLY NO SECURE LAYERS" comment.** The
  class-level comment at `Universal_Controller.java:23` is stale relative to
  actual enforcement: there are no controller-level security annotations
  anywhere in infra-plane (authorization is entirely service-layer), and all
  `Universal_Service` methods except `createCollection` do route through
  `hasPermittionForActionInCollection` — against the caller-supplied
  `dataBaseName`/`collectionName`. `createCollection` instead routes through
  `hasPermittionToCreateCollection` (service authorization + the
  `INFRA_PLANE_ADMIN_DATABASES` env allowlist) because its target namespace
  does not exist yet and no per-collection grant could match it. The comment
  appears to refer to the absence of transport/filter-layer controls, not to
  missing authorization.
- **Non-constant-time hash compare.** `isServiceAuthorized` compares the
  stored `authHashKey` with plain `String.equals`
  (`SecurityController.java:101`) — early-exit comparison of secret-adjacent
  material. Documented as-is; the request-header credential path uses `String`
  throughout (see
  [../api/components/auth-hash-support.md](../api/components/auth-hash-support.md)).
- **`serviceToServiceReport` silent miss.** An absent report id returns `false`
  without a `SECURITY` log, unlike `serviceToCollection` which always logs on
  walk-miss. It also does not null-check the `ownedServiceReports` list
  itself — safe today only because `hasAccessForServiceReport` calls
  `approveServiceReportOwnerShip` first, which rejects a null list.
- **Identifier typos kept verbatim:** `hasPermittionForActionInCollection`
  (missing "s"), `Universal_Service.chekExistanceById`,
  `ServiceReports_Service.fetchOwnedList` parameter `requestMarketId`,
  log messages spelling "innactive". Renaming is out of scope; the matrix
  above uses the real names.

## Authorization decision flow

```mermaid
flowchart TD
    REQ["HTTP request<br/>Request-Maker-Id + Auth-Clear-Key headers"] --> HASH["Controller: AuthHashSupport.hashAuthClearKey<br/>→ authHashKey (SHA-256 hex)"]
    HASH --> SVC["@Service method(requestMakerId, authHashKey, ...)"]
    SVC --> GUARD{"SecurityController guard<br/>(per operation type)"}
    GUARD -->|"collection CRUD / universal"| HPC["hasPermittionForActionInCollection"]
    GUARD -->|"config owned-*"| HAC["hasAccessForConfig"]
    GUARD -->|"report owned-*"| HASR["hasAccessForServiceReport"]
    GUARD -->|"token approval"| IATU["isAuthorizedTokenUsage"]
    GUARD -->|"owned list"| ISA["isServiceAuthorized + per-item ownership filter"]
    HPC --> ISA
    HAC --> ISA
    HASR --> ISA
    IATU --> ISA
    ISA --> FETCH["QuickEntitiesAccess.fetchService<br/>Saved* cache → Services_RepositoryInt.fetchById → MongoDB"]
    FETCH --> CHK{"service fetchable?<br/>isActive?<br/>authHashKey equals?"}
    CHK -->|"no"| DENY1["SECURITY log → guard returns false"]
    CHK -->|"yes"| NEXT{"next check in chain"}
    NEXT -->|"ownership bidirectional?"| OWN{"approve*OwnerShip<br/>service.owned* ∋ id ∧ target.owners ∋ service"}
    NEXT -->|"collection permission?"| VA["ValidateAction.serviceToCollection /<br/>serviceToServiceReport<br/>walk grants for READ/WRITE/DELETE"]
    NEXT -->|"token chain?"| TOK["token.isActive ∧<br/>allowedServices[requestMakerId].allowedEndPoints ∋ endPoint"]
    OWN -->|"no"| DENY2["SECURITY log → false"]
    VA -->|"no"| DENY3["SECURITY log (serviceToCollection)<br/>or silent false (serviceToServiceReport) → false"]
    TOK -->|"no"| DENY4["SECURITY log → false"]
    OWN -->|"yes"| ACTIVE{"target isActive?<br/>(config/report/token only)"}
    VA -->|"yes"| ALLOW["guard returns true"]
    TOK -->|"yes"| ALLOW
    ACTIVE -->|"yes"| ALLOW
    ACTIVE -->|"no"| DENY5["SECURITY log → false"]
    DENY1 --> SVCERR["ProcessingResult.error(LogStatus.SECURITY,<br/>'Access denied.')"]
    DENY2 --> SVCERR
    DENY3 --> SVCERR
    DENY4 --> SVCERR
    DENY5 --> SVCERR
    SVCERR --> RESP["ProcessingResult serialized as response body<br/>(HTTP 200; failure is in the payload)"]
    ALLOW --> REPO["@Repository CRUD → MongoCollection&lt;Document&gt; → MongoDB"]
    REPO --> RESP
```

This diagram complements
[../architecture/request-flow.md](../architecture/request-flow.md), which
covers the transport and `ProcessingResult` propagation; here the focus is the
internal guard chain and which check emits which denial.

## Related

- [data-models.md](data-models.md) — BSON shapes of `Service_Model`,
  `Token_Model`, and the embedded permission/ownership structures evaluated
  here.
- [secrets-management.md](secrets-management.md) — how `authHashKey`-adjacent
  credential material and MongoDB secrets are handled.
- [module-security.md](module-security.md) — the separate core
  `LxModuleSecInt` module-protection boundary (not HTTP authorization).
- [../api/components/security-controller.md](../api/components/security-controller.md)
  — per-method signature inventory and call graph.
- [../api/components/quick-entities-access.md](../api/components/quick-entities-access.md)
  — the cached entity reads behind every guard.
- [../architecture/request-flow.md](../architecture/request-flow.md) —
  end-to-end HTTP → MongoDB path.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-21
