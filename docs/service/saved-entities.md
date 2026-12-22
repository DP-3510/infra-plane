# Saved Entities — Bounded RAM Caches and Engine-Driven Reload/Purge

**Source:** `io.github.dp3510.infra_plane.tools.saved_entities` (`SavedServices`,
`SavedConfigs`, `SavedServiceReports`, `SavedTokens`),
`io.github.dp3510.infra_plane.tools.QuickEntitiesAccess`,
`io.github.dp3510.infra_plane.execution` (`SavedEntityStoreInt`,
`Saved*StoreAdapter`, `SavedEntitiesReloadWorkload`/`Task`,
`SavedEntitiesPurgeWorkload`/`Task`, `SavedEntitiesExecutor`,
`SavedEntitiesPurgeResult`),
`io.github.dp3510.infra_plane.commands.entities.{list,reload,purge}`,
`io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule`,
`io.github.dp3510.infra_plane.builders.env.modules.InfraPlanePerformanceModuleBuilder`
**API surface:** internal — the stores are static facades consumed by
`QuickEntitiesAccess`, the `@Service` authorization path, and the `$ ls-*` /
`$ rl-*` / `$ pg-*` terminal commands; see
[../api/components/quick-entities-access.md](../api/components/quick-entities-access.md)
for the read-through contract
**Audience:** operators, contributors

## Purpose

infra-plane keeps four static in-RAM caches — one per persisted entity kind —
so the high-frequency authorization reads (`SecurityController` →
`QuickEntitiesAccess`) do not hit MongoDB on every request. This page documents
the service-layer subsystem around those caches: the store shape and bounds,
the terminal command surface, and — since feat-02b — the core execution-engine
machinery that now performs every reload and purge as a registered workload.

The cache-internal mechanics (eviction order, `lastActivity` bookkeeping,
repository write-path updates) are owned by
[../architecture/saved-entities.md](../architecture/saved-entities.md); this
page owns the store inventory, the env knobs as consumed here, the command
contracts, and the execution-engine integration.

## Store inventory

All four stores live in `tools/saved_entities/` and share an identical shape:
a `private static HashMap<String, T>` of id → model plus a parallel
`HashMap<String, Long>` of id → last-activity timestamp. Every static method
that touches the maps is `synchronized` on the class monitor, so each public
operation — including the `tryToClear`/`enforceSizeBound`/`deleteAll` sweeps —
is atomic (fix-01). `keySet()` and `lastActivityList()` return defensive
snapshots taken under the monitor, so no live map view escapes to callers; see
[../architecture/saved-entities.md](../architecture/saved-entities.md).

| Store class | Cached model | Entity key | Store name | `refetchItem` path |
|-------------|--------------|------------|------------|--------------------|
| `SavedServices` | `Service_Model` | `services` | `Saved services` | `QuickEntitiesAccess.fetchService` |
| `SavedConfigs` | `Config_Model` | `configs` | `Saved configs` | `QuickEntitiesAccess.fetchConfig` |
| `SavedServiceReports` | `ServiceReport_Model` | `reports` | `Saved reports` | `QuickEntitiesAccess.fetchServiceReport` |
| `SavedTokens` | `Token_Model` | `tokens` | `Saved tokens` | `QuickEntitiesAccess.fetchToken` |

Each store exposes `contains`, `get`, `keySet`, `lastActivityList`, `add`,
`update`, `delete`, `deleteAll`, `reloadAll`. `keySet()` and
`lastActivityList()` return detached snapshots, not live views. `add` ignores
already-cached ids; `update` no-ops on uncached ids; `deleteAll` removes every
entry from both maps. `reloadAll()` still exists but is **no longer called by
any command** —
reload/purge were migrated to the execution engine (feat-02b); the method is
retained as dead-but-harmless API.

Reads and writes are maintained by `QuickEntitiesAccess` (read-through
populate on miss) and by the `*_RepositoryImpl` classes (`update`/`delete`
after MongoDB writes) — see
[../architecture/saved-entities.md](../architecture/saved-entities.md) and
[../api/components/quick-entities-access.md](../api/components/quick-entities-access.md).

## Bounds — `INFRA_PLANE_SAVED_ENTITIES_*`

Two knobs bound every store, parsed by
`InfraPlanePerformanceModuleBuilder` during env-data load and exposed through
`InfraPlanePerformanceModule` (resolved lazily by each store via
`InfraPlanePerformanceModule.resolve()`, which falls back to defaults with a
`WARNING` when the module is not registered):

| Env var | Module field | Default | Semantics |
|---------|--------------|---------|-----------|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `SAVED_ENTITIES_IDLE_TTL_MS` | `600000` (10 min) | entries idle longer than this are evicted from both maps on the next store access |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `SAVED_ENTITIES_MAX_SIZE` | `10000` | while `size > max`, the entry with the oldest `lastActivity` is evicted; `-1` disables the bound entirely |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | `SAVED_ENTITIES_SWEEP_INTERVAL_MS` | `1000` | amortization gate: the eviction/size-bound sweep runs **at most once per interval** per store instead of on every access (values `<= 0` are rejected by the builder; the test seam uses the same knob) |

Residency bound per store: `O(maxSize + adds-per-sweep-interval)` — between
sweeps the map can overshoot `maxSize` by the number of `add`/`addBatch`
calls in one interval; TTL staleness is bounded by `TTL + interval`.

The builder parses all twelve module knobs (`INFRA_PLANE_SAVED_ENTITIES_*`,
`INFRA_PLANE_COLLECTION_CACHE_*`, `INFRA_PLANE_UNIVERSAL_*`,
`INFRA_PLANE_BINARY_MAX_BYTES`, `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES`,
`INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`) all-or-nothing: any
parse failure or out-of-range value fails the whole build and the loader
falls back to a default-constructed module. Size-overflow eviction logs
`LogStatus.WARNING` ("Saved ... cache exceeded [max], evicted oldest entries.").
Per-var reference pages:
[docs/2.0.0/arguments/infra-plane/](../2.0.0/arguments/infra-plane/).

## Terminal commands

`L1CommandSetter` registers the **15 saved-entity commands** below — five per
family — during L2 bootstrap, plus `$ help` entries in `L1HelpCommand` under
the groups "List entities", "Reload entities", "Purge entities". The full
registration surface is now 22 calls — 20 `placeCommand` (the 15 entity
commands + 3 `spring-*` lifecycle + `$ mongo-status` + `$ iperf-stats`) and
2 `replaceCommand` (`$ help`, `$ rb-modules` overlay) — see
[../operations/terminal.md](../operations/terminal.md) and
[../reference/conventions/command-naming.md](../reference/conventions/command-naming.md).

| Command | Class | Interface | Effect |
|---------|-------|-----------|--------|
| `$ ls-services` / `$ ls-configs` / `$ ls-reports` / `$ ls-tokens` | `Saved{Services,Configs,Reports,Tokens}ListCommand` | extend `SavedEntitiesListCommandBase` (`LxNonInteractiveCommandInt`) | read-only snapshot: `TOTAL_ELEMENTS` + per-id row of seconds remaining against the hardcoded `PURGE_TIMEOUT_MS = 600000` constant |
| `$ ls-entities` | `SavedEntitiesListCommand` | `LxNonInteractiveCommandInt` (direct) | runs the four per-store list commands sequentially — four output sections |
| `$ rl-services` / `$ rl-configs` / `$ rl-reports` / `$ rl-tokens` | `ReloadSaved{Services,Configs,Reports,Tokens}Command` | `LxCommandInt` | engine reload for one store; prints `TOTAL_ELEMENTS` (post-reload `keySet().size()`), `WORKLOAD_RUN_ID`, `MESSAGE` |
| `$ rl-entities` | `ReloadSavedEntitiesCommand` | `LxCommandInt` | fans out to the four per-store reload commands in order services → configs → reports → tokens — four sequential engine runs |
| `$ pg-services` / `$ pg-configs` / `$ pg-reports` / `$ pg-tokens` | `PurgeSaved{Services,Configs,Reports,Tokens}Command` | `LxNonInteractiveCommandInt` | engine purge for one store; prints `PURGED_ELEMENTS`, `WORKLOAD_RUN_ID`, `MESSAGE` |
| `$ pg-entities` | `PurgeSavedEntitiesCommand` | `LxNonInteractiveCommandInt` | fans out to the four per-store purge commands in the same order — four sequential engine runs |

All output goes through `Output.printSection`; empty caches print
`TOTAL_ELEMENTS = 0` plus a per-family "no saved ... in RAM" `MESSAGE`.

## Execution-engine path (feat-02b)

Every `$ rl-*` / `$ pg-*` command submits its work to the core execution
engine (`ModuleManager.getExecutionManager()`) through the shared static
facade `SavedEntitiesExecutor` — progress bars, cancellation tokens, and
metrics come from the engine, and outcomes are reported honestly. The
`$ ls-*` commands stay direct cache reads; they do no engine work.

### Store contract — `SavedEntityStoreInt`

One module per saved entity kind, wired in by composition (polymorphic
modular design — no per-entity executor triplets). Seven methods:
`getEntityKey()` (stable kebab key used in workload/task/metric names),
`getStoreName()` (display name for logs), `snapshotIds()` (detached `List`
copy of the cached ids — `keySet()` already returns a snapshot, and the
adapter copies it so no store view leaks into a task), `wipe()`,
`refetchItem(id)` (re-fetch through `QuickEntitiesAccess`, which re-populates
the cache on success; `true` = resolved), `refetchItems(ids)` (BC-safe
`default` batch variant — per-item loop fallback; the four adapters override
it with the repositories' chunked `fetchByIds` + `Saved*.addBatch`, returning
the resolved count), `purge()` (count-then-wipe, returns removed count).

The four adapters — `SavedTokensStoreAdapter`, `SavedServicesStoreAdapter`,
`SavedConfigsStoreAdapter`, `SavedServiceReportsStoreAdapter` — are stateless
singletons (`public static final ... INSTANCE`, private constructor) that
delegate to the matching `Saved*` cache. Implementations cannot fail on their
own (misses surface as `null`/`false`/counts), so the contract carries no
`ProcessingResult` wrapper; the calling task owns error handling.

### Workloads and tasks

| Workload | Workload id | Task id | Body |
|----------|-------------|---------|------|
| `SavedEntitiesReloadWorkload` | `saved-<key>-reload` | `reload-saved-<key>` | `fetchTasks()` snapshots `snapshotIds()` once per run, sorts for deterministic progress, and emits ONE `SavedEntitiesReloadTask` |
| `SavedEntitiesPurgeWorkload` | `saved-<key>-purge` | `purge-saved-<key>` | `fetchTasks()` resets a per-run `AtomicLong` count channel and emits ONE `SavedEntitiesPurgeTask` |

**Reload task** mirrors the old `reloadAll()` loop but **chunked**: a
cancellation checkpoint (`saved-<key>-reload-start`) runs **before**
`store.wipe()` so a pre-cancelled run never deletes the cache; ids are then
refetched in chunks of `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (resolved lazily,
non-positive degrades to 1) — each chunk issues **one**
`refetchItems(List<String>)` batch call on the store adapter (which maps to
the repositories' chunked `fetchByIds`, one `in("_id", …)` query per chunk
instead of N sequential `fetchById` round-trips) followed by a bulk
`Saved*.addBatch` insert (one eviction sweep per chunk, not per item). A
per-chunk checkpoint (`saved-<key>-reload-chunk`) plus throttled progress
update keeps cancellation honest mid-run, and a final
`saved-<key>-reload-finish` checkpoint catches a cancel arriving during the
last chunk's fetch. A failed item/chunk is logged and the loop continues —
the task only fails on cancellation or an internal error, so engine
`FAIL_FAST` never sees per-item misses; unresolved items produce a
success-level `WARNING` result ("reload finished with [n] unresolved
entities"), not a task failure. `SavedEntityStoreInt.refetchItems` is a
BC-safe `default` that falls back to the per-item `refetchItem` loop, so
external implementers stay source-compatible. Progress is a nested item bar
(`saved-<key>-reload-items`) under the engine task session, updates throttled
to 250 ms; metrics: `saved-<key>-reload.items`, `.unresolved`,
`.fetch-nanos`.

**Purge task** checkpoints `saved-<key>-purge-start` before wiping, calls
`store.purge()` (count-then-`deleteAll`, one O(n) map clear — no item bar
needed), writes the count into the per-run `AtomicLong`, and increments
metric `saved-<key>-purge.items`. `WorkloadRunResult` carries no payload, so
the count travels through that channel; `fetchTasks()` resets it every run so
a stale count can never leak into a later purge.

### Executor — `SavedEntitiesExecutor`

Static facade with two entry points, `reload(store)` →
`ProcessingResult<String>` (workload run id) and `purge(store)` →
`ProcessingResult<SavedEntitiesPurgeResult>` (immutable `workloadRunId` +
`purgedElements`). Both serialize the whole register → run → resolve sequence
under a static `ENGINE_LOCK`, so **one saved-entity engine run is in flight at
a time across all four stores** — run-id → outcome correlation stays trivially
correct and the `$ rl-entities`/`$ pg-entities` fan-outs cannot interleave.

**Reload precondition:** `reload()` refuses with an `ERROR` result — before
any workload is registered — unless `SpringRuntimeModule.get()` returns a
holder whose context `isRunning()` **and** mongo is effectively available
the `MongoDBModule.state()` snapshot's `mongoDbUse`/`wereLoaded` flags).
The guard exists because the reload task wipes the RAM cache before
re-fetching each id through repository beans that only exist while the
context runs — without it a `$ rl-*` on a stopped context (or with
`MONGO_DB_USE=false`, where `wereLoaded` is still `true` but the config
fields are unset) would leave every cache silently empty. Declared residual:
`MONGO_DB_USE=true` with a failed `MongoClient` build still passes the
snapshot check (the client probe lives on the context-bound factory bean).
`purge()` is intentionally unguarded — it is RAM-only.

- **Registration:** each workload registers once per engine instance; the
  `ConcurrentHashMap<String, RegisteredWorkload>` record holds
  `{manager, workload, store}` and an identity check covers engine
  re-creation; each engine instance gets its **own** `RunResultCollector`
  (run ids restart at 1 per engine, so a dead engine's late callback deposits
  into an orphaned collector no `awaitResult` reads — the per-engine
  `EngineBinding` swap closes that stale-result window).
- **Outcome contract:** `runWorkloadSync` returns success + run id after its
  bounded drain wait *regardless* of outcome, so a single static
  `RunResultCollector` (`LxExecutionListenerInt`) captures every finished run
  into a run-id-keyed map (remove-on-read, 128-entry bound) and
  `resolveRunOutcome` polls it up to 2000 ms. Success is reported **only** on
  `WorkloadOutcome.COMPLETED`; `FAILED`/`CANCELLED`/`TERMINATED` map to
  `ERROR` naming the outcome; a run that never reaches a terminal state inside
  the budget returns an honest `WARNING` ("outcome unknown, check
  `$ exe-status`"). Purge additionally requires a recorded count — `-1`
  (cancelled/failed run) becomes an `ERROR` instead of a guessed number.

```mermaid
flowchart LR
    CMD["$ rl-* / $ pg-* commands"] --> EXE["SavedEntitiesExecutor<br/>(ENGINE_LOCK)"]
    EXE --> EM["core execution engine<br/>runWorkloadSync"]
    EM --> WL["SavedEntities{Reload,Purge}Workload<br/>saved-&lt;key&gt;-reload / -purge"]
    WL --> TASK["SavedEntities{Reload,Purge}Task"]
    TASK --> ADP["Saved*StoreAdapter<br/>(SavedEntityStoreInt)"]
    ADP --> CACHE[("Saved* bounded HashMap caches")]
    ADP -->|"refetchItem"| QEA["QuickEntitiesAccess.fetchX"]
    QEA --> REPO["X_RepositoryInt.fetchById"]
    REPO --> MONGO[("MongoDB")]
    EXE -.->|"run-id outcomes"| COLL["RunResultCollector<br/>(COMPLETED-only success)"]
```

## Design notes and boundaries

- **Why the engine for reload/purge but not for batch writes:** the
  `Universal_RepositoryImpl` chunked batch ops deliberately stay synchronous
  request-scoped loops — `WorkloadRunResult` carries no payload, the bounded
  sync drain would report honest-WARNING "outcome unknown" for large inputs,
  and a global engine lock would serialize concurrent REST traffic. See
  [../api/components/universal-repository.md](../api/components/universal-repository.md).
- **Global serialization:** `ENGINE_LOCK` covers every saved-entity
  submission, so a long reload blocks a concurrent purge (and vice versa)
  until the first run resolves. This is intentional — it keeps the
  run-id → outcome correlation correct without per-call listener state.
- **`Saved*.reloadAll()` is retained but unused** by the command surface;
  it performs the same wipe-then-refetch loop synchronously and remains
  available to in-process callers.
- **No secrets involved:** caches hold already-authorized entity models;
  `Token_Model.authHashKey` handling is covered by
  [secrets-management.md](secrets-management.md).

## Related

- [../architecture/saved-entities.md](../architecture/saved-entities.md) —
  store internals: `lastActivity` bookkeeping, eviction order,
  `QuickEntitiesAccess` read-through, repository write-path updates.
- [../api/components/quick-entities-access.md](../api/components/quick-entities-access.md)
  — the read facade every `refetchItem` goes through.
- [../api/components/performance-module.md](../api/components/performance-module.md)
  — `InfraPlanePerformanceModule` knobs and resolution semantics.
- [../api/components/universal-repository.md](../api/components/universal-repository.md)
  — why the universal batch ops stay synchronous (feat-02c design note).
- [security-model.md](security-model.md) — the authorization path that reads
  through these caches on every guarded call.
- [data-models.md](data-models.md) — the persisted shapes being cached.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
