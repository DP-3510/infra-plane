# InfraPlanePerformanceModule — tunable performance knobs

`io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule` is a
plain configuration module (not a core `LxModule`) holding the five
env-tunable performance knobs of infra-plane. It is built during
`L2DataLoadController.loadEnvData()`, registered in core's typed module
registry (`ModuleManager.addModule`/`replaceModule` under
`InfraPlanePerformanceModule.class`), and resolved lazily by consumers via
`InfraPlanePerformanceModule.resolve()`.

**Source:** `modules/InfraPlanePerformanceModule.java`,
`builders/env/modules/InfraPlanePerformanceModuleBuilder.java`,
`loaders/L2DataLoadController.java`
**Audience:** operators, contributors

## Knobs

| Field | Getter | Env var | Default | Constraints | Consumer |
|-------|--------|---------|---------|-------------|----------|
| `SAVED_ENTITIES_IDLE_TTL_MS` (`long`) | `getSavedEntitiesIdleTtlMs()` | `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `600000` (10 min) | none — `-1` is parsed as a plain long, not special-cased | `Saved*` stores' `tryToClear()` idle eviction |
| `SAVED_ENTITIES_MAX_SIZE` (`int`) | `getSavedEntitiesMaxSize()` | `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `10000` | `-1` = unlimited (bound check skipped) | `Saved*` stores' oldest-activity eviction |
| `UNIVERSAL_BATCH_SIZE` (`int`) | `getUniversalBatchSize()` | `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `1000` | must be `>= 1`; out-of-range fails the whole build | `Universal_RepositoryImpl` chunking (see [universal-repository.md](universal-repository.md)) |
| `UNIVERSAL_SCAN_PAGE_SIZE` (`int`) | `getUniversalScanPageSize()` | `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `1000` | must be `>= 1`; out-of-range fails the whole build | `Universal_RepositoryImpl` time-range scan default page size when the request omits `limit` (hard ceiling `10000` applied on top) |
| `BINARY_MAX_BYTES` (`long`) | `getBinaryMaxBytes()` | `INFRA_PLANE_BINARY_MAX_BYTES` | `536870912` (512 MiB) | must be `>= 1`; out-of-range fails the whole build | `Universal_RepositoryImpl.placeBinaryArtifact` — declared `Content-Length` pre-check + streaming byte counter on the universal GridFS upload endpoints |
| `COLLECTION_CACHE_TTL_MS` (`long`) | `getCollectionCacheTtlMs()` | `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` | `300000` (5 min) | must be `>= 1`; out-of-range fails the whole build | `MongoDBSetter.MongoCollectionFactory` positive namespace-existence cache TTL |
| `COLLECTION_CACHE_MAX_SIZE` (`int`) | `getCollectionCacheMaxSize()` | `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` | `4096` | `>= 1` or `-1` = unlimited; `0`/other negatives fail the whole build | `MongoCollectionFactory` namespace-cache bound (oldest-first eviction) |
| `SAVED_ENTITIES_SWEEP_INTERVAL_MS` (`long`) | `getSavedEntitiesSweepIntervalMs()` | `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | `1000` | must be `>= 1`; out-of-range fails the whole build | `Saved*` stores' amortized eviction-sweep gate (at most one sweep per interval per store) |
| `UNIVERSAL_MAX_IDS_PER_REQUEST` (`int`) | `getUniversalMaxIdsPerRequest()` | `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` | `10000` | must be `>= 1`; out-of-range fails the whole build | `Universal_Service` request-cardinality cap on id-list endpoints (`*-many-by-id`, `remove-many-by-id`) — checked after the permission gate, before the repository |
| `UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` (`int`) | `getUniversalMaxDocumentsPerRequest()` | `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` | `1000` | must be `>= 1`; out-of-range fails the whole build | `Universal_Service` cap on document-list write bodies (`place-many`, `replace-many-by-id`) |
| `CREATE_COLLECTION_MAX_INDEXES` (`int`) | `getCreateCollectionMaxIndexes()` | `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` | `64` | must be `>= 1`; out-of-range fails the whole build | `Universal_Service.createCollection` index-spec list cap |
| `SCAN_INDEX_CACHE_MAX_SIZE` (`int`) | `getScanIndexCacheMaxSize()` | `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` | `1024` | `>= 1` or `-1` = unlimited; `0`/other negatives fail the whole build | `Universal_RepositoryImpl` bound on the ensured-scan-index marker set and the one-time skip-warning set |

Defaults are duplicated in two places by design: the no-arg constructor
(`ARE_SET = false`) and the builder's `environment.parseLong/parseInt`
fallback arguments (`ARE_SET = true` on builder-produced instances). The
builder is all-or-nothing: any parse failure or a range-check violation on any knob
(`<= 0` where `>= 1` is required; `0` or `< -1` on the `*_MAX_SIZE` knobs
that accept `-1` = unlimited) fails `build()` and the
loader substitutes a
default-constructed module — **performance knobs are non-fatal to boot**
(`L2DataLoadController.java:52-63`).

## Build and registration path

```mermaid
flowchart TD
    A["L2DataLoadController.loadEnvData()"] --> B["MongoDBModule_EnvLoader.processing()"]
    B --> C["new InfraPlanePerformanceModuleBuilder(environment)"]
    C --> D["registerPerformanceModuleBuilder(builder)<br/>BuilderRegistry key 'infra-plane-performance'"]
    C --> E["builder.build()"]
    E -->|"success"| F["built module (ARE_SET=true)"]
    E -->|"failure (bad env / out-of-range)"| G["new InfraPlanePerformanceModule()<br/>defaults (ARE_SET=false)"]
    F & G --> H{"ModuleManager.existModule<br/>(InfraPlanePerformanceModule.class)?"}
    H -->|"yes"| I["ModuleManager.replaceModule"]
    H -->|"no"| J["ModuleManager.addModule"]
    I & J --> K["typed registry — consumers call resolve()"]
```

- **BuilderRegistry:** the builder is registered under the kebab-case key
  `INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance"`
  (`L2DataLoadController.java:22`). Registration uses `addBuilder` on first
  sight and `replaceBuilder` only when the existing entry is the same class —
  a foreign builder under that key is preserved. Core's `$ rb-modules`
  iterates only its own fixed module-key lists, so this key is outside the
  **core** rebuild — but infra-plane overlays `$ rb-modules` with
  `InfraPlaneBuildModulesCommand`, whose app rebuild re-runs
  `L2DataLoadController.loadEnvData()` and therefore rebuilds and
  re-registers this module (see
  [../../operations/terminal.md](../../operations/terminal.md#infra-plane-modules-rebuild--rb-modules-overlay)).
- **Typed registry:** `upsertPerformanceModule` does
  `existModule → replaceModule | addModule`; a failed upsert logs `WARNING`
  but does not fail `loadEnvData()`.
- **`resolve()` contract** (`InfraPlanePerformanceModule.resolve()`):
  `ModuleManager.getModule(InfraPlanePerformanceModule.class)`; `null` →
  `WARNING` + default instance; exception → `EXCEPTION` + default instance.
  Never returns `null`, so consumers can cache the result safely.

## Consumer caching pattern

Both `Universal_RepositoryImpl` and the four `Saved*` stores cache the
resolved module and call `resolve()` at most once (the universal impl
additionally wraps the call in try/catch returning a default module). This
keeps `ModuleManager.getModule` off the per-request path — see the comment
at `Universal_RepositoryImpl.java:383-386`. Because the cache would
otherwise pin the boot-time instance forever, every consumer exposes a
`resetPerformanceConfig()` (`Universal_RepositoryImpl` instance method;
`SavedConfigs`/`SavedServices`/`SavedServiceReports`/`SavedTokens` static
methods) that drops the cached reference; the `$ rb-modules` overlay invokes
the full reset set after every rebuild attempt — the four `Saved*` stores,
`Universal_RepositoryImpl`, `Universal_Service`, and
`MongoDBSetter.MongoCollectionFactory` — so the freshly registered module
(and republished MongoDB configuration) is picked up lazily on next
access. `$ iperf-stats` prints all twelve knobs plus the four per-call env
keys (`INFRA_PLANE_ADMIN_DATABASES`, `INFRA_PLANE_MANAGEMENT_WRITERS`,
`INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS` —
`"<unset>"` fallback, live env read) and a `TLS_ENABLED` row
(`true`/`false`/`UNKNOWN`).

## Related

- [universal-repository.md](universal-repository.md) — `UNIVERSAL_BATCH_SIZE`
  chunking, `UNIVERSAL_SCAN_PAGE_SIZE` scan paging, and the request-cardinality
  caps in action.
- [quick-entities-access.md](quick-entities-access.md) — the `Saved*` stores
  bounded by the cache knobs.
- [saved-entities.md](../../architecture/saved-entities.md) — eviction
  semantics of the cache bounds.
- Argument pages:
  [INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS](../../2.0.0/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md),
  [INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE](../../2.0.0/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md),
  [INFRA_PLANE_UNIVERSAL_BATCH_SIZE](../../2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md),
  [INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE](../../2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE.md),
  [INFRA_PLANE_BINARY_MAX_BYTES](../../2.0.0/arguments/infra-plane/INFRA_PLANE_BINARY_MAX_BYTES.md),
  plus the audit-hardening knobs
  [INFRA_PLANE_COLLECTION_CACHE_TTL_MS](../../2.0.0/arguments/infra-plane/INFRA_PLANE_COLLECTION_CACHE_TTL_MS.md),
  [INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE](../../2.0.0/arguments/infra-plane/INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE.md),
  [INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS](../../2.0.0/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS.md),
  [INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST](../../2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST.md),
  [INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST](../../2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST.md),
  [INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES](../../2.0.0/arguments/infra-plane/INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES.md),
  [INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE](../../2.0.0/arguments/infra-plane/INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
