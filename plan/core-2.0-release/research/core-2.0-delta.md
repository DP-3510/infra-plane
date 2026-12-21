# Core 1.5.1 → 2.0.0 migration research — delta report for infra-plane

Researcher artifact for initiative `core-2.0-release`. All evidence is read-only inspection of
`/home/main/Projects/Repositories/own/sdks/core` (branch `dev`, `core/pom.xml:10` =
`2.0.0-beta-01-SNAPSHOT`) and `/home/main/Projects/Repositories/own/apps/infra-plane` (branch `dev`,
`infra-plane/pom.xml:40` = `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT`).

Note on branches: core's `2.0.0-beta-01-SNAPSHOT` code lives on the `dev` branch of the core repo
(`git branch --show-current` → `dev`); `main` still carries the 1.5.x line. The STATUS intake note
saying "built from core `main`" is therefore imprecise — the installed snapshot is the `dev` build.

---

## 1. Every breaking change (CHANGELOG + migration.md)

Sources: `/home/main/Projects/Repositories/own/sdks/core/CHANGELOG.md` (`## [2.0.0-beta-01]`,
lines 6–76) and `/home/main/Projects/Repositories/own/sdks/core/docs/2.0.0/migration.md` (whole file).

### 1.1 Version / coordinate

- Version `1.5.1-beta-01-SNAPSHOT` → `2.0.0-beta-01-SNAPSHOT` (CHANGELOG.md:10).
- Maven coordinate **unchanged**: `io.github.dp-3510:core` (migration.md:16–18, 357–365).
  Only `<version>` in the consumer POM changes (`infra-plane/pom.xml:40`).
- Java 21, Spring Boot BOM 4.2.0, Jackson 3 (`tools.jackson.core:jackson-databind` via
  `jackson-bom:3.3.0`), JUnit 6.1.3 — all unchanged (migration.md:33–39). infra-plane already aligns
  (`infra-plane/pom.xml:9`, `:19`, `:28–33`, `:49–52`).
- **No backward compatibility**: no deprecation shims, no dual packages, old bytecode does not link
  (migration.md:11–13).

### 1.2 `configs` → `modules` rename (end to end)

CHANGELOG.md:12–19; migration.md §2 (lines 44–57) and §3.1 (lines 65–86):

- Package `io.github.dp3510.core.configs` → `io.github.dp3510.core.modules`.
- Seven config POJOs renamed `*Configurations` → `*Module`:
  `MainModule`, `DebuggingModule`, `FileLoggingModule`, `NetworkModule`, `VaultModule`,
  `ClientsModule`, `PerformanceModule` (POJO field names unchanged, migration.md:84).
- Builders moved `builders.env.configurations.*Builder` → `builders.env.modules.*ModuleBuilder`
  (e.g. `VaultModuleBuilder`).
- Secrets-management command package `...available_commands.configurations_secrets_managment`
  → `...available_commands.modules_secrets_management` (spelling fixed).
- Rebuild command `$ rb-config` → `$ rb-modules` (class `BuildConfigurationsModulesCommand` →
  `BuildModulesCommand`; CommandSetterModule.java:138).
- **New config POJOs**: `modules.PerformanceTuningModule` (35 `PERF_*` vars) and
  `modules.ExecutionModule` (12 `EXECUTION_MODULE_*` vars), each with an `XModuleBuilder`
  (`builders/env/modules/PerformanceTuningModuleBuilder.java`, `ExecutionModuleBuilder.java`).

### 1.3 Module orientation refactor

CHANGELOG.md:20–25; migration.md §3 (lines 59–166), §5 (208–237), §8 (301–318):

- `main` package **removed**: `io.github.dp3510.core.main` → `io.github.dp3510.core.core`
  (`ModuleManager`, `CoreStarterModule`, `CoreBootstrapModule`, `CoreRuntimeStatus`, `CoreVersion`,
  plus new `ModuleManagerModule`, `BuilderRegistry`, `ModuleFactoryRegistry`).
- Nearly every service class renamed to `*Module` suffix (full table migration.md §3.2–3.5).
  Relevant to infra-plane: `Terminal`→`TerminalModule`, `TerminalCommandController`→
  `TerminalCommandControllerModule`, `Environment`→`EnvironmentModule`, `SecretManager`→
  `SecretManagerModule`, `ShutdownController`→`ShutdownControllerModule`,
  `CoreBootstrap`→`CoreBootstrapModule`, `CoreStarter`→`CoreStarterModule`,
  `LogOutput`→`LogOutputModule`, `TerminalProgressRunner`→`TerminalProgressRunnerModule`,
  `VaultServerAdapter`→`VaultServerAdapterModule`, `DataLoadController`→`DataLoadControllerModule`,
  `CommandSetter`→`CommandSetterModule` (`Command_Setter` deleted).
- Every class now implements an `Lx...Int` role contract in `interfaces/`; engine-internal SPI in
  `execution/spi/` (docs/2.0.0/architecture/module-orientation.md:8–13).
- Fixed (non-replaceable) registry roots: `module-registry`, `terminal`,
  `terminal-progress-controller`, `network-request-sender` (module-orientation.md:127–141;
  `ModuleManagerModule.FIXED_ROOT_KEYS`).

### 1.4 File logging session tree (breaking for deployments)

CHANGELOG.md:26–28; migration.md §9 (343–347); docs/2.0.0/logging/README.md:14–43:

- Old flat layout gone. New two-level tree:
  `<FILE_LOGGING_BASE_DIRECTORY>/<app-slug>-<yyyy.MM.dd-HHmmss>/<date-session>/` where the active
  date-session is `current-run` (collisions `current-run-2`, …); graceful shutdown renames to
  `yyyy.MM.dd-NN`; interrupted runs recovered next startup become `!yyyy.MM.dd-NN` (legacy `<run>`
  dirs are recognized and migrated). Per-task logs under `tasks/` gated by
  `FILE_LOGGING_TASK_LOGS_ENABLED` (default `true`) + `FILE_LOGGING_TASKS_DIRECTORY_NAME`
  (default `tasks`).
- Audit split: `$ log-sessions` lists sessions, `$ log-audit` audits one interactively
  (CommandSetterModule.java:125–126; CHANGELOG.md:29–30).

### 1.5 Network adapter move + failure taxonomy

CHANGELOG.md:31–34; migration.md §3.5 (150–153), §8 (308); docs/2.0.0/network/README.md,
error-model.md:

- `tools.other.HttpRequestSender` → `tools.network.NetworkRequestSenderModule`, accessed via
  `ModuleManager.getNetworkClient()` returning `LxNetworkClientInt`
  (`trySend(HttpRequest, BodyHandler[, timeout]) → ProcessingResult<HttpResponse<T>>`,
  interfaces/LxNetworkClientInt.java). `BufferedHttpResponse` moved package only;
  `HttpResponseBodyReader` → `HttpResponseBodyReaderModule`; new `NetworkRequestStage` enum
  (`VALIDATION, DNS_RESOLVE, CONNECT, TLS_HANDSHAKE, REQUEST_WRITE, RESPONSE_HEADERS, BODY_READ,
  TIMEOUT, INTERRUPTED, UNKNOWN`). No typed exceptions — failures are classified
  `ProcessingResult`s with `[stage]` tags.

### 1.6 Contract signature changes

migration.md §5.2 (223–230), §8 (312–314):

- `LxDataLoadControllerInt`: all four methods now return `ProcessingResult<Boolean>`
  (`loadEnvData`, `loadRemoteData`, `loadEnvSecrets`, `loadRemoteSecrets`) —
  interfaces/LxDataLoadControllerInt.java; reference impl `loaders/DataLoadControllerModule.java:30–55`.
- `LxModuleBuilderControllerInt`: `buildLxModules()` / `buildLxTools()` return
  `ProcessingResult<Boolean>` (interfaces/LxModuleBuilderControllerInt.java).
- New `LxBuildableInt<T>`: `ProcessingResult<T> build()` — every `XModuleBuilder` and HTTP-client
  builder implements it; old `processing()` entry points removed (migration.md:230, 312).
- `LxCommandInt` now `extends LxExecutableInt`; `void processing()` kept for terminal dispatch,
  default `execute()` bridges to `ProcessingResult<Boolean>` (interfaces/LxCommandInt.java).
- `LxAppStarterInt` retained but has **no implementor** in core — reserved contract
  (`void processing()`, interfaces/LxAppStarterInt.java; module-orientation.md:26, 211–215).
- Progress interfaces renamed (migration.md §5.1, 210–221):
  `LxTerminalProgressInt`→`LxProgressSessionInt`, `LxTerminalProgressControllerInt`→
  `LxProgressControllerInt`, `LxTerminalProgressTaskInt`→`LxProgressTaskInt`,
  `LxTerminalProgressContextualCompletionInt`→`LxProgressContextualCompletionInt`.
  Method signatures unchanged; `startProgress`/`startStepProgress` return `LxProgressSessionInt`
  (interfaces/LxProgressControllerInt.java).

### 1.7 Removed APIs (no replacement under old name)

migration.md §8 (301–318), §A.5 (457–485):

- `CoreStarter.processing()` deprecated `void` overload → `CoreStarterModule.processingWithResult()`
  / `processing(LxEnvironmentInt)` (core/CoreStarterModule.java:46–52).
- `ModuleManager.addAdditionalModules` / `replaceAdditionalModules` / `removeAdditionalModules`
  (plural `void`) → singular `boolean`-returning `addAdditionalModule` /
  `replaceAdditionalModule` / `removeAdditionalModule` (core/ModuleManager.java:305–330).
- `setters.Command_Setter`, `tools.adapters.VaultServerAddapter` (misspelled alias) — deleted.
- `tools.other.HttpRequestSender` class — use `ModuleManager.getNetworkClient()`.
- Builder `processing()` entry points and deprecated `void` `ModuleBuilderController` methods
  (`builBasicConfigModules`, `buildBasicConfigModules`, `buildAdditionalConfigModules`,
  `buildBasicTools`, `buildHttpClients`) → `buildBasicModules(WithResult)`,
  `buildAdditionalModules(WithResult)`, `buildBasicToolsWithResult`, `buildHttpClientsWithResult`,
  plus new `assemblePerfModuleWithResult` (builders/ModuleBuilderControllerModule.java:88–260).
- `LxDataLoadControllerInt`/`LxModuleBuilderControllerInt` `void` signatures → `ProcessingResult`
  variants (§1.6).
- `tools.debugging.audit.LogAuditVisitorInt` → `interfaces.LxLogAuditVisitorInt`.
- `setBuildInCommands` **kept** as `CommandSetterModule.setBuildInCommands(LxTerminalInt)`
  (CommandSetterModule.java:58; migration.md:483–485).

### 1.8 Env var renames (minimal-prefix rule)

migration.md §6 (239–276); CHANGELOG.md:17–19, 261–262. Only vars lacking module identity were
renamed; `FILE_LOGGING_*`, `VAULT_*`, `KEY_STORE_*`, `TRUST_STORE_*`, `SSL_*`, `TLS_VERSION`,
`SSL_CONTEXT_NAME`, `HTTP_REQUESTS_TIME_OUT_MS`, `*_HTTP_CLIENT_*`, `BUILD_*_HTTP_CLIENT`,
`NTW_VAULT_*` kept their names.

| 1.5.x | 2.0.0 | Owner |
|---|---|---|
| `INFO_OUT_PUT` | `DEBUGGING_MODULE_INFO_OUT_PUT` | DebuggingModule |
| `MESSAGE_OUT_PUT` | `DEBUGGING_MODULE_MESSAGE_OUT_PUT` | DebuggingModule |
| `WARNING_OUT_PUT` | `DEBUGGING_MODULE_WARNING_OUT_PUT` | DebuggingModule |
| `ERROR_OUT_PUT` | `DEBUGGING_MODULE_ERROR_OUT_PUT` | DebuggingModule |
| `EXCEPTION_OUT_PUT` | `DEBUGGING_MODULE_EXCEPTION_OUT_PUT` | DebuggingModule |
| `SECURITY_OUT_PUT` | `DEBUGGING_MODULE_SECURITY_OUT_PUT` | DebuggingModule |
| `TOGGLE_TIME_HOURS` | `DEBUGGING_MODULE_TOGGLE_TIME_HOURS` | DebuggingModule |
| `APP_NAME` | `MAIN_MODULE_APP_NAME` | MainModule |
| `APP_PORT` | `MAIN_MODULE_APP_PORT` | MainModule |
| `CORE_AUTO_START` | `MAIN_MODULE_CORE_AUTO_START` | MainModule |
| `IS_APP_ACTIVE` | `MAIN_MODULE_IS_APP_ACTIVE` | MainModule |
| `PERF_STATS_LOG_ENABLED` | `PERFORMANCE_MODULE_STATS_LOG_ENABLED` | PerformanceModule |
| `PERF_STATS_LOG_INTERVAL_MS` | `PERFORMANCE_MODULE_STATS_LOG_INTERVAL_MS` | PerformanceModule |

New env vars: `FILE_LOGGING_TASK_LOGS_ENABLED`, `FILE_LOGGING_TASKS_DIRECTORY_NAME`,
12 `EXECUTION_MODULE_*`, 35 `PERF_*` (docs/2.0.0/arguments/execution/README.md,
arguments/perf-module/README.md). Per-var contract pages under `docs/2.0.0/arguments/`.

### 1.9 Terminal command deltas

migration.md §7 (278–299); CommandSetterModule.java:82–141 registers the full 2.0.0 set:

- `$ rb-config` → `$ rb-modules` (`BuildModulesCommand`); old name removed, no alias.
- `$ log-audit` same name, new two-step workflow with `$ log-sessions`.
- New: `$ exe-stats`, `$ exe-status` (status/ExecutionStatsCommand.java,
  ExecutionStatusCommand.java).
- All other canonical names unchanged (`$ help`, `$ start/stop/interrupt/terminate/clear`,
  `$ gc`, `*-stats` family incl. `$ prf-stats`, `$ env`, `$ env-var`, `$ env-edit`, `$ rb-tools`,
  `$ ld-ntw-sec`, `$ rm-sec`).

### 1.10 `ModuleManager` accessor renames

migration.md §4 (168–206); verified against core/core/ModuleManager.java:

| 1.5.x | 2.0.0 (file:line) |
|---|---|
| `getMainConfigurations()`/`setMainConfigurations` | `getMainModule()`/`setMainModule` (ModuleManager.java:144,181) |
| `getDebuggingConfigurations()`/… | `getDebuggingModule()`/`setDebuggingModule` (:147,:185) |
| `getFileLoggingConfigurations()`/… | `getFileLoggingModule()`/`setFileLoggingModule` (:150,:189) |
| `getNetworkConfigurations()`/… | `getNetworkModule()`/`setNetworkModule` (:157,:198) |
| `getVaultConfigurations()`/… | `getVaultModule()`/`setVaultModule` (:160,:202) |
| `getClientsConfigurations()`/… | `getClientsModule()`/`setClientsModule` (:164,:207) |
| `getPerformanceConfigurations()`/… | `getPerformanceModule()`/`setPerformanceModule` (:168,:212) |
| `getFileLoggingController()`/… | `getFileLoggingControllerModule()`/`setFileLoggingControllerModule` (:153,:193) |
| `getEnvironment()` → `Environment` | `getEnvironment()` → `LxEnvironmentInt` (:89–91) |
| `getSecretManager()` → `SecretManager` | `getSecretManager()` → `LxSecretStoreInt` (:333–335) |
| `getTerminal()`/`fetchTerminal()` → `Terminal` | → `TerminalModule` (:829–835) |
| `getTerminalProgressController()` → `LxTerminalProgressControllerInt` | → `LxProgressControllerInt` (:460–462) |

New accessors (ModuleManager.java): `getNetworkClient()`/`initNetworkClient()`/
`setNetworkClient()`/`getPreferredHttpClient()` (:339–386), `getPerfModule()` (:521),
`getPerformanceConstraints()` (:525), `getPerformanceTuningModule()`/`setPerformanceTuningModule()`
(:172,:217), `getExecutionModule()`/`setExecutionModule()` (:176,:222), `getAppActivity()` (:531),
`getExecutionManager()` (:640), `getExecutionMetrics()` (:560), `getExecutionCancellationToken()`
(:602), `getExecutionWorkerPool()` (:648), `getExecutionScheduler()` (:656),
`getExecutionCycleController()` (:664), `getExecutionResolver()` (:672),
`getModuleRegistry()`/`getBuilderRegistry()`/`getModuleFactoryRegistry()` (:76–86).

Unchanged and still present: `addModule`/`replaceModule`/`getModule`/`removeModule`/`existModule`/
`requireModule`/`requireAdditionalModule` (:255–288), `getAdditionalModules(key)` (:301),
`getAdditionalModulesKeySet` (:297), `existAdditionalModules` (:291), singular
`add/replace/removeAdditionalModule` (:305–330), `getScanner`/`setScanner` (:393–395,:425),
`getObjectMapper`/`setObjectMapper` (:390,:420), `getCustomHttpClient`/`getDefaultHttpClient`/
`getTrustEveryOneHttpClient` (:397–417), `initTerminal()`/`initTerminal(boolean)` (:845–862),
`setEnvironmentVariable` (:117), `existEnvironmentVariable` (:104), `getCoreLifecycleStatus`/
`setCoreLifecycleStatus` (:228–237), `getAppVersion`/`setAppVersion` (:243–252),
`initTerminalProgressController`/`getTerminalProgressController` (:460–489),
`initPerformanceMonitor`/`getPerformanceMonitor` (:492–518), `setTerminal` (:837).

---

## 2. Package/package-structure map (old → new)

From migration.md §2 (lines 44–57) plus directory listing of
`core/src/main/java/io/github/dp3510/core/`:

| 1.5.x | 2.0.0 | Notes |
|---|---|---|
| `io.github.dp3510.core.main` | `io.github.dp3510.core.core` | `main/` dir removed; `ModuleManager` moved with package change only |
| `io.github.dp3510.core.configs` | `io.github.dp3510.core.modules` | 7 `XModule` POJOs; new `modules.perf` subpackage |
| `io.github.dp3510.core.builders.env.configurations` | `io.github.dp3510.core.builders.env.modules` | 9 `XModuleBuilder`s (incl. new `PerformanceTuningModuleBuilder`, `ExecutionModuleBuilder`) |
| `...terminal.available_commands.configurations_secrets_managment` | `...modules_secrets_management` | spelling fixed; commands keep `*Command` names |
| `io.github.dp3510.core.tools.other` | `io.github.dp3510.core.tools.network` | `NetworkRequestSenderModule`, `HttpResponseBodyReaderModule`, `BufferedHttpResponse`, `NetworkRequestStage` |
| *(new)* | `io.github.dp3510.core.execution` (+`.models`,`.spi`) | execution engine |
| *(new)* | `io.github.dp3510.core.modules.perf` (+`.models`) | perf-module |
| *(new)* | `io.github.dp3510.core.core` | composition root: `CoreBootstrapModule`, `CoreStarterModule`, `CoreBootstrapProgressModule`, `ModuleManagerModule`, `BuilderRegistry`, `ModuleFactoryRegistry`, `CoreRuntimeStatus`, `CoreVersion`, `ModuleManager` |
| unchanged | `interfaces` | now ~91 role contracts (`Lx...Int`); engine SPI in `execution/spi/` without `Lx` prefix |
| unchanged | `tools.debugging`, `tools.progress`, `tools.performance`, `tools.adapters`, `tools.security`, `terminal`, `loaders`, `secrets`, `setters`, `lifecycle`, `processing`, `builders.clients` | class names inside changed to `*Module` per §1.3 |

Not moved: `tools.Output`, `tools.Parse`, `tools.EnvironmentModule` (was `tools.Environment`),
`tools.security.Sensitive` (still `io.github.dp3510.core.tools.security.Sensitive`),
`tools.debugging.ProcessingResult` + `LogStatus` (value types, unchanged API).

---

## 3. New core 2.0.0 capabilities relevant to infra-plane

### 3.1 Execution framework (`io.github.dp3510.core.execution`)

- Contracts: consumer implements `LxWorkloadInt` (`getWorkloadId`, `getWorkloadName`,
  `fetchTasks() → ProcessingResult<List<LxTaskInt>>`, `getConfiguration()`, `validate()`),
  `LxTaskInt` + `LxTaskProcessorInt.processTask(context)` or `LxCycleProcessorInt`,
  optional `LxSubtaskInt`; contexts `LxWorkloadContextInt`/`LxExecutionContextInt` are the only
  objects task code receives (docs/2.0.0/execution/README.md:12–25;
  usage/execution-quickstart.md:21–69).
- Engine façade: `ModuleManager.getExecutionManager()` → `LxExecutionManagerInt`;
  `registerWorkload`, `runWorkload`/`runWorkloadSync`, `addRunListener`,
  `fetchWorkloadStates`, `awaitTermination`, `requestWorkloadCancellation`
  (usage/execution-quickstart.md:53–69; ModuleManager.java:640–825 lazy init chain:
  worker pool → scheduler → cycle controller → resolver → metrics → cancellation token → manager).
- Config: `ExecutionModule` built by `ExecutionModuleBuilder` from 12 `EXECUTION_MODULE_*` env vars
  (`ENABLED` default true, `MAX_WORKLOADS` 8, `MAX_CONCURRENCY` = availableProcessors,
  `MAX_PARALLEL_TASKS_PER_WORKLOAD` 4, `QUEUE_CAPACITY` 1024, `MAX_CYCLES` -1,
  `FAILURE_POLICY` ordinal FAIL_FAST, `SHUTDOWN_DRAIN_MS` 5000, `CANCELLATION_ENABLED` true,
  `ACTIVITY_WATCH_INTERVAL_MS` 250, `METRICS_ENABLED` true, `METRICS_LOG_INTERVAL_MS` 60000)
  — modules/ExecutionModule.java:21–51; builders/ModuleBuilderControllerModule.java:333.
- Commands: `$ exe-stats`, `$ exe-status` already registered by core's `CommandSetterModule`
  (CommandSetterModule.java:129–130) — infra-plane gets them free once on 2.0.0.
- What infra-plane would need: implement `LxWorkloadInt`/`LxTaskInt` units (e.g. for saved-entity
  reload/purge batch jobs), call `ModuleManager.getExecutionManager().registerWorkload(...)`,
  optionally register `LxExecutionListenerInt`. No bootstrap wiring needed — engine lazy-inits.
  Natural fit: `Universal_RepositoryImpl` chunked many-operations and the reload/purge commands
  could become workloads/tasks to gain per-task logs, progress bars, metrics, cancellation.

### 3.2 Performance module (`modules.perf`, `PerformanceTuningModule`)

- App-level perf **policies** (not the display monitor): `PerfCoordinatorModule` umbrella +
  `PerfMetricsRegistryModule`, `MemoryManagerModule`, `GcControllerModule`,
  `AdaptivePolicyEngineModule`, `PerformanceConstraintsModule` under
  `core/modules/perf/` (docs/2.0.0/performance/perf-module.md module-layout table;
  architecture/module-orientation.md:67–74).
- Config: `PerformanceTuningModule` POJO + `PerformanceTuningModuleBuilder` reading 35 `PERF_*`
  env vars (CPU/core ceilings, heap warning/critical %, GC monitor/auto-request gates, adaptive
  engine off by default, metrics persistence) — docs/2.0.0/usage/performance-tuning.md;
  arguments/perf-module/README.md; assembled late in bootstrap by
  `ModuleBuilderControllerModule.assemblePerfModuleWithResult()` (CoreStarterModule.java:184–191).
- Facades: `ModuleManager.getPerfModule()` (`LxPerfModuleInt`),
  `getPerformanceConstraints()` (`LxPerformanceConstraintsInt`)
  (ModuleManager.java:521–527).
- Separate existing surface kept: `PerformanceModule` (`PERFORMANCE_MODULE_STATS_LOG_*`) +
  `PerformanceMonitorModule` live footer row + `$ prf-stats` + `$ gc`
  (CHANGELOG 1.5.1 entries; CommandSetterModule.java:85,119).
- What infra-plane would need: nothing for basic use — perf-module assembles automatically during
  `CoreStarterModule.processing`. To tune: set `PERF_*` env vars. To exploit: register
  `WorkloadPerformanceProfile` via `LxPerfMetricsInt` when adopting the execution engine; note
  infra-plane's own `InfraPlanePerformanceConfigurations` (additional module key
  `infra-plane-performance-config`) is an L2 cache/batch tuning object — decide whether it stays a
  string-keyed additional module or migrates to typed registration / perf-module profiles.

### 3.3 Per-task logging

- `TaskLogSessionControllerModule` writes `<slug>.log` + `<slug>.perf.log` under `tasks/` inside
  the active date-session; gated by `FILE_LOGGING_ENABLED` + `FILE_LOGGING_TASK_LOGS_ENABLED`
  (default true) + active controller (docs/2.0.0/logging/per-task-logs.md "Gating";
  components/TaskLogging.md). Emitted by the execution engine only — plain apps leave `tasks/`
  empty.
- What infra-plane needs: nothing unless it adopts the execution engine; if it does, per-task logs
  are automatic when file logging is on.

### 3.4 Network failure taxonomy

- `NetworkRequestStage` enum + stage-tagged classified `ProcessingResult` messages
  (`HTTP request failed at stage [connect], attempt [2/5], target [...]`) —
  tools/network/NetworkRequestStage.java; docs/2.0.0/network/error-model.md.
- Retry notices now `WARNING` not `MESSAGE` (CHANGELOG.md:71).
- What infra-plane needs: replace any `HttpRequestSender` usage with
  `ModuleManager.getNetworkClient().trySend(...)`; parse/log `getLogStatus()`/`getMessage()`.
  (infra-plane currently has no direct `HttpRequestSender` usage — it uses VaultServerAdapter.)

### 3.5 Module registries (`BuilderRegistry` / `ModuleFactoryRegistry`)

- `ModuleManager.getBuilderRegistry()` / `getModuleFactoryRegistry()`
  (ModuleManager.java:80–86); `BuilderRegistry` maps module key → `LxBuildableInt` builder so
  `$ rb-modules` rebuilds registered builders instead of a hardcoded list
  (builders/ModuleBuilderControllerModule.java:328–336 registers the 9 module builders + 3 HTTP
  client builders; module-orientation.md:155–162).
- What infra-plane needs: to make its `InfraPlanePerformanceConfigurationsBuilder` rebuildable via
  `$ rb-modules`, register it in the `BuilderRegistry` under a kebab-case module key (or accept that
  it stays L2-built only). Its current key `infra-plane-performance-config` is a string-keyed
  additional module, orthogonal to the builder registry.

### 3.6 Composition root `io.github.dp3510.core.core` + `$ log-sessions`/`$ log-audit`/`$ env*`

- `CoreBootstrapModule` fluent builder (core/CoreBootstrapModule.java:51–91):
  `.appVersion(String)`, `.environment(LxEnvironmentInt)`, `.property(key,value)`,
  `.startTerminal(boolean)`, `.build().start() → ProcessingResult<Boolean>`.
- `$ env`, `$ env-var`, `$ env-edit` (runtime env editing via `ModuleManager.setEnvironmentVariable`
  → builders/loaders observe edits on `$ rb-modules`), `$ log-sessions`, `$ log-audit`
  (CommandSetterModule.java:125–126,134–136).
- What infra-plane needs: env-var audit of its own `MONGO_DB_*`, `INFRA_PLANE_*`,
  `ADDITIONAL_VAULT_*` vars — all still parsed through `LxEnvironmentInt.parseX` so they keep
  working; `$ env-edit` now lets operators fix them at runtime before `$ rb-modules` (though
  infra-plane's L2 loaders are not re-run by `$ rb-modules` — see open question).

---

## 4. Downstream L2 bootstrap in core 2.0.0

### Canonical example

`docs/2.0.0/getting-started.md` §3 (lines 49–86) and `expl/consumer-maven/src/main/java/
consumer_example/Main.java`:

```java
import io.github.dp3510.core.core.CoreBootstrapModule;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;

ProcessingResult<Boolean> bootstrapResult = CoreBootstrapModule.builder()
    .appVersion("example")
    .environment(EnvironmentModule.of(values))   // or omit -> ModuleManager.getEnvironment()
    .startTerminal(false)
    .build()
    .start();
```

(migration.md checklist item 10, lines 385–398; getting-started.md:59–63, 116–122.)

- `CoreBootstrapModule.start()` runs `CoreStarterModule.processingWithResult()` then optionally
  `ModuleManager.initTerminal()` + `getTerminal().start()` (CoreBootstrapModule.java:27–49).
- `CoreStarterModule` sequence (CoreStarterModule.java:46–206): set env → build basic modules
  (debugging, file-logging, main, performance, performance-tuning, execution) → build basic tools →
  init app-activity → start file logging → `<=== L0 CORE STARTED ===>` → if
  `MainModule.CORE_AUTO_START` (env `MAIN_MODULE_CORE_AUTO_START`, default `false` —
  modules/MainModule.java:20) skip the rest → build additional modules (vault, network, clients) →
  `DataLoadControllerModule.loadEnvSecrets` → build HTTP clients → `loadRemoteSecrets` →
  `buildHttpClientsWithResult` → `initNetworkClient` → `assemblePerfModuleWithResult` →
  `<=== L0 CORE LAYER LOGS ENDS HERE ===>`.
- `CoreStarterModule` still has public no-arg and `(appVersion)` constructors
  (CoreStarterModule.java:21–41) — infra-plane could call it directly, but `CoreBootstrapModule`
  is the documented facade.

### 1.5.1 → 2.0.0 starter deltas

| infra-plane usage (1.5.1) | 2.0.0 equivalent |
|---|---|
| `io.github.dp3510.core.main.CoreBootstrap` (Main.java:13,30) | `io.github.dp3510.core.core.CoreBootstrapModule` |
| `.environment(Environment)` where field type `Environment` | `.environment(LxEnvironmentInt)`; `Environment` class → `EnvironmentModule` (`EnvironmentModule.of(Map)`, `.system()` — tools/EnvironmentModule.java:39–47) |
| `ModuleManager.getEnvironment()` → `Environment` | → `LxEnvironmentInt` (ModuleManager.java:89) |
| `ModuleManager.initTerminal()` / `getTerminal()` → `Terminal` | same names; returns `TerminalModule` (ModuleManager.java:833,845) |
| `io.github.dp3510.core.lifecycle.ShutdownController.shutdown(1)` | `ShutdownControllerModule.shutdown(...)` (lifecycle/ShutdownControllerModule.java:50) |
| `ModuleManager.getSecretManager()` → `SecretManager` | → `LxSecretStoreInt`; `SecretManager.SecretAction` → `LxSecretStoreInt.SecretAction` (interfaces/LxSecretStoreInt.java:41) |
| `ModuleManager.getMainConfigurations().CORE_VERSION/APP_NAME` | `getMainModule().CORE_VERSION/APP_NAME` (MainModule.java:10,15; CORE_VERSION flows from `CoreVersion.get()`) |
| `ModuleManager.getNetworkConfigurations().APP_PORT/SSL_*/mTLS_ENABLED/KEY_STORE_*/TRUST_STORE_*/SSL_CONTEXT_NAME` | `getNetworkModule().*` — `APP_PORT` stays on `NetworkModule` (modules/NetworkModule.java:9), though its env var is `MAIN_MODULE_APP_PORT` (builders/env/modules/NetworkModuleBuilder.java:63) |
| `ModuleManager.getVaultConfigurations().VAULT_USE` | `getVaultModule().VAULT_USE` |
| `ModuleManager.getClientsConfigurations()` | `getClientsModule()` |
| `new TerminalProgressRunner(controller)` + `LxTerminalProgress*` types | `TerminalProgressRunnerModule` + `LxProgressControllerInt`/`LxProgressSessionInt`/`LxProgressTaskInt` |
| `LxAppStarterInt.processing()` | unchanged contract (`void processing()`); infra-plane's `processingWithResult()` is its own addition and can stay |

Env-var equivalent of old `CORE_AUTO_START`: `MAIN_MODULE_CORE_AUTO_START`
(docs/2.0.0/arguments/main/MAIN_MODULE_CORE_AUTO_START.md). infra-plane's `Main.main`
bootstrap call shape is otherwise identical (migration.md checklist item 10).

`LxTerminalInt` (implemented by `TerminalModule`) exposes `placeCommand`/`replaceCommand`/
`removeCommand`/`invokeCommand`/`interruptActiveCommand`, all returning
`ProcessingResult<Boolean>` (interfaces/LxTerminalInt.java:13–27; TerminalModule.java:104–200) —
infra-plane's `L1CommandSetter` calls them as statements, which still compiles, but return values
are now ignorable `ProcessingResult`s (consider checking them).

---

## 5. File-logging session tree — deployment impact

- Controlled by unchanged `FILE_LOGGING_ENABLED` + `FILE_LOGGING_BASE_DIRECTORY` (still required
  when enabled; invalid values now fail the config build — docs/2.0.0/logging/file-logging.md:30–32)
  plus unchanged `FILE_LOGGING_MODE` (`ALL_IN_ONE`/`PER_TYPE`/`MIXED`),
  `FILE_LOGGING_ALL_IN_ONE_FILE_NAME`, `FILE_LOGGING_TERMINAL_CAPTURE`,
  `FILE_LOGGING_TERMINAL_SESSION_FILE_NAME`, and the six `FILE_LOGGING_<STATUS>_OUT_PUT` toggles.
- **What breaks for existing deployments**: any tooling/scripts/log-shippers keyed on the old flat
  layout (`<base>/<run>/core.log` or `<base>/<run>-N/…`) must be updated to the two-level tree
  (`<base>/<app-session>/<date-session>/…`, active dir literally named `current-run`). Old `<run>`
  directories are auto-recognized and migrated to `!yyyy.MM.dd-NN` on next startup
  (CHANGELOG.md:209–213; logging/README.md:41–43). `current-run` is a portable name (no Windows
  reserved-char issue).
- infra-plane has no docker env templates carrying `FILE_LOGGING_*` in-repo (only
  `expl/environment/infra-plane-performance.env.example` with `INFRA_PLANE_*` vars), so the break is
  in external deployment configs, not the repo.
- `$ rb-modules` now rebuilds file logging through the registry; lifecycle-var changes restart
  file logging with a fresh session tree (logging/file-logging.md:43–51).

---

## 6. infra-plane core API usage — rename/remove cross-check

Full import inventory of `infra-plane/src` (75 Java files; grep of `import io.github.dp3510.core.*`):

| Core symbol used by infra-plane | 2.0.0 status | Affected files |
|---|---|---|
| `tools.debugging.ProcessingResult` + `LogStatus` (112 imports) | **unchanged** | everywhere |
| `core.main.ModuleManager` (19 imports) | **package move** → `core.core.ModuleManager`; accessor renames per §1.10 | Main.java, L2AppStarterImpl.java, AdditionalDataLoadController_Impl.java, all loaders, L1CommandSetter.java, MongoDBSetter.java, InfraPlanePerformanceConfigurations(Builder), QuickEntitiesAccess.java, Base_Service.java, all `*RepositoryImpl.java`, tests |
| `tools.Output` (10) | unchanged (`Output.printSection`, `Output.formatSection` kept — tools/Output.java) | commands |
| `tools.Environment` (8) | **renamed** `EnvironmentModule`; `ModuleManager.getEnvironment()` now returns `LxEnvironmentInt` — field/param types must change | Main.java, L2AppStarterImpl.java, AdditionalDataLoadController_Impl.java, all 4 loaders, InfraPlanePerformanceConfigurationsBuilder.java, tests |
| `interfaces.LxNonInteractiveCommandInt` (8) | unchanged (re-based on `LxExecutableInt`, still `void processing()`) | all commands |
| `secrets.SecretManager` (5) | **renamed** `SecretManagerModule`; accessor returns `LxSecretStoreInt`; `SecretManager.SecretAction` → `LxSecretStoreInt.SecretAction` | Main.java (clearSecrets), MongoDBSecrets_EnvLoader, AdditionalVautlSecrets_EnvLoader, AdditionalSecrets_Loader, MongoDBSetter.java:76–82 |
| `interfaces.LxCommandInt` (5) | unchanged contract | commands |
| `configs.VaultConfigurations` (3) | → `modules.VaultModule` + `getVaultModule()` | MongoDBSecrets_EnvLoader.java:249, AdditionalVautlSecrets_EnvLoader.java:313, AdditionalSecrets_Loader.java:417 |
| `tools.security.Sensitive` (2) | unchanged package/name | Service_Model.java:15, Token_Model.java:15 |
| `terminal.Terminal` (2) | → `terminal.TerminalModule` | Main.java:57, L1CommandSetter.java |
| `tools.progress.TerminalProgressRunner` (1) | → `TerminalProgressRunnerModule` | L2AppStarterImpl.java:13,43 |
| `interfaces.LxTerminalProgressTaskInt`/`LxTerminalProgressInt`/`LxTerminalProgressControllerInt` (3) | renamed to `LxProgressTaskInt`/`LxProgressSessionInt`/`LxProgressControllerInt` | L2AppStarterImpl.java:6–8,38,45,48 |
| `tools.Parse` (1) | unchanged (`Parse.toSha256` — tools/Parse.java) | AuthHashSupport.java:23,42 |
| `tools.debugging.LogOutput` (1) | → `LogOutputModule` (`printCommandOutput` kept, LogOutputModule.java:160) | L1HelpCommand.java:10,58 |
| `tools.adapters.VaultServerAdapter` (1) | → `VaultServerAdapterModule`; `fetchSecrets(HttpClient, LxSecretStoreInt, String, String)` signature now takes `LxSecretStoreInt` (VaultServerAdapterModule.java:25–30) | AdditionalSecrets_Loader.java:339,432–435 |
| `terminal.available_commands.main.HelpCommand` (1) | unchanged (`fetchCommandText()` kept, HelpCommand.java:78) | L1HelpCommand.java |
| `main.CoreBootstrap` (1) | → `core.CoreBootstrapModule` | Main.java:13,30 |
| `lifecycle.ShutdownController` (1) | → `lifecycle.ShutdownControllerModule` | Main.java:12,39,50,60,68 |
| `interfaces.LxDataLoadControllerInt` (1) | **signature change**: methods must return `ProcessingResult<Boolean>` — infra-plane's `void loadEnvData()` overrides won't compile; merge `*WithResult` methods into the interface names | AdditionalDataLoadController_Impl.java |
| `interfaces.LxAppStarterInt` (1) | unchanged (`void processing()`) | L2AppStarterImpl.java:17 |
| `configs.NetworkConfigurations` (1) | → `modules.NetworkModule` + `getNetworkModule()` | MongoDBSetter.java:29,43,103–134 |
| `configs.ClientsConfigurations` (1) | → `modules.ClientsModule` + `getClientsModule()` | AdditionalSecrets_Loader.java:337,348 |
| `ModuleManager.getMainConfigurations()` (Base_Service.java:11–13) | → `getMainModule()`; `getNetworkConfigurations().APP_PORT` → check owner module (likely `MainModule.APP_PORT` under `MAIN_MODULE_APP_PORT`) | Base_Service.java |
| `ModuleManager.addModule(Class,T)` / `requireModule` / `getAdditionalModules` / singular `add/removeAdditionalModule` | all still exist with same signatures (ModuleManager.java:255–330) | repositories, QuickEntitiesAccess, InfraPlanePerformanceConfigurations, tests |

Not used by infra-plane (no action): `HttpRequestSender`/`tools.other`, `Command_Setter`,
`VaultServerAddapter`, plural additional-module APIs, builder `processing()` entry points,
`LxModuleBuilderControllerInt`, execution/perf packages.

Env vars infra-plane reads itself (`MONGO_DB_*`, `INFRA_PLANE_*`, `ADDITIONAL_VAULT_*`,
`SERVICES_*`, `CONFIGS_*`, `TOKENS_*`) are parsed via `LxEnvironmentInt.parseX` — unaffected by the
rename, but deployments must rename the 13 core-owned vars listed in §1.8.

---

## Implementation implications for planners

1. Mechanical rename pass is large but shallow: ~19 `ModuleManager` import sites, ~8 `Environment`
   type sites, 5 `SecretManager` sites, config-type getters in `MongoDBSetter`,
   `Base_Service`, loaders, `Main`, `L2AppStarterImpl`, `L1CommandSetter`, plus tests
   (`Environment.of` → `EnvironmentModule.of`, `ModuleManager` package).
2. `L2AppStarterImpl` needs the progress-interface rename and `TerminalProgressRunnerModule`;
   its `LxAppStarterInt.processing()` contract is unchanged, so the layer-start shape survives.
3. `AdditionalDataLoadController_Impl` must be reshaped to the new
   `LxDataLoadControllerInt` (`ProcessingResult<Boolean>` on all four methods) — the existing
   `*WithResult` methods are already the right bodies; merge names.
4. `AdditionalSecrets_Loader` switches `VaultServerAdapter` → `VaultServerAdapterModule` and
   `SecretManager` → `LxSecretStoreInt`; `MongoDBSetter`'s `SecretManager.SecretAction` anonymous
   classes become `LxSecretStoreInt.SecretAction`.
5. Repo parity work (separate from API migration): infra-plane's own `additional_modules/configs/*`
   are static-field config holders (`MongoDBConfgurations`, `EndPointConfigurations`,
   `InfraPlanePerformanceConfigurations`) — the "same mode as core" goal likely means converting
   these to `modules/` `XModule` POJOs + `builders/env/modules/` builders registered in
   `BuilderRegistry`, per module-orientation naming rules.
6. New-feature adoption candidates (per STATUS "FULL latest-feature adoption"): execution engine
   for reload/purge/batch workloads; `PERF_*` tuning for the universal repository's chunked ops;
   `$ exe-*`/`$ log-*` commands come free; consider typed `addModule` registration (already used by
   repositories) over the remaining string-keyed `infra-plane-performance-config`.

## Contradictions, risks, and open questions

- **Core branch**: STATUS says core 2.0.0 was "built from core `main`", but the core repo's `dev`
  branch holds `2.0.0-beta-01-SNAPSHOT` (`core/pom.xml:10`); `main` is still 1.5.x. The `~/.m2`
  snapshot presumably came from `dev`. Confirm which ref CI/release will use (core repo rule:
  dev-first, promote to main only after green CI).
- **`APP_PORT` ownership — resolved**: `APP_PORT` remains a `NetworkModule` field
  (modules/NetworkModule.java:9) read via `getNetworkModule().APP_PORT`; only its env var was
  renamed to `MAIN_MODULE_APP_PORT` (NetworkModuleBuilder.java:63, default 8080). infra-plane's
  `getNetworkConfigurations().APP_PORT` → `getNetworkModule().APP_PORT` is a straight rename.
- **`$ rb-modules` vs L2 loaders**: core rebuild covers only core's 9 module builders + 3 HTTP
  client builders (ModuleBuilderControllerModule.java:52–64,328–336). infra-plane's env loaders
  (`MongoDBConfigurations_EnvLoader`, secret loaders) are NOT re-run by `$ rb-modules` — runtime
  `$ env-edit` of `MONGO_DB_*`/`INFRA_PLANE_*` vars will not take effect unless infra-plane adds its
  own rebuild path or registers builders in `BuilderRegistry`. Flag for planning.
- **`LxAppStarterInt` has no core implementor** and remains `void processing()`; infra-plane's
  `processingWithResult()` is a local extension — decide whether to keep it or adopt
  `LxExecutableInt.execute()`.
- **Terminal command return values**: `placeCommand`/`replaceCommand` now return
  `ProcessingResult<Boolean>`; infra-plane ignores them today (L1CommandSetter). Ignoring is legal
  Java but loses failure reporting — recommend checking per DP-3510 style.
- **Secrets lifecycle**: `Main.clearSecrets()` removes `KEY_STORE_PWD`/`TRUST_STORE_PWD` after
  Spring start; with `LxSecretStoreInt` the `remove` returns `ProcessingResult<Boolean>` — same
  call shape, verify `SecretManagerModule.remove` semantics unchanged (secrets/SecretManagerModule.java:88).
- File-logging layout change affects any external log collection/rotation for infra-plane
  deployments; no in-repo templates found, but `docker/` only has a README — check deployment repos
  outside this workspace if they exist.

## Sources inspected

Core repo (`/home/main/Projects/Repositories/own/sdks/core`, branch `dev`):
- `CHANGELOG.md` (full, 394 lines)
- `docs/2.0.0/migration.md` (full, 510 lines)
- `docs/2.0.0/getting-started.md`, `integration/lx-layers.md`, `integration/modules.md`,
  `integration/interfaces.md`, `architecture/module-orientation.md`
- `docs/2.0.0/logging/{README,file-logging,per-task-logs}.md`, `execution/{README,observability}.md`,
  `usage/{execution-quickstart,performance-tuning,configuration}.md`, `network/{README,error-model}.md`,
  `performance/{README,perf-module}.md`, `arguments/file-logging/FILE_LOGGING_TASK_LOGS_ENABLED.md`,
  `arguments/file-logging/FILE_LOGGING_TASKS_DIRECTORY_NAME.md`
- Source: `core/{ModuleManager,CoreBootstrapModule,CoreStarterModule,ModuleManagerModule,
  BuilderRegistry,ModuleFactoryRegistry}.java`, `interfaces/` (all `Lx*Int` read for relevant
  contracts), `setters/CommandSetterModule.java`, `builders/ModuleBuilderControllerModule.java`,
  `builders/env/modules/*`, `modules/{MainModule,ExecutionModule,...}.java`,
  `tools/{EnvironmentModule,Output,Parse}.java`, `tools/network/*`,
  `tools/progress/TerminalProgressRunnerModule.java`, `tools/adapters/VaultServerAdapterModule.java`,
  `tools/debugging/{ProcessingResult,LogOutputModule}.java`, `secrets/SecretManagerModule.java`,
  `lifecycle/ShutdownControllerModule.java`, `terminal/{TerminalModule,LxTerminalInt,
  available_commands/main/HelpCommand}.java`, `loaders/DataLoadControllerModule.java`
- `expl/consumer-maven/src/main/java/consumer_example/Main.java`, `expl/environment/*.env.example`

infra-plane repo (`/home/main/Projects/Repositories/own/apps/infra-plane`, branch `dev`):
- `infra-plane/pom.xml`, `Main.java`, `L2AppStarterImpl.java`,
  `AdditionalDataLoadController_Impl.java`, `L1CommandSetter.java`, all 4 loaders,
  `MongoDBSetter.java`, `MongoDBConfgurations.java`, `InfraPlanePerformanceConfigurations(Builder).java`,
  `Base_Service.java`, `QuickEntitiesAccess.java`, `AuthHashSupport.java`, command classes,
  repository `addModule` usages, all test files' core imports; `expl/environment/
  infra-plane-performance.env.example`; `plan/core-2.0-release/STATUS.md`.
