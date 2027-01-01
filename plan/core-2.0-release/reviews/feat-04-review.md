# feat-04 review — r1

- Step: feat-04 — CORE logging audit + interceptor eval + `resetForTests` adoption
- Stage: N2 features (sequential)
- Review round: r1
- Date: 2026-12-18
- Reviewer: independent subagent

## Verdict: APPROVED

## Evidence inspected (all produced by this reviewer unless noted)

1. **Zero `src/main` changes** — `find infra-plane/src/main -newermt '2026-12-18 08:24'` (feat-03 review timestamp) → **0 files**. The only post-feat-03 mtimes are exactly the 5 test files at 08:26–08:27. `grep -rn "LogStatus.CORE\|resetForTests" infra-plane/src/main` → zero usages; the single `resetForTests` hit is a comment in `execution/SavedEntitiesExecutor.java:169` (feat-02b artifact, mtime 08:11). LogStatus histogram re-grepped: ERROR 155, EXCEPTION 129, INFO 88, WARNING 51, SECURITY 49, MESSAGE 4, CORE 0.
2. **`LogStatus.CORE` confined to L0** — grep over `sdks/core/core/src/main/java`: all 8 usages are L0 lifecycle (`CoreStarterModule.java:146,166,282,283`, `CoreBootstrapModule.java:43`, `ShutdownControllerModule.java:212`, `RegistryManagerModule.java:202`, `RuntimeDegradedModeModule.java:74`, `ModuleManager.java:341`). infra-plane's only lifecycle-shaped logs are L2 `MESSAGE` banners already adjudicated by approved rb-16b. Zero-adoption decision is consistent with core's own scoping; "module registration summary" events already emit INFO via `emitModuleEvent`.
3. **`LxLogInterceptorInt` contract** — read `sdks/core/.../interfaces/logging/LxLogInterceptorInt.java` in full: observes/enriches/suppresses existing `LogEvent`s; javadoc explicitly forbids generating new events (lines 33–39, "must never generate new log events themselves"). `LxLogAuditVisitorInt`/`LxLogAuditTargetResolverInt` verified as file-scan contracts over parsed `LogEntry` records (`$ log-audit` path), not HTTP access logging. `grep registerLogInterceptor` → only `LogOutputModule.java:216,222` definitions; zero production callers in core or infra-plane. `grep -rni "access.log" infra-plane/src` → 0 hits. Deferral is correct: an interceptor cannot create the per-request event source that doesn't exist, and authz denials already emit `LogStatus.SECURITY` through the same pipeline.
4. **`resetForTests` semantics** — `ModuleManager.java:153` → `ModuleManagerModule.resetForTests()` (:738): clears MODULE_STORE + builder/module-factory registries, re-seeds post-construction defaults, resets `APP_VERSION`/`OUT_OF_MEMORY_DETECTED`. Verified it also covers the test-relevant facade state: `setCustomHttpClient`/`setDefaultHttpClient`/`setTrustEveryOneHttpClient` mutate fields on the seeded `HttpClientModules` instance (`ModuleManagerModule.java:937-948`) and `setObjectMapper` goes through `storeModule` — all wiped by the store clear + re-seed, so `AdditionalSecrets_LoaderTest`'s stub-client state cannot leak.
5. **5 test files read in full** — `execution/SavedEntitiesExecutorEngineTest`, `execution/SavedEntityStoreAdaptersTest`, `loaders/env/AdditionalVaultSecrets_EnvLoaderTest`, `loaders/env/MongoDBSecrets_EnvLoaderTest`, `loaders/remote/AdditionalSecrets_LoaderTest`. Adoption is correct: `tearDown` calls `shutdownEngineQuietly()` BEFORE `resetForTests()` in the engine test (reset clears module entries but does not stop worker threads — ordering verified necessary and correct); loader tests pair `resetMongoDBModule()` (static `MongoDBModule` fields, untouched by reset) with `resetForTests()` in both `@BeforeEach` and `@AfterEach`. Non-adoptions justified: `InfraPlanePerformanceModuleTest`/`SavedEntitiesBoundsTest` do targeted single-module remove/add mid-test (reset would be broader than needed, not wrong); `MongoDBModule_EnvLoaderTest` never touches `ModuleManager`. No test depends on `@BeforeEach` registrations surviving `tearDown` — every class re-registers what it needs in `setUp`.
6. **Own build evidence** — `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, Tests run: 109, Failures: 0, Errors: 0, Skipped: 0; jacoco 83 classes; spring-boot repackage OK. Independently reproduced (matches implementer's evidence).

## Findings

None blocking.

## Non-blocking observations

1. **Count nit**: the implementer agent note and STATUS table say "resetForTests() adopted in **4** test classes" — the actual footprint is **5** test files (all five listed above). Cosmetic STATUS inaccuracy only; corrected in the step-table row during this review.
2. **Spec wording vs outcome**: the feat-04 bullet says "Adopt `LogStatus.CORE` for service milestone events" (imperative), and the acceptance "CORE-status usages compile and appear in core-events.log" is vacuously satisfied with zero usages. The documented zero-adoption is defensible — it follows rb-16b's approved MESSAGE ruling for L2 banners and core's L0-only CORE scoping — but the orchestrator may wish to surface this deviation to the user at publication since it narrows the spec's literal ask.

## Follow-up

No further review pass required. feat-04 is DONE.
