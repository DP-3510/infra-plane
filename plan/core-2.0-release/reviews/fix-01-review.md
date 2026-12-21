# fix-01 review — Saved* cache thread-safety remediation

- Step: fix-01 (N2), stage: review r1, date: 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/Saved{Tokens,Services,Configs,ServiceReports}.java` — read all four fully.
- All callers of `keySet()` / `lastActivityList()` / `deleteAll()` / `reloadAll()` across `src/main` and `src/test` (grep-verified):
  - `execution/Saved{Tokens,Services,Configs,ServiceReports}StoreAdapter.java` (`snapshotIds`, `wipe`, `purge`),
  - `commands/entities/list/Saved*ListCommand.java` + `SavedEntitiesListCommandBase.java`,
  - `commands/entities/reload/ReloadSaved*Command.java` (`keySet().size()` only),
  - `tools/QuickEntitiesAccess.java`, `repositories/implementations/*_RepositoryImpl.java` (`add`/`update`/`delete`/`contains`/`get`),
  - tests: `SavedEntitiesBoundsTest`, `SavedEntitiesCacheConcurrencyTest`, `SavedEntityStoreAdaptersTest`, `SavedEntitiesExecutorEngineTest`, `jcstress/SavedEntitiesCacheStressTest`.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/tools/saved_entities/SavedEntitiesCacheConcurrencyTest.java` — read fully.
- `SavedEntitiesBoundsTest.java:215-281` — `liveLastActivity` reflection seam.
- `execution/SavedEntitiesExecutor.java` — `ENGINE_LOCK` usage.
- `modules/InfraPlanePerformanceModule.java:241-256` (`resolve()`) and core `ModuleManager.java`/`ModuleManagerModule.java` (`getModule` → `MODULE_STORE.get`).
- Docs: `docs/service/saved-entities.md`, `docs/architecture/saved-entities.md`, `docs/2.0.0/known-issues.md`, `docs/testing/guarantees-registry.md`.
- Commands run by reviewer:
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS, Tests run: 110, Failures: 0, Errors: 0** (re-run independently, 11.6s).
  - Inspected `infra-plane/target/jcstress-results/`: `index.html` shows both stress tests PASSED with empty INTERESTING columns; `SavedEntitiesCacheStressTest.html` contains **488 OK + 8 Acceptable, 0 INTERESTING** (report timestamped 2026-12-18 09:56, consistent with the implementer's claimed `-Pjcstress` re-run; not re-run — 27min cost unjustified given fresh report + green default gate).

## Findings

### Blocking

None.

### Verification detail

1. **Monitor coverage** — In all four classes every method touching `tokens`/`services`/`configs`/`serviceReports` or `lastActivity` is `synchronized` on the class monitor: `performanceConfig()`, `tryToClear()`, `enforceSizeBound()`, `contains`, `get`, `keySet`, `lastActivityList`, `add`, `update`, `delete`, `deleteAll`. Both maps are `private static`; no public field or unsynchronized helper escapes. Nested calls (`contains`→`tryToClear`→`enforceSizeBound`, `add`→`tryToClear`) are reentrant-safe and keep check-then-act atomic. `keySet()` returns `new HashSet<>(...)` and `lastActivityList()` `new HashMap<>(...)` taken under the monitor — no live view escapes.
2. **Caller audit** — No caller depends on live-map semantics. Store adapters wrap `keySet()` in `new ArrayList<>(...)`; list commands iterate the snapshots read-only (`SavedEntitiesListCommandBase.java:44,54-66`); reload/purge commands use `keySet().size()` + `deleteAll()`; repository impls use only the synchronized mutators/accessors. `QuickEntitiesAccess.fetchX` does `contains(id)` then `get(id)` as separate monitor acquisitions — a concurrent `deleteAll()` can make `get` return null, degrading to a cache miss (returns null to caller). Benign, pre-existing check-then-act semantics, not corruption.
3. **`reloadAll()`** — deliberately unsynchronized, documented in the class comment (lines 24-30 of each file). It composes `keySet()` snapshot → `deleteAll()` → per-id `QuickEntitiesAccess.fetchX` → `add`. Honest assessment: TOCTOU exists — an `add` landing between the snapshot and `deleteAll` is wiped and not re-fetched (missed), and a `delete(id)` racing the fetch loop can be resurrected by the subsequent `add`. This cannot corrupt either map (all mutation is under the monitor) and the cache self-heals on next access via `QuickEntitiesAccess`. Acceptable for an admin-triggered cache reload; the rationale is documented in code and `docs/architecture/saved-entities.md:38-39`.
4. **`deleteAll()` clearing both maps** — verified no caller relied on `lastActivity` surviving; `reloadAll` rebuilds activity via `add()`; test helpers were updated to use `deleteAll()` (the extra `liveLastActivity(...).clear()` calls are now redundant no-ops — harmless).
5. **New concurrency test** — asserts the right invariants: zero actor-thrown throwables across 4 threads × 400 mixed ops, `keySet()` equals `lastActivityList().keySet()` at quiescence, and size ≤ `SAVED_ENTITIES_MAX_SIZE=64`. Uses only `SavedTokens` (sufficient — all four classes are structurally identical); jcstress covers deep interleaving.
6. **Test seam** — `liveLastActivity(Class)` reflection on the private `lastActivity` field is confined to `SavedEntitiesBoundsTest`; used only for timestamp injection/wipe in single-threaded tests. Sound; no production exposure.
7. **Deadlock check** — Inside the class monitor the only outward calls are `performanceConfig()` → `ModuleManager.getModule` → `MODULE_STORE.get` (registry store read, no callback into `Saved*`) and `ProcessingResult.error` logging (terminal output path; no path back into `Saved*`). `QuickEntitiesAccess` fetches happen only in unsynchronized `reloadAll`. `SavedEntitiesExecutor.ENGINE_LOCK` serializes submissions on the caller thread while engine worker threads acquire the `Saved*` monitors — monitor ordering is one-directional (ENGINE_LOCK → Saved* monitor on workers; Saved* monitor never acquires ENGINE_LOCK), so no lock cycle.
8. **Docs** — `docs/service/saved-entities.md:40-55,121-122`, `docs/architecture/saved-entities.md:35-39,102`, `docs/2.0.0/known-issues.md:65-67` (caveat → fixed note), `docs/testing/guarantees-registry.md:46` all accurately describe the landed synchronized/snapshot design, including the `ENGINE_LOCK` serialization claim (verified at `SavedEntitiesExecutor.java:49,63,104`).

## Non-blocking observations

- `reloadAll()` now has zero callers in `src/main` and `src/test` (reload/purge flows go through `SavedEntityStoreInt` adapters + workloads). It remains as public API surface; harmless, but a future cleanup could remove it.
- `SavedEntitiesBoundsTest.resetAllSavedEntities` calls `liveLastActivity(...).clear()` immediately after `deleteAll()`, which already clears `lastActivity` — redundant but harmless.
- `enforceSizeBound`'s `oldestKey == null → break` escape is now unreachable through the public API (both maps are always mutated together under the monitor), though the guard remains as defense-in-depth.

## Re-review required?

No. All acceptance criteria for fix-01 are satisfied with independently produced evidence.
