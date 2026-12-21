# Core delta feature matrix — core @646502d vs plan baseline @035aeac

Researcher report (read-only agent; content preserved verbatim). Sources: core repo
`dev` @646502d, SDK `main`, infra-plane `dev` working tree.

## Confirmed facts

- Core `dev`/`main` carry `2.0.0-beta-01-SNAPSHOT`; infra-plane pom already references it. No backward-compat shims in core.
- Bootstrap: `CoreBootstrapModule.builder()...start()` → `CoreStarterModule` → registry bootstrap → basic module/tool builds → app activity → file-logging startup → optional full module build → secret loading → HTTP clients → network client → perf-module assembly → `completeBootstrap()`.
- `ModuleManager` = static facade over `ModuleManagerModule` (`core/core/.../ModuleManager.java:64-82`). Fixed-root modules: `module-registry`, `terminal`, `terminal-progress-controller`, `network-request-sender`, `registry-manager`.
- `ModuleManager.initTerminal()` is now **daemon-thread by default** — behavior change vs 1.5.x; hosts needing JVM keep-alive call `initTerminal(false)`.
- `TerminalModule` registers all built-in commands in constructor. Built-ins now include `$ env`, `$ env-var`, `$ env-edit`, `$ rb-tools`, `$ rb-modules`, `$ ld-ntw-sec`, `$ rm-sec`, `$ log-sessions`, `$ log-audit`, `$ exe-stats`, `$ exe-status`, `$ sec-stats`, etc. (`$ allsec-stats` alias removed).
- `ProcessingResult.LogStatus` = `INFO, MESSAGE, SECURITY, WARNING, ERROR, EXCEPTION, CORE` — new `CORE` routes to `LogEventCategory.CORE` (`core-events.log` when file logging enabled).
- Execution engine is lazy: `ModuleManager.getExecutionManager()` chain initializes on first touch. `ExecutionModule` exposes 13 `EXECUTION_MODULE_*` env vars; defaults: enabled, max workloads 8, queue 1024, cancellation on, metrics on, fail-fast.
- `NetworkRequestSenderModule` (`interfaces.network.LxNetworkClientInt`) fixed root `network-request-sender`; `getNetworkClient().trySend(...)` → `ProcessingResult<HttpResponse<T>>` with timeouts, retry policy, `HTTP_RESPONSE_MAX_BODY_BYTES` (1 GiB), `NetworkRequestStage`-tagged failures.
- Perf module `core.modules.perf.*` assembled automatically during bootstrap; ~35 `PERF_*` env vars via `PerformanceTuningModuleBuilder`; `PERF_ADAPTIVE_ENABLED` default false. Distinct from `tools.performance.PerformanceMonitorModule` (`$ prf-stats`, `$ gc`).
- File logging: `FileLoggingControllerModule` + `AsyncFileLogSinkModule` (bounded queue 8192, daemon writer, graceful drain). Layout `<base>/<app-session>/current-run/yyyy.MM.dd-NN`, `tasks/` per-task logs, `core-events.log`. Automatic when `FILE_LOGGING_ENABLED`.
- Token/root security: `interfaces.security` contracts (`LxModuleSecInt`, `LxSecurityPolicyInt`, `LxTokenInt`, `LxTokenManagerInt`, `LxTokenScopeInt`, `LxTokenSecretInt`, `LxTokenTypeInt`) + TokenManagerModule etc. Secrets `char[]`, constant-time compare, wipe; atomic issuance, revocation, lazy expiry, scope checks, single-use consumption, audit events; `isPubliclyIssuable()` gates public vs privileged issuance. Root protection: `RootProtectionMode.STRICT_PROTECTION` default, `DYNAMIC_ACCESS` opt-in; `ROOT_PROTECTION_MODE`, `ROOT_PROTECTION_MAX_ACTIVE_TOKENS`. Root-registry mutation requires scoped universal token via `requestUnlock`/`mutateUnlocked`.
- Universal registries: `interfaces.registry` (`LxRegistryInt`, `LxRegistryEntryInt`, `LxRegistryManagerInt`) + `RegistryModule`/`RegistryManagerModule`; typed+keyed entries, immutable metadata, tombstones, lock state, bootstrap phases, atomic mutation batches. `BuilderRegistry.addBuilder(String, LxBuildableInt<?>)` signature unchanged. Consumer-owned NON-ROOT stores via `ModuleManager.registerConsumerRegistryStore(LxRegistryInt)`. `$ rb-modules` iterates fixed core builder list — does NOT rebuild arbitrary L2 builders.
- OOM/degraded mode: `ModuleManager.isOutOfMemoryDetected()` + `RuntimeDegradedModeModule` shed observability automatically.
- JCStress: opt-in `-Pjcstress` profile (jcstress-core 0.16), tests under `src/test/java/.../jcstress`. NOT published as test-jar — downstream must copy profile shape and write own scenarios.
- SDK exists on `main` @2.0.0-beta-01-SNAPSHOT with migrated split-interface imports; infra-plane declares NO SDK dependency.

## Feature adoption matrix

| Feature | Core module(s) | Applicable? | Adoption mode | Effort |
|---|---|---|---|---|
| Bootstrap/composition | CoreBootstrapModule, CoreStarterModule, ModuleManagerModule | Yes — wired | Automatic (done; `startTerminal(false)`) | Done |
| Config POJOs | MainModule, DebuggingModule, FileLoggingModule, NetworkModule, VaultModule, ClientsModule, PerformanceModule, PerformanceTuningModule, ExecutionModule, RootProtectionModule | Yes | Automatic via basic-build | None |
| Module registry | ModuleManager + core-module-registry store | Yes — repositories use it | Automatic; import fixes | Low |
| Execution engine | ExecutionManagerModule, ExecutionWorkerPoolModule, ExecutionSchedulerModule, CycleControllerModule, ExecutionProfileResolverModule, ExecutionMetricsRegistryModule, ExecutionCancellationTokenModule | Yes — reload/purge/universal batch ops (`SavedServices.reloadAll`, `rl-*`/`pg-*` commands, chunked universal writes) | Opt-in; `LxWorkloadInt`/`LxTaskInt`/processor contracts; lazy init | Medium |
| Network request sender | NetworkRequestSenderModule | Yes — `AdditionalSecrets_Loader`/Vault raw `HttpClient` calls are candidates | Opt-in refactor to `getNetworkClient().trySend` | Low |
| Perf coordinator | core.modules.perf.* | Yes | Automatic; `PERF_*` env tuning | None→low |
| Live perf monitor | PerformanceMonitorModule (`$ prf-stats`, `$ gc`) | Yes | Automatic | None |
| File logging | FileLoggingControllerModule, AsyncFileLogSinkModule | Yes — document deployment/log-collection impact | Automatic when enabled | None |
| Token infrastructure | TokenManagerModule + token model modules | Partial — protects module/registry ops, NOT HTTP auth; infra-plane `Token_Model`/`SecurityController` is separate domain authority | Opt-in `LxModuleSecInt` on own modules / custom token types | Medium (conditional) |
| Root protection | RootProtectionModule, RegistryBootstrapModule unlock tokens | Yes — protects core-root stores | Automatic (STRICT default) | None |
| Universal registries | RegistryModule, RegistryManagerModule, BuilderRegistry, ModuleFactoryRegistry | Yes — builder registration used | Automatic; optional consumer stores | Low |
| Log pipeline / CORE severity | LogEvent, LogEventCategory, CoreOperationEventEmitter, LogStatus.CORE | Yes — CORE for service milestones; interceptors for access logs | Automatic + opt-in registerLogInterceptor | Low |
| OOM degraded mode | RuntimeDegradedModeModule | Yes | Automatic | None |
| Terminal + built-ins | TerminalModule, CommandSetterModule | Partial — HTTP service; ops value; `.startTerminal(false)` then `initTerminal()` in Main | Automatic once terminal initialized (daemon default) | None; decide prod exposure |
| Progress sessions | TerminalProgressRunnerModule, interfaces.progress.* | Yes — used; nested sessions free | Automatic | None |
| SSL/HTTP client setters | SslSetterModule, ClientsModule | Yes — Spring-aware | Automatic | None |
| JCStress | core test sources + `-Pjcstress` | Conditional — copy profile, own scenarios; no test-jar | Opt-in test setup | Medium |
| Secrets manager | SecretManagerModule | Yes — used (MongoDBSetter, vault loaders); empty-key rejection + defensive-copy get | Automatic | Low |

## API delta vs 035aeac — compilation breaks

1. `io.github.dp3510.core.interfaces` split into `commands`, `configuration`, `environment`, `execution`, `lifecycle`, `logging`, `modules`, `network`, `performance`, `progress`, `registry`, `security`, `terminal`. Remaps:
   - `interfaces.LxBuildableInt` → `interfaces.modules.LxBuildableInt`
   - `interfaces.LxEnvironmentInt`, `LxSecretStoreInt`, `LxDataLoadControllerInt` → `interfaces.environment.*`
   - `interfaces.LxAppStarterInt`, `LxExecutableInt`, `Processing` → `interfaces.lifecycle.*`
   - `interfaces.LxCommandInt`, `LxNonInteractiveCommandInt` → `interfaces.commands.*`
   - `interfaces.LxProgress*` → `interfaces.progress.*`; `LxTerminalInt` → `interfaces.terminal.*`
   - `interfaces.LxNetworkClientInt` → `interfaces.network.*`
   - `interfaces.LxModuleRegistryInt`/`LxModuleFactoryInt`/`LxModuleBuilderControllerInt` → `interfaces.modules.*`
   - `interfaces.LxPerfModuleInt`/constraints → `interfaces.performance.*`
   - `interfaces.LxLogSinkInt` → `interfaces.logging.*`
   - New-only: `interfaces.registry.*`, `interfaces.security.*`, `interfaces.execution.*`, `interfaces.configuration.*`
2. `LxDataLoadControllerInt` methods return `ProcessingResult<Boolean>` — `L2DataLoadController` must match.
3. `LxBuildableInt<T>` requires `ProcessingResult<T> build()` — builder conforms; import only.
4. `ModuleManager` moved `core.main` → `core.core`; `configs` → `modules`; config classes renamed (`MainConfigurations`→`MainModule` etc.).
5. `LogStatus.CORE` added — source-compatible.
6. `initTerminal()` daemon-by-default — call `initTerminal(false)` if JVM keep-alive needed.
7. `SecretManagerModule`: empty-string keys rejected; `get` returns defensive copies.
8. NetworkRequestSender: new env vars (`HTTP_RESPONSE_MAX_BODY_BYTES`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES`, `HTTP_REQUESTS_RETRY_*`, `HTTP_REQUESTS_RETRYABLE_FAILURE_STAGES`, `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS`, `HTTP_BODY_READER_POOL_SIZE`, `*_HTTP_CLIENT_FALLBACK_ENABLED`, `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`).
9. `Parse` under `tools`; `environment.parseInt/parseLong` on `LxEnvironmentInt` preferred.
10. New ModuleManager accessors: `getExecutionManager`, `getExecutionWorkerPool`, `getExecutionScheduler`, `getPerfModule`, `getPerformanceConstraints`, `getTokenManager`, `getRegistryManager`, `getBuilderRegistry`, `getModuleFactoryRegistry`, `registerConsumerRegistryStore`, `resetForTests`.
11. `WorkloadRun`/`TaskRun.setState` removed — internal, unused by infra-plane.
12. Trust-everyone fallback no longer implicit in core's `NetworkSecretsLoaderModule`; infra-plane's own chain unaffected.
13. ~34 flat `core.interfaces.*` import sites remain across ~20 files — full compile audit required.

## Recommended adoption sequence

1. **Blocking**: fix split-interface/package imports; align `LxDataLoadControllerInt` returns; compile green.
2. **Automatic (verify)**: perf coordinator, file logging, root STRICT, OOM shed, CORE events, daemon-terminal default.
3. **Low**: migrate secret loaders to `getNetworkClient().trySend`; `LogStatus.CORE` for milestones; `resetForTests()`.
4. **Medium**: execution engine for `SavedEntities.reload*`/`rl-*`/`pg-*`/universal-batch (progress+cancellation+metrics free); optional `WorkloadPerformanceProfile`.
5. **Conditional**: `LxModuleSecInt`/custom token types for infra-plane modules — do NOT replace `SecurityController`/`Token_Model` HTTP auth.
6. **Test-only**: copy `-Pjcstress` profile; scenarios for `SavedEntities` caches + new concurrent state.

## Risks / open questions

- Terminal posture in production (`initTerminal(false)` vs HTTP-only ops).
- `$ rb-modules` cannot rebuild `infra-plane-performance` — custom rebuild command needed if desired.
- Deployment env-var surface grew (`PERF_*`×35, `EXECUTION_MODULE_*`×13, `FILE_LOGGING_*`, `ROOT_PROTECTION_*`, `HTTP_*` retry vars, `DEBUGGING_MODULE_CORE_*`) — document.
- `core-events.log` new file to collect; ~30 INFO registry lines at terminal init.
- Execution engine fail-fast default — choose `EXECUTION_MODULE_FAILURE_POLICY` deliberately.
