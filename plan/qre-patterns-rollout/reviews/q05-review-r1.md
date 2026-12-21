# Review — q05-saved-cache-bounds (r1)

- Step: q05-saved-cache-bounds — bounded `Saved*` caches consuming performance config
- Stage: implementation review, round 1
- Date: 2026-12-13
- Reviewer: reviewer-subagent

## Verdict: APPROVED

(with one verification caveat — see Findings / Evidence; the module-wide
`mvn clean verify` is currently red **solely** because of q09's in-flight
`fetchAll`-removal edits outside q05's touch domain. q05's own files compile
cleanly and the implementer's recorded full-verify evidence stands.)

## Evidence inspected

- `plan/qre-patterns-rollout/PLAN.md` step q05 (~line 291), `sections/04-saved-entities-bounds.md`
  in full (§2.1 cached-resolve TTL contract, §2.2 bound, §2.3 optional throttle,
  §3 non-goal, §4 acceptance), `sections/03-performance-config-module.md` §3.5
  (cached `volatile` holder contract), `STATUS.md` implementer notes + evidence log.
- Actual diffs and full current content of all four touched files:
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/SavedServices.java`
  - `.../SavedConfigs.java`
  - `.../SavedServiceReports.java`
  - `.../SavedTokens.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/configs/InfraPlanePerformanceConfigurations.java`
  (`resolve()` never returns null — WARNING+defaults fallback — so the cached
  holder can never cache null; getters `getSavedEntitiesIdleTtlMs()` /
  `getSavedEntitiesMaxSize()` exist, one-liner `this.` style).
- Acceptance greps re-run by reviewer:
  - `grep -rn "60_000 \* 10" .../tools/saved_entities/` → **0 hits** ✓
  - `grep -rn "private static volatile InfraPlanePerformanceConfigurations" .../saved_entities/` → **4 hits** (one per class) ✓
  - `grep -rn "resolve()" .../saved_entities/` → **4 hits, all at line 25 inside each class's `performanceConfig()` accessor** — never on `tryToClear`/`contains`/`get`/`add`/`update` hot paths ✓
- Reviewer-produced compile evidence: `javac` of the four `Saved*.java` files with
  `-sourcepath infra-plane/src/main/java` and the Maven dependency classpath →
  **exit 0**, 19 classes emitted including `QuickEntitiesAccess`, all four
  models, all four repository *interfaces*, and `InfraPlanePerformanceConfigurations`.
  The q05 files and their entire transitive source closure compile cleanly.
- Reviewer re-ran `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD FAILURE**,
  but all 5 errors are `method does not override or implement a method from a
  supertype` (`fetchAll`) in `repositories/implementations/*_RepositoryImpl.java`
  — files owned by in-flight step **q09-fetchall-removal** (STATUS: IMPLEMENTING;
  `git diff` shows q09 has already removed `fetchAll` from the `*RepositoryInt`
  interfaces while impls still carry `@Override fetchAll`). Zero errors in
  q05's touch domain. Implementer's earlier recorded run: BUILD SUCCESS,
  Tests run: 2, Failures: 0.

## Findings (by severity)

### Blocking

None.

### Non-blocking observations

1. **Same-millisecond tie edge in min-scan eviction.** `enforceSizeBound()` picks
   the first key with the strictly-minimum `lastActivity` (`activity < oldestActivity`,
   iteration order of a fresh `ArrayList` over `HashMap.keySet()`). If the
   just-added entry shares an identical `System.currentTimeMillis()` timestamp
   with older entries, it could theoretically be chosen as `oldestKey` and evicted
   in the same call — spec §2.2 requires only that `lastActivity` be updated
   *before* the bound check (it is, in `add`/`contains`/`get`/`update`), and the
   spec's own recommended min-scan approach has the identical property. A
   tie-break preferring the triggering key would be marginally safer but is not
   required; smoke evidence shows correct oldest-first behavior. q08's unit tests
   should be aware ties are possible under fast sequential adds.
2. **`enforceSizeBound()` also runs on read paths** (`contains`/`get`/`update` →
   `tryToClear`). This is the disclosed "superset of spec" deviation — harmless:
   it early-returns on `maxSize < 0` and `size <= maxSize`, costing one config
   getter + one `size()` per access, and guarantees the bound holds after any
   mutation regardless of which public method performed it.
3. **WARNING logged via `ProcessingResult.error(LogStatus.WARNING, ...)` once per
   enforcement pass** — matches spec §2.2's log-volume contract (not per key).
   Message text uses per-class entity names ("Saved services cache exceeded
   [10000], evicted oldest entries.") consistent with the spec's suggested shape.
4. **`tryToClear()`/`enforceSizeBound()`/`performanceConfig()` return `void`/plain
   object**, not `ProcessingResult<T>` — justified: `performanceConfig()`'s shape
   is mandated verbatim by spec §3.5, and the two private helpers are narrow
   internal helpers that cannot meaningfully fail (they log their own WARNING via
   `ProcessingResult.error`). Consistent with the DP-3510 exception list.
5. **Pre-existing (unchanged) patterns retained**: unguarded unboxing
   `System.currentTimeMillis() - lastActivity.get(key)` in `tryToClear()`'s TTL
   loop (NPE only if the maps diverge — they are maintained together at every
   mutation site), non-alphabetical `java.util` import order in `SavedServices.java`,
   and absence of `// VARIABLES`-style section comments — all pre-date this step;
   the diff introduces none of these.

## Checklist detail

- **TTL semantics**: `keepTime < idleTtlMs` replaces `keepTime < (60_000 * 10)`
  with identical comparator; default `SAVED_ENTITIES_IDLE_TTL_MS = 600000L`
  (`InfraPlanePerformanceConfigurations` no-arg ctor) == `60_000 * 10`. Behavior
  preserved at default. ✓
- **Bound semantics**: `maxSize < 0` → early return (`-1` unlimited escape ✓);
  `size <= maxSize` → early return; `while (size > maxSize)` min-`lastActivity`
  eviction until `size <= maxSize`. `maxSize == 0` evicts everything — consistent
  with spec "any `>= 0` enables bound". ✓
- **Termination / size accounting**: each iteration removes exactly one key from
  BOTH maps; loop exits on `size <= maxSize` or `oldestKey == null` (safe break
  even under map divergence — no infinite loop, no ConcurrentModification since
  iteration is over a copied `ArrayList`, same style as the pre-existing TTL
  loop). ✓
- **`resolve()` never on hot paths**: verified — 4 occurrences, all inside the
  `performanceConfig()` accessor; accessor caches into `private static volatile`
  field; benign first-use race explicitly permitted by §3.5. ✓
- **Public API unchanged**: `contains`, `get`, `keySet`, `lastActivityList`,
  `add`, `update`, `delete`, `deleteAll`, `reloadAll` signatures untouched. ✓
- **Deviations**: (a) no 1 s `tryToClear` throttle — §2.3 makes it optional
  ("is acceptable"), implementer's rationale (a floor could mask bound
  enforcement from q08's rapid-add tests) is sound; (b) bound enforcement inside
  `tryToClear()` — a strict superset of spec §2.2's "after any put" requirement,
  spec-permitted. Both reasonable. ✓
- **DP-3510 style**: 4-space indent, no tabs, `catch`-free private helpers,
  WARNING via `ProcessingResult.error(LogStatus.WARNING, ...)`, English
  period-terminated messages with `[value]` interpolation, import-section
  comments preserved, no lambdas/streams/`Optional`. ✓

## Verification caveat for the orchestrator

The step acceptance line `mvn -B -ntp -f infra-plane/pom.xml clean verify` green
**cannot be re-demonstrated right now** because q09-fetchall-removal is
mid-edit and has left the module uncompilable (5 `@Override fetchAll` errors in
repository impls vs. already-edited interfaces). This is transient cross-step
contamination outside q05's touch domain — the same situation the q03 review
recorded with q06's mid-edit `Parse` references. Reviewer evidence: targeted
`javac` of the q05 files + full transitive source closure → clean; implementer
evidence: earlier full `clean verify` BUILD SUCCESS (2/2 tests). The build must
be re-verified green after q09 lands; q09's own acceptance already requires it.

## Another review pass required?

No — for q05 itself. Recommend the orchestrator simply re-run
`mvn -B -ntp -f infra-plane/pom.xml clean verify` once q09 completes (or as part
of q09's review) to close the module-wide verification loop.
