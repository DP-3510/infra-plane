# st-05 review — Positive-existence namespace cache in `MongoCollectionFactory` (P1)

- Step: st-05 (implementation)
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` of `setters/MongoDBSetter.java` — namespace cache block (lines ~243-287 fields, `performanceConfig()` lazy resolve, `resetPerformanceConfig()`), `collectionExistenceCheck` hit/record path (306-329), `recordKnownNamespace`/`evictOldestNamespaceLocked` (338-379), `createCollection` refresh (446). Also contains st-03/st-04 `MongoDBModule.state()` snapshot migration — reviewed only the st-05 cache portions per assignment.
- `git diff` of `commands/modules/InfraPlaneBuildModulesCommand.java` — `invalidatePerformanceCaches` now resets `Universal_RepositoryImpl` and `MongoCollectionFactory` as independent best-effort blocks; the repository WARNING no longer early-returns past the factory reset (lines ~94-121).
- `git diff` of `setters/MongoDBSetterTest.java` (+6 cache tests + CountingCatalog Proxy fake; rest is st-03/st-04 state-helper migration).
- `git diff` of `commands/modules/InfraPlaneBuildModulesCommandTest.java` (+1 factory-reset wiring test; 2 pre-existing tests updated to `performanceModule(maxSize)` helper with `sweepIntervalMs=0` — legitimate st-06 seam fix, matches the st-06 review precedent).
- `modules/InfraPlanePerformanceModule.java:70-178, 367` — public extended ctor accepts arbitrary knob values; `resolve()` never returns null (falls back to `new InfraPlanePerformanceModule()` defaults, warning logged).
- `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:53-54, 109-115` — env parse + range validation: TTL `<= 0` rejected; maxSize `< -1 || == 0` rejected → all-defaults fallback. So env can only produce `>= 1` or `-1`.
- Spec: `sections/step-decomposition.md` `### Step st-05`; design `sections/remediation-design.md` P1 (~line 547); evidence `research/performance-audit.md` F1/§2.1.
- Wave-gate `mvn clean verify` reported GREEN by orchestrator; implementer reported javac clean + JUnit launcher 25/25 + 13/13 PASS. Reviewer did not re-run builds per assignment.

## Acceptance criteria check

- **Second `getCollection` skips catalog scans** — satisfied. `collectionExistenceCheck` returns `true` on unexpired `knownNamespaces.get(key)` before any `listDatabaseNames`/`listCollectionNames` call; `cachedNamespaceSkipsTheCatalogScansOnRepeatChecks` proves 1 scan across 4 checks via the counting fake.
- **Negative results never cached** — satisfied. `recordKnownNamespace` is invoked only after both catalog lists confirm existence; both `return false` paths record nothing. `missingNamespaceIsNeverCached` proves 3 scans for 3 misses.
- **TTL/size bounds + eviction** — satisfied. Expiry = `now + COLLECTION_CACHE_TTL_MS`, hit requires `expiry > now` (strict — TTL=0 test seam works). `maxSize > 0` evicts oldest via `knownNamespaceOrder` deque when `size() >= maxSize` and key absent; `-1` skips eviction entirely; `sizeBoundEvictsTheOldestNamespace` deterministically proves oldest-first eviction.
- **`createCollection` invalidation/refresh** — satisfied. `recordKnownNamespace` runs only on the success path after `createIndexes`; `createCollectionRefreshesTheNamespaceEntry` proves a refreshed entry survives where the TTL-expired one would have re-scanned.
- **Reload-reset wiring** — satisfied. `resetPerformanceConfig()` nulls the volatile module ref AND clears map+deque under `NAMESPACE_CACHE_LOCK`; wired via `springRuntime.getBean(MongoCollectionFactory.class)` as an independent best-effort block. `resetPerformanceConfigDropsTheNamespaceCache` + `buildModulesCommandResetsTheMongoCollectionFactoryNamespaceCache` cover both levels, including the absent-repository-bean path.
- **Concurrency** — hits are lock-free `ConcurrentHashMap.get`; all map/deque mutation is confined to `NAMESPACE_CACHE_LOCK`, keeping the 1:1 mirror exact. `resetPerformanceConfig` ordering is safe under all interleavings (clear-under-lock either removes a just-recorded entry or a post-clear record uses the freshly resolved module). `performanceConfig()` lazy-resolve matches the `SavedServices` pattern; `resolve()` can never return null.

## Non-blocking observations

1. `recordKnownNamespace` treats `maxSize == 0` as "don't record" (`MongoDBSetter.java:347`), and its comment claims "0 disables the cache entirely" — but the hit path never consults the knob, so a programmatically built module with `maxSize=0` would stop recording yet still serve existing entries. Unreachable via env (builder rejects 0 → defaults) and self-consistent in practice since `resetPerformanceConfig` clears on every rebuild; consider fixing the comment or removing the dead branch in a later cleanup.
2. `now + collectionCacheTtlMs` can overflow to a negative expiry for absurd TTL values reachable only via direct ctor (env accepts any positive long). Effect is safe degradation — entries never hit, every check re-scans. Nit only.
3. Namespace key `dataBaseName + "." + collectionName` relies on database names containing no `.` (MongoDB forbids `.` in db names, so the first-dot split is unambiguous even though collection names may contain dots). Sound as implemented; worth a one-line comment someday.
4. Expired entries occupy size slots until evicted — bounded by `maxSize`, so the residency claim `O(COLLECTION_CACHE_MAX_SIZE)` holds; documented in the field comment.

## Findings

None blocking.

## Recommendation

Approve. No further review pass required for st-05.
