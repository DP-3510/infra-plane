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
   `service.isActive`, requires a non-empty stored `authHashKey`, and
   compares the stored hash to the presented hash via
   `AuthHashSupport.compareAuthHashes` — a **constant-time**
   `MessageDigest.isEqual` over the UTF-8 bytes of the canonical lowercase
   SHA-256 hex strings (`SecurityController.java`, `AuthHashSupport.java`).

All authorization entity reads go through `QuickEntitiesAccess`, so decisions
are served from the bounded `Saved*` caches whenever possible — see
[../api/components/quick-entities-access.md](../api/components/quick-entities-access.md)
and [../architecture/saved-entities.md](../architecture/saved-entities.md).
A cache/repository miss returns `null`, which every guard treats as denial
(the miss itself was already logged `WARNING` "does not exist" upstream).

## The `SecurityController` facade

Twelve `public static` methods (`security/SecurityController.java`);
`false` always means denied. Guards never throw and never mutate state.
Four of them are the **management-write allowlist** helpers
(`hasPermittionForManagementWrite`, `isServiceInManagementWriters`,
`hasPermittionForServiceSelfModify`, `hasPermittionToCreateCollection`)
added by the audit-hardening initiative; the rest are the original
authorization guards.

| Method | Signature essentials | Check chain (in order) |
|--------|---------------------|------------------------|
| `isServiceAuthorized` | `(id, authHashKey)` | `authHashKey != null` → service fetchable → `isActive` → stored `authHashKey` non-empty → constant-time `compareAuthHashes` |
| `hasPermittionForManagementWrite` | `(id, authHashKey, dataBase, collection, Permissions_Model)` | `hasPermittionForActionInCollection` **AND** `isServiceInManagementWriters(id)` — the collection grant is unchanged; the allowlist is an additional AND |
| `isServiceInManagementWriters` | `(id)` | per-call `INFRA_PLANE_MANAGEMENT_WRITERS` csv read → exact `entry.trim().equals(id)`; unset/empty/unmatched/exception → `false` |
| `hasPermittionForServiceSelfModify` | `(requestMakerId, targetServiceId)` | non-self target → `true`; self-target → `isServiceInManagementWriters(requestMakerId)` (defense-in-depth; the management gate already ran upstream) |
| `hasPermittionToCreateCollection` | `(id, authHashKey, dataBase, collection)` | `isServiceAuthorized` → `INFRA_PLANE_ADMIN_DATABASES` env allowlist match (`*` / `dbName` / `dbName.collectionName`) |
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
  `report.permissions.contains(requiredPermission)`. Null `service`,
  `serviceReportId`, `requiredPermission`, or `ownedServiceReports` list log
  `ERROR`; a walked-but-unmatched report id or a present-but-insufficient
  permission logs `SECURITY` via `logServiceReportDenial` — symmetric with
  `serviceToCollection` (the earlier silent-miss asymmetry was removed).

## Permission matrix

Every fixed-collection service captures `MongoDBModule.config()` once per
call and passes `config.getInfrastructureDataBaseName()` plus its own
`config.get*CollectionName()` **per permission check** (the snapshot is
immutable for the call, so a `$ rb-modules`/`$ spring-restart` reload is
honored on the next request without rebuilding the service bean);
`Universal_Service` resolves the permission against the
**caller-supplied** `dataBaseName`/`collectionName` query params instead.

Management writes (`place`, `replaceById`, `removeById` on the four fixed
collections) go through `hasPermittionForManagementWrite` — the same
collection grant **plus** `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist
membership; READ paths keep the plain `hasPermittionForActionInCollection`
gate. `Services_Service.replaceById`/`removeById` additionally run
`hasPermittionForServiceSelfModify` so a service cannot rewrite or delete
its own service document unless it is itself allowlisted (D2).

| Service | Method | Guard | Target | Required permission |
|---------|--------|-------|--------|---------------------|
| `Services_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `SERVICES_COLLECTION_NAME` | `READ` |
| `Services_Service` | `place`, `replaceById` | `hasPermittionForManagementWrite` (+ self-modify guard on `replaceById`) | `SERVICES_COLLECTION_NAME` | `WRITE` + allowlist |
| `Services_Service` | `removeById` | `hasPermittionForManagementWrite` (+ self-modify guard) | `SERVICES_COLLECTION_NAME` | `DELETE` + allowlist |
| `Services_Service` | `fetchById` response | — | `Service_Model` | `authHashKey` stripped via `Service_Model.sanitizedCopy()` — never serialized to REST callers |
| `Configs_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `CONFIGS_COLLECTION_NAME` | `READ` |
| `Configs_Service` | `place`, `replaceById` | `hasPermittionForManagementWrite` | `CONFIGS_COLLECTION_NAME` | `WRITE` + allowlist |
| `Configs_Service` | `removeById` | `hasPermittionForManagementWrite` | `CONFIGS_COLLECTION_NAME` | `DELETE` + allowlist |
| `Configs_Service` | `fetchOwnedById` | `hasAccessForConfig` | the named config document | ownership (bidirectional) + config `isActive`; no `Permissions_Model` |
| `Configs_Service` | `fetchOwnedList`, `fetchOwnedListPage` | `isServiceAuthorized` + per-item `isActive` + `approveConfigOwnerShip` | service's `ownedConfigs` | ownership only; returns active, mutually-owned configs |
| `ServiceReports_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `SERVICES_REPORTS_COLLECTION_NAME` | `READ` |
| `ServiceReports_Service` | `place`, `replaceById` | `hasPermittionForManagementWrite` | `SERVICES_REPORTS_COLLECTION_NAME` | `WRITE` + allowlist |
| `ServiceReports_Service` | `removeById` | `hasPermittionForManagementWrite` | `SERVICES_REPORTS_COLLECTION_NAME` | `DELETE` + allowlist |
| `ServiceReports_Service` | `fetchOwnedById` | `hasAccessForServiceReport` | the named report | `READ` on the report grant + ownership + `isActive` |
| `ServiceReports_Service` | `fetchOwnedList`, `fetchOwnedListPage` | `isServiceAuthorized` + per-item `isActive` + `approveServiceReportOwnerShip` | service's `ownedServiceReports` | ownership only; returns active, mutually-owned reports |
| `ServiceReports_Service` | `replaceContentOfOwnedById` | `hasAccessForServiceReport` | the named report | `WRITE` on the report grant + ownership + `isActive`; persists a repository-fresh copy — the live cached model is never mutated |
| `Tokens_Service` | `checkExistanceById`, `fetchById` | `hasPermittionForActionInCollection` | `TOKENS_COLLECTION_NAME` | `READ` |
| `Tokens_Service` | `place`, `replaceById` | `hasPermittionForManagementWrite` | `TOKENS_COLLECTION_NAME` | `WRITE` + allowlist |
| `Tokens_Service` | `removeById` | `hasPermittionForManagementWrite` | `TOKENS_COLLECTION_NAME` | `DELETE` + allowlist |
| `Tokens_Service` | `approveAccessToEndPoint` | `isAuthorizedTokenUsage` | token usage approval | token `isActive` + caller ∈ `allowedServices` + `endPoint` ∈ `allowedEndPoints` |
| `Universal_Service` | `chekExistanceById`, `checkExistanceManyById`, `fetchById`, `fetchManyById`, `fetchIdsByTimeRange`, `countByTimeRange`, `fetchDocsByTimeRange`, `fetchBinaryArtifact`, `fetchBinaryArtifactMetadata`, `checkBinaryArtifactExistence` | `hasPermittionForActionInCollection` | caller-supplied `(dataBaseName, collectionName)` | `READ`; Document payloads on the configured **services** collection additionally get `authHashKey` redacted (see below) |
| `Universal_Service` | `place`, `placeMany`, `replaceById`, `replaceManyById`, `upsertById`, `incrementField`, `placeBinaryArtifact`, `removeById`, `removeManyById`, `removeBinaryArtifact` | `hasPermittionForActionInCollection` | caller-supplied `(dataBaseName, collectionName)` | `WRITE`/`DELETE`; **plus** the `INFRA_PLANE_MANAGEMENT_WRITERS` allowlist when the target is a configured management namespace (see below) |
| `Universal_Service` | `createCollection` | `hasPermittionToCreateCollection` — `isServiceAuthorized` **plus** `INFRA_PLANE_ADMIN_DATABASES` env allowlist (`*` / `dbName` / `dbName.collectionName`; unset denies) **plus** the management-writer allowlist when the target is a management namespace | caller-supplied `(dataBaseName, collectionName)` | env allowlist — **no `Permissions_Model` value** (the target collection does not exist yet, so the per-collection ACL cannot apply) |
| `Base_Service` | `status()` | none | — | unauthenticated (`GET /infra-plane/status`) |

Notes on the matrix:

- `fetchOwnedList`/`fetchOwnedListPage`/`fetchOwnedById` variants do
  **not** consult `dataBaseList` — access is ownership-based, filtered per
  item, and (for reports) additionally gated by the per-report
  `Report_Model.permissions` grant inside `hasAccessForServiceReport`.
  `fetchOwnedListPage` is the additive `?limit=`/`?cursor=` paginated
  variant; with neither parameter the controller dispatches to the
  unpaginated `fetchOwnedList`, which still returns the bare
  `List<...>` wire shape.
- `approveAccessToEndPoint` is an **approval oracle**, not a data access:
  `Tokens_Service` returns `success(INFO, "Access approved.", true)` when
  `isAuthorizedTokenUsage` passes. The `requestedEndPoint` argument is the raw
  `endPoint` query-param string compared by `List.contains` — the caller
  declares which endpoint string it wants approved. The token id itself now
  travels **raw** (see "Token id transport" below).
- The token-owner principal (`tokenOwnerId`, sent in the `Token-Owner`
  header) is **not** authenticated: `isAuthorizedTokenUsage` only verifies
  that `tokenOwnerId` owns the token via `approveTokenOwnerShip`; the owner's
  own `authHashKey` is never checked. Only the request maker
  (`requestMakerId` + `authHashKey`) must be a registered active service.
  This oracle-only status is unchanged — the token system remains
  advisory (D3: auth-protocol hardening is documented, not redesigned).

## Ownership approval flows

Configs, service reports, and tokens use **bidirectional ownership**: the
service document must list the target id (`ownedConfigs`,
`ownedServiceReports[].id`, `ownedTokens`) **and** the target document's
`owners` array must contain the service id. A one-sided link denies with a
`SECURITY` log naming both sides. Document schemas are in
[data-models.md](data-models.md); there are no foreign keys — consistency is
enforced at check time, not write time.

## Management-write allowlist (`INFRA_PLANE_MANAGEMENT_WRITERS`)

The four fixed collections (services, configs, service-reports, tokens) are
the **management plane**: a service holding a collection `WRITE`/`DELETE`
grant on them could otherwise rewrite grants, mint services, or delete
tokens — a privilege-escalation path. Since the audit-hardening initiative,
every management write/remove additionally requires membership in the
`INFRA_PLANE_MANAGEMENT_WRITERS` env allowlist:

- `SecurityController.hasPermittionForManagementWrite` = the unchanged
  `hasPermittionForActionInCollection` grant check **AND**
  `isServiceInManagementWriters(id)`.
- The allowlist is a comma-separated list of exact service ids — trimmed,
  case-sensitive, **no wildcard**. It is read per call via
  `ModuleManager.getEnvironment()`, so `$ env-edit` / `$ rb-modules`
  refreshes are honored without a restart (same contract as
  `INFRA_PLANE_ADMIN_DATABASES`).
- **Fail closed:** unset, empty, unmatched, or an environment-evaluation
  exception all deny with `SECURITY`. There is no "allow all" value.
- Wired into all 12 fixed-collection write/remove service methods
  (`place`, `replaceById`, `removeById` × 4 services). READ paths
  (`checkExistanceById`, `fetchById`, `fetchOwned*`) and the
  ownership-scoped `replaceContentOfOwnedById` are deliberately **not**
  gated — ownership-scoped report writes stay grant+ownership based.
- `Services_Service.replaceById`/`removeById` additionally run
  `hasPermittionForServiceSelfModify`: a service may not target its own
  service document unless it is itself allowlisted (prevents a
  WRITE/DELETE-granted service from rewriting or locking out its own
  grants).

See [the argument page](../2.0.0/arguments/infra-plane/INFRA_PLANE_MANAGEMENT_WRITERS.md).

## Universal-surface management gate and redaction

`Universal_Service` can address **any** MongoDB namespace, including the
configured management collections — so the fixed-collection allowlist alone
would be bypassable. Two complementary guards close that:

- **Management-write gate (st-17b).** All 11 universal write/provisioning
  endpoints (`place`, `placeMany`, `replaceById`, `replaceManyById`,
  `upsertById`, `incrementField`, `removeById`, `removeManyById`,
  `placeBinaryArtifact`, `removeBinaryArtifact`, `createCollection`) run
  `managementWriteViolation(requestMakerId, dataBaseName, collectionName)`
  inside the permission block, **before** namespace validation and the
  request-size caps — so a denied caller still gets `SECURITY`, never a
  validation `WARNING`. `isManagementNamespace` matches **both** the
  configured infrastructure database name **and** one of the four
  configured collection names against the `MongoDBModule.config()`
  snapshot; the same collection name under a different database is **not**
  management, and an unloaded config matches nothing. On a management
  namespace the caller must additionally be listed in
  `INFRA_PLANE_MANAGEMENT_WRITERS` (per-call env read, fail closed).
  Universal READ endpoints and writes to non-management namespaces are
  unaffected.
- **`authHashKey` redaction (st-18b).** The four universal
  Document-returning READ endpoints (`fetch-by-id`, `fetch-many-by-id`,
  `fetch-docs-by-time-range`, `fetch-binary-metadata`) strip the
  `authHashKey` field — recursively, at top level, inside nested
  sub-documents and list/array elements — **iff** the resolved
  `(dataBaseName, collectionName)` equals the configured services
  namespace. Redaction is copy-on-write: clean payloads return the same
  instance, stored/fetched documents are never mutated, and the fixed
  `Services_Service.fetchById` already returns `Service_Model.sanitizedCopy()`
  (st-18). Callers still need `READ` on the services collection; the
  secret field simply never reaches the wire.

## Token id transport and oracle status

Token documents are stored under their **raw `_id`** — there is no hashed-id
write path anywhere (verified end-to-end). The transport was normalized in
the audit-hardening initiative (decision D5):

- `GET /infra-plane/tokens/exist-by-id`, `fetch-by-id`, `remove-by-id` take
  the target id as a **`?id=` query parameter** (`@RequestParam`), matching
  every other controller — they previously used an `id` header.
- `GET /infra-plane/tokens/approve-access-to-end-point` keeps its
  `Token-Owner` and `Id` **headers** (the SDK's
  `AdditionlRequestsBuilder` contract sends the clear token id in `Id`),
  but the server no longer SHA-256-hashes the `Id` value — the previous
  hashing was the id asymmetry bug that made every approval lookup miss.
  A null/empty `Id` is rejected `ERROR` before the service runs.
- `AuthHashSupport.hashHeaderValue` (the generic header-hashing helper the
  old code used for `Id`) is now **unused by main code** — retained as a
  public utility covered by `AuthHashSupportTest`; documented status, not a
  live code path.
- The token system remains an **advisory approval oracle** (see the
  permission-matrix notes): `approve-access-to-end-point` answers whether a
  token would permit a caller+endpoint pair; it grants no data access by
  itself, and the `Token-Owner` principal is unauthenticated (D3 deferred
  auth-protocol hardening).

## Scan-index creation policy (`INFRA_PLANE_SCAN_INDEX_*`)

The universal time-range scans (`fetch-ids-by-time-range`,
`fetch-docs-by-time-range`, `count-by-time-range`) lazily ensure a compound
`(timeField ASC, _id ASC)` index per `(dataBaseName, collectionName,
timeField)` triple — client-driven index creation was a finding, so it is
now env-gated per call (decision D6):

- `INFRA_PLANE_SCAN_INDEX_POLICY`: `auto` = historical always-create;
  `allowlist` = create only for `timeField`s listed in
  `INFRA_PLANE_SCAN_INDEX_FIELDS`; `never` = never create; **unset/blank
  defaults to `allowlist`**; any unrecognized value fails closed like
  `never`. Both variables are read per call via
  `ModuleManager.getEnvironment()` — `$ env-edit`/`$ rb-modules` reloads
  apply without restart.
- `INFRA_PLANE_SCAN_INDEX_FIELDS`: comma-separated field paths matched
  verbatim (dotted paths like `meta.ts` supported).
- A skipped ensure returns success — the scan/count still runs **without**
  the index, with a bounded one-time `WARNING` per triple (the
  `warnedScanIndexSkips` set is itself bounded by
  `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`). The ensured-index marker map is
  bounded by the same knob; overflow stops caching so the idempotent
  `createIndex` simply re-issues next call.

See the argument pages
[INFRA_PLANE_SCAN_INDEX_POLICY](../2.0.0/arguments/infra-plane/INFRA_PLANE_SCAN_INDEX_POLICY.md),
[INFRA_PLANE_SCAN_INDEX_FIELDS](../2.0.0/arguments/infra-plane/INFRA_PLANE_SCAN_INDEX_FIELDS.md),
[INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE](../2.0.0/arguments/infra-plane/INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE.md).

## GridFS binary residual (documented limitation)

The five `*-binary` endpoints arbitrate concurrent overwrites through the
unique `metadata.artifactId` index ensured at bucket setup: the loser's
`close()` throws `DuplicateKeyException`, the upload aborts, and the
endpoint returns a clean `EXCEPTION` result — exactly one writer wins.
Mid-stream download failures are logged `EXCEPTION` and rethrown so the
container aborts the response instead of reporting a clean EOF.

**Residual:** `GridFSDownloadStream` resolves the file document eagerly
(`openDownloadStream` fetches it before the HTTP 200 commits) but the
chunk cursor still opens lazily on first read, and there is **no
delete-during-read consistency** — a `remove-binary` landing mid-download
can still fault the stream (surfaced as the aborted-response `EXCEPTION`
above, never as silent corruption). True revision pinning/read locks are
out of scope; consumers that need immutable artifacts should version ids.

## Cache-coherence contract (S7)

`Saved*` entity caches are **read-through with TTL** (default 600 s idle)
behind every authorization decision. Security-relevant consequences,
documented as the landed contract:

- **Revocation propagates** on the next write-through (`Saved*.delete` /
  `update` ordering around every repository write), on TTL/size eviction,
  or immediately via the `$ rl-*`/`$ pg-*` terminal commands.
- **Single-instance deployment is assumed.** There is no cross-instance
  invalidation channel — a second app instance serving stale grants is a
  known limitation, not fixed by this initiative.
- **Check-then-act TOCTOU is inherent:** a grant can be revoked between the
  `SecurityController` check and the repository write; the window is
  bounded by cache freshness, not eliminated.
- `MongoDBModule` configuration is published as one immutable
  `MongoDBModuleState` snapshot (`config()`/`state()`/`wereLoaded()`); every
  reader captures it once per call, so no torn half-updated configuration
  can be observed mid-reload.

## Transport TLS posture

`Auth-Clear-Key` travels in a request header — over plaintext HTTP it is
sniffable. At every successful Spring context launch (boot and
`$ spring-start`/`$ spring-restart`) `SpringRuntimeModule` reports the
transport state read from core `NetworkModule.SSL_ENABLED` (the same flag
`SslSetterModule` wires into the embedded Tomcat connector): `WARNING`
when TLS is disabled (plaintext + credential exposure noted), `MESSAGE`
when enabled, `WARNING` "cannot be determined" when the network module is
absent. `$ iperf-stats` prints a `TLS_ENABLED` row (`true`/`false`/
`UNKNOWN`). Operators should treat a disabled-TLS `WARNING` as actionable.

## Known quirks (verified against source)

- **Latent NPEs on malformed documents.** Several guards fetch entities
  successfully but then dereference list/map fields without null checks:
  `approveConfigOwnerShip`/`approveTokenOwnerShip` call
  `service.getOwnedConfigs()`/`getOwnedTokens()`/`token.getOwners()`
  directly, `hasAccessForConfig`/`hasAccessForServiceReport` dereference
  `config.getIsActive()`/`serviceReport.getIsActive()`, and
  `isAuthorizedTokenUsage` dereferences `token.getAllowedServices()` and
  the per-caller `getAllowedEndPoints()`. A persisted document carrying
  `null` for those fields produces an NPE (surfacing as the service-layer
  `EXCEPTION` catch → `ProcessingResult` error), not a clean denial. Pinning
  tests document the asymmetry; fixing requires a data-contract decision
  (reject-at-write vs tolerate-at-read) and was left out of scope.
- **Identifier typos kept verbatim:** `hasPermittionForActionInCollection`
  (missing "s"), `Universal_Service.chekExistanceById`,
  `ServiceReports_Service.fetchOwnedList` parameter `requestMarketId`,
  log messages spelling "innactive"/"doesnt". Renaming is out of scope; the
  matrix above uses the real names.
- **`ServiceReports_Service.checkExistanceById` returns a failed-shape
  result for absent ids.** It answers `error(INFO, ..., false)` — a
  non-success `ProcessingResult` carrying `false` — where the other three
  entity repositories return `success(..., false)`. Pinned by tests;
  cosmetic inconsistency, not a security issue.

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
    VA -->|"no"| DENY3["SECURITY log → false"]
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

**Last verified:** 2.0.0-beta-01 — 2026-12-22
