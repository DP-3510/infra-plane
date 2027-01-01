# Remediation design — infra-audit-hardening (revision r1)

Detailed remediation design for every confirmed finding in
`research/api-security-audit.md`, `research/concurrency-audit.md`,
`research/performance-audit.md`, and `research/surface-drift-audit.md`.
All `path:line` references verified against the working tree on
`main-dev`. Path prefix for Java files:
`infra-plane/src/main/java/io/github/dp3510/infra_plane/` (abbreviated
`src/main/...` below); tests under `infra-plane/src/test/java/...`.

Conventions every fix must follow (DP-3510 style + repo rules):

- `ProcessingResult<T>` for all fallible operations; exceptions only at
  real boundaries, converted immediately; no exceptions escape service
  internals.
- Spring: constructor injection into `private final` fields; **no
  `@Autowired`**, no DI framework additions.
- Secrets in `char[]` only; wipe after use; constant-time compares
  (`AuthHashSupport.compareAuthHashes` precedent).
- No streams/lambdas/`var`/**records** in production code (plain final
  classes only); anonymous classes for callbacks; UPPER CASE section
  comments (`// VARIABLES`, `// CONSTRUCTORS`, `// READ`, `// WRITE`,
  `// DELETE`, `// OTHER`).
- Every new tunable: parsed in `InfraPlanePerformanceModuleBuilder`
  into the immutable `InfraPlanePerformanceModule`, printed by
  `commands/status/InfraPlanePerformanceStatsCommand`, documented in
  `docs/2.0.0/arguments/`, `expl/environment/`, and docker preset env
  files, and reloadable via `InfraPlaneBuildModulesCommand` →
  `SpringRuntimeModule.rebuildConfigurationModules()` →
  `invalidatePerformanceCaches` (`commands/modules/
  InfraPlaneBuildModulesCommand.java:84-107`). Per-call env keys
  (precedent `SecurityController.ADMIN_DATABASES_ENV_KEY`,
  `security/SecurityController.java:35-82`) skip builder wiring but
  MUST still appear in the stats command output (step st-07 owns this).
- API-compat gate: removing/changing public signatures requires explicit
  user approval; backward-incompatible auth-protocol changes are a
  veto-and-report item, never absorbed silently.
- Streaming discipline: every resident bound must be declared; bounded
  queues declare overflow policy; skip/reject paths counted.

Driver note (verified): `mongodb-driver-sync` **5.13.0** is managed by
`spring-boot-dependencies` 4.2.0 (`~/.m2/.../spring-boot-dependencies/
4.2.0.pom:152` `<mongodb.version>5.13.0`); `MongoBulkWriteException` and
`MongoWriteException` live in `mongodb-driver-core` 5.13.0 (verified in
the local repo jar).

---

## Part 1 — Security findings and fix designs

### S1. HIGH — Privilege escalation via management-collection writes

(requires user decision — see Decision ledger)

**Finding (verified):** `place`/`replace-by-id`/`remove-by-id` on
`/services`, `/configs`, `/service-reports`, `/tokens` are gated only by
collection-level `WRITE`/`DELETE` on the four fixed infra collections
(`services/{Services,Configs,ServiceReports,Tokens}_Service.java`). Any
service holding `WRITE` on `SERVICES_COLLECTION_NAME` can mint or rewrite
`Service_Model` documents — arbitrary `dataBases[]` grants,
`isActive=true`, self-chosen `authHashKey` — i.e. full privilege
escalation. Same pattern for configs `owners`, tokens
`allowedServices`/`allowedEndPoints`. There is no admin tier and no
self-protection.

**Proposed design — "management-write allowlist" (Option A, recommended):**

Mirror the proven `create-collection` pattern
(`SecurityController.ADMIN_DATABASES_ENV_KEY`,
`security/SecurityController.java:35-82`): introduce a new env key
`INFRA_PLANE_MANAGEMENT_WRITERS` — a comma-separated allowlist of service
ids permitted to perform `place`/`replace-by-id`/`remove-by-id` on the
four management collections. Semantics:

- Unset/empty → **deny all** management writes (fail-closed), consistent
  with `INFRA_PLANE_ADMIN_DATABASES`. Behavior change for deployments
  relying on collection-WRITE for management → **user decision D1** on
  the default (deny-all vs warn-and-allow transition).
- Read per call via `ModuleManager.getEnvironment()` — honors
  `[$ env-edit]`/`[$ rb-modules]` without restart; **no builder wiring**,
  but the stats command MUST print its effective value (owned by st-07).
- Enforcement point: new `SecurityController` guard,
  `hasPermittionForManagementWrite(id, authHashKey, collection)` =
  `isServiceAuthorized` + `ValidateAction.serviceToCollection(...WRITE)`
  (grant requirement unchanged) **AND** `isServiceInManagementWriters(id)`.
  Same guard for DELETE (`remove-by-id`).
- READ/`fetch-by-id`/`fetch-owned-*` unchanged; ownership-scoped
  operations keep the bidirectional-ownership model.
- Self-modify guard (D2): reject `replace-by-id`/`remove-by-id` on
  `/services` where `id == requestMakerId` unless allowlisted —
  prevents a compromised WRITE-granted service rewriting/locking out
  its own grants.

**Alternatives considered:** Option B (`Permissions_Model.ADMIN` grant
value) — bigger blast radius: schema change inside `Service_Model`,
`ValidateAction`, all stored service docs, SDK grant construction.
Rejected as primary. Option C (ownership-scoped management writes) —
services don't "own" services; doesn't fit the model.

**Safe sub-fixes that do NOT need the decision (ship regardless):**

1. **Strip `authHashKey` from service fetch responses.** `GET
   /services/fetch-by-id` returns the full `Service_Model` including
   `authHashKey` (unsalted SHA-256, offline-brute-forceable) to any
   service with READ on the services collection
   (`@Sensitive` on `models/service/Service_Model.java:15` is not
   honored by REST serialization). Fix at the service boundary:
   `Services_Service.fetchById` returns a copy with `authHashKey`
   nulled (minimal BC-safe change on the existing model; a
   `Service_Model_Public` DTO is the cleaner alternative — implementer
   chooses, prefer the copy). Internal security paths keep using the
   cached full model. Must also cover `place`/`replace-by-id` responses
   if they echo the model. Step **st-18**, ordered BEFORE the
   decision-gated st-17.
2. Ownership/`isActive` semantics unchanged — no silent grant changes.

### S2. HIGH — Cleartext `Auth-Clear-Key`, advisory token system

(partially decision-gated; BC veto applies to protocol change)

**Findings (verified):**

- `Auth-Clear-Key` header is cleartext on every call (SDK
  `BaseRequestsBuilder.java:56-59`; server hashes via
  `tools/AuthHashSupport.java:18-34`). Secrecy relies entirely on core
  `NetworkModule.SSL_ENABLED` TLS — unverified in deployments, no
  app-layer enforcement.
- Stored `authHashKey` is unsalted SHA-256 of the clear key
  (`models/service/Service_Model.java:15-16`).
- `isAuthorizedTokenUsage` never authenticates `tokenOwnerId`
  (`security/SecurityController.java:241-242`); **no data endpoint
  requires a token** — advisory oracle only.
- No replay protection, nonce, timestamp window, rate limiting, or
  lockout on auth failures.

**Design:**

- *Safe now — assigned to step st-30:* boot-time `LogStatus.WARNING`
  when the effective TLS state is disabled (accessor TBD at impl —
  check core `NetworkModule`/`ModuleManager` in the authorized read-only
  core root), plus a `tlsEnabled` informational line in
  `InfraPlanePerformanceStatsCommand` output, plus a
  `docs/service/security-model.md` note. If the core flag is not
  readable at app layer, degrade to documenting the requirement and
  recording the gap — do not invent a parallel TLS detector.
- *Decision-gated (BC veto — report, don't implement):* any change to
  the auth exchange (HMAC challenge-response, nonce, salted+peppered
  hash, mandatory token gate) breaks the SDK contract and every stored
  `authHashKey`. Recorded as decision **D3**; step is BLOCKED.
- *Rate limiting / lockout:* env-gated bounded failure counter per
  service id (bounded map ~10k ids, window+lockout knobs) consulted in
  `isServiceAuthorized` before hash compare — decision **D4**; bundled
  with the optional transport filter **A6/D8** in step st-20.
- *Token owner authentication:* real impact nil while tokens are
  advisory; folded into S4/D5 decision.

### S3. MEDIUM — Functional/security-consistency bugs (safe fixes, no decision)

1. **`ServiceReports_Service.fetchOwnedList` always returns error**
   (verified `services/ServiceReports_Service.java:132-156` — missing
   success return). Fix: `ProcessingResult.success(...)` with the
   filtered list; mirror `Configs_Service.fetchOwnedList`; add null-
   guard on `fetchService(requestMarketId)` before
   `.getOwnedServiceReports()` (currently NPE→EXCEPTION). Step **st-01**.
2. **`fetchOwnedById` denies at `WARNING`** (`:125`) → `LogStatus.SECURITY`
   for a consistent audit signal. Same step st-01.
3. **`ValidateAction.serviceToServiceReport` silent-false + missing
   null-check** (`security/ValidateAction.java:95-102`): add
   `ownedServiceReports == null` guard and `LogStatus.SECURITY` denial
   log on absent report id, symmetric with `serviceToCollection`.
   Dedicated step **st-32**, ordered BEFORE the st-24 test sweep so
   tests certify the fixed behavior.
4. **`fetch-by-id` hash disclosure** — S1 sub-fix 1 / step st-18.
5. **`/infra-plane/status` unauthenticated** — returns core version, app
   name, port. Open question D9; default: keep public for health checks,
   document.

### S4. MEDIUM — Token surface inconsistencies (decision-gated; SDK contract verified)

**Verified SDK contract** (read-only root
`sdks/infra-plane-integration-sdk`):

- `AdditionlRequestsBuilder.approveAccessToEndPoint(tokenId, tokenOwner,
  endPoint)` (`request_builders/AdditionlRequestsBuilder.java:29-60`)
  sends `GET /infra-plane/tokens/approve-access-to-end-point?endPoint=…`
  with headers **`Token-Owner: <tokenOwner>`** and **`Id: <tokenId>`** —
  the builder comment says "Id : clear token id". `InfraPlaneAdapter.
  approveAccessToEndPoint` (`InfraPlaneAdapter.java:653-689`) is the only
  SDK caller.
- Server side (`Tokens_Controller.java:112-116`) SHA-256-hashes the `Id`
  header before lookup; CRUD endpoints (`exist/fetch/remove-by-id`) take
  the raw `id` **header un-hashed** (`Tokens_Controller.java:33-97`).
- `Token_Model.id // HASH` comment suggests hashed `_id`s. Whether token
  documents are actually stored hashed is **unverifiable from the repo**
  (data lives in Mongo; `presets/` has token examples — surface-drift
  §6 verified preset shapes but did not resolve the `_id` convention).

**Compatibility analysis per option:**

- **Option (a) raw `_id` everywhere (recommended):** server stops
  hashing `Id` in `approve-access-to-end-point` and looks up the raw id.
  Wire format is IDENTICAL (SDK already sends the clear id) → **no SDK
  change required**; only server lookup semantics + stored-doc
  convention change. Existing hashed-`_id` token docs become
  unreachable → requires data migration note (re-issue or re-key tokens)
  — flag in docs/CHANGELOG. CRUD `id` transport normalized header→
  `@RequestParam` for consistency (SDK does not call token CRUD —
  verified §2.5 of api audit — so transport change is safe for known
  consumers).
- **Option (b) hashed `_id` everywhere:** server hashes the CRUD `id`
  header too. Wire format for approve unchanged; CRUD callers must pass
  the CLEAR id and server hashes — consistent API, but every existing
  raw-`_id` doc migrates, and any out-of-repo management tooling that
  addresses docs by stored `_id` breaks. No SDK change needed either
  (SDK doesn't call CRUD).
- Either way the `Token-Owner` unauthenticated-principal quirk
  (`SecurityController.java:241-242`) stays documented until tokens gain
  a real enforcement point.

**Step st-19** implements the D5 decision; BLOCKED until decided.

### S5. MEDIUM — Unbounded request payloads / DoS surface

Fix via new env knobs (full §7 wiring — numeric knobs owned by st-07,
enforcement by st-12):

- `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` (default 10000, `>=1`):
  reject `exist-many-by-id`, `fetch-many-by-id`, `remove-many-by-id`
  when `ids.size()` exceeds cap → `ProcessingResult.error(
  LogStatus.WARNING, ...)` before any Mongo work.
- `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` (default 1000):
  same for `place-many`, `replace-many-by-id`.
- `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` (default 64): cap
  `CreateCollectionRequest.indexes` size.
- Enforcement in `Universal_Service` (request validation layer) — keeps
  repository reusable; WARNING not SECURITY (malformed request).
- `fetchManyById` materializes all matches (`Universal_RepositoryImpl
  .java:196-228`) — bounded by the ids cap × doc size; consumers
  needing larger sets self-chunk (QRE `ChunkedFetchSupport` precedent).
  Documented; streaming variant deferred.
- `fetch-owned-list` unbounded — bounded by operator-controlled service
  doc size; pagination is API item A3.

### S6. Input validation hardening (safe)

- `dataBaseName`/`collectionName` reach `getDatabase().getCollection()`
  with null-check only (`setters/MongoDBSetter.java:277-278`). Add
  length cap + blank/control-char rejection at `Universal_Service`
  entry producing WARNING (Mongo rejects illegal names server-side
  today → EXCEPTION; this makes it a clean client error). Exact charset
  rule: implementer verifies against Mongo namespace rules; keep
  conservative (reject only clearly-illegal: empty, over-length >120,
  control chars).
- `place-many` per-document `_id` validation: whole-request WARNING
  listing offender count (no partial accept — clean semantics).
- Universal `removeById`/`replaceById` no-match honesty: check
  `DeleteResult.getDeletedCount()`/`UpdateResult.getMatchedCount()` →
  WARNING "no document matched". Response shape unchanged
  (`ProcessingResult<String>`), only LogStatus/message — flag in review.
- Universal `place()`/`placeMany` find-then-insert pre-check
  (`Universal_RepositoryImpl.java:289-292,301-336`; perf F6 /
  concurrency F4 universal domain): remove the `find().first()`
  pre-check, rely on unique `_id` + `DuplicateKeyException`→WARNING —
  same fix shape as st-08 for entity repos. Dedicated step **st-33**
  (kept separate from st-08's entity-repo scope and st-13's validation
  scope — one concern per step).

### S7. Security-decision staleness (document + ordering fix)

Concrete fix under concurrency C3 (evict-before-write, st-14). Document
in `docs/service/security-model.md` (st-26): `Saved*` caches are
read-through with TTL (default 600 s); revocation propagates on
write-through ordering, TTL expiry, or `rl-*`/`pg-*` commands;
**single-instance deployment assumed** — multi-instance needs an
invalidation channel (none exists; recorded as known limitation, not
fixed this initiative).

---

## Part 2 — Concurrency findings and fix designs

### C1. HIGH — Live-cached model mutation (F1, verified)

`ServiceReports_Service.replaceContentOfOwnedById`
(`services/ServiceReports_Service.java:165-168`) fetches the **live
cached** `ServiceReport_Model` via `QuickEntitiesAccess.fetchServiceReport`,
calls `setContent(content)` on it — mutating an object shared by all
threads — then persists. Data race on `content`; cache poisoning if
`replaceById` fails.

**Fix (local, safe) — step st-02:** never mutate the cached instance.

```java
// pseudo-shape (ProcessingResult discipline; no streams/lambdas)
ProcessingResult<ServiceReport_Model> fetchResult =
    serviceReportsRepository.fetchById(id);
if (!fetchResult.getSuccess() || fetchResult.getData() == null)
    return ProcessingResult.error(LogStatus.WARNING, "Service report not found.");
ServiceReport_Model fresh = fetchResult.getData();   // repo builds a NEW instance — verify at impl
fresh.setContent(content);
return serviceReportsRepository.replaceById(fresh);
```

Verify `ServiceReports_RepositoryImpl.fetchById` constructs a fresh model
from the `Document` (audit indicates yes — `document.get("content",
Document.class)` at fetch time); if it shares state, add an explicit
copy. Rule encoded in docs (st-26): **cached `*_Model` instances are
read-only; mutation requires a repository-fresh copy**.

### C2. MEDIUM-HIGH — Torn `MongoDBModule` static reads during `$ rb-modules` (F2, verified) — TWO compile-atomic steps

`modules/MongoDBModule.java:8-25` — ~10 `public static` non-volatile
fields rewritten field-by-field by `MongoDBModule_EnvLoader`
(`clearDependentModules` nulls 8 fields `:26-37`; `tryToLoad` writes
`:75-86`; `processing()` then calls `validate()` reading the fields
`:95-140` and sets `WERE_LOADED`). Concurrent request threads read the
fields per call → torn config (new DB + old collection → misrouted
writes). **14 reader files verified by grep** (excluding the loader
itself): `commands/status/MongoStatusCommand.java`,
`execution/SavedEntitiesExecutor.java`,
`loaders/env/AdditionalVaultSecrets_EnvLoader.java`,
`loaders/env/MongoDBSecrets_EnvLoader.java`,
`loaders/remote/AdditionalSecrets_Loader.java`,
`repositories/implementations/{Configs,ServiceReports,Services,Tokens}
_RepositoryImpl.java`, `services/{Configs,ServiceReports,Services,
Tokens}_Service.java`, `setters/MongoDBSetter.java`. Plus **8 test
files** referencing the fields (compile-coupled).

**Fix — immutable holder, single atomic publication, in TWO steps:**

**st-03 (additive, compile-green):**

1. New `modules/MongoDBConfig` — immutable: `private final` fields for
   the 10 values; no setters.
2. New `modules/MongoDBModuleState` (or fold into one holder class —
   implementer chooses, prefer ONE class `MongoDBModuleState` holding
   `MongoDBConfig config` + `boolean wereLoaded`, both final):
   `private static volatile MongoDBModuleState STATE =
   MongoDBModuleState.empty()` where `empty()` = a NON-NULL holder with
   a NON-NULL `MongoDBConfig` whose fields are null/defaults +
   `wereLoaded=false` — **non-null default is mandatory**: ~81 read
   sites must never see a null holder or NPE (field reads return null
   exactly as today's statics do; `MongoDBSetter.java:49` and
   `SavedEntitiesExecutor.java:97` already treat unloaded as disabled).
3. `MongoDBModule.config()` → `STATE.config` (single volatile read,
   immutable snapshot); `MongoDBModule.state()` → `STATE`;
   `MongoDBModule.wereLoaded()` → `STATE.wereLoaded`;
   `MongoDBModule.publish(state)` → one volatile write.
   **Non-null contract (clarified r2):** `config()` never returns null —
   before first publish it returns the `empty()` holder's config whose
   FIELDS are null/defaults, preserving today's pre-load
   `WERE_LOADED=false` semantics (`MongoDBSetter.java:49`,
   `SavedEntitiesExecutor.java:97`, `MongoStatusCommand.java:40-46`).
   Existing public static fields **remain untouched** in this
   step — nothing reads `config()` yet; build stays green.

**st-04 (migrate-and-remove, compile-green at completion):**

1. `MongoDBModule_EnvLoader` rewritten assemble-then-publish:
   `tryToLoad` parses into locals → builds candidate `MongoDBConfig` →
   `validate(candidate)` checks the CANDIDATE's fields (not the
   published state — fixes today's validate-after-partial-write smell)
   → single `MongoDBModule.publish(new State(candidate, wereLoaded))`.
   `clearDependentModules` publishes an empty/cleared state instead of
   nulling fields. Failure paths publish `wereLoaded=false` state.
2. All 14 reader files migrated: `MongoDBModule.X` →
   `MongoDBModule.config().getX()`; methods needing ≥2 fields capture
   `MongoDBModuleState state = MongoDBModule.state()` (or `config()`)
   ONCE per call for intra-call consistency. `WERE_LOADED` readers →
   `wereLoaded()`.
3. Public static fields REMOVED at the end of this step; the 8 coupled
   test files updated in the same step.
4. **BC note:** fields are internal plumbing — the SDK has its own
   `EndPointModule` and never touches `MongoDBModule` (verified). Removal
   is an internal refactor; CHANGELOG note in st-26. No deprecated
   mirrors are kept (they could never stay consistent).

### C3. MEDIUM — Write-then-cache staleness / non-atomic cache+DB (F3, verified)

Every entity repository does `mongoOp()` **then** `Saved*.update/delete()`
(e.g. `Services_RepositoryImpl.java:321-322,344-345`; same in Configs/
Tokens/ServiceReports impls). Between Mongo commit and cache update,
`QuickEntitiesAccess` serves pre-write state to `SecurityController` →
ghost authorization window.

**Fix — evict-before-write (step st-14):** for `removeById` and
`replaceById` on the four entity repositories:

1. `Saved*.delete(id)` **before** the Mongo op.
2. Mongo op.
3. On success: do NOT re-warm — next `QuickEntitiesAccess.fetch*`
   repopulates read-through.
4. On Mongo failure: cache already evicted → next fetch re-reads DB →
   self-healing, no divergence (strictly better than today's
   write-then-cache).

`place` unchanged (`Saved*.update` no-ops for uncached ids; document
the asymmetry). Residual documented (S7): check-then-act authz TOCTOU
(F14) is inherent; multi-instance has no invalidation channel.

### C4. MEDIUM — Find-then-write TOCTOU + false-success in entity repos (F4, verified)

- `Configs_RepositoryImpl`/`ServiceReports_RepositoryImpl`: `find()
  .first()` pre-check then `insertOne`/`replaceOne`/`deleteOne`.
- `Services_RepositoryImpl`/`Tokens_RepositoryImpl`: no existence check;
  double `place` → raw driver exception → EXCEPTION (noisy).

**Fix (step st-08):**

1. `place`: attempt `insertOne`, catch duplicate-key
   (`DuplicateKeyException`/`MongoWriteException` code 11000 — verify
   exact driver 5.13 type at impl; driver-core 5.13.0 confirmed to ship
   `MongoWriteException`/`MongoBulkWriteException`) →
   `ProcessingResult.error(LogStatus.WARNING, "already exists")`.
   Remove find-pre-checks (unique `_id` index is the real guard; also
   saves an RTT).
2. `replaceById`/`removeById`: `UpdateResult.getMatchedCount()`/
   `DeleteResult.getDeletedCount()` == 0 → WARNING "no document
   matched". Drop pre-checks.
3. Driver exceptions converted at repository boundary per existing
   `ProcessingResult` pattern.

### C5. MEDIUM — Unordered bulk writes, partial commits (F5, verified)

`Universal_RepositoryImpl`: `bulkWrite(ops, new BulkWriteOptions()
.ordered(false))` at `:327` (placeMany), `:399` (replaceManyById);
`deleteMany` chunks at `:677`. Driver is **mongodb-driver-sync/core
5.13.0** — bulk failures surface as `com.mongodb.MongoBulkWriteException`
(verified present in driver-core 5.13.0 jar).

**Fix (step st-09):**

- Switch write bulk ops to ordered semantics (default `ordered(true)`
  — stop at first failure). Per-chunk atomicity unchanged (each chunk is
  its own bulkWrite).
- On `MongoBulkWriteException`: the exception's `getWriteErrors()` gives
  the failing op's `getIndex()`; in ordered mode all ops BEFORE that
  index in the chunk are committed — the driver does NOT report a
  committed count, so the service computes
  `committed = chunkOffset + firstErrorIndex` and returns an EXCEPTION
  result stating "processed N of M documents before failure". Ops after
  the failure index are unattempted.
- Per-item success/failure reporting (richer contract) deferred —
  API-change decision, recorded in ledger (D10 covers ordering choice).
- Mongo multi-doc transactions rejected — requires replica-set
  transactions, changes deployment requirements; noted as future option.

### C6. MEDIUM — Secret material as `String` (F12, hygiene)

- `loaders/remote/AdditionalSecrets_Loader.java:35-64` — `requireText`
  returns `String`; intermediates never wiped.
- `setters/MongoDBSetter.java:124-128` — **driver-forced**:
  `MongoCredential.createCredential(String user, String source,
  char[] password)` requires `String` for username and source
  (verified signature use at `:124-126`). The two `new String(char[])`
  there CANNOT be removed — the driver API demands String. What CAN be
  fixed: ensure no OTHER `new String` on secret material in these files,
  wipe any `char[]` copies we create, and confirm `secretManager.use`
  callbacks wipe their arrays (core contract — verify).
- `models/service/Service_Model.java` `authHashKey` `@Sensitive String`
  — credential-equivalent hash; type change is API-visible → decision
  D12 (recommend keep String; hash is not cleartext).

**Fix (step st-11):** `char[]` path in `AdditionalSecrets_Loader`
(`requireCharArray`-style, wipe in `finally`, mirroring
`MongoDBSecrets_EnvLoader.parseCharArray` precedent); `MongoDBSetter`
keeps the two driver-forced conversions but adds wiping of any
intermediate arrays and a code comment documenting why the Strings are
unavoidable; sweep `toString()`/log paths for `@Sensitive` leaks
(verify `Service_Model.toString` — add explicit exclusion if needed).

### C7. LOW — `QuickEntitiesAccess` contains-then-get eviction race (F7)

`tools/QuickEntitiesAccess.java:37,55,73,91` — `contains(id)` then
`get(id)` are two monitor acquisitions; eviction between → null →
transient false denial. **Fix (folded into st-06):** atomic
`getIfPresent(id)` on each `Saved*` class (single synchronized method,
still touches `lastActivity`); `QuickEntitiesAccess` uses it.

### C8. LOW — `SavedEntitiesExecutor.RunResultCollector` blunt clear

`execution/SavedEntitiesExecutor.java:315-318` — `if (size >= 128)
results.clear()` drops ALL outcomes including in-flight runs'.
**Fix (step st-10):** evict oldest entries only (bounded FIFO
selection); in-flight results survive; engine-recreate
`clearResults()` path (F9) documented as intentional.

### C9. MEDIUM — GridFS fetch/delete + overwrite races, servlet-thread uploads (F6 — disposition: FIX NOW, step st-29)

`Universal_RepositoryImpl` + `Universal_Controller`:

- `fetchBinaryArtifact`: `findBinaryFile` → `openDownloadStream` →
  `StreamingResponseBody` (`:970-977`, controller `:336-340`). A
  concurrent `removeBinaryArtifact`/overwrite can delete the file
  between find and stream-open or mid-read → truncated 200 response.
- `placeBinaryArtifact` overwrite: find→delete→upload (`:915-928`);
  concurrent overwrites race but the unique `metadata.artifactId` index
  (`MongoDBSetter.java:390-394`) lets only one file doc win; loser
  aborts via `abortQuietly` — likely consistent, wasted bytes only.
- Uploads stream up to `BINFRA_PLANE_BINARY_MAX_BYTES` (512 MiB) on the
  **servlet request thread** — capacity hazard, not a race; mitigated
  by st-31's `server.tomcat.threads.max` pin + documented.

**Fix shape (st-29):**

1. **Eager stream resolution:** resolve the `GridFSDownloadStream` (or
   at minimum `openDownloadStream(file.getId())`) in the service/
   repository BEFORE the controller commits the 200 response — pass the
   open stream into `StreamingResponseBody`. Shrinks the
   find→commit window to stream-open only; a delete during the open
   still errors → clean error result instead of truncated 200.
2. **Mid-stream failure honesty:** wrap `transferTo` so a
   `MongoGridFSException`/IO failure mid-copy logs EXCEPTION and aborts
   the stream — the response may already be committed (documented
   residual: HTTP semantics can't un-send headers); at minimum the
   failure is loud in logs, never silent.
3. **Overwrite path:** keep unique-index arbitration; on
   `MongoWriteException`/duplicate during upload abort quietly (existing
   `abortQuietly`); add a test asserting the loser gets a clean
   WARNING/EXCEPTION result, not a hang.
4. **Residual documented:** true delete-during-active-read consistency
   would need GridFS revision pinning or app-level read locks — out of
   scope; recorded in security-model/concurrency docs (st-26).
5. Thread-pool bound via st-31 constants — no async offload (keeps the
   synchronous REST contract documented in `Universal_RepositoryImpl
   .java:61-78`).

### C10. Verified-safe / explicitly-dispositioned (no action)

`SpringRuntimeModule` lifecycle locking + volatile fields;
`InfraPlanePerformanceModule` immutability + `SECURITY_LOCK` (P1 nit
theoretical — noted); `Saved*` map monitor discipline; purge
`AtomicLong` publication; `ensuredScanIndexes`/`ensuredGridFSIndexes`
benign duplicate-create races; no `@Async`/`@Scheduled`/private pools.

**F8 explicit disposition (added r2):** `Saved*` `reloadAll()` wipe is
**accepted benign-by-design** — reload is operator-initiated via
`rl-*` commands, bounded by `SAVED_ENTITIES_MAX_SIZE`, each cache op is
individually synchronized (no corruption), the wipe window self-heals
via read-through repopulation, and a concurrent `add` lost between
snapshot and `deleteAll` is re-fetched on next access. No code change;
st-15b's chunked refetch preserves the same semantics. Recorded so the
"fix ALL concurrency problems" mandate has an explicit answer for F8.

---

## Part 3 — Performance findings and fix designs

### P1. HIGH — Per-request catalog scans (verified `MongoDBSetter.java:253-270,280,358`)

Every repo op → `getCollection` → `collectionExistenceCheck` →
`listDatabaseNames().into(ArrayList)` + `listCollectionNames().into(...)`:
2 catalog round-trips + materialization per request, per GridFS call.

**Fix — positive-existence cache (step st-05):**

- `MongoCollectionFactory` gains `ConcurrentHashMap<String, Long>
  knownNamespaces` keyed `"db.collection"` → expiry epoch millis.
- `getCollection`: cache hit & unexpired → resolve directly; else run
  existing full check; success → record `now + TTL`; failure → record
  nothing (**positive-only** — deleted-then-recreated collections are
  never masked beyond TTL; document).
- **Knob resolution mechanism (specified):** the factory has no
  `InfraPlanePerformanceModule` reference today. Add
  `private volatile InfraPlanePerformanceModule performanceConfig`
  with lazy `InfraPlanePerformanceModule.resolve()` (public static at
  `modules/InfraPlanePerformanceModule.java:291` — same pattern as
  `SavedServices.java:31-35`) + `resetPerformanceConfig()` that drops
  the module ref AND clears `knownNamespaces`. Wire the reset into
  `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches`
  (`commands/modules/InfraPlaneBuildModulesCommand.java:84-107`) via
  `springRuntime.getBean(MongoCollectionFactory.class)` — same
  best-effort pattern as the `Universal_RepositoryImpl` reset at
  `:96-104`.
- Bounds: `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` (def 300000),
  `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` (def 4096, `-1`=unlimited;
  on overflow evict oldest — track insertion order or evict arbitrary
  key, implementer picks, must stay bounded per §8).
- **Invalidation:** `createCollection` refreshes/clears the key on
  success; no drop-endpoint exists → TTL covers deletion.

### P2. HIGH — `Saved*` O(n) sweep per access (verified `SavedServices.java:44-59,89-137`)

`tryToClear()` iterates all `lastActivity` on EVERY
`contains`/`get`/`add`/`update`; auth path pays 2 sweeps per request;
`enforceSizeBound`/`reloadAll` are O(n²).

**Fix — amortized sweep + bulk paths (step st-06):**

- `private static volatile long lastSweep` per `Saved*` class (same
  class monitor). `tryToClear()` early-returns when
  `now - lastSweep < INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`
  (def 1000 ms — knob owned by st-07); otherwise sweeps + stamps.
  Per-access `lastActivity.replace(id, now)` still runs every call —
  LRU ordering preserved.
- **Declared residency bound (streaming discipline):** the size cap
  `SAVED_ENTITIES_MAX_SIZE` is now enforced at most once per sweep
  interval → transient overshoot bound = `maxSize + (adds per
  interval)`; worst case adds-per-interval is request-rate-bound, not
  history-bound — document `O(maxSize + sweepInterval × addRate)` in
  the class comment. TTL eviction similarly lags ≤ one interval —
  effective staleness bound = TTL + sweepInterval (was TTL).
- `enforceSizeBound`: single-pass — copy `(key, activity)` pairs once,
  select the `excess` oldest via repeated-min or insertion sort
  (plain loops, no streams), evict all at once. O(n log n) worst case
  once per sweep instead of O(n·excess).
- `reloadAll`/`SavedEntitiesReloadTask`: new synchronized `addBatch`
  (or `addAll`) inserts without per-item `tryToClear`; single sweep at
  end — reused by st-15b.
- C7's atomic `getIfPresent` in the same four files — same step.

### P3. MEDIUM-HIGH — Unbounded `*-many` lists

Covered by S5/st-12 knobs (st-07 owns definitions).

### P4. MEDIUM — Client-driven permanent index creation (verified `Universal_RepositoryImpl.java:92,746-747,819-841`)

`ensureScanIndex` creates a permanent server index for ANY client
`timeField`; `ensuredScanIndexes` unbounded `ConcurrentHashMap`.

**Fix — index-creation policy (step st-16, BLOCKED on D6):**

- `INFRA_PLANE_SCAN_INDEX_POLICY` env key read per call via
  `ModuleManager.getEnvironment()` (ADMIN_DATABASES precedent — no
  builder wiring; stats row owned by st-07):
  - `auto` — current behavior;
  - `allowlist` — auto-create only when `timeField` ∈
    `INFRA_PLANE_SCAN_INDEX_FIELDS` (comma-separated, per-call env);
  - `never` — never create; scan runs unindexed with one-time WARNING.
- Bound `ensuredScanIndexes` at `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`
  (st-07 knob, def 1024, `-1`=unlimited): on overflow stop caching new
  markers (createIndex is server-side idempotent no-op — repeated calls
  acceptable, documented).
- **D6 decision:** default value (`auto` preserves behavior; `allowlist`
  is the hardened recommendation). Step BLOCKED until decided.

### P5. MEDIUM — Sequential per-id saved-entity reload (verified `SavedEntitiesReloadTask.java:124-156`)

Up to 10k sequential `find().first()` RTTs.

**Fix — split into two steps:**

- **st-15a (repo seam):** add `fetchByIds(List<String> ids)` (chunked
  `Filters.in("_id", chunk)` by `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`) to
  the four entity `*RepositoryInt` seams + impls; mirror in ALL
  `Fake*Repository` test doubles (compiler-enforced per surface-drift
  §4.3); repo-level tests.
- **st-15b (reload task):** `SavedEntitiesReloadTask` refetches per
  chunk via the batch seam + st-06 `addBatch`; progress bar +
  cancellation checkpoints per chunk preserved.

### P6. LOW — Server/servlet limits (verified: no `application*.properties`)

**Fix (step st-31):** pin safe defaults in
`SpringBootApplicationRunner.DEFAULT_PROPERTIES`
(`modules/SpringBootApplicationRunner.java:19-22`, immutable
`Map.of`): `server.tomcat.threads.max` (e.g. 200),
`server.tomcat.max-swallow-size`, `server.max-http-request-header-size`.
Spring Boot **4.2.0** — verify relaxed-binding property names against
Boot 4.x (NOT 3.x docs). These are constants, not env knobs: env
override still works automatically via Spring relaxed binding
(`SERVER_TOMCAT_THREADS_MAX` etc.) — document that in st-26. Request
BODY size is NOT covered by Tomcat form limits (`@RequestBody` JSON is
materialized by Jackson regardless) — the real control is st-12's
app-level caps; document explicitly. Stats surface: not applicable
(constants, not tunables) — justified deviation recorded; docs in st-26.

### P7. Deferred perf items (explicit)

- **Mongo connection-pool knobs** (`MONGO_DB_*` pool/socket/timeout):
  DEFERRED — driver defaults (maxPoolSize=100) unverified under load;
  adding knobs requires new `MongoDBModule_EnvLoader` vars + stats +
  docs — recorded as follow-up, not this initiative (no PLAN §9
  commitment exists in the artifacts; if the orchestrator's PLAN.md
  lists them, this deferral is the recorded disposition).
- GridFS mid-stream consistency residual — C9.

---

## Part 4 — API improvement proposals

Constraint: every NEW API kind specifies its security coverage.
Existing model (per-request `Request-Maker-Id` + `Auth-Clear-Key` →
`isServiceAuthorized` + grant check) covers every endpoint; a
transport-layer filter (A6) is optional hardening, not required.

### A1. `POST /infra-plane/universal/count-by-time-range` — step st-22

- Body `TimeRangeScanRequest` → `ProcessingResult<Long>` via
  `countDocuments` with the same range filter as the scan.
- Security: `hasPermittionForActionInCollection(..., READ)` — identical
  to `fetch-docs-by-time-range`; same API kind, same coverage.
- Surfaces: `EndPointModule` constant, controller, service, repo method
  - `Universal_RepositoryInt` seam (mirrored in fakes), SDK builder is
  a **separate-repo follow-up** (recorded, not implemented here),
  `expl/downstream/rest-api.example.http` entry (st-22 touches +
  st-26 docs).

### A2. `count-by-id-set` — REJECTED

Marginal gain over `exist-many-by-id`; skip unless requested.

### A2b. Generic `query` endpoint — REJECTED (explicit)

A generic filter DSL is a new API *kind* requiring a strict DSL (the
`timeField` regex precedent), per-collection ACL reuse, and a much
larger security review surface (operator-injection, ReDoS, unbounded
projection). Not justified by any known consumer (QRE uses the
existing surface). Recorded as rejected; revisit only with a concrete
consumer requirement.

### A3. Paginated `fetch-owned-list` — step st-23

- Additive optional `?limit=&cursor=` on `GET /configs/fetch-owned-list`
  and `GET /service-reports/fetch-owned-list`; cursor over the owned-id
  list (post ownership/`isActive` filter — pages may be short;
  semantics documented). BC-safe (optional params).
- Security: identical ownership filter (`isServiceAuthorized` +
  bidirectional ownership + isActive); pagination adds no new
  authorization surface.
- Ordered BEFORE decision-gated st-17 (see step-decomposition for the
  file-overlap serialization).

### A4. `@ControllerAdvice` transport-error envelope — step st-21

- New `controllers/advice/` advice mapping Spring MVC exceptions
  (missing header/param → 400, type mismatch → 400, malformed JSON →
  400, unexpected → 500) to a **plain final class** error envelope
  (NO records — banned in production code) consistent with the
  `binaryErrorResponse` precedent (`Universal_Controller.java:398-414`).
- `ProcessingResult`-in-HTTP-200 contract unchanged; LogStatus→HTTP
  status mapping deferred pending SDK non-2xx handling verification
  (decision D7).
- Security coverage: none needed — transport concern; service-layer
  auth checks unchanged.

### A5. Token surface normalization — step st-19 (BLOCKED, D5)

Per S4 analysis: raw-`_id` recommended (no SDK change — wire format
identical); `id` header→`@RequestParam` normalization safe (SDK doesn't
call CRUD). Oracle-only status documented.

### A6. Transport auth filter + auth-failure lockout — step st-20 (BLOCKED, D4/D8)

- `OncePerRequestFilter`/interceptor extracting + hashing
  `Auth-Clear-Key` once per request into a request attribute — removes
  the 47× copy-paste hash block; service-layer checks remain
  (defense in depth).
- Optional env-gated bounded failure counter + lockout (knobs via
  st-07-style wiring if approved).
- New security tool per mandate; enables D4 cleanly.

### A7. `GET /infra-plane/status` — open question D9

Default: keep public (health checks), document; optional field trim.

---

## Part 5 — Decision ledger (user decisions required)

| # | Item | Options | Recommendation |
|---|------|---------|----------------|
| D1 | S1 management-write allowlist default | deny-all vs warn-transition | deny-all (fail-closed, ADMIN_DATABASES precedent) |
| D2 | S1 scope | allowlist vs +ownership vs +Permissions_Model.ADMIN | allowlist now; ADMIN tier later if needed |
| D3 | S2 auth-protocol hardening | implement vs document-only | document-only (BC veto — SDK + stored hashes break) |
| D4 | S2 rate-limit/lockout | implement env-gated vs defer | implement bounded counter (st-20) |
| D5 | S4 token `_id` + transport | raw-id+param vs hashed | raw id + `@RequestParam` — SDK wire format unchanged, no SDK follow-up needed for approve; CRUD transport safe (SDK doesn't call it) |
| D6 | P4 scan-index policy default | auto vs allowlist vs never | `allowlist` recommended; `auto` preserves behavior |
| D7 | A4 HTTP status mapping | envelope-only vs full LogStatus→HTTP | envelope-only now; revisit after SDK non-2xx check |
| D8 | A6 transport filter | include vs defer | include (enables D4) |
| D9 | A7 `/status` payload | keep vs trim vs auth | keep + document |
| D10 | C5 bulk ordering | ordered+counts vs per-item results | ordered+committed-count now; per-item deferred |
| D11 | C2 `MongoDBModule` field removal | remove vs keep mirrors | remove (internal plumbing; CHANGELOG note) |
| D12 | C6 `authHashKey` field type | keep String vs char[] | keep String (API-visible; hash not cleartext) |

Safe fixes needing NO decision: S3.1-S3.5, C1, C3, C4, C7, C8, C9,
P1, P2, P5, P6, A1, A3, A4-envelope, st-32 ValidateAction guards.

## Open questions carried forward

- **Core engine listener threading (concurrency-audit §5):** whether
  `LxExecutionManagerInt` invokes `fetchTasks` concurrently or calls
  run-result listeners on multiple threads — verified only from
  infra-plane comments; needs a core-side check before st-10/st-25
  sign-off. Recorded for orchestrator.
- Deployment topology (single vs multi infra-plane instance) —
  documented limitation, not fixed.
- Mongo server privileges for `listDatabases`/`listCollections` — if
  denied, EVERY request currently fails at `collectionExistenceCheck`
  (returns false → WARNING); P1's cache preserves this behavior;
  confirm against deployment.
- Whether any deployment grants WRITE on management collections to
  non-admin services — determines real-world S1 exposure (Mongo data,
  not repo).
