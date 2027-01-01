# core @646502d → 6ad3f52 API/behavior delta for infra-plane (researcher 6c0994df)

## Verdict: NO compile-breaking signature changes. infra-plane compiles clean and all 110 tests pass against core@6ad3f52 (verified: mvn clean verify BUILD SUCCESS 2026-12-18).

## Verified-unchanged surfaces (all infra-plane call sites checked)
- LxModuleSecInt (7 methods — InfraPlanePerformanceModule matches), LxSecretStoreInt, LxEnvironmentInt, LxDataLoadControllerInt, LxAppStarterInt, LxCommandInt/LxNonInteractiveCommandInt, LxProgress*, execution SPI (LxTaskInt/LxWorkloadInt/LxTaskProcessorInt/LxCancellationTokenInt), LxExecutionManagerInt (registerWorkload/runWorkloadSync/unregisterWorkload/addRunListener/requestWorkloadCancellation; NEW default fetchWorkloadStateMap() is BC-safe), WorkerPoolInt.shutdown, all ModuleManager statics used, all constructors used, Terminal placeCommand/replaceCommand, CoreBootstrapModule.builder().start(), ShutdownControllerModule.

## Behavior changes (non-breaking)
1. Root registry LOCK after bootstrap (RegistryBootstrapModule) — infra-plane's MODULE_STORE is non-root/unlocked; Spring-time addModule still safe.
2. New reserved key "registry-manager" — unused by infra-plane.
3. OOM latch one-way; resetForTests() still resets — already adopted.
4. NetworkRequestSenderModule: bounded body-reader pool + queue permits; NON-IDEMPOTENT methods no longer retried by default (HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS opt-in). infra-plane's only path is Vault GET — unaffected.
5. TRUST_EVERY_ONE_HTTP_CLIENT now double opt-in (BUILD_... + new TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE) — infra-plane has NO trust-every-one references; verify env/docs only.
6. SecretScrubber in exception diagnostics — <redacted> fragments possible; no infra-plane assertions on exception text.
7. SecretManagerModule re-implemented on non-root RegistryModule + OwnerCredentialSecurityPolicyModule — LxSecretStoreInt surface unchanged.
8. LxTokenManagerInt seeded module — infra-plane uses own Tokens_Service; unaffected.
9. runWorkloadSync bounded wait (EXECUTION_MODULE_SHUTDOWN_DRAIN_MS, default 5000ms, returns success+WARNING on timeout) — SavedEntitiesExecutor tests pass.
10. New boot steps auto-run (initAppActivity watchdog, initNetworkClient, assemblePerfModuleWithResult) — log output only.

## New env vars (additive; docs parity candidates)
- ClientsModuleBuilder: HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES, HTTP_REQUESTS_RETRY_{DELAY,BACKOFF_BASE,BACKOFF_MAX,JITTER}_MS, HTTP_REQUESTS_RETRYABLE_FAILURE_STAGES, HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS, HTTP_BODY_READER_{POOL_SIZE,QUEUE_CAPACITY,WAIT_ENABLED,WAIT_MILLIS}, TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE
- ExecutionModuleBuilder: EXECUTION_MODULE_{PERMIT_WAIT_ENABLED,PERMIT_WAIT_MILLIS,CANCELLATION_ABANDON_TIMEOUT_MS,METRICS_ENABLED,METRICS_LOG_INTERVAL_MS}
- RootProtectionModuleBuilder: ROOT_PROTECTION_{MODE,MAX_ACTIVE_TOKENS} (already documented in doc-02/03 fix)
- FileLoggingModuleBuilder: 14 FILE_LOGGING_* vars
- PerformanceTuningModuleBuilder: ~30 PERF_* vars

## Pom drift
- core jackson-bom 3.3.1 vs infra-plane 3.3.0 (pom.xml:78) — bump recommended
- core surefire 3.7.0 vs infra-plane 3.6.1 (pom.xml:209) — optional
- jacoco 0.8.16, exec 3.8.0, spring-boot 4.2.0 — already aligned

## Recommended steps
1. rs-01: pom alignment (jackson-bom 3.3.1, surefire 3.7.0), verify TRUST_EVERY_ONE unused in code/env/docs, evaluate optional adoptions (fetchWorkloadStateMap/awaitTermination/requestGlobalShutdown, EXECUTION_MODULE_PERMIT_WAIT_*, SecretScrubber use) — adopt only if clearly beneficial, else document deferral.
2. rs-02: docs/env parity — update docs/2.0.0/arguments/core/README.md pointer table + expl/environment + docker env examples for new core knob families; update guarantees-registry if behavior notes changed.
3. verify-03: mvn verify + check-docs + compose config.
4. pub-02: grouped commit(s) on dev.
