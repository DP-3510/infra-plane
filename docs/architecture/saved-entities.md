# Saved entities — bounded in-RAM caches

infra-plane keeps four static in-RAM stores — `SavedServices`, `SavedConfigs`,
`SavedServiceReports`, `SavedTokens` under
`io.github.dp3510.infra_plane.tools.saved_entities` — that cache the service,
config, service-report, and token documents most often read by the
authorization path. Each store is a bounded `HashMap` pair with idle-TTL and
max-size eviction, fronted by the `QuickEntitiesAccess` read-through facade and
maintained by the repositories on writes and by `$ ls-*`/`$ rl-*`/`$ pg-*`
terminal commands.

This page documents the cache architecture and its current command triggers.
Engine-level scheduling of background refresh is owned by the execution-engine
docs; the store contract described here is independent of who triggers it.

**Source:** `tools/saved_entities/Saved*.java`, `tools/QuickEntitiesAccess.java`,
`commands/entities/**`, `modules/InfraPlanePerformanceModule.java`,
`builders/env/modules/InfraPlanePerformanceModuleBuilder.java`
**Audience:** operators, contributors

## Store shape

All four `Saved*` classes share the same structure (verified identical across
`SavedServices`, `SavedConfigs`, `SavedServiceReports`, `SavedTokens`):

- `private static HashMap<String, T> entities` — id → model
  (`Service_Model`, `Config_Model`, `ServiceReport_Model`, `Token_Model`).
- `private static HashMap<String, Long> lastActivity` — id → last-access
  `System.currentTimeMillis()`; refreshed on every `contains`/`get`.
- `private static volatile InfraPlanePerformanceModule performanceConfig` —
  lazily resolved once via `InfraPlanePerformanceModule.resolve()`
  (`ModuleManager.getModule`, falling back to defaults with a `WARNING` when
  the module is not registered, e.g. in tests).
- Concurrency (fix-01): every static method that touches the maps is
  `synchronized` on the class monitor, so check-then-act sequences and the
  `tryToClear`/`enforceSizeBound`/`deleteAll` sweeps are atomic.
  `keySet()` and `lastActivityList()` return defensive snapshots — no live
  map view escapes the monitor. `reloadAll()` stays unsynchronized on purpose:
  it composes the synchronized primitives and must not hold the monitor across
  `QuickEntitiesAccess` repository fetches.

API surface per store: `contains`, `get`, `keySet`, `lastActivityList`, `add`,
`update`, `delete`, `deleteAll`, `reloadAll`.

## Bounds and eviction

`tryToClear()` runs on the successful lookup/mutation paths of
`contains`/`get`/`add`/`update` (early returns on null/missing ids skip it)
and enforces two bounds from `InfraPlanePerformanceModule`:

| Knob | Env var | Default | `-1` semantics |
|------|---------|---------|----------------|
| `SAVED_ENTITIES_IDLE_TTL_MS` | `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `600000` (10 min) | not special-cased — parsed as `long` |
| `SAVED_ENTITIES_MAX_SIZE` | `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `10000` | unlimited (bound check skipped) |

- **Idle TTL:** entries whose `lastActivity` is older than
  `SAVED_ENTITIES_IDLE_TTL_MS` are removed from both maps.
- **Size bound:** while `entities.size() > SAVED_ENTITIES_MAX_SIZE`, the entry
  with the oldest `lastActivity` is evicted; overflow logs
  `LogStatus.WARNING` ("Saved ... cache exceeded [max], evicted oldest entries.").

Both knobs are parsed by `InfraPlanePerformanceModuleBuilder` during
`L2DataLoadController.loadEnvData()`; a parse failure or out-of-range value
fails the build and the loader falls back to a default-constructed module
(non-fatal, `WARNING`). Per-var pages:
[INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS](../2.0.0/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md),
[INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE](../2.0.0/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md).
The sibling knob `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default `1000`) belongs to
`Universal_RepositoryImpl` batching, not to these stores.

## Read path — `QuickEntitiesAccess`

`tools/QuickEntitiesAccess` is the single read facade used by
`SecurityController` (and anywhere else that needs an entity by id). For each
entity type (`fetchService`, `fetchConfig`, `fetchServiceReport`,
`fetchToken`):

1. `SavedX.contains(id)` / `SavedX.get(id)` — cache hit returns the model and
   refreshes `lastActivity`.
2. On miss, `ModuleManager.requireModule(X_RepositoryInt.class)` resolves the
   repository (registered by the `@Repository` constructor), calls
   `fetchById(id)`, and `SavedX.add(id, model)` populates the cache.
3. A failed fetch logs `WARNING` ("... does not exist.") and returns `null` —
   callers treat `null` as denial/not-found.

## Write path — repositories

Each `X_RepositoryImpl` mutates the matching store after MongoDB writes:

| Repository op | Store call | Effect |
|---------------|-----------|--------|
| `place` / `replaceById` | `SavedX.update(id, model)` | replaces the entry **only if already cached** — `update` no-ops on uncached ids, so a newly placed entity is not cached until first read |
| `removeById` | `SavedX.delete(id)` | removes entity + `lastActivity` entry |

## Command triggers

`L1CommandSetter` registers five commands per entity family during L2 bootstrap
(see [boot-sequence.md](boot-sequence.md)):

| Command | Class | Effect on stores |
|---------|-------|------------------|
| `$ ls-services` / `$ ls-configs` / `$ ls-reports` / `$ ls-tokens` / `$ ls-entities` | `Saved*ListCommand` (shared `SavedEntitiesListCommandBase`) | read-only: prints `keySet()`/`lastActivityList()` snapshot |
| `$ rl-services` / `$ rl-configs` / `$ rl-reports` / `$ rl-tokens` / `$ rl-entities` | `ReloadSaved*Command` | submits `SavedEntitiesReloadWorkload` (`saved-<key>-reload`) to the core execution engine via `SavedEntitiesExecutor.reload` — snapshot ids → wipe → re-fetch each id through `QuickEntitiesAccess` (repopulates from MongoDB); `$ rl-entities` fans out to the four per-store runs. **Guarded:** the reload refuses unless the Spring context is running **and** the `MongoDBModule.state()` snapshot's `mongoDbUse`/`wereLoaded` flags are both true — a snapshot-only check that passes even when the `MongoClient` bean failed (`USE=true`-but-client-failed is a documented residual) |
| `$ pg-services` / `$ pg-configs` / `$ pg-reports` / `$ pg-tokens` / `$ pg-entities` | `PurgeSaved*Command` | submits `SavedEntitiesPurgeWorkload` (`saved-<key>-purge`) via `SavedEntitiesExecutor.purge` — count-then-`deleteAll()` wipes the whole store from RAM and returns the count as `PURGED_ELEMENTS`; `$ pg-entities` fans out to the four per-store runs |

Reload/purge/list commands implement core `LxCommandInt` /
`LxNonInteractiveCommandInt` and live in
`commands/entities/{list,reload,purge}/`; the engine workloads, tasks, store
adapters (`SavedEntityStoreInt`), and the shared `SavedEntitiesExecutor`
live in `execution/` — see
[../service/saved-entities.md](../service/saved-entities.md) for the full
engine-path contract.

## Flow

```mermaid
flowchart LR
    subgraph Readers
        SEC["SecurityController / services"] --> QEA["QuickEntitiesAccess.fetchX"]
    end
    subgraph Stores["Saved* bounded stores"]
        STORE[("entities + lastActivity HashMaps")]
    end
    QEA -->|"cache hit: contains/get"| STORE
    QEA -->|"cache miss"| REPO["X_RepositoryInt.fetchById"]
    REPO --> MONGO[("MongoDB")]
    REPO -->|"SavedX.add"| STORE
    WR["X_RepositoryImpl place/replace/remove"] -->|"update / delete"| STORE
    CMD["$ ls-* / $ rl-* / $ pg-* commands"] --> STORE
    PERF["InfraPlanePerformanceModule<br/>TTL + max-size knobs"] -.->|"bounds on every access"| STORE
```

## Related

- [request-flow.md](request-flow.md) — where `QuickEntitiesAccess` sits on the authorization read path.
- [module-orientation.md](module-orientation.md) — `tools/` package and repository self-registration.
- [boot-sequence.md](boot-sequence.md) — when the knobs are parsed and commands registered.
- Env vars: [docs/2.0.0/arguments/README.md](../2.0.0/arguments/README.md) (infra-plane section).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
