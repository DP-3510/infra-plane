# Ecosystem research — core 2.0.0-beta-01 migration for infra-plane

Researcher artifact for initiative `core-2.0-release`. Read-only survey of the DP-3510 ecosystem as of 2026-12-15. All paths are absolute; `:line` references are to the checked-out `dev` branch (except infra-plane-integration-sdk, checked out on `main`).

## 1. Mandate and scope

Mandate: determine which sibling repos already run core `2.0.0-beta-01-SNAPSHOT`, how the migrated SDK adapted to the core 2.0 module architecture, what the SDK exposes to infra-plane, how siblings handle logging/terminal/progress/secrets/MongoDB, what "release mode" means in this ecosystem, and what breaks if infra-plane moves to core 2.0.0 while SDK clients stay on 1.5.1.

Authorized read-only roots inspected: `sdks/core`, `sdks/infra-plane-integration-sdk`, `sdks/core-test-layer`, `apps/market-data-collector`, `apps/feature-engine`, `apps/quant-research-engine`, `apps/binance-data-collector`, plus the target repo `apps/infra-plane` (read-only except this artifact).

## 2. Confirmed facts

### Q1 — Which repos depend on which core version

| Repo | Artifact version | core dep | SDK dep | Evidence |
|---|---|---|---|---|
| `sdks/core` (`core/core/pom.xml`) | `2.0.0-beta-01-SNAPSHOT` | — (is core) | — | `core/core/pom.xml:10` |
| `sdks/infra-plane-integration-sdk` | `2.0.0-beta-01-SNAPSHOT` | `2.0.0-beta-01-SNAPSHOT` | — | `infra-plane-integration-sdk/pom.xml:9,73-74` |
| `sdks/core-test-layer` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `core-test-layer/pom.xml:9,43-50` |
| `apps/market-data-collector` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `market-data-collector/pom.xml:16,40-47` |
| `apps/feature-engine` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` (+ two more `1.5.1` deps, likely market-data-sdk/quant-sdk) | `feature-engine/pom.xml:16,44-63` |
| `apps/quant-research-engine` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` (+ two more `1.5.1` deps) | `quant-research-engine/pom.xml:16,40-59` |
| `apps/binance-data-collector` | `1.0-SNAPSHOT` | `core:1.0-SNAPSHOT` (legacy lineage, not the `io.github.dp-3510` line) | — | `binance-data-collector/pom.xml:19,35-36` |
| `apps/infra-plane` (target) | `1.5.1-beta-01-SNAPSHOT` | `1.5.1-beta-01-SNAPSHOT` | **none** | `infra-plane/pom.xml:17,41-42`; full dep list at `infra-plane/pom.xml:39-64` (core, jackson-databind, spring-boot-starter-web, mongodb-driver-sync, junit-jupiter) |

**Only the SDK is on core 2.0.0.** Every application repo — including infra-plane — is still on the 1.5.1 line. `binance-data-collector` is a legacy artifact on an unrelated `core:1.0-SNAPSHOT` coordinate and is not part of the 1.5.x/2.0.x ecosystem.

Local Maven state (`~/.m2/repository/io/github/dp-3510/`): `core` has `1.4.0`, `1.5.0`, `1.5.1-beta-01`, and `2.0.0-beta-01-SNAPSHOT` installed; `infra-plane-integration-sdk` has **only** `1.5.1-beta-01-SNAPSHOT` installed — the 2.0.0 SDK has not been `mvn install`ed yet. This matches the STATUS note that core 2.0.0 was installed locally.

### Q2 — How the SDK adapted to core 2.0 (the only migrated consumer; canonical pattern)

The SDK migration happened in git history on its `main` branch: commit `189c5cb` "Bumped core dependency to 2.0.0-beta-01-SNAPSHOT and migrated SDK to core 2.0.0 module APIs", followed by `4a53852` (tests), `ea347ef`/`dcbe6a2` (docs/version), merged as `1c72aab` "Merged 2.0.0-beta-01". The SDK repo's checked-out branch is `main`; its AGENTS.md mandates dev-first for public repos, so the merge to `main` already happened — presumably after a green `dev` CI run.

Canonical L1 bootstrap on core 2.0 (`sdks/infra-plane-integration-sdk/.../main/L1AppStarter.java`):

- `implements LxAppStarterInt` (interface still only declares `void processing()` — `core/interfaces/LxAppStarterInt.java:5-7`); the class adds its own `processingWithResult()`.
- Starts core via `new CoreStarterModule(null, environment).processingWithResult()` — `L1AppStarter.java:42-43`. `CoreStarterModule` lives in `io.github.dp3510.core.core` (was `core.main.CoreStarter`).
- Wraps its own steps in `TerminalProgressRunnerModule.processing("l1-bootstrap", 6, LxProgressTaskInt)` using `ModuleManager.getTerminalProgressController()` → `LxProgressControllerInt`, session type `LxProgressSessionInt` — `L1AppStarter.java:48-55`. Note the 3-arg overload (no description); the 4-arg overload with `progressDescription` also exists (`core/tools/progress/TerminalProgressRunnerModule.java:64-77`).
- Milestone logs `<=== L1 INFRA-PLANE-INTEGRATION-SDK STARTED ===>` / `... LAYER LOGS ENDS HERE ===>` at `LogStatus.MESSAGE` — `L1AppStarter.java:61,115`.
- Honors `MainModule.CORE_AUTO_START` before building additional modules — `L1AppStarter.java:64-70`.
- Registers shared objects via the **singular** `ModuleManager.addAdditionalModule(key, obj)` returning `boolean` — `L1AppStarter.java:83-92` (adapter key `"infra-plane-adapter"`).

Configs→modules migration pattern in the SDK:

- **No `*Configurations` classes remain.** The one config POJO is `modules/InfrastructureModule.java`: `public final` UPPER_SNAKE fields, no-arg ctor with `"not-set"`/`false`/`0` defaults and `ARE_SET=false`, full ctor sets `ARE_SET=true` — same shape the old `*Configurations` classes had, just renamed `*Module` (matching core's own `configs.XConfigurations` → `modules.XModule` rename, migration.md §3.1).
- Builders live under `builders/env/modules/` — `builders/env/modules/InfrastructureModuleBuilder.java`. It parses env vars through `LxEnvironmentInt` (`environment.parseBoolean/parseString/parsePort`), collects all `ProcessingResult`s, returns `ProcessingResult<InfrastructureModule>` from `processing()`; a private `tryToLoad()` returns the module or `null`. Package `builders.env.modules` mirrors core's `builders.env.modules.*ModuleBuilder` (migration.md §2).
- `builders/L1ModuleBuilderController.java:28-47` — `buildAdditionalModules()` builds each module via its builder, registers results with `ModuleManager.addAdditionalModule("infrastructure-module", ...)`, and registers plain-object modules directly (`"infra-plane-response-parser"` → `new ResponseHandler()`).
- `modules/EndPointModule.java` is a constants-only class (static final endpoint strings) — the SDK's parallel of infra-plane's `EndPointConfigurations`.

Command registration on 2.0 (`setters/L1CommandSetter.java`):

- `ModuleManager.getTerminal()` now returns `TerminalModule` (`core/terminal/TerminalModule.java`); commands are placed via `terminal.placeCommand("$ x", cmd)` / `terminal.replaceCommand("$ help", cmd)`, each returning `ProcessingResult<Boolean>` — `L1CommandSetter.java:22,56,72,77,93`.
- Setter is grouped into private per-group methods (`setMainCommands`, `setStatusCommands`, `setModulesAndSecretsManagementCommands`) each returning `ProcessingResult<Boolean>`.
- There is **no** `CommandSetterModule` usage in the SDK — app-layer setters remain plain classes; `core.setters.CommandSetterModule` is core's own internal setter.

Data loading on 2.0 (`loaders/L1DataLoadController.java`):

- `loadEnvSecrets()` → `InfrastructureSecretsEnvLoader(environment).processing()`; `loadRemoteSecrets()` → `VaultSecretsEnvLoader` then `InfrastructureSecretsLoader` — `L1DataLoadController.java:27-51`. (Note: SDK loaders are app-owned classes, not core's `*EnvLoaderModule`s.)

Execution/performance/network module adoption: **none.** The SDK uses only core defaults plus its own `InfrastructureModule`; it does not touch `EXECUTION_MODULE_*`, `PERF_*`, or `ModuleManager.getNetworkClient()`. No sibling app has adopted them either (no app is on 2.0 yet).

Core's own consumer example confirms the minimal bootstrap: `core/expl/consumer-maven/src/main/java/consumer_example/Main.java` uses `CoreBootstrapModule.builder().appVersion("example").environment(EnvironmentModule.of(map)).startTerminal(false).build().start()`.

### Q3 — SDK target version and what infra-plane must match

- SDK is already on `2.0.0-beta-01-SNAPSHOT` with `core:2.0.0-beta-01-SNAPSHOT` (`infra-plane-integration-sdk/pom.xml:9,73-74`). A "2.0.0-compatible SDK" exists — it IS the current SDK source; it just hasn't been `mvn install`ed to `~/.m2` under the 2.0.0 version yet.
- **infra-plane does not depend on the SDK at all.** Its pom (`infra-plane/pom.xml:39-64`) lists only `io.github.dp-3510:core`, jackson, spring-boot-starter-web, mongodb-driver-sync, junit. No `infra_plane_integration_sdk` import exists anywhere in `infra-plane/src` (verified by grep). infra-plane is the *server* the SDK talks to; the coupling is the HTTP wire contract, not a Maven dependency.
- Wire contract check: infra-plane serves endpoints from its own `additional_modules/configs/EndPointConfigurations.java` (e.g. `ROOT_END_POINT="/infra-plane"` line 9, universal CRUD lines 65-72+). SDK's `modules/EndPointModule.java` defines the client side. Diffing the quoted path literals shows identical paths except infra-plane extras (`/services`, `/status`, `/fetch-owned-list`) that the SDK doesn't call — i.e. the API surface the SDK uses is unchanged between SDK 1.5.1 and 2.0.0. **Keeping endpoint paths and JSON payload shapes stable preserves mixed-version client/server compatibility.**

### Q4 — How siblings/core handle the four subsystems

**File logging session tree (core 2.0):** restructured to a two-level tree `<base>/<app-session>/<date-session>/` with in-progress `current-run`, `!`-prefixed recovered sessions, and a `tasks/` subdirectory for per-task `<task>.log`/`<task>.perf.log` when the execution engine runs — `core/docs/2.0.0/migration.md:343-347`, `docs/2.0.0/logging/file-logging.md`. New env vars `FILE_LOGGING_TASK_LOGS_ENABLED`, `FILE_LOGGING_TASKS_DIRECTORY_NAME`; new commands `$ log-sessions` and reworked `$ log-audit` (migration.md §6-7). `FILE_LOGGING_*` var names themselves are unchanged (minimal-prefix rename rule, migration.md §6).

**Terminal daemon mode:** `ModuleManager.initTerminal(boolean daemonThread)` / `new TerminalModule(daemonThread)` — `core/core/ModuleManager.java:845-860`, `core/terminal/TerminalModule.java:41-53`. Default is non-daemon `terminal-thread` keeping the JVM alive (`docs/2.0.0/terminal/README.md:5,25,34`; `docs/2.0.0/known-issues.md:47-53`). market-data-collector (still 1.5) shows the app-side pattern: env `MARKET_DATA_COLLECTOR_TERMINAL_DAEMON` parsed via `environment.parseBoolean(KEY, false)` then `ModuleManager.initTerminal(flag)` — `market-data-collector/Main.java:22-35`. infra-plane currently calls no-arg `ModuleManager.initTerminal()` → non-daemon (`infra-plane/Main.java:43`).

**Progress reporting:** `TerminalProgressRunnerModule.processing(name, totalSteps[, description], LxProgressTaskInt)` — `core/tools/progress/TerminalProgressRunnerModule.java:64-77`. Interface renames: `LxTerminalProgressInt`→`LxProgressSessionInt`, `LxTerminalProgressControllerInt`→`LxProgressControllerInt`, `LxTerminalProgressTaskInt`→`LxProgressTaskInt` (migration.md §5.1); `ModuleManager.getTerminalProgressController()` returns `LxProgressControllerInt` (ModuleManager.java:460). Nested bars: `startProgress`/`startStepProgress` auto-attach to the innermost live session (per project rule; implemented in `tools/progress/*` modules incl. `NestedTerminalProgressSessionRendererModule`). `TerminalProgressSupport` (named in the global style rule) does **not** exist as a class in core 2.0 — the runner/controller modules are the mechanism.

**Secrets/vault:** `ModuleManager.getSecretManager()` returns `LxSecretStoreInt` (implemented by `secrets.SecretManagerModule`) — `ModuleManager.java:333`, `interfaces/LxSecretStoreInt.java`. Methods: `put`, `exist`, `get` (returns `ProcessingResult<char[]>`), `remove`, `keySet`, `clear`, `use`, `useAndClear`, nested `SecretAction` interface (was `SecretManager.SecretAction`). Vault side: `VaultModule` (was `VaultConfigurations`), env loader `VaultSecretsEnvLoaderModule`, remote `NetworkSecretsLoaderModule`, adapter `tools.adapters.VaultServerAdapterModule`. infra-plane's current usages that must be rewritten: `SecretManager`/`SecretManager.SecretAction` (`MongoDBSetter.java:59,72-82`, `AdditionalVautlSecrets_EnvLoader.java:35`, `MongoDBSecrets_EnvLoader.java:29,66`, `AdditionalSecrets_Loader.java:77,98`, `Main.java:87-95`), `VaultConfigurations` (`AdditionalVautlSecrets_EnvLoader.java:44`, `MongoDBSecrets_EnvLoader.java:89`, `AdditionalSecrets_Loader.java:91`), `ClientsConfigurations` (`AdditionalSecrets_Loader.java:22`), `VaultServerAdapter` (`AdditionalSecrets_Loader.java:106`).

**MongoDB:** infra-plane is the **only** repo using `mongodb-driver-sync` (`infra-plane/pom.xml:56-58`). No sibling app or the SDK uses the Mongo driver; quant-research-engine only references Mongo collection names in a dev-test comment (`NextGenPersistenceDevTest.java:1165`). infra-plane's `MongoDBSetter` builds `MongoClient`/SSLContext itself from `NetworkConfigurations` keystore/truststore fields (`MongoDBSetter.java:43,103-134`) — on 2.0 those become `NetworkModule` fields via `ModuleManager.getNetworkModule()`.

### Q5 — "Release mode" conventions

- **core/RELEASING.md** (510-line-class doc, actually ~120 lines shown): manual maintainer release only; no automation, no credentials in repo. Current artifact `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`. Validation: `mvn -B -ntp -f core/pom.xml clean verify` then unsigned release-shape `mvn -B -ntp -f core/pom.xml -Prelease -Dgpg.skip=true clean verify`; expected artifacts main/sources/javadoc jars; real publish is `mvn ... -Prelease clean deploy` after maintainer prerequisites (Central namespace `io.github.dp-3510`, GPG key, token in private settings.xml). Explicit warning: SNAPSHOT ≠ release; version decision deferred; Maven Central immutable.
- **SDK/RELEASING.md**: same template, artifact `io.github.dp-3510:infra-plane-integration-sdk:2.0.0-beta-01-SNAPSHOT`.
- **infra-plane/RELEASING.md** already exists in the same template but still says `1.5.1-beta-01-SNAPSHOT`.
- **feature-engine/RELEASING.md**: private-repo variant — internal `-SNAPSHOT` installs only, CHANGELOG milestones, no public registry.
- **Branch/versioning conventions**: public repos (core, SDK) mandate dev-first: all changes on `dev`, merge to `main` only after green GitHub CI on `dev` (AGENTS.md in both repos; also injected as always-on rules). quant-research-engine AGENTS.md adds the publication convention: approved publishing = split logical commits on `dev`, push, PR; merge to `main` only on explicit request. Versioning: coordinated `-SNAPSHOT` lines per repo (`1.5.1-beta-01-SNAPSHOT` → `2.0.0-beta-01-SNAPSHOT` for core/SDK; apps stayed `1.5.1-beta-01-SNAPSHOT`).
- **Repo layout parity** ("same mode as core/sdk"): root OSS files — LICENSE (GPLv2 for public repos), NOTICE, CHANGELOG.md, CODE_OF_CONDUCT.md, CONTRIBUTING.md, SECURITY.md, STYLE_GUIDE.md, RELEASING.md, README.md, AGENTS.md; `docs/<version>/` tree; `expl/` examples + `expl/environment/*.env.example`; `docker/`; `.github/` templates+CI; buildable project in a same-named subdirectory (`core/core/pom.xml`, `infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml`, `infra-plane/infra-plane/pom.xml` — infra-plane already matches this). infra-plane currently has `docs/1.5.1/` only; core uses `docs/2.0.0/` with subdirs `arguments/ components/ conventions/ execution/ integration/ logging/ network/ performance/ terminal/ usage/`.

### Q6 — Cross-repo constraints

- infra-plane's only ecosystem dependency is `core` (no SDK dep — `infra-plane/pom.xml:39-64`). Moving infra-plane to `core:2.0.0-beta-01-SNAPSHOT` does **not** affect SDK compilation (SDK doesn't depend on infra-plane either — dependency direction is SDK→core only).
- SDK clients stay on `core:1.5.1` + `sdk:1.5.1-beta-01-SNAPSHOT`. Those resolve today only because `~/.m2` still contains the **frozen** `infra-plane-integration-sdk:1.5.1-beta-01-SNAPSHOT` artifact — the SDK source no longer produces that version (pom is `2.0.0-beta-01-SNAPSHOT`). market-data-collector, feature-engine, quant-research-engine, and core-test-layer will keep building against the stale local snapshot, but **the 1.5.1 SDK can never be rebuilt or patched again** from source; any SDK fix requires either a 1.5.1-branch rebuild or migrating the client.
- core-test-layer (`core-test-layer/pom.xml:43-50`) tests the SDK; it is pinned to sdk `1.5.1-beta-01-SNAPSHOT` and will silently keep testing the stale artifact — flag for the plan.
- Mixed-artifact hazard (migration.md §10.12, Appendix A): never let `core:1.5.1` and `core:2.0.0` coexist on one classpath; different binary names, no shims.
- Wire compatibility is the real cross-version contract: infra-plane on core 2.0.0 serving SDK-1.5.1 clients is fine **iff** endpoint paths, HTTP methods, and JSON payload shapes are unchanged. Verified: endpoint literals match (Q3); payload models (`models/token/Token_Model`, etc.) are infra-plane-owned and independent of core version.
- Env-var surface: infra-plane's own vars (`MONGO_DB_*`, `ADDITIONAL_VAULT_*`, `INFRA_PLANE_*`, `*_COLLECTION_NAME`) are app-owned and unaffected. But any deployment env relying on renamed core vars (`APP_NAME`→`MAIN_MODULE_APP_NAME`, `APP_PORT`→`MAIN_MODULE_APP_PORT`, `CORE_AUTO_START`→`MAIN_MODULE_CORE_AUTO_START`, `IS_APP_ACTIVE`→`MAIN_MODULE_IS_APP_ACTIVE`, `INFO_OUT_PUT`→`DEBUGGING_MODULE_INFO_OUT_PUT`, etc. — full table migration.md §6) must be updated; infra-plane's repo contains no such `.env` examples (only `expl/environment/infra-plane-performance.env.example`), so impact is on deployment configs outside the repo.

## 3. Implementation implications for planners

1. **The migration guide already exists and is authoritative**: `sdks/core/docs/2.0.0/migration.md` (510 lines) — package moves (§2), complete rename inventory (§3), `ModuleManager` accessor table (§4), interface changes (§5), env-var renames (§6), command deltas (§7), removed APIs (§8), consumer checklist (§10). infra-plane should follow §10 step-by-step; no guesswork needed for core API mapping.
2. **infra-plane will not compile against core 2.0.0 at all** — the old classes are gone, not deprecated (verified: no `core/main/`, `core/configs/`, `core/tools/Environment.java`, `core/terminal/Terminal.java`, `core/secrets/SecretManager.java`, `core/lifecycle/ShutdownController.java`, `TerminalProgressRunner` under `core/core/src/main`). Every `io.github.dp3510.core.*` import in infra-plane (29 distinct imports; counts in research notes) needs rewriting per migration.md §2-§5.
3. **Concrete infra-plane rewrite surface** (evidence in Q4/Q6): `Main.java` (CoreBootstrap→CoreBootstrapModule, Environment→LxEnvironmentInt/EnvironmentModule, ShutdownController→ShutdownControllerModule, SecretManager→LxSecretStoreInt, Terminal→TerminalModule); `L2AppStarterImpl.java` (LxTerminalProgress*→LxProgress*, TerminalProgressRunner→TerminalProgressRunnerModule, Environment type); `AdditionalDataLoadController_Impl.java` (`LxDataLoadControllerInt` now requires `ProcessingResult<Boolean>` returns — the `*WithResult` variants already exist, just flip the overrides); `L1CommandSetter.java` (Terminal→TerminalModule); `MongoDBSetter.java`, `AdditionalVautlSecrets_EnvLoader.java`, `MongoDBSecrets_EnvLoader.java`, `AdditionalSecrets_Loader.java` (config getters + SecretManager/VaultServerAdapter renames); `Base_Service.java:13` (`getMainConfigurations().APP_NAME`→`getMainModule()`, `getNetworkConfigurations()`→`getNetworkModule()`); `L1HelpCommand.java:58` (`LogOutput`→`LogOutputModule`). Tests import `core.main.ModuleManager`, `core.tools.Environment` too.
4. **App-level `*Configurations` classes** (`EndPointConfigurations`, `InfraPlanePerformanceConfigurations`, `MongoDBConfgurations`) are infra-plane-owned; core does not force a rename. For "same mode as core/sdk" parity the natural mapping is `*Module` + builders under `additional_modules/configs/builders/env/modules/` (mirroring SDK's `builders/env/modules/`), but this is a design decision for planning, not a compile requirement.
5. **Adoptable new core 2.0 features** for the "FULL latest-feature adoption" goal (STATUS.md): execution engine (`ModuleManager.getExecutionManager()`, `EXECUTION_MODULE_*`), perf-module (`getPerfModule()`, `PERF_*` — relevant since infra-plane already has `InfraPlanePerformanceConfigurations` that could map onto `PerformanceTuningModule`), universal network client (`getNetworkClient()` — infra-plane currently uses raw MongoDB driver + Spring, may not need it), file-logging session tree + per-task logs, `$ log-sessions`/`$ log-audit`/`$ exe-stats`/`$ exe-status` commands, `BUILD_*`/`rb-modules` rename (`$ rb-config`→`$ rb-modules` if infra-plane exposes it — check its L1CommandSetter).
6. **Release-mode checklist for infra-plane** (from core/SDK RELEASING.md + STATUS decisions): bump pom to `2.0.0-beta-01-SNAPSHOT`, `mvn -B -ntp -f infra-plane/pom.xml clean verify`, update RELEASING.md current-status line, CHANGELOG.md entry, docs tree (`docs/2.0.0/`), env examples, dev-first branch rule once public (mirror core AGENTS.md), `plan/` never committed.
7. **Do not break the wire contract**: keep `EndPointConfigurations` paths and JSON shapes identical so SDK-1.5.1 clients (market-data-collector, feature-engine, QRE) keep working against the migrated server.

## 4. Contradictions, risks, and open questions

- **SDK 1.5.1 artifact is frozen in `~/.m2` only.** Sibling apps and core-test-layer pin `infra-plane-integration-sdk:1.5.1-beta-01-SNAPSHOT`, which the SDK repo can no longer produce. If `~/.m2` is cleaned, all four consumers fail to resolve. Whether a `1.5.1` maintenance branch/tag exists in the SDK repo was not verified (only `main`/`dev`/`origin/*` branches seen; git tags not checked — recommend `git tag`/`git branch -a` check during planning).
- **SDK repo is checked out on `main`** while its AGENTS.md mandates dev-first; the 2.0.0 merge (`1c72aab`) is already on `main`. Whether CI ran green on `dev` first is not verifiable locally — noted, not blocking.
- **infra-plane does not consume the SDK**, so "what API must infra-plane match" reduces to the HTTP contract + shared env-var names — both verified stable. If the initiative later wants infra-plane to *use* SDK classes (e.g. shared request builders), that would be a new dependency decision.
- **`LxAppStarterInt` is a reserved contract**: migration.md §5.2 says it "currently has no implementor" in core's view, yet SDK `L1AppStarter` and infra-plane `L2AppStarterImpl` both implement it — harmless, but the interface only declares `void processing()`; the `processingWithResult()` convention is app-side, not contractual.
- **infra-plane `Main.java` boot order differs from SDK consumers**: it calls `CoreBootstrap` (→`CoreBootstrapModule`) itself, then `ModuleManager.initTerminal()`, then L2 starter, then Spring Boot, then `terminal.start()`. The 2.0 `CoreBootstrapModule` has the same fluent builder (`appVersion/environment/property/startTerminal/build/start` — `core/core/CoreBootstrapModule.java:51-88`), so the shape ports cleanly; `startTerminal(true)` could replace the manual init+start if desired.
- **`Environment.system()` vs `EnvironmentModule`**: 2.0 uses `EnvironmentModule.system()`/`EnvironmentModule.of(Map)` (`tools/EnvironmentModule.java:39,43`) and `ModuleManager.getEnvironment()` returns `LxEnvironmentInt`. infra-plane passes `Environment` objects through constructors — all those field/parameter types change to `LxEnvironmentInt`.
- **MongoDB SSL/mTLS**: `MongoDBSetter` reads `NetworkConfigurations`/`NetworkModule` keystore fields directly; on 2.0 verify `NetworkModule` keeps identical public field names (migration.md §3.1 says field names unchanged).
- **binance-data-collector** is on a legacy `core:1.0-SNAPSHOT` coordinate — out of scope for this migration; noted so planners don't treat it as a 1.5.x peer.

## 5. Sources inspected

- `sdks/core`: `core/pom.xml`, `docs/2.0.0/migration.md` (full), `docs/2.0.0/getting-started.md`, `docs/2.0.0/logging/file-logging.md`, `docs/2.0.0/terminal/README.md`, `docs/2.0.0/known-issues.md`, `RELEASING.md`, `AGENTS.md`, `core/core/{ModuleManager,CoreStarterModule,CoreBootstrapModule}.java`, `core/interfaces/{LxAppStarterInt,LxDataLoadControllerInt,LxModuleBuilderControllerInt,LxSecretStoreInt,LxEnvironmentInt}.java`, `core/terminal/TerminalModule.java`, `core/tools/EnvironmentModule.java`, `core/tools/progress/TerminalProgressRunnerModule.java`, `expl/consumer-maven/src/main/java/consumer_example/Main.java`, full `core/core/src/main/java` tree listing.
- `sdks/infra-plane-integration-sdk`: `pom.xml`, `AGENTS.md`, `RELEASING.md`, `docs/2.0.0/` tree, `main/L1AppStarter.java`, `builders/L1ModuleBuilderController.java`, `builders/env/modules/InfrastructureModuleBuilder.java`, `modules/{InfrastructureModule,EndPointModule}.java`, `setters/L1CommandSetter.java`, `loaders/L1DataLoadController.java`, git log.
- `sdks/core-test-layer`: `pom.xml`.
- `apps/market-data-collector`: `pom.xml`, `Main.java`, `additional_modules/main/L2AppStarter.java`.
- `apps/feature-engine`, `apps/quant-research-engine`: `pom.xml`, `RELEASING.md` (feature-engine), QRE `AGENTS.md` (injected rule), `NextGenPersistenceDevTest.java` grep.
- `apps/binance-data-collector`: `pom.xml`.
- `apps/infra-plane` (read-only): `pom.xml`, `RELEASING.md`, `README.md`, `Main.java`, `L2AppStarterImpl.java`, `AdditionalDataLoadController_Impl.java`, `L1CommandSetter.java`, `MongoDBSetter.java`, `EndPointConfigurations.java`, all controllers' mappings, full core-import census of `src/main` and `src/test`, `plan/core-2.0-release/STATUS.md`, `docs/` tree, `expl/environment/`.
- `~/.m2/repository/io/github/dp-3510/` directory listing (artifact versions installed locally).
