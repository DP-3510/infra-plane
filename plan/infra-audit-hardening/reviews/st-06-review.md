# st-06 review — Amortize `Saved*` sweep + atomic `getIfPresent` + `addBatch` (P2 + C7)

- Step: st-06 (implementation)
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` of all four `tools/saved_entities/Saved{Services,Configs,ServiceReports,Tokens}.java` — verified identical pattern in each (residency-bound comment, `lastSweep` field, gated `tryToClear`, single-pass `enforceSizeBound`, delegating `get`, new `getIfPresent`, new `addBatch`).
- `git diff` of `tools/QuickEntitiesAccess.java` — all four `fetch*` methods now probe via `getIfPresent` (lines ~40, 59, 78, 97); no remaining `contains`+`get` pairs.
- New `tools/saved_entities/SavedEntitiesSweepTest.java` (4 tests, read in full).
- `git diff` of `SavedEntitiesBoundsTest.java`, `SavedEntitiesCacheConcurrencyTest.java`, `jcstress/SavedEntitiesCacheStressTest.java` — ctor updates to the st-07 extended `InfraPlanePerformanceModule` ctor with `sweepIntervalMs=0`.
- `modules/InfraPlanePerformanceModule.java:165-215` — extended ctor + `getSavedEntitiesSweepIntervalMs()` exist (st-07 landed).
- `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:57,119-120` — env parse + `<= 0` rejection confirmed (builder enforces >= 1; `<= 0` reachable only via direct ctor test seam, as commented).
- `tools/saved_entities/SavedServices.java` full read (lines 17-215) incl. unchanged `contains`/`add`/`update`/`delete`/`deleteAll`/`reloadAll`.
- Spec: `sections/step-decomposition.md` `### Step st-06`; design `sections/remediation-design.md` P2 (~line 580) + C7 (~line 470); evidence `research/performance-audit.md` F2 + `research/concurrency-audit.md` F7.
- Wave-gate `mvn clean verify` reported GREEN by orchestrator; implementer evidence: javac clean + JUnit launcher 8/8 + 5/5 PASS. No mvn/git commands run by reviewer (read-only inspection per assignment).

## Correctness verification

1. **Sweep amortization (P2/F2):** `tryToClear()` is `synchronized` on the class monitor; `lastSweep` is a plain `static long` touched ONLY inside that monitor (plus test reflection) — thread-safe per design ("same class monitor"). Gate `sweepIntervalMs > 0 && now - lastSweep < sweepIntervalMs → return` gives ≤1 sweep per interval; `<= 0` preserves legacy per-access sweep as documented test seam. `lastActivity.replace(id, now)` still executes on every `contains`/`get`/`getIfPresent`/`add`/`update` BEFORE `tryToClear()`, so LRU ordering is preserved even when the sweep is skipped — acceptance criterion "LRU ordering preserved" holds.
2. **TTL/size-bound honesty:** idle-TTL eviction and `enforceSizeBound` now run at most once per interval; class comments declare `O(maxSize + adds-per-sweep-interval)` residency and `TTL + interval` effective staleness — matches design wording and §8 residency-bound requirement. Bound is honest: overshoot is request-rate-bound, not history-bound.
3. **`enforceSizeBound` single-pass:** copies `(key, activity)` pairs once, sorts ascending, evicts `excess` oldest in one selection — O(n log n) vs prior O(n·excess) repeated-min. `lastActivity` orphans are skipped in the evict count (`services.remove(key) != null` guard) and a defensive tail removes orphan `services` entries HashMap-order until the cap holds — cap cannot be broken by the lastActivity/services invariant skew.
4. **`getIfPresent` atomicity (C7/F7):** single synchronized method; `services.get(id)` → null-check → `lastActivity.replace` → `tryToClear()` → return. Because the whole sequence is under one monitor acquisition, no eviction can slip between presence check and fetch — the transient false denial is eliminated. `get()` delegates to it, preserving the refresh-on-hit contract.
5. **`addBatch`:** null/empty map no-op; per-entry null id/value skip and `containsKey` skip-existing — identical observable semantics to `add()`; single `tryToClear()` at end (the intended amortization); shared `now` timestamp is fine (activity granularity is ms anyway).
6. **Tests prove amortization:** `SavedEntitiesSweepTest` observes `lastSweep` via reflection (deterministic, no sleeps): 200+ mixed accesses leave `lastSweep` unchanged; `forceNextSweep` (lastSweep=0) proves eviction still occurs after the interval; `getIfPresent` identity/refresh/delete/null coverage on all four caches; `addBatch` skip-existing/null/no-extra-sweep on all four caches. Bounds/Concurrency/jcstress suites pin `sweepInterval=0` so their per-access-eviction/quiescence assertions remain valid — the jcstress deviation is justified (MAX_SIZE arbiter requires per-op enforcement) and documented.

## Findings

No blocking findings.

### Non-blocking observations

1. `getIfPresent` returns the value fetched BEFORE `tryToClear()` runs, whereas the old `get()` returned `services.get(id)` AFTER the sweep. Divergence is unreachable in practice for idle eviction (lastActivity is refreshed to `now` immediately before the sweep) and for size eviction (the refreshed entry sorts newest; only `maxSize <= 0` or a same-millisecond `addBatch` timestamp tie could evict it — and even then the caller now correctly receives the hit instead of a post-sweep null). Strictly better for the C7 false-miss goal; noted for the record only. (`SavedServices.java:131-142`, same shape in the other three classes.)
2. `lastSweep` is not `volatile`; correctness relies entirely on monitor confinement, which holds for all production paths. Test reflection writes bypass the monitor but are single-threaded JUnit-only. Acceptable; the class comment already documents the confinement.
3. Clock regression (`now - lastSweep` negative) would defer sweeps until the clock catches up — transient, self-healing, same exposure class as any `currentTimeMillis` TTL scheme. Not worth churn.
4. `QuickEntitiesAccess` carries the explanatory comment only on `fetchService`; the other three `getIfPresent` call sites are uncommented. Cosmetic only.
5. `reloadAll()` still uses per-item `add()` — correct for this step; st-15b owns the `addBatch` migration (per step-decomposition line ~405).

## Verification evidence

- Reviewer-produced: full diff inspection of all in-scope files, spec/design cross-check, builder range-check verification, grep confirmation that no `contains`+`get` pairs remain in `QuickEntitiesAccess` and no other main-source callers of `Saved*.contains` were broken.
- Reused (orchestrator-reported): wave-gate `mvn clean verify` GREEN; implementer javac + JUnit launcher runs.

## Disposition

APPROVED. No further review pass required for st-06. Downstream consumers (st-15b `addBatch` reload, st-24/st-25 test steps) may proceed.
