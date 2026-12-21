# Review — tests-runtime-hardening (round 1)

- Step: `tests-runtime-hardening` (stage: tests)
- Initiative: `runtime-resilience`
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

Plan inputs: `plan/runtime-resilience/PLAN.md` §11 step
tests-runtime-hardening (acceptance bullets), `STATUS.md` deviation log
(incl. tests-runtime-hardening and tests-commands env-refresh notes).

Files inspected (all under
`infra-plane/src/test/java/io/github/dp3510/infra_plane/`):

- NEW `repositories/RepositoryTestFakes.java` (254 lines)
- NEW `repositories/LazyCollectionResolutionTest.java` (358 lines, 13 @Test)
- NEW `repositories/PerformanceConfigResetTest.java` (191 lines, 2 @Test)
- NEW `setters/MongoDBSetterTest.java` (353 lines, 15 @Test)
- NEW `tools/ServicePermissionResolutionTest.java` (230 lines, 5 @Test)
- NEW `execution/SavedEntitiesReloadGuardTest.java` (319 lines, 7 @Test)
- MODIFIED `execution/ExecutionTestFakes.java` (+FakeDataLoadController,
  +FakeSpringApplicationRunner)
- MODIFIED `execution/SavedEntitiesExecutorEngineTest.java` (guard
  preconditions + statics restore + perf-config cleanup)

Production code cross-checked (read-only):
`repositories/implementations/Configs_RepositoryImpl.java` (`collection()`
helper, "MongoDB configurations are not loaded." guard),
`setters/MongoDBSetter.java` (`MongoCollectionFactory` null-client
probes, "Mongo client is not available."),
`execution/SavedEntitiesExecutor.java` (reload guard order:
store-null → executionManager → spring-running → effective-mongo →
registration), `modules/SpringRuntimeModule.java` (3-arg ctor,
`launchInitial`→`launch` does NOT refresh controllers or reseed —
verified at lines 149-170, 387-415; `get()` reads
`ADDITIONAL_MODULE_KEY`), core `ModuleManager.getExecutionManager()`
(lazy-init only when no module registered — recording fake preempts it),
core `ModuleManagerModule.resetForTests()` (reseeds fresh
`SecretManagerModule` + system `LxEnvironmentInt` — confirms the
env-refresh deviation note and per-test secret isolation).

Commands run by reviewer:

```
cd /home/main/Projects/Repositories/own/apps/infra-plane && \
mvn -B -ntp -f ./infra-plane/pom.xml test \
  -Dtest='LazyCollectionResolutionTest,PerformanceConfigResetTest,MongoDBSetterTest,ServicePermissionResolutionTest,SavedEntitiesReloadGuardTest,SavedEntitiesExecutorEngineTest'
```

Result (reviewer-produced): **Tests run: 50, Failures: 0, Errors: 0,
Skipped: 0 — BUILD SUCCESS** (5.2 s). Matches the implementer's claimed
50-test domain scope exactly (13+2+15+5+7+8).

## Verification against acceptance criteria

1. **Coverage matches plan** — PASS.
   - Lazy resolution: unloaded-statics error-not-throw ×4 repos (all ops
     on Configs, read ops on the other three), null-client propagation
     ×4 via the real `MongoCollectionFactory(null)`, null-factory NPE→
     EXCEPTION-result, scripted factory failure propagation, per-call
     self-heal ×4 (mutate `MongoDBModule.*_COLLECTION_NAME` /
     `INFRASTRUCTURE_DATA_BASE_NAME` between calls, assert recorded
     `(db.collection)` pairs — the headline property, incl. the
     Tokens non-static proof), success-path document mapping and the
     `place()` write path.
   - Setter degradation matrix: not-loaded, `MONGO_DB_USE=false` with
     `WERE_LOADED=true` (the EnvLoader early-true case), `USE=null`,
     host/port missing, auth-enabled secrets missing (empty store AND
     absent `LxSecretStoreInt` module), SSL trust-store file missing,
     `TRUST_STORE_PWD` missing; positive paths (auth secrets present,
     auth disabled, SSL context builds via self-generated PKCS12) and
     factory probes on null-client/throwing-provider/live-client
     (500 ms server-selection timeout — no hang).
   - Reload guard matrix before workload registration, proven by a
     recording `LxExecutionManagerInt` counter fake: no module /
     never-launched / stopped context / `USE=false`+`WERE_LOADED=true` /
     `WERE_LOADED=false`; null-store validation precedes guards; purge
     bypasses every guard and still reaches registration+run.
   - Perf resets: `Universal_RepositoryImpl` instance holder + all four
     `Saved*` static holders — drop-to-null then re-resolve to the
     newly registered module.
   - Per-call statics permission checks: all 4 services flip
     allowed→SECURITY on collection rename and fail closed on null
     statics (beyond the plan minimum — good).
2. **Real contracts, not trivia** — PASS. Assertions target
   `ProcessingResult` success/failure, `LogStatus.SECURITY`, recorded
   factory `(dataBase, collection)` arguments, engine-call counters,
   and the cached-module identity — all observable contracts. The only
   reflection is `PerformanceConfigResetTest.readPerformanceConfig`
   on the private `performanceConfig` holder, justified because the
   drop-and-reresolve contract has no other observable channel.
3. **Fakes faithful, no Mockito** — PASS. `MongoCollection`/
   `FindIterable` are `java.lang.reflect.Proxy` stand-ins with fluent
   self-return and primitive defaults; `RecordingCollectionFactory`
   subclasses the real non-final factory (ctor accepts null client, as
   the plan anticipated); `ObjectProvider` anonymous impls; real
   `GenericApplicationContext` behind `FakeSpringApplicationRunner`;
   `FakeSavedEntityStore` reused from existing test fixtures.
4. **Statics snapshot/restore hygiene** — PASS. Every test class
   captures/restores all 10 `MongoDBModule` statics via
   `captureMongoDBStatics`/`restoreMongoDBStatics` in
   `@BeforeEach`/`@AfterEach`; `Saved*` caches cleared via the public
   `resetPerformanceConfig()`+`deleteAll()`; `ModuleManager.resetForTests()`
   in teardown; `SpringRuntimeModule` stopped and its additional-module
   entry removed; real `MongoClient`s tracked and closed. No
   cross-test leakage path found.
5. **Engine-test modifications preserve intent** — PASS. Reload tests
   keep their original cache-replacement assertions; `prepareReloadPreconditions()`
   only satisfies the new guard (running module via `launchInitial`,
   which verifiably skips env-refresh/reseed so the injected fakes
   survive even with the always-seeded system environment). Purge tests
   exercise the same engine path; the guard's non-application to purge
   is separately proven in `SavedEntitiesReloadGuardTest`.
6. **Failure branches + edge cases** — PASS per AGENTS.md: rejection
   paths asserted with message-content checks, SECURITY log-status
   checks, counter-based "before registration" proof, null/empty inputs,
   and documented untestable items (mTLS `KEY_STORE_PWD` guard behind
   cert-bearing trust store; `QuickEntitiesAccess` WARNING is log-only).
7. **Compile + run** — PASS, reviewer-run, 50/50 green (evidence above).
8. **No production files touched by this step** — PASS. All new/modified
   files are under `src/test/`; the 22 modified `src/main` files in
   `git status` belong to the earlier implementation steps of this
   initiative (uncommitted `dev` work), outside this step's touches.

## Findings

None blocking.

## Non-blocking observations

- `configsPlaceWritesThroughTheResolvedCollectionAndUpdatesTheCache`
  (LazyCollectionResolutionTest.java:273) is named "...AndUpdatesTheCache"
  but deliberately does NOT assert the cache (documented deferred
  `Saved* update()` no-op sweep item, PLAN §3/§14.7). The in-test NOTE
  explains this; a rename would be marginally clearer but is not
  required.
- `QuickEntitiesAccess`'s distinct module-missing WARNING has no
  direct assertion (no log-capture channel in the repo's test setup);
  implementer notes indirect coverage via SecurityControllerTest. The
  observable behavior (SECURITY denial) IS covered in
  ServicePermissionResolutionTest.
- `ServiceReports_RepositoryImpl.checkExistanceById` missing-document
  INFO-level error oddity is pre-existing (flagged in prior reviews);
  tests correctly supply a found `Document` for the success path.

## Re-review required

No. Step is approved as implemented.
