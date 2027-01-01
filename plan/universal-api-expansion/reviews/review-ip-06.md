# Review — ip-06 (RepositoryTestFakes extension)

- Step: ip-06 — Extend RepositoryTestFakes for scan testing
- Stage: tests
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/RepositoryTestFakes.java`
  (full file, 661 lines) and its complete `git diff` vs HEAD (+433/−24 region).
- Old version via `git show HEAD:...RepositoryTestFakes.java` for byte-level
  behavioral comparison of `first()`/`into()`/`iterator()`/fluent paths.
- Consumers: `grep` for `RepositoryTestFakes|RecordingCollectionFactory|
  proxyCollection|setFindResult` across the repo — consumers are
  `LazyCollectionResolutionTest`, `PerformanceConfigResetTest`,
  `ServicePermissionResolutionTest`, `MongoDBSetterTest`,
  `SavedEntitiesReloadGuardTest`, `SavedEntitiesExecutorEngineTest`.
- Production call shapes: `grep` for `.first()/.into()/.iterator()/.cursor()`
  under `src/main` — repositories use only `first()` and `into()`; the
  in-flight ip-03 scan core (`Universal_RepositoryImpl.java:528-539`) uses
  `find(filter).sort().limit().projection().into(new ArrayList<>())` plus
  `collection.createIndex(...)` at line 596 — every one of those calls is
  handled by the extended fakes.
- Reviewer-run verification (own evidence):
  `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp
  -f infra-plane/pom.xml test` → **BUILD SUCCESS, Tests run: 227, Failures: 0,
  Errors: 0, Skipped: 0** (matches the implementer's 227-test claim; the
  EXCEPTION stack traces in the log are expected output of
  `InfraPlaneBuildModulesCommandTest` failure-path tests, not failures).

## Acceptance criteria check

1. **`into(target)` populates target with scripted docs** — VERIFIED.
   `proxyFindIterable` handler (lines 149-156) adds `state.findResults` to the
   caller's `Collection` and returns `args[0]` (correct: driver
   `MongoIterable.into(A)` returns `A`). With only legacy `setFindResult` set,
   `findResults` is empty → `addAll` is a no-op → target stays empty and the
   same object is returned — byte-identical to old behavior.
2. **`createIndex` recorded** — VERIFIED. `recordIndexSpecs` (268-286) captures
   the `Bson` keys and `IndexOptions` per `(dataBase, collection)` into
   `RecordedIndexSpec`; `createIndexes` iterates `IndexModel` lists
   (288-316). Recording happens BEFORE a scripted failure throws (81-101), so
   ip-07 can count retry attempts.
3. **Fluent calls self-return** — VERIFIED. Unchanged idiom
   `method.getReturnType().isInstance(proxy)` (173-174) plus
   `defaultValue` for primitives; `filter/sort/limit/projection/into/first/
   iterator/cursor` all recorded via `recordCall` before dispatch.
4. **Existing fake consumers still green** — VERIFIED by the 227-test run.
   `proxyCollection(Document)` public signature preserved; all pre-existing
   entry points (`setFindResult`, `setScriptedResult`, `getCalls`,
   `captureMongoDBStatics`/`restoreMongoDBStatics`) unchanged in contract.
   `first()` falls back to `findResult` when `findResults` is empty
   (`firstDocument`, 393-399) — identical to old `return findResult`.
5. **ip-07 readiness** — VERIFIED. `setFindResults(List)` (582-588)
   defensively copies and takes precedence over `findResult`;
   `setIndexCreationFailure` (593-597) scripts a `RuntimeException` thrown
   after recording; `setCreatedIndexName` (599-603); `clearRecordings` (608-612)
   clears only find/index recordings. `RecordedFindCall.getArgumentJson()`
   (450-456) serializes `Bson` args (filter/sort/projection) to extended JSON
   via `toBsonDocument(...).toJson()`; non-Bson args (e.g. `limit` Integer)
   remain available via `getArgument()`. New `proxyMongoCursor` (191-245)
   implements `hasNext/next/tryNext/available` over an immutable snapshot with
   `AtomicInteger` position — correct for `iterator()`/`cursor()` return-type
   dispatch (164-169).
6. **Concurrency-readiness claims** — VERIFIED in code. `calls`, `findCalls`,
   `indexSpecs` are `Collections.synchronizedList` (514-516); getters return
   defensive `new ArrayList<>(...)` copies (555-565); `setFindResults` copies
   input so per-state lists are never mutated in place (585-587);
   `documentsSnapshot()`/`firstDocument()` only read. Plain (non-volatile)
   fields `findResult`/`findResults`/`scriptedResult`/`indexCreationFailure`
   follow the standard set-before-use test pattern — acceptable for the
   ip-07 racing-first-scan test which scripts state before spawning threads.

## Findings

No blocking findings.

## Non-blocking observations

- `iterator()`/`cursor()` now fall back to the single `findResult` via
  `documentsSnapshot()` (401-411), whereas the old `iterator()` always
  returned an empty iterator. This is a deliberate, documented semantic
  extension; no production code or existing test consumes `iterator()` on the
  fake (verified by grep — repos use only `first()`/`into()`), and the 227-test
  suite is green. `into()` intentionally does NOT fall back to `findResult`,
  preserving the old always-empty `into()` behavior for legacy consumers —
  a slight asymmetry, but it is the conservative choice.
- `RecordedFindCall` records `collectionName` but not `dataBaseName` (only
  `RecordedIndexSpec` carries both). ip-07 tests are per-(db,collection) anyway;
  if a future test needs db attribution on find calls, that is a one-line
  extension — not a defect for this step.
- `getFindCalls()`/`getIndexSpecs()` copy the synchronized lists without
  synchronizing on them during the copy; a concurrent add mid-copy could in
  theory race. Test-scale usage makes this theoretical only.
- `git status` shows concurrent in-flight ip-03 changes to
  `Universal_RepositoryImpl.java`/`Universal_RepositoryInt.java` (src/main) —
  outside this step's scope; the suite compiled and passed with them present,
  so no interference was observed.

## Recommendation

Approve ip-06. ip-07 can proceed against these fakes: script pages via
`setFindResults`, assert query shape via `getFindCalls()`/`getArgumentJson()`,
assert index specs via `getIndexSpecs()`, and exercise failure-retry via
`setIndexCreationFailure` + `clearRecordings`.
