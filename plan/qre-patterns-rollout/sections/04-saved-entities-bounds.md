# Section 04 — `Saved*` bounded cache + configurable eviction

## 1. Current state

Four static cache classes under `tools/saved_entities/` — `SavedServices.java`,
`SavedConfigs.java`, `SavedServiceReports.java`, `SavedTokens.java` — each holds:

- `private static HashMap<String, X_Model> <entities> = new HashMap<>();`
- `private static HashMap<String, Long> lastActivity = new HashMap<>();`
- `private static void tryToClear()` — evicts entries idle longer than hardcoded
  `60_000 * 10` ms (e.g., `SavedServices.java:19-30`), invoked on access paths.
- `reloadAll()` iterates keys and refetches (`SavedServices.java:100-110`).

Gaps vs QRE RAM-cache concepts (catalog §2.4, research applicability map row "RAM/streaming"):

1. **Time-bound only** — no size bound; a flood of distinct ids grows the maps until the
   10-minute idle TTL evicts them. Under auth-spray or bulk SDK sync traffic this is a
   memory-growth vector.
2. **Hardcoded TTL** — cannot be tuned per environment.
3. `tryToClear` cadence is per-access (O(n) scan over `lastActivity` on every call once
   implemented naively — check each class's actual call sites during implementation).

## 2. Design — consume `resolve()`, keep static shape

The classes are static utilities consumed by `QuickEntitiesAccess`
(`tools/QuickEntitiesAccess.java:21` uses `ModuleManager.requireModule`) and security checks
(`SecurityController`). They cannot be constructor-injected — the QRE `resolve()` idiom is
the correct fit (same as loader/command-side consumers in QRE), **with mandatory caching**:
`tryToClear()`/`contains`/`get`/`add` run per REST request and `ModuleManager.getAdditionalModules`
logs 2× INFO per call, so each class gets a lazy cached holder (see `sections/03` §3.5):

```java
private static volatile InfraPlanePerformanceConfigurations performanceConfig;

private static InfraPlanePerformanceConfigurations performanceConfig() {
    if (performanceConfig == null)
        performanceConfig = InfraPlanePerformanceConfigurations.resolve();
    return performanceConfig;
}
```

### 2.1 Configurable idle TTL

Replace `60_000 * 10` with
`performanceConfig().getSavedEntitiesIdleTtlMs()` inside `tryToClear()` (cached holder —
`resolve()` must not run per request). Default `600_000` preserves behavior exactly.

### 2.2 Size bound (opt-in)

- `SAVED_ENTITIES_MAX_SIZE` default **`10000`** = bounded by default (user ruling, former
  OQ-3 — active hardening, NOT behavior-preserving). `-1` = explicit unlimited escape
  hatch; any `>= 0` enables bound.
- When `>= 0`: after any `put` into `<entities>`/`lastActivity`, if
  `entities.size() > maxSize`, evict the **oldest `lastActivity` entries first** until
  `size <= maxSize`. Implementation: collect keys, `sort` by `lastActivity` ascending
  (or single-pass min-extraction loop — DP style forbids streams; a simple
  `for`-loop min-scan repeated is O(n·k) — prefer collecting into a list and sorting with
  `List.sort(Comparator...)`? Comparator/lambda is a lambda — DP style forbids lambdas!
  Use `Collections.sort` with an anonymous `Comparator` — that is the Mongo-builder-lambda
  precedent, acceptable — or simplest conforming approach: repeatedly find the min-`lastActivity`
  key in a `for` loop and remove it; k evictions × O(n) scan is fine for cache-sized n).
  **Planner recommendation: min-scan eviction loop** — zero new imports beyond what exists,
  obviously correct, n is bounded by maxSize anyway.
- The just-inserted/just-accessed entry must never be evicted in the same call — update
  `lastActivity` **before** the bound check.
- Eviction logs `ProcessingResult.error(LogStatus.WARNING, "Saved <type> cache exceeded [maxSize], evicted oldest entries.")`-style message once per enforcement pass (not per key — log volume contract, QRE writer precedent catalog §2.5).

### 2.3 `tryToClear` cadence

Keep the existing per-access invocation shape (verify actual call sites per class during
implementation — if `tryToClear` already runs on every read, adding a throttle
`if (now - lastClearRun < minIntervalMs) return;` with a static `lastClearRun` field and a
fixed 1 000 ms floor is acceptable; do NOT add a new env knob for this — two knobs are
enough). If investigation shows `tryToClear` is NOT on hot paths, leave cadence unchanged.

## 3. Explicit non-goal: negative caching

`QuickEntitiesAccess` miss → `SecurityController` treats as unauthorized/not-owner. Caching
absent ids would delay recognition of newly created entities → security-semantics risk.
Recorded non-adoption — decided, not an open question (see PLAN §13 decision log; former
OQ-5 resolved: negative caching stays OUT for this initiative).

## 4. Acceptance

- `git diff` on the four `Saved*.java` files shows: TTL from the **cached**
  `performanceConfig()` holder, size-bound block, `private static volatile` holder per
  class, no signature changes to public methods (`contains`, `fetch*`, `reloadAll`, etc.).
- `resolve()` appears only inside each class's `performanceConfig()` accessor — never
  inline on `tryToClear`/`contains`/`get`/`add`/`update` hot paths (log-volume contract,
  `sections/03` §3.5).
- Default config (`resolve()` with nothing registered) → TTL 600 000 ms and
  MAX_SIZE 10 000 (bounded — deliberate behavior change per user ruling; only the TTL is
  behavior-preserving).
- Unit tests (q08): bound enforcement evicts oldest-first; `-1` disables; TTL boundary.
