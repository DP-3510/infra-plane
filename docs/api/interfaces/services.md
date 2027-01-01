# Service contracts

Contract reference for infra-plane's `@Service` layer under
`io.github.dp3510.infra_plane.services` — the classes that sit between the
`@RestController`s and the `*_RepositoryInt` implementations. Unlike the
repositories, services **own authorization**: every public method takes the
caller's `requestMakerId` and the server-computed `authHashKey` (SHA-256 of the
`Auth-Clear-Key` header — see [auth-hash-support.md](../components/auth-hash-support.md))
and gates the repository call behind a `SecurityController` check. A denied
check returns `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")`
— except where noted.

**Source:** `services/*.java`, `security/SecurityController.java`,
`security/ValidateAction.java`
**Audience:** contributors, SDK integrators embedding infra-plane modules

## Shared conventions

- Signature shape: `(String requestMakerId, String authHashKey, …operation
  args…)` → `ProcessingResult<T>`. The first two parameters are credentials,
  not operation data.
- Authorization happens **before** any repository or `QuickEntitiesAccess`
  call; on denial the method returns immediately and the repository is never
  touched.
- Every method body is wrapped in try/catch; a thrown exception becomes
  `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while …", e)`.
- Collection-scoped services capture `MongoDBModule.config()` once per call
  and pass `config.getInfrastructureDataBaseName()` plus the per-resource
  collection name **per permission check** — the immutable
  `MongoDBModuleState` snapshot means a `$ rb-modules` rebuild that
  republishes the configuration is honored on the next request without
  rebuilding the service beans (and an unloaded config fails closed through
  `SecurityController`).
- `Base_Service` is **not** a `@Service` bean — it is a static helper
  (`status()`) returning the plain-text status string for
  `GET /infra-plane/status`. It performs no authorization and touches no
  repository.

## `Services_Service` (`@Service`)

Backs `Services_Controller` (`/infra-plane/services`). Collection:
`SERVICES_COLLECTION_NAME`.

| Method | Signature (after credentials) | Guard | `ProcessingResult` payload |
|--------|-------------------------------|-------|----------------------------|
| `checkExistanceById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Boolean` |
| `fetchById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Service_Model` |
| `place` | `(Service_Model serviceToPlace)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `replaceById` | `(Service_Model serviceToReplace)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `removeById` | `(String id)` | `hasPermittionForManagementWrite(…, DELETE)` | `String` |

No owned-resource or list methods exist for services — a service manages its
own document only through the generic collection permissions above.

## `Configs_Service` (`@Service`)

Backs `Configs_Controller` (`/infra-plane/configs`). Collection:
`CONFIGS_COLLECTION_NAME`.

| Method | Signature (after credentials) | Guard | `ProcessingResult` payload |
|--------|-------------------------------|-------|----------------------------|
| `checkExistanceById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Boolean` |
| `fetchById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Config_Model` |
| `place` | `(Config_Model newConfig)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `replaceById` | `(Config_Model configToUpdate)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `removeById` | `(String id)` | `hasPermittionForManagementWrite(…, DELETE)` | `String` |
| `fetchOwnedById` | `(String id)` | `hasAccessForConfig(requestMakerId, authHashKey, id)` — service authorized + bidirectional ownership (`service.ownedConfigs` ∋ id ∧ `config.owners` ∋ serviceId) + `config.isActive` | `Config_Model` |
| `fetchOwnedList` | `()` | `isServiceAuthorized` only; result filtered per item to `config.isActive` ∧ `approveConfigOwnerShip` | `List<Config_Model>` |
| `fetchOwnedListPage` | `(Integer limit, String cursor)` | same ownership/isActive filter; `limit` bounds the owned-id window consumed per page, `cursor` resumes via the opaque `UniversalScanCursor`-style `"<index>:<id>"` codec | `OwnedListPage` (`items`, `nextCursor`, `hasMore`) |

`fetchOwnedList` iterates `QuickEntitiesAccess.fetchService(requestMakerId)
.getOwnedConfigs()`, resolves each config through the `SavedConfigs`-backed
read path, and returns only items that are active **and** pass the
bidirectional ownership check.

## `ServiceReports_Service` (`@Service`)

Backs `ServiceReports_Controller` (`/infra-plane/service-reports`).
Collection: `SERVICES_REPORTS_COLLECTION_NAME`.

| Method | Signature (after credentials) | Guard | `ProcessingResult` payload |
|--------|-------------------------------|-------|----------------------------|
| `checkExistanceById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Boolean` |
| `fetchById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `ServiceReport_Model` |
| `place` | `(ServiceReport_Model serviceReportToPlace)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `replaceById` | `(ServiceReport_Model serviceReportToReplace)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `removeById` | `(String id)` | `hasPermittionForManagementWrite(…, DELETE)` | `String` |
| `fetchOwnedById` | `(String id)` | `hasAccessForServiceReport(…, READ)` — service authorized + ownership via `service.ownedServiceReports` ∧ `report.owners` + `report.isActive` + per-report `READ` permission | `ServiceReport_Model`; denial returns `LogStatus.SECURITY` like every other guard |
| `fetchOwnedList` | `(String requestMarketId, String authHashKey)` | `isServiceAuthorized`, then per-item `isActive` ∧ `approveServiceReportOwnerShip` filter — returns the filtered `List<ServiceReport_Model>` on success (the former always-error fall-through was fixed) | `List<ServiceReport_Model>` |
| `fetchOwnedListPage` | `(String requestMakerId, String authHashKey, Integer limit, String cursor)` | same ownership/isActive filter with windowed pagination — identical contract to `Configs_Service.fetchOwnedListPage` | `OwnedListPage` |
| `replaceContentOfOwnedById` | `(String id, Map<String, Object> content)` | `hasAccessForServiceReport(…, WRITE)`; fetches a **repository-fresh** copy via `serviceReportsRepository.fetchById` (never the live cached model), sets `content`, then `replaceById` — a failed write cannot poison the cache | `String` |

Note the parameter name in source is `requestMarketId` (sic) on
`fetchOwnedList` — the identifier is kept as-is.

## `Tokens_Service` (`@Service`)

Backs `Tokens_Controller` (`/infra-plane/tokens`). Collection:
`TOKENS_COLLECTION_NAME`.

| Method | Signature (after credentials) | Guard | `ProcessingResult` payload |
|--------|-------------------------------|-------|----------------------------|
| `checkExistanceById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Boolean` |
| `fetchById` | `(String id)` | `hasPermittionForActionInCollection(…, READ)` | `Token_Model` |
| `place` | `(Token_Model newToken)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` |
| `replaceById` | `(Token_Model tokenToUpdate)` | `hasPermittionForManagementWrite(…, WRITE)` | `String` — repository returns `success(INFO)` on match and `WARNING` on a 0-match (the former `error(INFO)` false-failure was fixed) |
| `removeById` | `(String id)` | `hasPermittionForManagementWrite(…, DELETE)` | `String` |
| `approveAccessToEndPoint` | `(String requestedEndPoint, String tokenOwnerId, String tokenId)` — controller passes the **raw** `Id` header value (no hashing; token `_id`s are stored raw) | `isAuthorizedTokenUsage` — request-maker authorized + token ownership (`tokenOwner`'s service owns the token ∧ `token.owners` ∋ owner) + `token.isActive` + `token.allowedServices[requestMakerId].allowedEndPoints` ∋ `requestedEndPoint` | `Boolean` (`true` = approved); denial returns `error(SECURITY, "Access denied.", false)` |

`approveAccessToEndPoint` does not touch the tokens collection — it is a pure
authorization probe used by callers to validate a token before using it
elsewhere.

## `Universal_Service` (`@Service`)

Backs `Universal_Controller` (`/infra-plane/universal`). Unlike the fixed
services it has **no** `dataBaseName`/`collectionName` fields — the namespace
arrives as method arguments and is forwarded to both the
`SecurityController` check and the repository.

| Method | Signature (after credentials) | Guard | `ProcessingResult` payload |
|--------|-------------------------------|-------|----------------------------|
| `chekExistanceById` | `(String dataBaseName, String collectionName, String id)` | `hasPermittionForActionInCollection(…, READ)` on the **caller-supplied** namespace | `Boolean` — method name contains the source typo `chek` (kept as-is) |
| `checkExistanceManyById` | `(String dataBaseName, String collectionName, List<String> ids)` | same, `READ` | `HashMap<String, Boolean>` |
| `fetchById` | `(String dataBaseName, String collectionName, String id)` | same, `READ` | `Document` |
| `fetchManyById` | `(String dataBaseName, String collectionName, List<String> ids)` | same, `READ` | `List<Document>` |
| `fetchIdsByTimeRange` | `(String dataBaseName, String collectionName, TimeRangeScanRequest request)` | same, `READ` | `TimeRangeIdsPage` |
| `fetchDocsByTimeRange` | `(String dataBaseName, String collectionName, TimeRangeScanRequest request)` | same, `READ` | `TimeRangeDocumentsPage` |
| `countByTimeRange` | `(String dataBaseName, String collectionName, TimeRangeScanRequest request)` | same, `READ` — shares the scan's lazy index ensure; `limit`/`cursor` do not narrow the count | `Long` |
| `place` | `(String dataBaseName, String collectionName, Document document)` | same, `WRITE` | `String` |
| `placeMany` | `(String dataBaseName, String collectionName, List<Document> documents)` | same, `WRITE` | `String` |
| `replaceById` | `(String dataBaseName, String collectionName, Document document)` | same, `WRITE` | `String` |
| `replaceManyById` | `(String dataBaseName, String collectionName, List<Document> documents)` | same, `WRITE` | `String` |
| `upsertById` | `(String dataBaseName, String collectionName, Document document)` | same, `WRITE` | `String` (the upserted id) |
| `incrementField` | `(String dataBaseName, String collectionName, IncrementFieldRequest request)` | same, `WRITE` | `Long` (the new field value) |
| `removeById` | `(String dataBaseName, String collectionName, String id)` | same, `DELETE` | `String` |
| `removeManyById` | `(String dataBaseName, String collectionName, List<String> ids)` | same, `DELETE` | `String` |
| `placeBinaryArtifact` | `(String dataBaseName, String collectionName, String artifactId, String contentType, String sha256, String metadataJson, boolean overwrite, Long contentLength, InputStream content)` | same, `WRITE` | `String` (artifact id) |
| `fetchBinaryArtifact` | `(String dataBaseName, String collectionName, String artifactId)` | same, `READ` | `BinaryArtifactDownload` |
| `fetchBinaryArtifactMetadata` | `(String dataBaseName, String collectionName, String artifactId)` | same, `READ` | `Document` |
| `checkBinaryArtifactExistence` | `(String dataBaseName, String collectionName, String artifactId)` | same, `READ` | `Boolean` |
| `removeBinaryArtifact` | `(String dataBaseName, String collectionName, String artifactId)` | same, `DELETE` | `String` |
| `createCollection` | `(String dataBaseName, String collectionName, List<Document> indexSpecs)` | **`hasPermittionToCreateCollection`** — `isServiceAuthorized` + `INFRA_PLANE_ADMIN_DATABASES` env allowlist (the target collection does not exist yet, so the per-collection ACL cannot apply) | `String` |

The permission check is identical in shape to the fixed services, but
`ValidateAction.serviceToCollection` resolves the permission against the
**request-supplied** `dataBase`/`collection` pair inside the caller's
`Service_Model.dataBases` map — the service document must explicitly grant
`READ`/`WRITE`/`DELETE` on that namespace. `createCollection` is the one
exception: it provisions a namespace that does not exist yet, so it is gated
by `SecurityController.hasPermittionToCreateCollection` — service
authorization plus the `INFRA_PLANE_ADMIN_DATABASES` env allowlist
(`*`, `dbName`, or `dbName.collectionName` entries; unset denies). See
[security-controller.md](../components/security-controller.md) for the check
chain; the former `Universal_Controller` "TEMPORALLY NO SECURE LAYERS" comment
has been removed.

## Call flow

```mermaid
flowchart TD
    C["@RestController<br/>binds headers/params/body"] --> H["AuthHashSupport.hashAuthClearKey<br/>→ authHashKey (SHA-256 hex)"]
    H --> S["@Service method<br/>(requestMakerId, authHashKey, args…)"]
    S --> G{"SecurityController guard"}
    G -->|"collection CRUD"| P1["hasPermittionForActionInCollection<br/>isServiceAuthorized + ValidateAction.serviceToCollection"]
    G -->|"owned resource"| P2["hasAccessForConfig /<br/>hasAccessForServiceReport"]
    G -->|"token probe"| P3["isAuthorizedTokenUsage"]
    G -->|"owned list"| P4["isServiceAuthorized +<br/>per-item ownership/isActive filter"]
    P1 & P2 & P3 & P4 -->|"false"| D["ProcessingResult.error(SECURITY, 'Access denied.')"]
    P1 & P2 & P3 & P4 -->|"true"| R["*_RepositoryInt method<br/>(or QuickEntitiesAccess for owned lists)"]
    R --> M[("MongoDB collection")]
```

## Related

- [repositories.md](repositories.md) — the contracts invoked after
  authorization succeeds.
- [endpoints.md](endpoints.md) — which HTTP route reaches which service method.
- [security-controller.md](../components/security-controller.md) — the guard
  implementations (`hasAccessForConfig`, `isAuthorizedTokenUsage`, …).
- [Request flow](../../architecture/request-flow.md) — the end-to-end path.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
