# st-36 review — Controllers, commands, loaders, misc unit tests

- Step: st-36 (stage: tests)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `sections/step-decomposition.md` `### Step st-36`; gap table
  `research/surface-drift-audit.md` §4.2 (lines 128-137).
- Diff: 13 new test files under `infra-plane/src/test/java/...` —
  `controllers/{Base,Configs,Services,Tokens,ServiceReports}ControllerTest.java`,
  `commands/entities/{list/purge/reload}/*Test.java` (3 files) +
  `EntitiesCommandsRegistrationTest.java`, `loaders/L2DataLoadControllerTest.java`,
  `modules/EndPointModuleTest.java`,
  `models/{ModelValidationTest,InfraPlaneVersionTest}.java`. Test-only;
  no production edits attributable to this step.
- Production sources cross-checked: `controllers/{Base,Configs,Services,
  Tokens,ServiceReports}_Controller.java`, `commands/entities/**` (16 files,
  15 concrete commands + abstract base), `loaders/L2DataLoadController.java`,
  `modules/EndPointModule.java`, `tools/AuthHashSupport.java`,
  `models/token/Token_Model.java`, `models/service/Service_Model.java`,
  `repositories/RepositoryTestFakes.java` (state helpers).
- Reviewer-ran verification (own evidence):
  `mvn -B -ntp -o -f ./infra-plane/pom.xml test -Dtest='<all 13 st-36 classes>'`
  → **Tests run: 83, Failures: 0, Errors: 0 — BUILD SUCCESS** (matches the
  implementer's 83/83 claim exactly).

## Findings

No blocking findings.

### Gap-table coverage (acceptance criterion 1) — verified

- Controllers: all 5 gap-table controllers have dedicated tests.
  Endpoint counts match production: Configs 7, Services 6, Tokens 7
  (incl. approve), ServiceReports 8 (incl. replaceOwnedContentById),
  Base 1 (status).
- Commands: all 15 `commands/entities/{list,purge,reload}` concrete
  commands exercised — 4 per-type + 1 composite per family, verified
  against the 16 production files (5 list incl. abstract base, 5 purge,
  5 reload). `L1CommandSetter` entities surface pinned by
  `EntitiesCommandsRegistrationTest` (all 15 `$ ls-*`/`$ rl-*`/`$ pg-*`
  trigger→class bindings asserted via `TerminalModule.fetchCommand`).
- Misc: `L2DataLoadController` (all 4 `LxDataLoadControllerInt` entry
  points), `EndPointModule`, `InfraPlaneVersion`, and every
  `models/*` validate()-bearing POJO (Config, Service, ServiceReport,
  Token, AllowedEndPoints, Collection, DataBase, Report,
  Permissions_Model enum) covered. `models/universal/*` DTOs are
  request/response shapes exercised by the st-22/st-23 suites
  (`UniversalScanCursorTest`, controller/service tests) — reasonable
  reading of the gap row; see non-blocking note 3.

### Controller tests — meaningful (criterion 2)

- Capturing-subclass approach is sound: services have a single-arg
  constructor taking the repository (`super(null)` is safe because every
  public method is overridden); no mockito in module, consistent with
  repo convention.
- Every endpoint pins: (a) `Auth-Clear-Key` null/empty → ERROR
  `ProcessingResult` BEFORE the service runs (`lastMakerId` stays null);
  (b) service receives the SHA-256 hash, never the clear key
  (`expectedAuthHash` computed via the real `AuthHashSupport`);
  (c) maker-id / id / body pass through (`assertSame` on bodies).
  Verified against production: the hash gate at e.g.
  `ServiceReports_Controller.java:41-45,127-134` and
  `Tokens_Controller.java:109-121` matches the asserted contract.
- Pagination dispatch (st-23) pinned correctly: no params or blank
  cursor + null limit → legacy `fetchOwnedList`; limit or non-blank
  cursor → `fetchOwnedListPage` with limit/cursor forwarded. Matches
  production predicate `limit == null && (cursor == null ||
  cursor.isBlank())` exactly, including the blank-cursor BC leg.
- st-19 raw-id contract pinned: `approveAccessToEndPoint` asserts the
  `Id` header value reaches the service UNHASHED (`lastTokenId ==
  TOKEN_ID`) plus the null/empty id ERROR guard — verified against
  `Tokens_Controller.java:113-121`.
- st-22 endpoint constant pinned: `EndPointModuleTest` asserts
  `UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT == "/count-by-time-range"`
  and `UNIVERSAL_ROOT_ENDPOINT == "/universal"` — verified verbatim in
  `EndPointModule.java:65,75`.

### Command tests — real engine used correctly (criterion 3)

- `PurgeSavedEntitiesCommandsTest`/`ReloadSavedEntitiesCommandsTest`
  assemble the REAL `ExecutionModule` via
  `ModuleManager.setExecutionModule` + `getExecutionManager()`; engine
  modules are enumerated and shut down/removed in `shutdownEngineQuietly`
  (WorkerPoolInt.shutdown(1500L) then removeModule for all 14 engine
  module keys) — no leaked threads across tests.
- Reload happy paths are high-fidelity: fake `*RepositoryInt` modules +
  `FakeSpringApplicationRunner` + published `MongoDBModuleState` +
  `SpringRuntimeModule.launchInitial`, then `assertSame(repoInstance,
  Saved*.get(id))` proves the stale cached instance is REPLACED by the
  repository-fetched one through the real executor. Error path
  (preconditions absent) asserts stores stay intact.
- Recorded observation verified accurate: the executor "engine
  unavailable" branch is genuinely unreachable through the command
  surface (lazy assembly + non-null store adapters); the test pins the
  lazy-assembly contract instead of faking an unreachable error — honest
  coverage, correctly logged in STATUS.

### Recorded observations (criterion 6) — all accurate

- Lazy engine assembly: confirmed by test behavior and
  `ModuleManager.getExecutionManager()` semantics; also corroborated by
  the st-25 note.
- EndPointModule shared path constants: the test comment documents that
  `/exist-by-id`, `/place`, etc. are intentionally reused across entity
  roots — uniqueness is asserted per-root, not globally. Correct.
- Token_Model ctor quirk: `Token_Model.java:67-68` returns
  `ProcessingResult.error(WARNING, ..., true)` on null
  `allowedServicesMap` — WARNING with data=true is real; the test pins
  it exactly.

### Env/module isolation (criterion 5)

- Every ModuleManager-touching suite does `resetForTests()` in
  setUp+tearDown; Saved* stores cleared via `resetPerformanceConfig()` +
  `deleteAll()`; `MongoDBModule` state captured/restored via
  `RepositoryTestFakes.capture/restoreMongoDBModuleState` (immutable
  snapshot publish — correct per st-04 semantics).
- `L2DataLoadControllerTest` uses `EnvironmentModule.of(map)` injection —
  no process-env leakage; `InfraPlanePerformanceModule` registration is
  cleaned by `resetForTests()`.
- Controller tests touch no shared state (pure capturing doubles +
  `AuthHashSupport` pure hash).

### Style (criterion 7)

- Matches repo test conventions: package-matched, `// java // mvn //
  core // own` import-section comments, JUnit 5, no mockito, section
  banners (SETUP & TEARDOWN / TESTS / HELPERS), descriptive assertion
  messages. English in comments is clean.

## Non-blocking observations

1. `BaseControllerTest.statusIsStableAcrossCalls` assertion
   (`first.contains(second) || second.contains(first) || first.equals(second)`)
   is nearly tautological — it can only fail on nulls, which the
   preceding `assertNotNull` already covers. Harmless; a same-content
   assertion would be tighter.
2. `PurgeSavedEntitiesCommandsTest.setUp` calls
   `ModuleManager.resetForTests()` BEFORE `shutdownEngineQuietly()`;
   teardown orders it correctly (shutdown → clear → reset), so cleanup
   relies on tearDown having run. A foreign test class leaking an engine
   into the same fork would not be cleaned by setUp. Tests pass and the
   wave-gate is green — noted only.
3. `models/universal/*` DTOs have no dedicated validate()/POJO test in
   `ModelValidationTest`; they are exercised indirectly through the
   st-22/st-23 request/response paths. The gap-table row is arguably
   satisfied by that coverage; if the planner reads "all models/*" as
   including universal DTOs, a follow-up micro-step could add accessor
   round-trips. Not blocking — acceptance criterion met.
4. Controller tests invoke handler methods directly — they do not
   verify the `@GetMapping`/`@PostMapping` annotation→constant binding.
   That binding is partially covered by `EndPointModuleTest` constant
   pins and st-19's reflective `@RequestParam` checks; a wrong literal
   path inside an annotation would not be caught. Acceptable for this
   step's scope (no MockMvc infrastructure exists in the module).

## Verification evidence produced by this reviewer

- `mvn -B -ntp -o -f ./infra-plane/pom.xml test -Dtest='BaseControllerTest,
  ConfigsControllerTest,ServicesControllerTest,TokensControllerTest,
  ServiceReportsControllerTest,SavedEntitiesListCommandsTest,
  PurgeSavedEntitiesCommandsTest,ReloadSavedEntitiesCommandsTest,
  EntitiesCommandsRegistrationTest,L2DataLoadControllerTest,
  EndPointModuleTest,ModelValidationTest,InfraPlaneVersionTest'`
  → 83/83 PASS, BUILD SUCCESS (offline mode, surefire).
- Wave-gate `mvn clean verify` green per orchestrator report; the
  focused run above independently reproduces the new-suite result.

## Disposition

APPROVED. No re-review required. Non-blocking observations 1-4 may be
folded into st-26 docs/notes or a future polish step at planner
discretion.
