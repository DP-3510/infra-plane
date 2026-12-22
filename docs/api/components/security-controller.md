# SecurityController — authorization facade

`io.github.dp3510.infra_plane.security.SecurityController` is the single
authorization facade for the whole service: `public static` boolean
guards that every `@Service` method calls before touching a repository —
the eight guard methods plus the management-write allowlist helpers added
by the audit-hardening initiative (`hasPermittionForManagementWrite`,
`isServiceInManagementWriters`, `hasPermittionForServiceSelfModify`). All
entity lookups inside the guards go through `QuickEntitiesAccess`, so
authorization decisions read from the bounded `Saved*` caches whenever
possible. This page is the **contract-level** inventory; the deep security
model (granular access design, token chain rationale, secrets handling) is
owned by the [security model](../../service/security-model.md).

**Source:** `security/SecurityController.java`, `security/ValidateAction.java`,
`tools/QuickEntitiesAccess.java`, `models/service/Permissions_Model.java`
**Audience:** contributors, SDK integrators

## Method inventory

All methods return primitive `boolean` — `false` means denied. Denials are
logged at `LogStatus.SECURITY` (or `ERROR` for null-argument precondition
failures inside `ValidateAction`); a `false` from `QuickEntitiesAccess` fetches
already logged `WARNING` "does not exist" upstream.

| Method | Signature | Checks performed, in order | Used by |
|--------|-----------|----------------------------|---------|
| `isServiceAuthorized` | `(String id, String authHashKey)` | `authHashKey != null` → `QuickEntitiesAccess.fetchService(id)` non-null → `service.isActive` → `service.authHashKey` non-empty → `AuthHashSupport.compareAuthHashes(stored, presented)` — **constant-time** `MessageDigest.isEqual` over the UTF-8 bytes | every guard below; `fetchOwnedList` methods |
| `hasPermittionForManagementWrite` | `(String id, String authHashKey, String dataBase, String collection, Permissions_Model requiredPermission)` | `hasPermittionForActionInCollection` (unchanged grant check) **AND** `isServiceInManagementWriters(id)` — exact trimmed csv match against `INFRA_PLANE_MANAGEMENT_WRITERS` read per call via `ModuleManager.getEnvironment()`; unset/empty/unmatched/env-exception all fail closed | all 12 fixed-collection management write/remove service methods (`place`, `replaceById`, `removeById` on Services/Configs/Tokens/ServiceReports) — READ paths are not gated |
| `isServiceInManagementWriters` | `(String id)` | per-call `environment.get("INFRA_PLANE_MANAGEMENT_WRITERS")` → comma-separated exact `entry.trim().equals(id)`; no wildcard; exception → `false` | `hasPermittionForManagementWrite`, `hasPermittionForServiceSelfModify`, and (via `Universal_Service`) the universal-write management gate |
| `hasPermittionForServiceSelfModify` | `(String requestMakerId, String targetServiceId)` | `true` when `targetServiceId` differs from `requestMakerId` or is null; when self-targeting, requires `isServiceInManagementWriters(requestMakerId)` — defense-in-depth on top of the management gate already applied upstream | `Services_Service.replaceById`, `Services_Service.removeById` |
| `hasPermittionForActionInCollection` | `(String id, String authHashKey, String dataBase, String collection, Permissions_Model requiredPermission)` | `isServiceAuthorized` → `ValidateAction.serviceToCollection(service, permission, dataBase, collection)` | READ paths of all fixed-collection CRUD service methods; the grant half of every management write; `Universal_Service` READ endpoints |
| `hasPermittionToCreateCollection` | `(String id, String authHashKey, String dataBase, String collection)` | `isServiceAuthorized` → `isNamespaceAllowedForCreation(dataBase, collection)` — `INFRA_PLANE_ADMIN_DATABASES` env allowlist match (`*` / `dbName` / `dbName.collectionName`, comma-separated, read per request via `ModuleManager.getEnvironment()`; unset/empty/unmatched denies) | `Universal_Service.createCollection` only — the per-collection ACL cannot apply because the target collection does not exist yet |
| `hasAccessForConfig` | `(String serviceId, String authHashKey, String configId)` | `isServiceAuthorized` → `approveConfigOwnerShip(serviceId, configId)` → `config.isActive` | `Configs_Service.fetchOwnedById` |
| `hasAccessForServiceReport` | `(String serviceId, String authHashKey, String serviceReportId, Permissions_Model requiredPermission)` | `isServiceAuthorized` → `approveServiceReportOwnerShip` → `serviceReport.isActive` → `ValidateAction.serviceToServiceReport(service, reportId, permission)` | `ServiceReports_Service.fetchOwnedById` (READ), `replaceContentOfOwnedById` (WRITE) |
| `isAuthorizedTokenUsage` | `(String requestMakerId, String authHashKey, String requestedEndPoint, String tokenOwnerId, String tokenId)` | `isServiceAuthorized(requestMakerId)` → `approveTokenOwnerShip(tokenOwnerId, tokenId)` → `token.isActive` → `token.allowedServices.containsKey(requestMakerId)` → `token.allowedServices[requestMakerId].allowedEndPoints.contains(requestedEndPoint)` | `Tokens_Service.approveAccessToEndPoint` |
| `approveConfigOwnerShip` | `(String serviceId, String configId)` | both entities fetchable → `service.ownedConfigs.contains(configId)` ∧ `config.owners.contains(serviceId)` (bidirectional) | `hasAccessForConfig`; `Configs_Service.fetchOwnedList` per item |
| `approveServiceReportOwnerShip` | `(String serviceId, String serviceReportId)` | both fetchable → `serviceReportId` ∈ `service.ownedServiceReports[].id` ∧ `serviceReport.owners.contains(serviceId)` | `hasAccessForServiceReport`; `ServiceReports_Service.fetchOwnedList` per item |
| `approveTokenOwnerShip` | `(String serviceId, String tokenId)` | both fetchable → `service.ownedTokens.contains(tokenId)` ∧ `token.owners.contains(serviceId)` | `isAuthorizedTokenUsage` (note: called with `tokenOwnerId`, not the request maker) |

`Permissions_Model` is the enum `{READ, WRITE, DELETE}`
(`models/service/Permissions_Model.java`).

## `ValidateAction` — permission resolution helpers

`security/ValidateAction.java`, two `public static boolean` methods:

- **`serviceToCollection(Service_Model service, Permissions_Model permission,
  String dataBase, String collection)`** — walks
  `service.dataBases[]` → matching `dataBaseName` → `collections[]` →
  matching `collectionName` → returns
  `collection.permissions.contains(requiredPermission)`. Null arguments and
  null `dataBases`/`collections` lists log `ERROR`; a walked-but-unmatched
  permission logs `SECURITY` with the full context block.
- **`serviceToServiceReport(Service_Model service, String serviceReportId,
  Permissions_Model permission)`** — linear scan of
  `service.ownedServiceReports` for `id == serviceReportId`, then
  `report.permissions.contains(requiredPermission)`. Null `service`,
  `serviceReportId`, `requiredPermission`, or `ownedServiceReports` list
  log `ERROR`; a walked-but-unmatched report id or a missing permission
  logs `SECURITY` via `logServiceReportDenial` — symmetric with
  `serviceToCollection` (the earlier silent-miss asymmetry was removed).

## Call graph summary

```mermaid
flowchart TD
    subgraph Services["@Service layer"]
        CS["Configs_Service"]
        SS["Services_Service"]
        RS["ServiceReports_Service"]
        TS["Tokens_Service"]
        US["Universal_Service"]
    end
    subgraph Guards["SecurityController"]
        SC["isServiceAuthorized"]
        HPC["hasPermittionForActionInCollection"]
        HAC["hasAccessForConfig"]
        HASR["hasAccessForServiceReport"]
        IATU["isAuthorizedTokenUsage"]
        ACS["approveConfigOwnerShip"]
        ASSR["approveServiceReportOwnerShip"]
        ATS["approveTokenOwnerShip"]
    end
    subgraph Resolve["permission resolution"]
        VA1["ValidateAction.serviceToCollection"]
        VA2["ValidateAction.serviceToServiceReport"]
    end
    subgraph Cache["QuickEntitiesAccess → Saved* stores"]
        QE["fetchService / fetchConfig /<br/>fetchServiceReport / fetchToken"]
    end
    SS & CS & RS & TS & US --> HPC
    CS --> HAC
    RS --> HASR
    TS --> IATU
    CS & RS --> SC
    HAC --> ACS
    HASR --> ASSR
    IATU --> ATS
    HPC --> VA1
    HASR --> VA2
    SC & ACS & ASSR & ATS --> QE
    VA1 & VA2 --> QE
```

Every arrow into `QuickEntitiesAccess` is a cached read: `Saved*` hit → model
returned directly; miss → typed `*_RepositoryInt.fetchById` via
`ModuleManager.requireModule` → `Saved*.add`. A missing module or failed fetch
returns `null`, which every guard treats as denial.

## Behavioral notes

- **Denials never throw.** All guards return `false`; the service layer then
  emits the single `ProcessingResult.error(LogStatus.SECURITY, "Access
  denied.")` response payload.
- **`isServiceAuthorized` compares `authHashKey` in constant time** via
  `AuthHashSupport.compareAuthHashes` (`MessageDigest.isEqual` over the
  UTF-8 bytes of the canonical lowercase SHA-256 hex strings) — the earlier
  plain `String.equals` early-exit comparison was replaced during the
  audit-hardening initiative.
- **Management writes carry a second gate.** `hasPermittionForManagementWrite`
  = the unchanged per-collection grant check **AND** membership in the
  `INFRA_PLANE_MANAGEMENT_WRITERS` csv allowlist (exact service-id match,
  read per call so `$ env-edit`/`$ rb-modules` refreshes apply without
  restart). Unset allowlist denies every management write — fail closed.
  `Universal_Service` write/provisioning endpoints targeting a configured
  management namespace (infra DB + services/configs/service-reports/tokens
  collections) apply the same allowlist via `isManagementNamespace` +
  `managementWriteViolation`; universal READs and non-management namespaces
  are unaffected.
- **Ownership checks are bidirectional** for configs, service reports, and
  tokens: the service's owned-* list must contain the target id **and** the
  target's `owners` list must contain the service id. A one-sided link denies.
- **`isAuthorizedTokenUsage` authorizes two different principals**: the
  request maker (`requestMakerId` + its `authHashKey`) must be a registered
  active service, while the token *owner* (`tokenOwnerId`) only needs to own
  the token — the owner's own credentials are not checked.
- **`hasAccessForServiceReport` chains four checks** — the strictest guard;
  used only for the two owned-report service methods.
- **No guard mutates state.** All are read-only evaluations over cached
  models; there are no check-then-act windows inside `SecurityController`
  itself (the cache stores are the shared mutable state — see
  [quick-entities-access.md](quick-entities-access.md)).

## Related

- [services.md](../interfaces/services.md) — which service method calls which
  guard.
- [quick-entities-access.md](quick-entities-access.md) — the cached entity
  reads behind every guard.
- [auth-hash-support.md](auth-hash-support.md) — how `authHashKey` is produced
  before it reaches these guards.
- [Security model](../../service/security-model.md) — granular access design,
  token chain, permission matrix.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
