# Performance / RAM / streaming audit — infra-plane

Researcher artifact for initiative `infra-audit-hardening`. All paths are
relative to `/home/main/Projects/Repositories/own/apps/infra-plane/infra-plane/src/main/java/io/github/dp3510/infra_plane/`
unless stated otherwise. Facts vs inference are marked; unknowns are explicit.

## 1. Mandate and scope

Audit hot paths (controllers/services/repositories), MongoDB usage patterns,
RAM residency, async/IO, startup/shutdown, and DP-3510 streaming-discipline
compliance. Read-only roots used: `sdks/core` (ModuleManager/HTTP client),
`apps/quant-research-engine` (consumer pattern reference). No secrets read.

## 2. Confirmed facts

### 2.1 Mongo access layer — per-request catalog scans (top finding)

`MongoDBSetter.MongoCollectionFactory.getCollection()` calls
`collectionExistenceCheck()` on **every** repository operation
(`setters/MongoDBSetter.java:280`), and that check performs **two full
catalog listings materialized into ArrayLists on every call**:

- `client.listDatabaseNames().into(new ArrayList<String>())` — line 258
- `client.getDatabase(dataBaseName).listCollectionNames().into(new ArrayList<String>())` — line 261

Every HTTP request to any endpoint (universal CRUD, services, tokens,
configs, reports, and every GridFS binary call via `getGridFSBucket()` at
line 358) therefore pays **2 extra Mongo round trips plus full
database/collection-name materialization before the real query runs**.
`listDatabases`/`listCollections` are among the most expensive commands on a
busy server and typically require elevated privileges. There is no caching,
no TTL, no negative cache — a deleted-then-recreated collection is detected
(freshness is the only virtue), but the cost is paid per request, per chunk
boundary is NOT (getCollection is called once per repo op, not per chunk).

`checkConnection()` (`MongoDBSetter.java:240-251`) does the same
`listDatabaseNames().into(...)` — acceptable for an admin command.

### 2.2 Saved-entity RAM caches — O(n) sweep on every access, O(n²) reload

Four near-identical static caches: `tools/saved_entities/SavedServices.java`,
`SavedServiceReports.java`, `SavedTokens.java`, `SavedConfigs.java`
(Services/ServiceReports read in full; Tokens/Configs verified identical by
diff — naming only).

- `tryToClear()` (`SavedServices.java:44-59`) iterates **every** entry of
  `lastActivity` on **every** `contains()`, `get()`, `add()`, `update()`
  call (lines 89-137). Each call is O(cache size) — up to
  `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (default 10000,
  `modules/InfraPlanePerformanceModule.java:59`).
- `QuickEntitiesAccess.fetchService()` (`tools/QuickEntitiesAccess.java:37-49`)
  calls `SavedServices.contains(id)` **then** `SavedServices.get(id)` — two
  synchronized calls, each running a full O(n) `tryToClear()` sweep, on the
  auth path of **every authenticated request** (`security/SecurityController.java:158`).
- `enforceSizeBound()` (`SavedServices.java:61-87`) evicts LRU-style **one
  entry at a time**, each eviction rescanning all keys → O(n²) worst case
  when the bound is exceeded.
- `reloadAll()`/`SavedEntitiesReloadTask` re-add entries one-by-one through
  `add()`, each triggering `tryToClear()` → reloading a full 10k cache is
  ~O(n²) ≈ 10⁸ map iterations on the workload thread
  (`tools/saved_entities/SavedServices.java:117-126,153-163`;
  `execution/SavedEntitiesReloadTask.java:124-156`).
- Caches ARE bounded (TTL `SAVED_ENTITIES_IDLE_TTL_MS` default 600000 ms +
  size cap; `-1` disables the cap — `InfraPlanePerformanceModule.java:42-43,58-59`),
  which is good; the defect is the per-access full sweep, not residency.

### 2.3 Universal repository — mostly well-bounded, but unbounded `ids`

Good (streaming-disciplined):

- Time-range scan is a single indexed range query, `limit(pageSize+1)`
  probe, page size capped at `UNIVERSAL_SCAN_PAGE_SIZE_CEILING = 10000`
  (`repositories/implementations/Universal_RepositoryImpl.java:81,734-735,764-767`);
  compound `(timeField,_id)` index lazily ensured and cached per
  db.collection.field (`:819-841`, cache map `:92`).
- Chunked "many" ops split via `BatchingSupport.chunkRanges` with
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default 1000) and use `bulkWrite`
  unordered for writes (`:144-161,207-220,312-328,382-400,666-679`).
- GridFS upload/download stream through `GridFSUploadStream`/
  `GridFSDownloadStream` in 64 KiB chunks; server-side cap
  `INFRA_PLANE_BINARY_MAX_BYTES` (default 512 MiB) enforced during copy
  (`:879,905-944,977`).
- `upsertById`/`incrementField` are single atomic round trips (`:419-528`).

Findings:

- **No cap on `ids`/`documents` request lists anywhere.** `fetchManyById`
  (`:196-228`) accumulates ALL fetched documents into one `List<Document>`
  across all chunks — RAM is O(total matched docs), not O(batch). Same for
  `checkExistanceManyById` (`:137-142` pre-fills a HashMap for every id) and
  the write/delete "many" ops. The request `@RequestBody List<...>` is
  deserialized whole by Spring before any repo code runs
  (`controllers/Universal_Controller.java:60-103,148-190,264-277`). No
  `server.*`/Tomcat property files exist in the repo (only
  `infra-plane-version.properties` under resources), so no request-size or
  thread-pool tuning is pinned — Tomcat/Spring Boot defaults apply
  (inference: defaults, unverified at runtime).
- `place()` does `find().first()` then `insertOne` — 2 RTTs and a
  check-then-act race; duplicate `_id` would surface as a server
  DuplicateKeyException anyway (`:289-292`). Same pattern in
  `Configs_RepositoryImpl.java:105` and `ServiceReports_RepositoryImpl.java:105`.
- `ensureScanIndex` creates a **permanent server-side index for any
  client-supplied `timeField` string** on first scan (`:746-747,819-841`).
  `ensuredScanIndexes` (`:92`) is an unbounded `ConcurrentHashMap` keyed by
  `db.collection.timeField`; every distinct timeField value = one more
  server index forever + one more map entry. Any service with READ on the
  collection can spam index creation (perf + resource-exhaustion vector;
  overlaps the security audit's scope).

### 2.4 Saved-entity reload — sequential per-id fetches, single task

`SavedEntitiesReloadWorkload.fetchTasks()` returns exactly ONE
`SavedEntitiesReloadTask` holding all ids (`execution/SavedEntitiesReloadWorkload.java:56-76`);
the task loops `store.refetchItem(id)` → `QuickEntitiesAccess.fetchService`
→ single `find().first()` per id (`SavedEntitiesReloadTask.java:124-156`;
`SavedServicesStoreAdapter.java:50-57`; `Services_RepositoryImpl.java:72`).
Up to `SAVED_ENTITIES_MAX_SIZE` (10k default) **sequential** Mongo round
trips per reload, no batching (`in("_id", chunk)` exists only in the
universal repo, not in the entity repositories), no intra-task parallelism.
Progress bar + cancellation checkpoints are present and correct.

### 2.5 Async / IO / startup

- All Mongo driver calls are synchronous on Tomcat request threads —
  appropriate for request/response REST; the deliberate non-engine
  rationale is documented (`Universal_RepositoryImpl.java:61-78`).
- `MongoClient` is a singleton Spring bean built once per context
  (`setters/MongoDBSetter.java:44-107`) with **driver-default pool settings**
  (no `applyToConnectionPoolSettings` anywhere; no `MONGO_DB_*` pool env
  knob exists — `loaders/env/MongoDBModule_EnvLoader.java:40-91` lists the
  full knob set). Driver default maxPoolSize=100 (inference from driver
  defaults, not configured here).
- HTTP: no OkHttp/RestTemplate/WebClient in infra-plane; the only outbound
  HTTP is Vault secret fetch reusing core's shared `HttpClient`
  (`loaders/remote/AdditionalSecrets_Loader.java:86`;
  `core/.../ModuleManager.java:624-632` `getPreferredHttpClient` —
  shared, correctly reused).
- Saved-entity runs go through the core execution engine behind a global
  `ENGINE_LOCK` (`execution/SavedEntitiesExecutor.java:51,65`) — one
  saved-entity run at a time by design; bounded `RunResultCollector` map
  (bound 128, `:47,315-318`) — but `results.clear()` at the bound drops ALL
  captured outcomes including possibly in-flight runs' results (blunt but
  bounded; correctness impact minor since timed-out runs are already
  "outcome unknown").
- Startup: Spring context (and thus `MongoClient`) is created lazily via
  `SpringRuntimeModule.launchInitial` from `Main.springBootStart`
  (`Main.java:76-102`, `modules/SpringBootApplicationRunner.java:25-44`) —
  not on the hot path; graceful shutdown pinned
  (`server.shutdown=graceful`, 30 s drain, `SpringBootApplicationRunner.java:19-22`).
  `@ComponentScan` includes `io.github.dp3510.core`
  (`Main.java:19`) — scans core package for annotations; impact unknown
  (core beans are plain `new`, likely no `@Component`s — inference).
- Security path per request: SHA-256 of `Auth-Clear-Key`
  (`tools/AuthHashSupport.java:25`) + service fetch (cached, but see 2.2
  O(n) sweeps) + linear `ValidateAction.serviceToCollection` scan over the
  service's db/collection grant lists (`security/ValidateAction.java:43-72`)
  — O(grants), acceptable.

### 2.6 DP-3510 streaming discipline comparison

infra-plane is a DB-proxy service, not a bulk processor; the analog of the
batch cycle is the chunked universal ops + bounded caches. Compliance:

- RAM bounds: scan pages bounded (≤10000 docs/page, env-tunable);
  binary capped at 512 MiB streamed; saved-entity caches bounded by
  TTL+size env knobs with a memory-bound docker preset lowering them
  (`docker/production-memory-bound/app-env/infra-plane.env:7-14`).
- Violations/gaps vs discipline: (a) `fetchManyById`/`checkExistanceManyById`/
  `placeMany`/`replaceManyById`/`removeManyById` are O(request size) in RAM
  with **no declared bound** — request `ids` lists have no cap and no
  overflow policy; (b) `ensuredScanIndexes` and `ensuredGridFSIndexes`
  (`MongoDBSetter.java:230`) are unbounded resident registries keyed by
  client-influenced strings; (c) saved-entity caches are bounded but their
  eviction sweep is O(n) per access (CPU, not residency); (d) reload is
  O(n) sequential RTTs, not a streaming fold — acceptable for a cache
  rebuild but slow at the 10k default.
- QRE comparison: QRE consumes infra-plane through
  `infra-plane-integration-sdk`; its own discipline (sliced datasets,
  bounded async writer, folds) lives consumer-side. infra-plane's
  time-range scan + chunked many-ops are the seams QRE-style consumers
  need; the unbounded `ids` endpoints are the main contract gap a
  streaming consumer could hit (e.g. `getLotsByIds`-style calls must
  self-chunk — `ChunkedFetchSupport` exists consumer-side per QRE AGENTS.md).

## 3. Implementation implications for planners

Ranked findings (impact / confidence / fix size):

| # | Finding | Evidence | Impact | Confidence | Fix size |
|---|---------|----------|--------|------------|----------|
| F1 | Per-request `collectionExistenceCheck`: 2 full catalog list+materialize ops before every repo call | `setters/MongoDBSetter.java:253-270,280,358` | HIGH latency + Mongo server load on every endpoint | High (code-read) | Medium — cache positive existence per (db,collection) with TTL/invalidation-on-createCollection/removeStale, or drop pre-check and map driver NamespaceNotFound |
| F2 | Saved* caches: O(n) `tryToClear()` sweep on every get/contains/add/update; auth path pays 2 sweeps per request; reload/enforceSizeBound O(n²) | `tools/saved_entities/SavedServices.java:44-59,89-137`; `QuickEntitiesAccess.java:37-49`; `SecurityController.java:158` | HIGH CPU under cache pressure / high request rate | High | Medium — amortize sweep (min-interval gate), or LinkedHashMap access-order LRU + scheduled sweeper |
| F3 | Unbounded `ids`/`documents` lists on universal many-ops; `fetchManyById` materializes all matches; no request-size cap found | `Universal_RepositoryImpl.java:125-169,196-228,300-336,365-408,654-687`; `Universal_Controller.java` `@RequestBody` | MEDIUM-HIGH memory/DoS surface | High (code); Medium on exploitability (needs READ/WRITE grant) | Local tweak — env-capped max ids/docs per request + early reject |
| F4 | `ensureScanIndex` creates permanent server indexes for arbitrary client `timeField`; unbounded `ensuredScanIndexes` map | `Universal_RepositoryImpl.java:92,746-747,819-841` | MEDIUM — index proliferation, server resource exhaustion, JVM map growth | High | Medium — timeField allowlist or require pre-provisioned index; bound map |
| F5 | Saved-entity reload = one sequential `find().first()` per id, single task, up to 10k RTTs | `SavedEntitiesReloadTask.java:124-156`; `SavedEntitiesReloadWorkload.java:56-76`; `SavedServicesStoreAdapter.java:50-57` | MEDIUM — slow reloads at scale | High | Medium — add `fetchManyById`-style batch read to entity repositories + chunked refetch |
| F6 | `place()`/`Configs_RepositoryImpl.place`/`ServiceReports_RepositoryImpl.place` find-then-insert (2 RTTs, TOCTOU benign via dup-key) | `Universal_RepositoryImpl.java:289-292`; `Configs_RepositoryImpl.java:105`; `ServiceReports_RepositoryImpl.java:105` | LOW | High | Local tweak — rely on DuplicateKeyException or `replaceOne upsert` semantics |
| F7 | MongoClient pool untuned; no env knobs for pool/socket/timeout | `MongoDBSetter.java:74-101`; `MongoDBModule_EnvLoader.java` | LOW-MEDIUM — unknown until load-tested | Medium (defaults assumed) | Local tweak + new env knobs (requires module+stats+reload per §7 protocol) |
| F8 | `RunResultCollector` bound does blunt `clear()` of all outcomes | `SavedEntitiesExecutor.java:315-318` | LOW | High | Local tweak — evict oldest/only stale entries |
| F9 | No pinned servlet/thread/request limits (no `application*.properties`/`yml` found) | repo search; only `infra-plane-version.properties` | MEDIUM — depends on deployment | Medium | Local tweak — pin `server.tomcat.threads.*`, request-size limits via `DEFAULT_PROPERTIES` in `SpringBootApplicationRunner` |

Non-findings (verified OK): bounded scan paging + index caching;
bulkWrite for chunked writes; streamed GridFS with size cap; shared core
HttpClient; graceful shutdown pinned; secrets in `char[]` wiped
(`MongoDBSetter.java:158-161,182-185`); execution-engine usage for
saved-entity runs with honest outcome resolution.

## 4. Contradictions, risks, open questions

- **Open question:** does any deployment reverse-proxy/Tomcat config cap
  request bodies? None found in repo — presets/docker env files show no
  `server.*` settings. If none exists, F3's memory exposure is real.
- **Open question:** MongoDB server privileges — `listDatabases` requires
  privileges some hardened deployments deny; if denied, EVERY request
  currently fails at `collectionExistenceCheck` (it returns false →
  "collection doesn't exist" WARNING). Worth confirming against the
  security researcher’s findings.
- **Contradiction (minor):** `Universal_RepositoryImpl` documents why the
  chunked ops stay synchronous (`:61-78`) — consistent with the REST
  payload contract; no conflict, recorded for planners.
- **Unknown:** actual `SAVED_ENTITIES_MAX_SIZE`/request rates in
  production; Tomcat thread count; Mongo pool saturation under the
  per-request catalog scans (F1 likely dominates all other latency).
- **Evidence gap:** no load test or metrics exist in-repo; all impact
  ratings are code-derived, not measured.

## 5. Sources inspected

infra-plane (all under `infra-plane/src/main/java/io/github/dp3510/infra_plane/`):
`setters/MongoDBSetter.java`, `repositories/implementations/{Universal_RepositoryImpl,Services_RepositoryImpl,Configs_RepositoryImpl,ServiceReports_RepositoryImpl,Tokens_RepositoryImpl}.java`,
`services/{Universal_Service,Base_Service}.java`, `controllers/{Universal_Controller,Base_Controller,Services_Controller}.java`,
`security/{SecurityController,ValidateAction}.java`, `tools/{QuickEntitiesAccess,BatchingSupport,AuthHashSupport}.java`,
`tools/saved_entities/{SavedServices,SavedServiceReports,SavedTokens,SavedConfigs}.java`,
`execution/{SavedEntitiesExecutor,SavedEntitiesReloadTask,SavedEntitiesPurgeTask,SavedEntitiesReloadWorkload,SavedServicesStoreAdapter,SavedEntityStoreInt}.java`,
`modules/{MongoDBModule,InfraPlanePerformanceModule,SpringRuntimeModule,SpringBootApplicationRunner}.java`,
`builders/env/modules/InfraPlanePerformanceModuleBuilder.java`,
`loaders/env/MongoDBModule_EnvLoader.java`, `loaders/remote/AdditionalSecrets_Loader.java`,
`Main.java`, `commands/entities/list/SavedEntitiesListCommandBase.java`;
docker preset env files under `docker/production-memory-bound/app-env/`.

Read-only roots: `sdks/core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java` (`getPreferredHttpClient`),
`apps/quant-research-engine` (AGENTS.md streaming rules; consumer-side
`ChunkedFetchSupport` referenced).
