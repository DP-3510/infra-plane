# Review — docs-08b (security-model + secrets-management + module-security)

- **Step:** docs-08b (N4, docs parity — security pages)
- **Stage:** review r1
- **Date:** 2026-12-18
- **Reviewer:** independent reviewer subagent

## Verdict: APPROVED

All acceptance criteria met. Every factual claim spot-checked independently
against source; the permission matrix was verified exhaustively (all ~37
service-method guard call sites across all 6 services, not just a sample).
`check-docs.sh` re-run by reviewer → EXIT 0.

## Evidence inspected

### Files reviewed (full reads)

- `docs/service/security-model.md` (245 lines)
- `docs/service/secrets-management.md` (182 lines)
- `docs/service/module-security.md` (151 lines)
- `docs/service/README.md` (index update)

### Source files read/grepped for verification

- `security/SecurityController.java` (full, 201 lines)
- `security/ValidateAction.java` (full, 105 lines)
- All 6 `services/*.java` — `grep` of every `SecurityController.*` call site
  plus targeted reads (`ServiceReports_Service.java:115-160`,
  `Configs_Service.java:117-160`, `Base_Service.java`,
  `Universal_Controller.java:23`)
- `models/service/Service_Model.java`, `models/token/Token_Model.java`
  (`@Sensitive` annotations, field names)
- `loaders/env/MongoDBSecrets_EnvLoader.java`,
  `loaders/env/AdditionalVaultSecrets_EnvLoader.java`,
  `loaders/remote/AdditionalSecrets_Loader.java`,
  `loaders/L2DataLoadController.java` (full reads)
- `setters/MongoDBSetter.java`, `Main.java` (full reads)
- `modules/InfraPlanePerformanceModule.java` (full, 271 lines)
- Core (read-only): `LxSecretStoreInt.java`, `SecretManagerModule.java`,
  `builders/env/modules/VaultModuleBuilder.java`,
  `tools/adapters/VaultServerAdapterModule.java`,
  `tools/security/Sensitive.java`, `loaders/**/VaultSecretsEnvLoaderModule.java`,
  `NetworkSecretsLoaderModule.java`, `NetworkSecretsEnvLoaderModule.java`

### Commands run by reviewer

- `bash tools/docs/check-docs.sh` → **EXIT 0**: markdownlint 82 files 0
  issues; check-links OK (3 pre-existing KNOWN-VIOLATION for planned
  docs/2.0.0 pages); check-mermaid OK (15 blocks); check-freshness OK
  (45 scanned, 25 exemptions, 0 warnings).

## Independent verification detail

### 1. Permission matrix (highest-risk content) — fully verified

Grep-verified **every** `SecurityController` call site in all 6 services
(≈37 guarded methods). Every matrix row matches source exactly:

- `Services_Service`: checkExistanceById/fetchById→READ,
  place/replaceById→WRITE, removeById→DELETE on
  `MongoDBModule.SERVICES_COLLECTION_NAME` (:37,:53,:70,:86,:103) ✓
- `Configs_Service`: same READ/WRITE/DELETE pattern on
  `CONFIGS_COLLECTION_NAME` (:40,:56,:73,:89,:106); `fetchOwnedById`→
  `hasAccessForConfig` (:123); `fetchOwnedList`→`isServiceAuthorized` +
  per-item `isActive && approveConfigOwnerShip` (:138,:146) ✓
- `ServiceReports_Service`: same CRUD pattern on
  `SERVICES_REPORTS_COLLECTION_NAME` (:42,:58,:76,:91,:108);
  `fetchOwnedById`→`hasAccessForServiceReport(READ)` (:125);
  `fetchOwnedList`→`isServiceAuthorized(requestMarketId,…)` + per-item
  filter (:140,:148); `replaceContentOfOwnedById`→
  `hasAccessForServiceReport(WRITE)` (:168) ✓
- `Tokens_Service`: same CRUD pattern on `TOKENS_COLLECTION_NAME`
  (:37,:53,:70,:86,:103); `approveAccessToEndPoint`→
  `isAuthorizedTokenUsage(requestMakerId, authHashKey, requestedEndPoint,
  tokenOwnerId, tokenId)` → `success(INFO,"Access approved.",true)` (:122-123) ✓
- `Universal_Service`: all 10 methods → `hasPermittionForActionInCollection`
  against caller-supplied `(dataBaseName, collectionName)` — READ ×4
  (:37,:54,:72,:90), WRITE ×4 (:109,:127,:146,:164), DELETE ×2 (:184,:202) ✓
- `Base_Service.status()`: static, unauthenticated, returns `String` ✓
- Collection constants: all four services bind
  `MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` + own collection constant
  (Configs_Service.java:23-24 etc.) ✓

### 2. `SecurityController` 8-method table — verified against source

All 8 methods present with correct ordered check chains:

- `isServiceAuthorized` (:85-107): null-hash→SECURITY, fetch→null→false,
  `!isActive`→SECURITY, `getAuthHashKey().equals(authHashKey)` (:101 —
  `String.equals`, non-constant-time, as documented) ✓
- `hasPermittionForActionInCollection` (:109-118): isServiceAuthorized →
  `ValidateAction.serviceToCollection` ✓
- `hasAccessForConfig` (:120-136): isServiceAuthorized →
  approveConfigOwnerShip → config isActive ✓
- `hasAccessForServiceReport` (:138-162): isServiceAuthorized →
  approveServiceReportOwnerShip → report isActive →
  `ValidateAction.serviceToServiceReport` ✓
- `isAuthorizedTokenUsage` (:164-200): isServiceAuthorized(requestMakerId)
  → approveTokenOwnerShip(tokenOwnerId,tokenId) → token isActive →
  `allowedServices.containsKey(requestMakerId)` →
  `allowedEndPoints.contains(requestedEndPoint)` ✓
- Three `approve*OwnerShip` methods: bidirectional checks verified
  (:28, :55, :74); `approveServiceReportOwnerShip` null-list rejection at
  :46-47 confirmed (basis for doc's serviceToServiceReport safety claim) ✓

`ValidateAction` claims verified: `serviceToCollection` null-arg/null-list
→ERROR, walk-miss→SECURITY with context block (ValidateAction.java:23-72);
`serviceToServiceReport` null-args→ERROR, absent report id→silent `false`
(:102), no null-check on `ownedServiceReports` list (:95-97) ✓.

### 3. Documented quirks — all confirmed

- `ServiceReports_Service.fetchOwnedList` always-error: authorized branch
  builds list with no success return; falls through to
  `error(SECURITY,"Access denied.")` (:135-155) ✓
- `fetchOwnedById` WARNING denial at :128 (`LogStatus.WARNING`, unique
  among services — Configs uses SECURITY at :128) ✓
- `Universal_Controller.java:23` literal `// TEMPORALLY NO SECURE LAYERS`;
  doc's reconciliation (no controller-level authz annotations anywhere;
  all 10 service methods do guard) is accurate ✓
- `String.equals` at SecurityController.java:101 ✓
- Typos kept verbatim: `hasPermittion…`, `chekExistanceById`,
  `requestMarketId` (ServiceReports_Service.java:137), "innactive" in log
  messages (:98,:130,:149,:176) ✓
- Token-owner principal not authenticated (no owner authHashKey param) ✓

### 4. secrets-management.md — verified

- `LxSecretStoreInt` contract: defensive copies on put/get
  (SecretManagerModule.java:90,143), `use` zeroes private copy (:261),
  `useAndClear` removes+zeroes (:285-309), `remove`/`clear` zero after
  removal (:177-179,:221-223), all under `SECRET_LOCK` (:32) on non-root
  `RegistryModule` `"core-secret-registry"` (:28,36) ✓
- Secret inventory keys all real: `MONGO_DB_AUTH_{DATA_BASE,USER,PWD}`,
  `ADDITIONAL_VAULT_SECRET_{PATH,TOKEN}`, `KEY_STORE_PWD`,
  `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_{PATH,TOKEN}` (core
  VaultSecretsEnvLoaderModule.java:35-42, NetworkSecretsLoaderModule.java:68,
  NetworkSecretsEnvLoaderModule.java:47-60) ✓
- VAULT gating: `VAULT_USE` default false, `VAULT_PROTOCOL` default https
  (must be http/https), `VAULT_PORT` default 8200 via parsePort,
  `VAULT_HOST` parsed with no default → required when enabled
  (VaultModuleBuilder.java:26-28,37-40,62) ✓
- Loader chain: `L2DataLoadController.loadEnvSecrets`→MongoDBSecrets_EnvLoader
  (WERE_LOADED gate :86, VAULT_USE/MONGO_DB_AUTH skip :90-94, per-key
  `exist` check so Vault pre-load wins :32-57, validate :65-82);
  `loadRemoteSecrets`→AdditionalVaultSecrets_EnvLoader then
  AdditionalSecrets_Loader (both gated VAULT_USE && MONGO_DB_AUTH;
  coordinate exist-check → SECURITY :83-84; self-removal of both
  coordinate secrets at :106-107 — doc's line cite exact) ✓
- `MongoDBSetter`: credential only when `MONGO_DB_AUTH==true` && all three
  secrets exist (:61-62); nested `use` USER→DATA_BASE→PWD (:76-95);
  `new String(user)`/`new String(dataBase)` String intermediates (:86-87);
  password stays `char[]` into `MongoCredential.createCredential` ✓
- TLS: `get("TRUST_STORE_PWD")`/`get("KEY_STORE_PWD")` defensive copies +
  `Arrays.fill('\0')` in finally (:106-113,:122-133) ✓
- `Main.clearSecrets()` removes exactly the 5 documented keys after
  `springBootStart` (Main.java:53-54,:85-94) ✓
- `@Sensitive` is a marker annotation (Sensitive.java — empty @interface)
  on `Service_Model.authHashKey` (:15-16) and `Token_Model.id` (:15-16) ✓
- VaultServerAdapterModule: `VAULT_ADDR + "/v1/" + path`, `X-Vault-Token`
  header, HTTP 200 required, `/data/data` node, throwable-message
  suppression rationale (:90-94,:135-142,:153-154) ✓

### 5. module-security.md — verified vs feat-03 output

`InfraPlanePerformanceModule.java` (now `implements LxModuleSecInt` :34):

- `SECURITY_ID = "infra-plane-performance-module"` (:37), `getSecurityId()`
  (:108) ✓
- `getProtectionState()` synchronized on `SECURITY_LOCK`, default
  `UNPROTECTED` (:45-46,:60,:111-115) ✓
- `getSecurityPolicy()` returns injected policy; null →
  `OpenSecurityPolicyModule` fallback (:90,:124) ✓
- All 4 transitions funnel through `checkPermission` BEFORE the state
  mutation (:136-141,:156-161,:176-181,:196-201); PROTECT→LOCKED (:181),
  UNPROTECT→UNPROTECTED (:201) ✓
- `checkPermission` → `SECURITY_POLICY.authorize(operation, this,
  authorization)` (:229); null operation → ERROR (:224-227) ✓
- Denied outcomes re-wrapped via `ProcessingResult.errorWithoutOutput` in
  `toTransitionError` (:263-270) ✓
- 4-arg ctor `(long,int,int,LxSecurityPolicyInt)` is the policy injection
  point (:76-91); no-arg ARE_SET=false (:57), arg ctors ARE_SET=true (:86) ✓
- Immutable module, getters ungated (:95-104) — doc's "no WRITE target"
  reasoning matches source comment (:30-33) and feat-03 STATUS note ✓
- 3 rejected evaluations consistent with feat-03 review verdict
  (Saved* = static HashMaps; profile = hint value object; registerTokenType
  unneeded; MongoDBModule/EndPointModule = static holders) ✓
- "all 37 REST endpoints" scope claim consistent with docs-09a verified
  count ✓

### 6. Gates

- Footers `**Last verified:** 2.0.0-beta-01 — 2026-12-18` on all 3 pages ✓
- All internal links resolve (check-links OK; targets
  endpoints/services/security-controller/auth-hash-support/
  quick-entities-access/performance-module/data-models/saved-entities/
  request-flow/boot-sequence/module-orientation all exist) ✓
- `docs/service/README.md` index: 3 rows marked `landed (docs-08b)`,
  saved-entities correctly remains `planned — docs-08c` ✓
- Mermaid blocks pass syntax check (15 blocks total) ✓

## Findings

None blocking.

## Non-blocking observations

1. **Stale "docs-08b (planned)" pointers outside step scope** —
   `docs/README.md:19` (service/ row still says "security/secrets/
   saved-entities pages land in docs-08b/c" and "partially populated") and
   several `docs/api/**` pages still reference docs-08b as planned. The
   implementer correctly flagged this; it needs a cleanup sweep —
   **docs-10b reconciliation should own it** (its mandate already includes
   resolving stale index references). Not a defect of this step.
2. `ValidateAction.serviceToServiceReport` can still NPE if a matched
   `Report_Model.permissions` is null (:99 `getPermissions().contains`) —
   the doc covers the null *list* case but not null per-report permissions.
   Cosmetic gap; behavior is a caught EXCEPTION upstream, not a security
   bypass (exception → error result). Optional one-line note for a future
   pass; does not block.
3. Doc says module transitions are "idempotent on the already-active
   state" — source re-sets state unconditionally after the gate (comment
   at InfraPlanePerformanceModule.java:129 calls this idempotent success).
   Doc mirrors the source's own characterization; accurate enough.

## Recommendation

**APPROVED.** No re-review required. Suggested follow-up for orchestrator:
route the stale "docs-08b (planned)" pointer sweep to docs-10b (already in
its reconciliation scope); optionally note the `serviceToServiceReport`
null-permissions NPE edge in a future docs touch.
