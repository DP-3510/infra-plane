# Concurrency correctness audit — infra-plane

**Researcher artifact** for initiative `infra-audit-hardening`.
**Target repo:** `/home/main/Projects/Repositories/own/apps/infra-plane` (module `infra-plane/`, 98 main-source files under `infra-plane/src/main/java/io/github/dp3510/infra_plane/`).
**Authorized read roots used:** `sdks/core` (ModuleManager/registry conventions only), `sdks/infra-plane-integration-sdk` (listed, not needed — no SDK code paths affect infra-plane internals).

All paths below are relative to `infra-plane/src/main/java/io/github/dp3510/infra_plane/` unless stated otherwise.

---

## 1. Mandate and scope

Find ALL possible concurrency problems: shared mutable state, check-then-act races, unsafe publication, async/threading hazards, Spring singleton/lifecycle races, security-relevant TOCTOU, and rate each finding (severity / confidence / local vs architectural fix). Facts vs inference are separated; unknowns are marked.

**Headline:** the codebase is *unusually concurrency-aware* — the four `Saved*` static caches are fully `synchronized`, the executor serializes engine submissions under `ENGINE_LOCK`, `SpringRuntimeModule` guards lifecycle under `lifecycleLock` with `volatile` context fields, and the repo documents benign races (index ensure, GridFS unique index). The real residual problems are: (a) **mutable cached models shared across threads, one confirmed in-place mutation path**, (b) **non-volatile multi-field `MongoDBModule` statics rewritten during `$ rb-modules` while request threads read them**, (c) **cache-vs-DB update ordering gaps that widen authorization-staleness windows**, and (d) **find-then-write TOCTOU in the infra-collection repositories** (the universal domain already fixed this via `upsert-by-id`/`increment-field`, the infra domain did not).

---

## 2. Shared mutable state — enumeration

### 2.1 Process-static `Saved*` entity caches (the dominant shared state)

Four structurally identical classes (verified by diff — only type/name differences):

- `tools/saved_entities/SavedServices.java:20-22`
- `tools/saved_entities/SavedConfigs.java:20-22`
- `tools/saved_entities/SavedServiceReports.java:20-22`
- `tools/saved_entities/SavedTokens.java:20-22`

Each holds:

- `private static HashMap<String, X_Model> <entities>` — **plain HashMap, but every accessor is `static synchronized`** on the class monitor (e.g. `SavedServices.java:89,99,109,113,117,128,139,147`). `keySet()`/`lastActivityList()` return defensive copies (`:109-114`). `reloadAll()` is deliberately unsynchronized but composes only synchronized primitives (`:153-163`).
- `private static HashMap<String, Long> lastActivity` — same monitor discipline.
- `private static volatile InfraPlanePerformanceModule performanceConfig` — volatile + synchronized lazy init (`:31-35`), reset under the same monitor (`:40-42`). Correct.

**Verdict on the maps themselves:** access is fully serialized; publication of map contents is safe. **The problem is the VALUES: the cached `*_Model` objects are plain mutable POJOs shared by reference across all threads** (see §3.1). `get()` returns the live instance (`SavedServices.java:99-107`), so every reader sees the same mutable object.

### 2.2 `MongoDBModule` — public static non-volatile config fields

`modules/MongoDBModule.java:8-25`: `MONGO_DB_USE` (Boolean), `MONGO_DB_HOST` (String), `MONGO_DB_PORT` (Integer), `MONGO_DB_AUTH` (Boolean), `INFRASTRUCTURE_DATA_BASE_NAME`, four `*_COLLECTION_NAME` Strings, `WERE_LOADED` (boolean) — **all `public static`, none `volatile`, none synchronized**.

**Writers:** `loaders/env/MongoDBModule_EnvLoader.java` — `clearDependentModules()` nulls 8 fields individually (`:26-37`); `tryToLoad()` writes ~10 fields individually (`:75-86`); `WERE_LOADED` written last at `:145,149`. Invoked from `L2DataLoadController.loadEnvData()` (`loaders/L2DataLoadController.java:39`) which runs (a) at boot single-threaded, and (b) inside `SpringRuntimeModule.rebuildConfigurationModules()` under `lifecycleLock` (`modules/SpringRuntimeModule.java:224-235`) triggered by `commands/modules/InfraPlaneBuildModulesCommand.java` (`new BuildModulesCommand().processing()` then `springRuntime.rebuildConfigurationModules()`).

**Readers (concurrent, no lock):** every service method, e.g. `services/Services_Service.java:34,50,67,83,100`, `services/Tokens_Service.java:34,50,67,83,100`, `services/Configs_Service.java:37,53,70,86,103`, `services/ServiceReports_Service.java:39,55,73,88,105`; every repository `collection()` resolver, e.g. `repositories/implementations/ServiceReports_RepositoryImpl.java:190-193`, `Services_RepositoryImpl.java:358-361`, `Tokens_RepositoryImpl.java:229-232`, `Configs_RepositoryImpl.java:192-195`; `MongoDBSetter.mongoClient` bean (`setters/MongoDBSetter.java:49-57,86`); `SavedEntitiesExecutor.reload` guard (`execution/SavedEntitiesExecutor.java:97`); `commands/status/MongoStatusCommand.java:36-44`.

**Confirmed race:** during `$ rb-modules`, request threads can observe a *torn* configuration — e.g. new `INFRASTRUCTURE_DATA_BASE_NAME` with old `SERVICES_COLLECTION_NAME`, or nulls mid-`clearDependentModules`. Consequence is not just an error: `collection()` resolves `FACTORY.getCollection(DB, COLLECTION)` per call, so a torn read routes a write to the wrong (db, collection) pair until the rewrite completes. Window is small (operator-triggered command) but real. **No volatile → also no happens-before guarantee** for readers that don't synchronize; in practice the writes are plain stores so staleness is bounded but unspecified by the JMM.

### 2.3 `SpringRuntimeModule` shared state

`modules/SpringRuntimeModule.java`:

- `private volatile ConfigurableApplicationContext applicationContext` (`:36`), `private volatile String[] launchArgs` (`:37`) — volatile, good.
- `private final Object lifecycleLock` (`:28`) guards `start()` (`:98`), `restart()` (`:117`), `launchInitial()` (`:153`), `stop()` (`:175`), `rebuildConfigurationModules()` (`:224`). All context mutation happens under it.
- `isRunning()` (`:63-67`) and `getBean()` (`:72-93`) read the volatile **without** the lock — intentional; `getBean` on a closing/closed context throws and is converted to an error `ProcessingResult` (`:90-92`). Residual: a `getBean` racing `context.close()` can return a bean from a context mid-shutdown; Spring's own shutdown is graceful (`DEFAULT_PROPERTIES` pins `server.shutdown=graceful`, `SpringBootApplicationRunner.java:19-22`), so this is a small, mostly-benign window. **Low.**
- Non-volatile `coreDataLoadController`/`l2DataLoadController`/`controllersEnvironment` (`:25-34`) are only touched inside `lifecycleLock` (`refreshDataLoadControllersIfNeeded` `:270-286`) — safe **as long as no future reader touches them outside the lock**. Fragile-by-design; note for reviewers.
- `ModuleManager.removeModule/removeAdditionalModule` used for stale-bean cleanup (`:420-446`) — core registry is lock-protected (`sdks/core/.../registry/RegistryModule.java` uses `MUTATION_LOCK` throughout), so this side is safe.

### 2.4 `SavedEntitiesExecutor` statics

`execution/SavedEntitiesExecutor.java`:

- `ENGINE_LOCK` (`:51`) serializes all `reload()`/`purge()` submissions (`:65`,`:129`) — one saved-entity run in flight; correct and documented (`:37-41`).
- `RUN_LISTENER` (`:52`) — single `RunResultCollector` shared across engine lifetime; results keyed by run id in a `ConcurrentHashMap` (`:297`).
- `REGISTERED_WORKLOADS` — `ConcurrentHashMap` (`:53`), mutated only under `ENGINE_LOCK`.

**Finding E1 (low):** `RunResultCollector.onWorkloadFinished` bound check is check-then-act: `if (results.size() >= 128) results.clear(); results.put(...)` (`:315-318`). Two concurrent engine callbacks can both pass the size check (bound exceeded slightly — benign) or one `clear()` can wipe a *just-captured* result belonging to a different in-flight run → that run's `awaitResult` times out → spurious WARNING "outcome unknown" (`:256-257`). Requires ≥128 straggler results to trigger the clear path — very unlikely in practice (entries are removed on read; only timed-out runs accumulate). **Theoretical/low.** Fix is local (`computeIfAbsent`-style or per-key eviction).

**Finding E2 (info):** `awaitResult` polls with `Thread.sleep(10ms)` up to 2s on the *calling* thread (`:330-345`) — callers are terminal commands (`commands/entities/reload/*`, `purge/*`), not HTTP request threads, so blocking is acceptable. Interrupt is handled (`:341-344`). No issue.

### 2.5 `Universal_RepositoryImpl` per-bean state

`repositories/implementations/Universal_RepositoryImpl.java` (singleton `@Repository` `:58`):

- `private volatile InfraPlanePerformanceModule performanceConfig` (`:85`) — volatile lazy init in `performanceConfig()` (`:1154-1165`); non-atomic check-then-act but the module is immutable and `resolve()` fallbacks are equivalent → benign last-writer-wins. `resetPerformanceConfig()` (`:1147-1149`) plain volatile write — safe.
- `private final ConcurrentHashMap<String,Boolean> ensuredScanIndexes` (`:92`) — check-then-act `containsKey`→`createIndex`→`put` (`:828-833`); comment documents the duplicate-`createIndex` race as benign (same-spec create is a server-side no-op). **Confirmed benign by design.** Map is keyed by caller-influenced `db.collection.timeField` — growth bounded by number of distinct (existing) collections × time fields an authorized caller scans; low.
- `MongoDBSetter.MongoCollectionFactory.ensuredGridFSIndexes` (`setters/MongoDBSetter.java:230`, ensure at `:383-404`) — identical pattern, same benign-race documentation (`:378-382`).

### 2.6 `InfraPlanePerformanceModule` security state

`modules/InfraPlanePerformanceModule.java`: config fields are `public final` (`:42-48`) — immutable. `PROTECTION_STATE` guarded by `SECURITY_LOCK` (`:50,163-165,190-192,210-212,230-232,250-252`). **Finding P1 (low/theoretical):** `checkPermission` runs *outside* `SECURITY_LOCK` then the state change runs inside (`:186-192` etc.) — a check-then-act gap: a policy could revoke authorization between the check and the transition. Window is microscopic and the default `OpenSecurityPolicyModule` permits everything anyway (`:68,134`); only relevant if a composition root injects a strict policy. Local fix if ever needed.

### 2.7 Models

All entity/request models are plain mutable POJOs with setters and live `List`/`Map`/`Document` references:

- `models/service/Service_Model.java` — `authHashKey` is `@Sensitive String` (secret-in-String, see §6), `ownedConfigs`/`ownedServiceReports`/`ownedTokens`/`dataBases` mutable lists.
- `models/token/Token_Model.java` — `allowedServicesMap` is a plain `HashMap` (`:14,28-46`); `getAllowedServices()` returns the live map.
- `models/config/Config_Model.java`, `models/service_report/ServiceReport_Model.java` — `content` is `Map<String,Object>` (actually a BSON `Document` from `document.get("content", Document.class)`, e.g. `Configs_RepositoryImpl.java:80`).
- `models/service/Report_Model.java`, `DataBase_Model.java`, `Collection_Model.java`, `token/AllowedEndPoints_Model.java` — mutable POJOs.
- Request DTOs (`models/universal/*`) — request-scoped, not shared; no issue.

**Consequence:** anything returned by `Saved*.get()` / `QuickEntitiesAccess.fetch*()` is a shared mutable object. Publication itself is safe (synchronized map put/get establishes happens-before for the *reference*), but there is **no protection against in-place mutation of the object after publication** — see §3.1, the one confirmed mutation path.

### 2.8 Other statics (all safe/immutable)

- `Saved*StoreAdapter.INSTANCE` singletons (`execution/Saved*StoreAdapter.java:17`) — stateless.
- `EndPointModule` constants, `InfraPlaneVersion.VERSION` (`final`), `SpringBootApplicationRunner.DEFAULT_PROPERTIES` (`Map.of`, immutable), `SecurityController.ADMIN_DATABASES_ENV_KEY` — all immutable constants.
- `SecurityController` — all-static, stateless methods; reads env per call (`:58-63`) so `$ env-edit`+`rb-modules` is honored. No shared mutable state.
- `QuickEntitiesAccess` — static stateless; the only shared state it touches is the `Saved*` caches.
- `AuthHashSupport`, `BatchingSupport`, `UniversalScanCursor` — pure static functions.
- No `@Async`, `@Scheduled`, `@PostConstruct`, `@PreDestroy`, `@Transactional`, `new Thread`, `ExecutorService`, `CompletableFuture`, `parallelStream` anywhere in `src/main` (verified by grep — zero hits). Async work is exclusively the core execution engine (`LxExecutionManagerInt`) driven by `SavedEntitiesExecutor`, and Spring MVC request threads.

---

## 3. Findings — races and unsafe publication

### F1 — CONFIRMED: in-place mutation of a shared cached model before persistence (HIGH)

`services/ServiceReports_Service.java:165-168`:

```java
if (SecurityController.hasAccessForServiceReport(requestMakerId, authHashKey, id, Permissions_Model.WRITE)) {
    ServiceReport_Model serviceReportToReplace = QuickEntitiesAccess.fetchServiceReport(id);
    serviceReportToReplace.setContent(content);          // mutates the CACHED instance
    return serviceReportsRepository.replaceById(serviceReportToReplace);
}
```

`QuickEntitiesAccess.fetchServiceReport` returns the **live cached instance** (`tools/QuickEntitiesAccess.java:73-85` → `SavedServiceReports.get`, `tools/saved_entities/SavedServiceReports.java:99-107`). `setContent` (`models/service_report/ServiceReport_Model.java`) is a plain non-volatile field write on an object visible to every thread.

Consequences, all confirmed by code reading:

1. **Data race:** the `content` field write is not synchronized/volatile; readers of the cached model (any thread in `SecurityController`, `fetchOwnedList`, etc.) have no happens-before edge to this write.
2. **Cache poisoning window:** the mutation is visible to all threads *immediately*, before `replaceById` persists it (`repositories/implementations/ServiceReports_RepositoryImpl.java:152`). If the Mongo write fails (exception → `ProcessingResult.error` at `:157-159`), the cache permanently serves content that was never persisted — divergence survives until TTL eviction (`SavedServiceReports.tryToClear`, default 600000 ms) or `rl-*`/`pg-*` command.
3. **Authorization/TOCTOU adjacency:** the WRITE permission check (`hasAccessForServiceReport`) ran *before* the mutation; the mutated object is then what `replaceById` persists — the persisted content is exactly the caller-supplied map, so no privilege escalation, but the check-then-act gap means ownership/`isActive` could change between check and write (inherent, small).
4. `serviceReportToReplace` can be `null` (cache miss + repo miss) → NPE at `:167` → caught as EXCEPTION (`:173-175`) — transient-error path, not a race.

**Severity: HIGH. Confidence: confirmed (direct code path). Fix: local** — fetch a *copy*/fresh model (e.g. `serviceReportsRepository.fetchById(id)` which builds a new instance, or defensive-copy in `Saved*.get`), set content on the copy, then persist; alternatively make `SavedServiceReports.update` store an immutable snapshot. Architectural option: make all `*_Model` immutable or return defensive copies from `Saved*.get`.

### F2 — CONFIRMED: torn reads of `MongoDBModule` statics during `$ rb-modules` (HIGH-MEDIUM)

See §2.2. During `SpringRuntimeModule.rebuildConfigurationModules()` (`modules/SpringRuntimeModule.java:222-261`), `l2DataLoadController.loadEnvData()` rewrites the ~10 public static fields one-by-one (`loaders/env/MongoDBModule_EnvLoader.java:26-37,75-86`) while the *running* Spring context keeps serving HTTP requests that read those fields per call with no synchronization and no `volatile`. `WERE_LOADED` (`MongoDBModule.java:25`) is a plain boolean written at `:145/:149`.

Worst case is not a null-error but **misrouting**: `collection()` reads `INFRASTRUCTURE_DATA_BASE_NAME` and `*_COLLECTION_NAME` as two separate volatile-free loads (`ServiceReports_RepositoryImpl.java:190-193` etc.), so a request mid-rewrite can resolve `(new DB, old COLLECTION)` — writing service/token/config documents into a stale or wrong namespace. Window is bounded by the rewrite duration (microseconds–milliseconds) and requires an operator to run `$ rb-modules` concurrently with traffic.

**Severity: MEDIUM-HIGH (data-integrity impact, narrow window, operator-triggered). Confidence: confirmed race exists; exploitability depends on timing. Fix: architectural-lite** — either (a) make `MongoDBModule` an immutable holder published via one `volatile`/atomic reference (single-write publication), or (b) have `collection()` capture all needed statics into locals under a shared lock / seqlock, or (c) route config through `InfraPlanePerformanceModule`-style registered module instead of statics. Option (a) is the smallest correct fix.

### F3 — CONFIRMED: cache update is not atomic with the DB write; stale authorization window (MEDIUM)

Every infra repository does `mongoOp()` **then** `Saved*.update/delete()` as two separate steps:

- `repositories/implementations/Services_RepositoryImpl.java:344-345` (`deleteOne` → `SavedServices.delete`), `:321-322` (`replaceOne` → `SavedServices.update`), `:235-236` (`insertOne` → `update` — note `update` no-ops for uncached ids, `SavedServices.java:128-131`).
- Same pattern: `Configs_RepositoryImpl.java:116-117,152-153,178-179`; `Tokens_RepositoryImpl.java:146-147,192-193,215-216`; `ServiceReports_RepositoryImpl.java:116-117,152-153,176-177`.

Between the Mongo commit and the cache update, `QuickEntitiesAccess.fetch*` serves the **pre-write** model to `SecurityController` checks (`isServiceAuthorized` `security/SecurityController.java:149-177`, `approveConfigOwnerShip` `:84-99`, `approveTokenOwnerShip` `:130-147`, `isAuthorizedTokenUsage` `:234-270`). Consequences:

- A just-deleted service/token/config still authorizes requests for the gap (ghost authorization).
- A just-revoked permission (service `replaceById` shrinking `dataBases`/collections, token `isActive=false`, config `isActive=false`) remains effective in cache until the update lands — and longer if the entity was evicted and refetched stale? (No — refetch reads DB, so staleness is bounded by the gap plus TTL only if DB write itself is what changed; direct DB edits bypass the cache entirely until TTL/reload — inherent cache-coherence limitation, worth documenting.)
- Reverse order would be worse (cache-first → DB-fail divergence, the F1 bug); current order is the *lesser* evil but still non-atomic.

Additionally `Saved*.update()` **silently no-ops when the id is not cached** (`SavedServices.java:131`: `if (!services.containsKey(id)) return;`) — so `place`/`replaceById` of an uncached entity writes DB but leaves cache absent (harmless: next fetch populates), while `removeById` of an uncached entity is also a no-op (harmless). Consistent, but the asymmetry should be documented.

**Severity: MEDIUM. Confidence: confirmed window exists (two-step update); impact bounded by gap size (µs–ms) plus TTL staleness for out-of-band DB edits. Fix: local-to-moderate** — invalidate-then-write or write-then-invalidate ordering per operation, or accept-and-document with a "cache coherence" note; true fix is atomic cache+DB transaction which Mongo can't give — the practical mitigation is evict-before-write for deletes/replaces of security-relevant entities.

### F4 — CONFIRMED: find-then-write TOCTOU in infra-collection repositories (MEDIUM)

All four entity repositories use check-then-act against Mongo:

- `Configs_RepositoryImpl.place`: `find(...).first() != null` → `insertOne` (`:105-116`); `replaceById`: `find == null` → `replaceOne` (`:141-152`); `removeById`: `find == null` → `deleteOne` (`:173-178`).
- `ServiceReports_RepositoryImpl`: identical (`:105-116`, `:141-152`, `:173-178`).
- `Tokens_RepositoryImpl.place`: **no existence pre-check** — straight `insertOne` (`:146`); `replaceById`: no existence check, `replaceOne` non-upsert (`:192`); `removeById`: no check, `deleteOne` (`:215`).
- `Services_RepositoryImpl.place`: no pre-check, `insertOne` (`:235`); `replaceById`: no existence check (`:321`); `removeById`: no check (`:344`).

Races:

- Two concurrent `place` of the same id → both pass/no-check → second `insertOne` throws `DuplicateKeyException` → EXCEPTION result (no corruption; noisy error). For Services/Tokens there's no friendly "already exists" path at all.
- `replaceById`/`removeById` concurrent with a delete → `replaceOne`/`deleteOne` match 0 docs but the code still returns **success** ("replaced/removed successfully") — false-success responses; for Configs/ServiceReports the pre-check narrows but doesn't close the window.
- `place` in `Universal_RepositoryImpl` has the same pattern (`:289-292`) — acknowledged in-code; the universal domain already ships the atomic alternatives (`upsertById` `:419-449`, `incrementField` `:451-528`, documented at `controllers/Universal_Controller.java:192-197`), but the **infra entity domain has no atomic variant**.

**Severity: MEDIUM. Confidence: confirmed. Fix: local** — use `replaceOne(upsert=false)` result `getMatchedCount()`/`getModifiedCount()` for honest success, rely on unique `_id` + `DuplicateKeyException` mapping for place, or add upsert-style endpoints mirroring the universal fix.

### F5 — CONFIRMED: unordered bulk writes allow partial application (MEDIUM)

`Universal_RepositoryImpl`: `bulkWrite(operations, new BulkWriteOptions().ordered(false))` at `:327` (placeMany), `:399` (replaceManyById), and `deleteMany` chunks at `:677` (removeManyById — deleteMany is per-chunk atomic-ish but chunks are separate ops). With `ordered(false)`, a mid-batch failure leaves earlier ops committed while the caller gets an error `ProcessingResult` → **unsafe retry** (re-place duplicates, re-replace is idempotent-ish, re-remove is idempotent). No transaction/session is used anywhere (no `ClientSession`, no `@Transactional`, no Mongo transactions — verified by grep).

**Severity: MEDIUM (atomicity, not a data race). Confidence: confirmed. Fix: architectural-lite** — either `ordered(true)` + document partial-failure semantics, per-chunk error aggregation with per-item status, or Mongo multi-doc transactions where the deployment supports them.

### F6 — CONFIRMED (theoretical window): GridFS fetch/delete and overwrite races (LOW-MEDIUM)

`Universal_RepositoryImpl`:

- `fetchBinaryArtifact`: `findBinaryFile` → `openDownloadStream(file.getId())` (`:970-977`); a concurrent `removeBinaryArtifact` (`:1070-1076`) or `placeBinaryArtifact` overwrite-delete (`:915-921`) can delete the file+chunks between find and stream-open → `openDownloadStream` may succeed then fail mid-read, or the `StreamingResponseBody` (`controllers/Universal_Controller.java:336-340`) throws during `transferTo` → truncated response with committed 200 headers. Window is small; the unique `metadata.artifactId` index (`MongoDBSetter.java:390-394`) prevents *duplicate* files but not delete-during-read.
- `placeBinaryArtifact` overwrite path: `findBinaryFile` → `bucket.delete(existing)` → `openUploadStream` (`:915-928`) — two concurrent `overwrite=true` places of the same artifactId: both find the old file, both delete (second delete no-ops or errors?), both upload; the unique index makes only one file doc win at insert; the loser's upload aborts via exception → `abortQuietly` (`:950,1133-1141`). Likely consistent but the loser's already-streamed bytes are wasted; orphan-chunk risk is handled by GridFS abort. **Theoretical/low.**
- Upload streams up to `BINARY_MAX_BYTES` (default 512 MiB, `InfraPlanePerformanceModule.java:46,62`) on the **servlet request thread** (`placeBinaryArtifact` `:933-942` blocking `content.read`) — no bounded thread pool/offload; concurrent large uploads can exhaust Tomcat threads. Not a race but a concurrency-capacity hazard worth noting under the audit's threading mandate.

### F7 — LOW: `QuickEntitiesAccess` contains-then-get eviction race

`tools/QuickEntitiesAccess.java:37` (and `:55,73,91`): `if (SavedServices.contains(id)) return SavedServices.get(id);` — two separate monitor acquisitions. Between them, another thread's `tryToClear`/`enforceSizeBound`/`deleteAll` (all under the same class monitor, e.g. `SavedServices.java:44-87`) can evict the id → `get` returns `null` → `fetchService` returns `null` → caller treats as "does not exist" → transient false denial (or NPE upstream, e.g. `Configs_Service.java:136` `.getOwnedConfigs()` on null → caught EXCEPTION). Self-heals on retry. **Low.** Fix: single atomic `getOrFetch` or a `getIfPresent` that doesn't double-touch.

### F8 — LOW: `Saved*` `reloadAll()`/reload-task wipe is not atomic with concurrent cache use (by design, benign)

`SavedEntitiesReloadTask.processTask` calls `store.wipe()` (`SavedServices.deleteAll`) then re-fetches each id (`execution/SavedEntitiesReloadTask.java:122-156`) on an engine thread while HTTP threads concurrently `get`/`add`. Each cache op is individually synchronized so no corruption; a request during the wipe window misses cache → hits Mongo → repopulates → `add` no-ops if reload already re-added (`SavedServices.java:120`). Consistent. `reloadAll()` (`SavedServices.java:153-163`) snapshots `keySet()` then `deleteAll()` then refetches — a concurrent `add` between snapshot and `deleteAll` is wiped and (if not in snapshot) lost until next fetch — self-healing. **Info/benign.**

### F9 — LOW: `RunResultCollector` clear-on-engine-recreate can drop in-flight results (theoretical)

`SavedEntitiesExecutor.java:212-218`: when the engine instance changes, `RUN_LISTENER.clearResults()` wipes **all** captured outcomes — including a straggler from the old engine that a concurrent `awaitResult` (different thread, but `ENGINE_LOCK` serializes submissions so at most one await is active) might still be polling. Since `ENGINE_LOCK` serializes reload/purge calls, only one `awaitResult` can be active; a *previous* run's leftover result being cleared is intended. Residual: if `runWorkloadSync` returned but the listener callback hasn't fired yet when a *new engine* is registered and a new run starts with the same run-id sequence, the old callback could be misattributed — the code clears on engine-change precisely to prevent this (`:213-216`), and run ids restart at 1 per engine. Ordering between `clearResults()` and an in-flight old-engine callback is not synchronized → a late old-engine callback *after* clear could deposit a stale result that a new-engine run with the same id then consumes → **wrong outcome reported**. Window requires engine re-creation (tests/`resetForTests`, context restart) concurrent with a finishing run — narrow. **Low/theoretical.**

### F10 — INFO: `MongoCollectionFactory.getCollection` does full namespace listing per call

`setters/MongoDBSetter.java:272-293` → `collectionExistenceCheck` (`:253-270`) runs `listDatabaseNames()` + `listCollectionNames()` on **every** repository call — every request pays two admin round-trips; also a TOCTOU (collection dropped between check and use → op throws → error result, handled). Perf/latency concern more than correctness; the per-call check does mean a `create-collection` racing a `place` self-heals on retry. Not a bug; flag for the optimization track.

### F11 — INFO: `SavedEntitiesPurgeWorkload` count channel is correctly published

`execution/SavedEntitiesPurgeWorkload.java:29,80-84,101-103` — `volatile AtomicLong lastPurgedCount`, reset per `fetchTasks()`, read by executor after `COMPLETED` (`SavedEntitiesExecutor.java:167-173`). Engine completion provides the happens-before; volatile covers the rest. **Correct — no finding.** Same for `SavedEntitiesPurgeTask`'s `AtomicLong` (`SavedEntitiesPurgeTask.java:25,87`).

### F12 — Security-relevant: secret material handled as `String` (protocol violation, not a race)

Per the DP-3510 invariant "secrets in `char[]` only":

- `loaders/remote/AdditionalSecrets_Loader.java:35-64` — `requireText` returns `String`, `putSecrets` does `mongoDBAuthDataBase.toCharArray()` etc.; the intermediate `String`s are never wiped.
- `setters/MongoDBSetter.java:124-128` — `new String(mongoDBAuthUser)`, `new String(mongoDBAuthDataBase)` inside `MongoCredential.createCredential` — String credential material, not wiped (the `char[]` inputs come from `secretManager.use`, but the Strings persist in the credential object and heap).
- `models/service/Service_Model.java` — `authHashKey` is `@Sensitive String` (the *stored hash*, arguably not cleartext secret, but it's credential-equivalent material held as String).
- `tools/AuthHashSupport.java` — clear key arrives as `String` (unavoidable from HTTP header) and is hashed to a `String` SHA-256 — hash output as String is acceptable; the clear key String itself is request-scoped.

Not concurrency, but the mandate's security section covers credential-state handling; flag for the security track. **Medium (hygiene), local fix.**

### F13 — LOW: `ServiceReports_Service.fetchOwnedList` always returns "Access denied" (functional bug surfaced during audit)

`services/ServiceReports_Service.java:137-151` — builds `serviceReports` inside the `if` but unconditionally returns `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` at `:151` (missing success return). Not a race; recorded because it sits on a security path and will confuse reviewers. (Compare `Configs_Service.fetchOwnedList` `:148` which correctly returns success.)

### F14 — LOW: authorization check-then-act is inherent and un-mitigated

Every service method does `SecurityController.hasPermittionForActionInCollection(...)` then calls the repository (`services/*.java` pattern throughout, e.g. `Universal_Service.java:43-44`). Between the permission check (which reads cached `Service_Model`) and the Mongo operation, the underlying grant could be revoked → the operation still executes. This is the standard TOCTOU-on-authorization pattern; with F3's cache staleness the effective window is (cache-update gap) + (check-to-write gap). No request-scoped re-validation exists. **Inherent/low** — document; true fix would need DB-side ACLs or transactional recheck.

### F15 — Verified-safe areas (explicitly checked, no finding)

- `SpringRuntimeModule` lifecycle: all mutations under `lifecycleLock`; `applicationContext`/`launchArgs` volatile; `isRunning`/`getBean` lock-free reads degrade to error results. `@SuppressWarnings("this-escape")` on repository constructors (`Services_RepositoryImpl.java:28` etc.) publishes `this` to `ModuleManager` during construction — `FACTORY` is assigned before `addModule` (`:30-33`) so the escaped reference sees a fully-formed object for practical purposes; final-field + registry-lock publication makes this safe in practice. **Note only.**
- `InfraPlanePerformanceModule` config immutability + `SECURITY_LOCK` transitions (modulo F/P1 nit).
- `RunResultCollector.awaitResult` interrupt handling (`SavedEntitiesExecutor.java:338-344`).
- `Saved*` map discipline (fully synchronized, defensive snapshots) — the *maps* are correct; only the *values* are shared-mutable (F1).
- Core `ModuleManager`/registry: lock-protected (`sdks/core/core/src/main/java/io/github/dp3510/core/registry/RegistryModule.java` `MUTATION_LOCK`; `RegistryManagerModule.java` `REGISTRIES_LOCK`); `ModuleManager.REGISTRY` is `volatile` with synchronized init (`core/.../core/ModuleManager.java:67-72`).
- No unbounded queues, no private thread pools, no `@Async`/`@Scheduled` — all concurrency flows through Spring MVC threads + the core execution engine.
- jcstress coverage exists for the caches: `src/test/java/.../jcstress/SavedEntitiesCacheStressTest.java`, `InfraPlanePerformanceModuleSecurityStressTest.java`, plus `tools/saved_entities/SavedEntitiesCacheConcurrencyTest.java` — the team has already stress-tested the synchronized-map discipline.

---

## 4. Implementation implications for planners

1. **F1 is the only confirmed correctness/security bug** — fix `replaceContentOfOwnedById` to not mutate the cached instance (fetch fresh via repository or copy before `setContent`). Consider a broader "cached models must be treated as immutable" rule; the cheapest systemic fix is defensive copies in `Saved*.get`/`QuickEntitiesAccess.fetch*`, at some read-cost.
2. **F2** — replace `MongoDBModule`'s scattered statics with a single immutable config object published atomically (volatile holder or via the module registry). This is the highest-leverage structural fix; it also simplifies F10's per-call statics reads.
3. **F3/F4/F14** — define a cache-coherence contract: document that `Saved*` caches are *read-through with write-back ordering* and that authorization staleness is bounded by (update gap + TTL); optionally evict security-relevant entities *before* the DB write for deletes/replaces.
4. **F4/F5** — port the universal domain's atomic-write pattern (`upsertById`, honest `replaceOne` matched-count checks, ordered bulk semantics or per-item results) to the four entity repositories; add `DuplicateKeyException`→"already exists" mapping.
5. **F12** — sweep secret material to `char[]` per protocol (credential build path, Vault loader intermediates, `authHashKey` type decision needs user sign-off since it's API-visible).
6. Add concurrency tests for: F1 mutation path, F2 torn-read (hard to test — argue via design), F4 concurrent place/replace, F5 partial bulk failure. jcstress scenarios already exist for the caches — extend to the executor collector if F9 is fixed.

## 5. Contradictions, risks, open questions

- **Open question (evidence gap):** core execution engine internals (`LxExecutionManagerInt.runWorkloadSync`, listener callback threading, `fetchTasks` invocation thread) live in `sdks/core` — I verified the *contract assumptions* (listener may fire before/after latch, `fetchTasks` once per run) only from infra-plane comments (`SavedEntitiesExecutor.java:19-35,290-294`). If the engine ever invokes `fetchTasks` concurrently or calls listeners on multiple threads, F9's window widens. Recommend a core-side check during planning.
- **Open question:** whether `Document`/`HashMap` inside cached models (`content`, `allowedServicesMap`, `owners` lists) are ever mutated post-publication anywhere — I found only the F1 `setContent` path, but `getContent()`/`getAllowedServices()`/`getOwners()` return live references; any future caller mutating them recreates F1. No current second mutation site found (grep for `set[A-Z]` outside models/repos showed only `ServiceReports_Service.java:167` and repository fetch-time setters on fresh instances).
- **Contradiction (minor):** `SavedServices.update` no-ops for uncached ids while `QuickEntitiesAccess.fetchService` relies on `add` for population — `place`/`replaceById` of an uncached entity therefore never warms the cache (intentional? consistent but undocumented).
- **Risk:** `MongoDBModule` statics are also read by `MongoStatusCommand` (`commands/status/MongoStatusCommand.java:36-44`) which explicitly documents "mid-command statics rewrite is observed" — the codebase *knows* about F2 for the status command but not for request-path reads.
- **Unknown:** Spring Boot/Tomcat thread-pool sizing and whether `place-binary`'s 512 MiB streaming has any server-level cap — no `application.properties` exists in the repo (only `infra-plane-version.properties`); defaults apply. Marked unknown.
- **Unknown:** deployment topology — single instance assumed; if multiple infra-plane instances share Mongo, the `Saved*` caches are per-process and F3 staleness multiplies across instances (no invalidation channel exists).

## 6. Sources inspected

Target repo (all under `infra-plane/src/main/java/io/github/dp3510/infra_plane/`):

- `tools/saved_entities/Saved{Services,Configs,ServiceReports,Tokens}.java` (full reads + structural diff)
- `tools/QuickEntitiesAccess.java`, `tools/AuthHashSupport.java`, `tools/BatchingSupport.java`
- `execution/SavedEntitiesExecutor.java`, `SavedEntitiesReloadTask.java`, `SavedEntitiesReloadWorkload.java`, `SavedEntitiesPurgeTask.java`, `SavedEntitiesPurgeWorkload.java`, `SavedEntityStoreInt.java`, `SavedServicesStoreAdapter.java` (+ grep-verified siblings)
- `modules/MongoDBModule.java`, `InfraPlanePerformanceModule.java`, `SpringRuntimeModule.java` (full), `SpringBootApplicationRunner.java`, `EndPointModule.java`, `SpringApplicationRunnerInt.java`
- `security/SecurityController.java`, `security/ValidateAction.java` (partial — stateless confirmed)
- `services/{Base,Services,Configs,Tokens,ServiceReports,Universal}_Service.java` (full)
- `controllers/{Base,Services,Configs,Tokens,ServiceReports,Universal}_Controller.java` (full/near-full)
- `repositories/implementations/{Services,Configs,Tokens,ServiceReports,Universal}_RepositoryImpl.java` (full)
- `setters/MongoDBSetter.java` (full), `setters/L1CommandSetter.java` (structure)
- `loaders/L2DataLoadController.java`, `loaders/env/{MongoDBModule_EnvLoader,MongoDBSecrets_EnvLoader,AdditionalVaultSecrets_EnvLoader}.java`, `loaders/remote/AdditionalSecrets_Loader.java` (full)
- `commands/lifecycle/Spring{Start,Stop,Restart}Command.java`, `commands/modules/InfraPlaneBuildModulesCommand.java`, `commands/entities/list/SavedEntitiesListCommandBase.java`, `commands/status/MongoStatusCommand.java` (partial)
- `builders/env/modules/InfraPlanePerformanceModuleBuilder.java`, `Main.java`, `main/L2AppStarterImpl.java`, all `models/**` (full for entity models)
- `infra-plane/pom.xml`, `plan/infra-audit-hardening/STATUS.md`

Authorized read roots:

- `sdks/core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java` (static/volatile/lock conventions, lines 67-72, 199-253, 522-596)
- `sdks/core/core/src/main/java/io/github/dp3510/core/registry/{RegistryModule,RegistryManagerModule}.java` (lock usage, grep-verified)

Test-side evidence (read-only, for coverage context): `src/test/java/.../jcstress/SavedEntitiesCacheStressTest.java`, `InfraPlanePerformanceModuleSecurityStressTest.java`, `tools/saved_entities/SavedEntitiesCacheConcurrencyTest.java` (existence confirmed via file listing; contents not audited).
