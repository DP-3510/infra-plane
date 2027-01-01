# st-35 review — CRUD services + entity repositories tests

- Step: st-35 (stage: tests), review round 1, 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

Files (all NEW, test-only; no production edits in the step's diff):

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/ConfigsServiceCrudTest.java` (16 tests)
- `.../services/ServicesServiceCrudTest.java` (14)
- `.../services/TokensServiceCrudTest.java` (19)
- `.../services/ServiceReportsServiceCrudTest.java` (16)
- `.../services/BaseServiceTest.java` (1)
- `.../repositories/{Configs,Services,Tokens,ServiceReports}RepositoryReadPathsTest.java` (8/8/8/7)

Total @Test count: 97 — matches the implementer claim exactly.

Production code cross-checked:

- `services/Configs_Service.java` (8 public methods), `Services_Service.java` (5),
  `Tokens_Service.java` (6), `ServiceReports_Service.java` (8), `Base_Service.java` (1 static `status()`).
- `security/SecurityController.java:50-111` — `MANAGEMENT_WRITERS_ENV_KEY`,
  `hasPermittionForManagementWrite`, `isServiceInManagementWriters`, D2
  `hasPermittionForServiceSelfModify` (env read per call via
  `ModuleManager.getEnvironment()`).
- `repositories/implementations/*_RepositoryImpl.java` — quirk sites verified:
  `ServiceReports_RepositoryImpl.java:58-59` (absent id →
  `error(INFO,...,false)`), `Services_RepositoryImpl.java:77` and
  `Tokens_RepositoryImpl.java:81` (`fetchById` guards only `id == null`;
  `Configs_RepositoryImpl.java:77` guards both).
- `core/.../EnvironmentModule.java:55` — `of(Map)` exists;
  `core/.../ModuleManager.java:166` — `resetForTests()` clears the module
  registry incl. environment.

Commands run by reviewer:

- `mvn -o surefire:test -Dtest='<all 9 classes>'` → **Tests run: 97,
  Failures: 0, Errors: 0** (BUILD SUCCESS). Reviewer-produced evidence.

## Findings

None blocking. Acceptance criteria verified:

1. **Real code, designed fakes** — services are constructed over the real
   `*_RepositoryImpl` classes backed by `WriteTestFakes.InMemoryCollection`
   (a `MongoCollection` proxy recording writes) + `RepositoryTestFakes.
   RecordingCollectionFactory`; authorization runs the real
   `SecurityController`/`QuickEntitiesAccess`/`Saved*` cache chain. Denials
   assert zero repository calls via `factory.getCalls().isEmpty()` — not
   tautologies.
2. **st-17 allowlist interplay correct** — every CRUD suite sets
   `INFRA_PLANE_MANAGEMENT_WRITERS=CALLER_ID` via
   `ModuleManager.setEnvironment(EnvironmentModule.of(...))` AFTER
   `ModuleManager.resetForTests()` in `@BeforeEach`, and resets again in
   `@AfterEach` (+ `restoreMongoDBModuleState`, `Saved*.deleteAll`).
   Deny legs cover both unlisted-but-fully-granted (`OTHER_ID`) and
   wrong-hash callers; allow legs cover the listed `CALLER_ID`. No env leak
   path: env is re-set per test and cleared per teardown.
3. **Cross-step pins present** — st-18: `ServicesServiceCrudTest.fetchByIdReturnsTheStoredService`
   asserts `authHashKey == null` on the sanitized copy (production
   `Services_Service.java:61-62` confirmed). st-19: approve path uses the raw
   token id verbatim; repo test named `...UnderTheRawId`. st-23: pagination
   BC preserved — `fetchOwnedListPage` covered by the st-23 sibling suites
   (`ConfigsServiceOwnedListPageTest`, `ServiceReportsServiceOwnedListPageTest`),
   unpaginated `fetchOwnedList` covered here and in
   `ServiceReportsServiceOwnedListTest`.
4. **Landed quirks pinned, verified against production** —
   (a) ServiceReports `checkExistanceById` absent → failed result w/ `false`
   data: asserted in both the service test (`assertFalse(getSuccess())` +
   `FALSE` data) and repo test; production line confirmed.
   (b) Services/Tokens `fetchById("")` → WARNING not ERROR: pinned in both
   repo tests; production guards confirmed (`id == null` only).
   (c) `place()` write-then-cache ownership interaction documented in
   `seedOwnedReport` and exercised correctly.
5. **Repo read-path coverage** — per entity: `checkExistanceById`
   present/absent/arg-reject, `fetchById` mapping/missing/arg-reject,
   factory-failure propagation, plus configs place-validation pre-write
   rejection. Write honesty/ordering/batch seam correctly left to the
   existing `EntityRepository*`/`LazyCollectionResolutionTest` suites
   (referenced in file headers).
6. **Method coverage complete** — every public service method has deny+happy
   coverage either in the new CRUD files or in the named sibling suites
   (`fetchOwnedListPage`, `fetchOwnedList`, `replaceContentOfOwnedById`
   happy/failure legs). Service-layer EXCEPTION catch branches noted as
   unreachable through real repositories — honest, not artificially forced.
7. **Style** — DP-3510 conventions followed: section comment banners,
   `ProcessingResult`/`LogStatus` assertions, `this.` field access,
   try-free test bodies, English comments.

## Non-blocking observations

- The three landed quirks are recorded in the STATUS **implementation log**
  (line ~284) but not appended to the literal `## Deviation log` section —
  same pattern as st-24 (flagged there as non-blocking); planner should
  disposition all pinned quirks together at docs time.
- `ConfigsServiceCrudTest.java:225` uses `assertTrue(store.size() == 0)`
  where sibling files use `assertEquals(0, store.size())` — cosmetic only.
- STATUS note says "first pass had 3 failures ... all fixed as test
  corrections" — consistent with the pinned-quirk assertions now present.

## Re-review required?

No — APPROVED as-is.
