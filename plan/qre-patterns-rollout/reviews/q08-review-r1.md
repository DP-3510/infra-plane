# Review — q08-unit-tests (round 1)

- Step: q08-unit-tests (stage: tests)
- Review round: r1
- Date: 2026-12-13
- Reviewer: reviewer-subagent
- Verdict: **APPROVED**

## Evidence inspected

Files (all new, all under `infra-plane/src/test/java/io/github/dp3510/infra_plane/`):

- `tools/BatchingSupportTest.java` — 9 tests
- `additional_modules/configs/InfraPlanePerformanceConfigurationsTest.java` — 5 tests
- `additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilderTest.java` — 8 tests
- `tools/saved_entities/SavedEntitiesBoundsTest.java` — 3 tests × 4 Saved* classes
- `TestInfrastructureSmokeTest.java` — pre-existing q07 smoke (2 tests)

Cross-checked against production code:

- `tools/BatchingSupport.java` — `chunkRanges` semantics match every asserted case
  (size 0 → empty success list; `batchSize <= 0` and `size < 0` → error results).
- `additional_modules/configs/InfraPlanePerformanceConfigurations.java` — defaults
  600000/10000/1000, `ARE_SET` flags, uncached `resolve()` reading
  `ModuleManager.getAdditionalModules("infra-plane-performance-config")` per call;
  wrong-type module hits the `catch (Exception)` → defaults path (logs EXCEPTION,
  not WARNING — pre-existing, already noted non-blocking in q03-review-r1).
- `tools/saved_entities/Saved{Tokens,Services,Configs,ServiceReports}.java` — each has
  `private static volatile InfraPlanePerformanceConfigurations performanceConfig`,
  `tryToClear()` evicts when `keepTime >= idleTtlMs` (i.e. `keepTime < ttl → keep`),
  `enforceSizeBound()` evicts strict min-`lastActivity` until `size <= maxSize`,
  `maxSize < 0` early-returns. Public `keySet()`, `lastActivityList()` (live mutable
  map), `deleteAll()` exist on all four.
- Core APIs verified in `/home/main/Projects/Repositories/own/sdks/core/core/src/...`:
  `Environment.of(Map)` is a pure in-memory env (no `System.getenv` fallback),
  `ModuleManager.addAdditionalModule`/`removeAdditionalModule` behave as the tests assume.

Commands run by reviewer (own evidence):

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**,
  `Tests run: 27, Failures: 0, Errors: 0, Skipped: 0` (15.5s total).
  Per-suite: smoke 2, BatchingSupportTest 9, BuilderTest 8, ConfigurationsTest 5,
  SavedEntitiesBoundsTest 3 — matches implementer report exactly.
- `git status --short infra-plane/src/test` → entire `src/test/` is untracked new
  content for this initiative; no production files touched by q08.

## Spec conformance (PLAN.md §q08 acceptance + sections/02 §6, sections/03 §7, sections/04 §4)

| Required coverage | Present |
| --- | --- |
| chunkRanges: size 0, == batchSize, % == 0, < batchSize, batchSize > size | yes (plus remainder + 3 invalid-input cases) |
| Config defaults incl. MAX_SIZE 10000, invalid env → builder failure → defaults fallback, `resolve()` unregistered → WARNING+defaults | yes — defaults asserted for all three knobs + ARE_SET; builder failure cases assert `getSuccess()==false` + null data; resolve-unregistered asserts defaults (WARNING itself not assertable without log capture — acceptable) |
| Saved*: bound evicts oldest-first at 10000 default, `-1` disables, TTL boundary | yes — all three scenarios × all four Saved* classes |
| Deterministic, no private infra (STYLE_GUIDE §9) | yes — explicit timestamps, no sleeps, no Spring/Mongo |

No scope creep: only `src/test/**` files created; no production edits.

## Test quality

- Assertions are meaningful: exact `[start,end)` range pairs, exact sizes, `assertSame`
  for module identity, `ARE_SET` true/false both directions.
- Determinism: `SavedEntitiesBoundsTest` assigns strictly increasing `lastActivity`
  timestamps via the live `lastActivityList()` map, so the eviction candidate is
  deterministic regardless of `HashMap` iteration order. TTL test uses explicit
  `now - 2*ttl`, `now - ttl`, `now`, `now + 60s` — margins are seconds vs a 10 s TTL
  and a 600 s default bound window; no flakiness vector in practice.
- Bound test correctness verified against implementation: the 10001st `add` triggers
  exactly one enforcement pass; the subsequent probe `add` evicts the
  min-assigned-timestamp key; assertions (size == 10000, oldest gone, probe present)
  match `enforceSizeBound` semantics. TTL boundary matches `keepTime < idleTtlMs → keep`
  (exactly-at-TTL is evicted — asserted).

## Reflection / module-injection approach

Acceptable and correctly executed. The four `performanceConfig` holders are
`private static volatile` caches with no other reset path; reflection
`setAccessible` + `field.set(null, null)` is the standard way to unit-test static
caches on the classpath (no JPMS restrictions here). `resetAllSavedEntities()` in
`@BeforeEach`/`@AfterEach` removes the module key, nulls all four holders, and calls
`deleteAll()` + `lastActivityList().clear()` per class — cleanup is complete and
order-independent. `InfraPlanePerformanceConfigurationsTest` removes the module key
before/after each test; `resolve()` is uncached so no stale-state leakage. JUnit5
runs sequentially (no parallel config), so no cross-class interference.

## STYLE_GUIDE §9 conformance

- `<X>Test` naming, matching test packages: yes.
- JUnit assertions/lifecycle/`throws` used per §9.3; `ProcessingResult<T>` rule not applied to tests: correct.
- Ordered import-section comments (`// java`, `// mvn`, `// core`, `// sdk`, `// own`) present in all four files.
- No secrets, no env-specific paths, dummy model instances only.

## Findings

Blocking: none.

Non-blocking observations:

1. `SavedEntitiesBoundsTest.sizeBoundEvictsOldestFirstAtDefaultMaxSize` performs
   10001 `add` calls × 4 classes, each `add` running a full TTL scan — O(n²)-ish but
   the whole suite finished inside the 15.5 s verify run; no action needed.
2. TTL-boundary test relies on wall-clock `System.currentTimeMillis()` with ~seconds
   of margin; a >10 s stall or backward clock step mid-test could theoretically flake.
   Acceptable for a unit test; noted for completeness.
3. `resolve()` wrong-type module path logs EXCEPTION rather than WARNING (production
   code, not test scope) — already recorded as non-blocking in q03-review-r1.
4. The unregistered-`resolve()` test asserts defaults but cannot assert the WARNING
   log itself; spec acceptance is met via the defaults assertion.

## Recommendation

No further review pass required. Step q08 is approved; all PLAN.md §11 verification
already green (`clean verify`, 27 tests). Remaining initiative work: publication
step (commit split per PLAN §12, `.gitignore` precondition first, target branch `dev`,
no push without explicit user request).
