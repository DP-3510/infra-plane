# Section 01 — Repo skeleton/root files, build/pom migration, core 2.0 code migration, convention refactor, feature adoption

Planner scope: plan areas **A–F** of the `core-2.0-release` initiative for
`/home/main/Projects/Repositories/own/apps/infra-plane` (work on `dev`, local
commits only, no push). Evidence base: `research/core-2.0-delta.md`,
`research/infra-plane-state-and-parity.md`, `research/ecosystem-core-2.0.md`,
plus direct inspection of `sdks/core` (`dev` @ `84e9dd0`, `main` @ `035aeac`),
`sdks/infra-plane-integration-sdk` (`main`, the only migrated consumer —
canonical 2.0 patterns), and the infra-plane tree (70 main + 5 test Java files).

Canonical verification command for this repo (from `.github/workflows/ci.yml:50`
and `CONTRIBUTING.md`):

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

---

## A. Repo skeleton / root-file parity

Target state mirrors `sdks/core` root (verified listing) and `sdks/infra-plane-integration-sdk`.
infra-plane already has the same single-module layout (`infra-plane/pom.xml`),
GPLv2 `LICENSE` (byte-identical to core's), `CODE_OF_CONDUCT.md` (identical),
`plan/` (gitignored in both).

### Files to ADD

| File | Content source | Notes |
|---|---|---|
| `AGENTS.md` | Adapt `sdks/core/AGENTS.md` (on disk, currently **untracked** upstream — infra-plane's copy is the first committed one) | Same three bullets, repo name `DP-3510/infra-plane`, GPLv2 dev-first rule. Applies once repo goes public; harmless while private. |
| `NOTICE` | Mirror `sdks/core/NOTICE` | `DP-3510 infra-plane` / `Copyright 2026 Dmytro Pylypenko` + same license sentence. Required by RELEASING artifact checklist. |

### Files to FIX

| File | Fix |
|---|---|
| `.gitignore` | Align to core's `.gitignore`: add `**/target/` and `.m2/`; keep `.idea/`/`*.iml`/`*.iws` (infra-plane keeps IntelliJ ignores — core dropped them but they are harmless and intentional here); keep `plan/`, `*.env`, `.env`. |
| `.github/PULL_REQUEST_TEMPLATE.md` | Fix stale copy-paste: `` `mvn -B -ntp -f core/pom.xml clean verify` `` → `` `mvn -B -ntp -f infra-plane/pom.xml clean verify` `` (line ~20). Rest of template is already identical to core's. |
| `.github/ISSUE_TEMPLATE/*` | Point branch references at the correct branches; update version placeholders from `1.5.1-beta-01-SNAPSHOT` to `2.0.0-beta-01-SNAPSHOT`. Keep `dev`-branch references where the template asks for the development branch (dev-first rule) — mirror whatever core's templates do after checking them during implementation. |
| `.github/dependabot.yml` | Already correct (`directory: /infra-plane`) — no change. |
| `.github/workflows/ci.yml` | Add `dev` to `push.branches` and `pull_request.branches` (`[main]` → `[main, dev]`, matching core `.github/workflows/ci.yml:4-8`). Update footer comment block (lines 59-64) which documents the main-only trigger scope and `core/pom.xml`-style command; rewrite to describe dev+main scope and the `infra-plane/pom.xml` verify command. JaCoCo upload step (lines 52-57) becomes functional once rb-04 adds the plugin. |

### Files to REWRITE (community/release docs — details in step rb-03)

- `README.md` (1 KB → service-grade doc: identity, Maven coordinates
  `io.github.dp-3510:infra-plane:2.0.0-beta-01-SNAPSHOT`, Java 21, Spring Boot +
  MongoDB deps, env configuration families, terminal commands, docs links).
- `CONTRIBUTING.md` — drop "private DP-3510 repository" wording; expand toward
  core's shape (style guide pointer already correct, requirements, build/test,
  PR rules, secrets prohibition).
- `SECURITY.md` — expand toward core's shape: supported-versions statement,
  private vulnerability reporting channel for `DP-3510/infra-plane`, response
  scope, infra-plane-specific security notes (MongoDB auth, Vault secrets,
  token/authz model, REST API).
- `RELEASING.md` — expand the 685 B stub to core's structure: status line
  (`2.0.0-beta-01-SNAPSHOT`, not on Central), maintainer prerequisites
  (`io.github.dp-3510` namespace, GPG key, Central token, `settings.xml` with
  `publishingServerId=central`), release-time version decision, local
  validation commands (`clean verify` + `-Prelease -Dgpg.skip=true clean verify`
  expecting `-sources.jar`/`-javadoc.jar`), publication outline
  (`-Prelease clean deploy`), artifact-content checklist (LICENSE/NOTICE
  inclusion), immutability.
- `CHANGELOG.md` — replace "private product line" preamble with core's
  semantic-versioning framing; add a `[2.0.0-beta-01]` section recording: core
  dependency `1.5.1-beta-01-SNAPSHOT` → `2.0.0-beta-01-SNAPSHOT`, the package
  renames (`core.configs.*` → `core.modules.*Module`, `core.main` → `core.core`),
  env-var renames for the 13 core-owned vars (migration.md §6 table), the
  file-logging session-tree layout change (deployment-facing breaking note),
  `$ rb-config` → `$ rb-modules` (if exposed), infra-plane's own
  `*Configurations` → `*Module` renames, and carry forward the existing
  `[Unreleased]` fetch-all removal entry.
- `STYLE_GUIDE.md` — residual vocabulary drift only (`*Configurations` →
  `*Module` examples, `configurationsResult` → `modulesResult`, new package
  layout); full pass in rb-11 after the refactor lands.

### Explicit non-items

- `orch/` mailbox — untracked local-only in core; not committed anywhere; skip.
- `.vscode/` — untracked in core; skip.
- `docker/` — infra-plane is a deployable service, not a library; it needs its
  own compose/env decision (covered by step rb-14), not core's consumer-app
  template copy.
- `docs/` and `expl/` trees — covered by steps rb-12/rb-13/rb-14 (other planners
  may own the docs-depth scope; this section covers the skeleton/version rename
  and env-var coverage needed for release parity).

---

## B. Build / pom migration (`infra-plane/pom.xml`)

### Version decision: `2.0.0-beta-01-SNAPSHOT` — RECOMMENDED, aligned with core/SDK

Justification:

1. infra-plane now depends on `core:2.0.0-beta-01-SNAPSHOT`, whose API is
   binary-incompatible with 1.5.1 — the artifact cannot honestly stay on a
   `1.5.1` line (research/ecosystem-core-2.0.md Q1, Q6).
2. Coordinated release line: core and SDK are both `2.0.0-beta-01-SNAPSHOT`;
   infra-plane joining the same line makes the ecosystem story coherent and
   matches the user's "release as I did with core and sdk" framing.
3. Pre-first-public-release: core's CHANGELOG already established that breaking
   changes are acceptable in the `2.0.0-beta-01` line before first publication;
   infra-plane's fetch-all removal is recorded as breaking in its own
   CHANGELOG `[Unreleased]`.
4. Docs tree becomes `docs/2.0.0/` matching core's `docs/2.0.0/` convention.

`Main.java:24` hardcoded `APP_VERSION = "1.5.1-beta-01-SNAPSHOT"` is replaced by
a filtered resource (below) so pom and runtime version cannot drift.

### Parent decision: KEEP `spring-boot-starter-parent:4.2.0`

infra-plane is a deployable Spring Boot application, not a library. The parent
provides `spring-boot-maven-plugin` repackage management and dependency
versions; core uses a plain `spring-boot-dependencies` BOM import because it is
a library that must not inherit application-parent behavior. Parity of *pom
machinery* (enforcer, compiler lint, pinned plugins, jacoco, release profile) is
achieved by declaring the same plugin blocks explicitly — plugin versions in
`<build><plugins>` override parent `pluginManagement`. The `spring-boot.version`
property stays `4.2.0`, identical to core's `spring-boot-dependencies` version.
Re-evaluate only if Central publishing reveals parent-injected plugins that
break the release shape (none expected).

### Pom changes (all in `infra-plane/pom.xml` unless noted)

1. `<version>` → `2.0.0-beta-01-SNAPSHOT`.
2. Core dependency `<version>` → `2.0.0-beta-01-SNAPSHOT` (done in rb-05, NOT
   in rb-04 — see step ordering rationale).
3. Metadata block mirroring `core/core/pom.xml:13-43`: `<name>DP-3510
   infra-plane</name>`, `<description>` (Spring Boot + MongoDB data-plane
   service), `<url>https://github.com/DP-3510/infra-plane</url>`,
   `<licenses>` GPLv2, `<developers>` dp-3510/Dmytro Pylypenko,
   `<scm>` git URLs for `DP-3510/infra-plane`, `<issueManagement>` GitHub
   Issues URL.
4. `<properties>`: add `project.reporting.outputEncoding=UTF-8`.
5. `<build><resources>`: enable filtering on `src/main/resources` (core pom.xml:91-96).
6. Plugins to add (versions copied verbatim from `core/core/pom.xml`):
   - `maven-enforcer-plugin` 3.7.0 — `requireJavaVersion [21,22)`,
     `requireMavenVersion [3.8,)` (core pom.xml:99-121).
   - `maven-resources-plugin` 3.5.0, `propertiesEncoding=UTF-8` (:123-130).
   - `maven-compiler-plugin` 3.16.0 — `-Xlint:all -Werror` (:132-143).
     **Risk:** may surface pre-existing warnings; implementer fixes them in the
     same step (expected small — codebase is already strict).
   - `maven-surefire-plugin` 3.6.1 `useModulePath=false` (:145-152).
   - `maven-jar-plugin`: SKIP `Automatic-Module-Name` — infra-plane produces an
     executable Spring Boot jar, not a library module (decision; revisit never).
   - `jacoco-maven-plugin` 0.8.16 `prepare-agent` + `report`@`test` (:167-185) —
     makes the existing CI coverage-upload step functional.
   - `central-publishing-maven-plugin` 0.12.0, `extensions=true`,
     `publishingServerId=central` (:187-195).
   - Keep `spring-boot-maven-plugin` (repackage) as the only Boot plugin.
7. `<profiles><profile><id>release</id>` copied from core pom.xml:199-254:
   `maven-source-plugin` 3.4.0 (`jar-no-fork`@package),
   `maven-javadoc-plugin` 3.12.0 (`doclint=none`, `jar`@package),
   `maven-gpg-plugin` 3.2.8 (`sign`@verify).

### Version resource (new files)

- `infra-plane/src/main/resources/infra-plane-version.properties`:
  `infra-plane.version=${project.version}` (filtered).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/InfraPlaneVersion.java`:
  static `get()` reading the resource once (pattern mirrors core's
  `core/core/CoreVersion.java`). NOTE: core's `CoreVersion` returns `"unknown"`
  silently on failure — mirror that exact behavior (verify against
  `sdks/core/core/src/main/java/io/github/dp3510/core/core/CoreVersion.java`),
  do NOT invent a `"not-set"`+error fallback.
- `Main.java` `APP_VERSION` constant → `InfraPlaneVersion.get()` (lands in rb-05
  together with the rest of Main's 2.0 migration).

### Verification commands

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` — must stay GREEN after
  rb-04 (core dep intentionally still `1.5.1-beta-01-SNAPSHOT` here so the
  machinery lands independently of the API break).
- `cat infra-plane/target/classes/infra-plane-version.properties` →
  `infra-plane.version=2.0.0-beta-01-SNAPSHOT`.
- `mvn -B -ntp -f infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify`
  → `infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT-sources.jar` and
  `-javadoc.jar` produced.
- `ls infra-plane/target/site/jacoco/index.html` exists after verify.

---

## C. Code migration to core 2.0 API — full rewrite surface

All old core classes are **removed, not deprecated** — infra-plane will not
compile until every site is migrated. Import census: 65 files import
`io.github.dp3510.core.*`; ~112 `ProcessingResult`/`LogStatus` imports are
unchanged and need no edits.

### Step rb-05 — bootstrap / entry points (`Main`, `L2AppStarterImpl`, `AdditionalDataLoadController_Impl`, `L1CommandSetter`, `L1HelpCommand`)

Also performs the pom core-dep bump to `2.0.0-beta-01-SNAPSHOT` (the single
line that turns the build red until rb-07 finishes).

| File | Changes (evidence: research/core-2.0-delta.md §4, §6) |
|---|---|
| `Main.java` | `core.main.CoreBootstrap` → `core.core.CoreBootstrapModule`; `core.tools.Environment` → `core.interfaces.LxEnvironmentInt` (field/param type; `ModuleManager.getEnvironment()` now returns `LxEnvironmentInt`, ModuleManager.java:89); `core.lifecycle.ShutdownController` → `ShutdownControllerModule`; `core.secrets.SecretManager` → `LxSecretStoreInt` (`getSecretManager()` → `LxSecretStoreInt`, :333); `SecretManager.SecretAction` n/a here; `core.terminal.Terminal` → `terminal.TerminalModule`; `getMainConfigurations().APP_NAME` → `getMainModule().APP_NAME`; `APP_VERSION` → `InfraPlaneVersion.get()`; `@ComponentScan` unchanged. `CoreBootstrapModule.builder().appVersion(...).environment(LxEnvironmentInt).startTerminal(false).build().start()` shape identical (CoreBootstrapModule.java:51-91). |
| `L2AppStarterImpl.java` | `Environment` → `LxEnvironmentInt`; `LxTerminalProgressControllerInt` → `LxProgressControllerInt`; `LxTerminalProgressInt` → `LxProgressSessionInt`; `LxTerminalProgressTaskInt` → `LxProgressTaskInt`; `tools.progress.TerminalProgressRunner` → `TerminalProgressRunnerModule` — NOTE `processing(...)` is an INSTANCE method on a constructed runner (SDK canonical shape: construct runner then call the 3-arg `processing(name, steps, task)` overload); `getTerminalProgressController()` unchanged name, new return type; `loadEnvDataWithResult()` etc. calls collapse into the renamed interface methods (below). |
| `AdditionalDataLoadController_Impl.java` | **Contract fix:** `LxDataLoadControllerInt` methods now return `ProcessingResult<Boolean>` — replace the four `void loadX()` overrides + `*WithResult` twins with the four `ProcessingResult<Boolean> loadX()` methods directly (existing `*WithResult` bodies become the overrides). `Environment` → `LxEnvironmentInt`; `addAdditionalModule` singular call stays (already correct, :54). |
| `L1CommandSetter.java` | `core.main.ModuleManager` → `core.core.ModuleManager`; `core.terminal.Terminal` → `TerminalModule`. Full grouped-setter rewrite lands in rb-10 — for rb-05 only the mechanical type/import fix + `placeCommand`/`replaceCommand` return-value handling decision applied. |
| `L1HelpCommand.java` | `tools.debugging.LogOutput` → `LogOutputModule` reached via `LogOutputModule.getInstance()` (`printCommandOutput` kept, LogOutputModule.java:160); `terminal.available_commands.main.HelpCommand` unchanged. |

### Step rb-06 — loaders and MongoDB setter

| File | Changes |
|---|---|
| `loaders/env/MongoDBConfigurations_EnvLoader.java` | `core.main.ModuleManager` → `core.core`; `tools.Environment` → `LxEnvironmentInt`; `secrets.SecretManager` → `LxSecretStoreInt`; `configs.VaultConfigurations` → `modules.VaultModule` + `getVaultModule()` (:249 area). |
| `loaders/env/MongoDBSecrets_EnvLoader.java` | Same trio + `SecretManager.SecretAction` → `LxSecretStoreInt.SecretAction` (:66). |
| `loaders/env/AdditionalVautlSecrets_EnvLoader.java` | Same + `VaultConfigurations` → `VaultModule` (:313). |
| `loaders/remote/AdditionalSecrets_Loader.java` | `SecretManager` → `LxSecretStoreInt` (:77,:98); `Configs.ClientsConfigurations` → `ClientsModule` + `getClientsModule()` (:337,:348); `VaultConfigurations` → `VaultModule` (:417); `tools.adapters.VaultServerAdapter` → `VaultServerAdapterModule` and `fetchSecrets(HttpClient, LxSecretStoreInt, String, String)` signature (:432-435); `getCustomHttpClient()`/`getDefaultHttpClient()`/`getTrustEveryOneHttpClient()` **unchanged** in 2.0 (ModuleManager.java:397-417). |
| `setters/MongoDBSetter.java` | `configs.NetworkConfigurations` → `modules.NetworkModule` + `getNetworkModule()`; `APP_PORT`/`SSL_*`/`mTLS_ENABLED`/`KEY_STORE_*`/`TRUST_STORE_*`/`SSL_CONTEXT_NAME` field names unchanged (:29,:43,:103-134); `SecretManager.SecretAction` → `LxSecretStoreInt.SecretAction` (:59,:72-82). |

### Step rb-07 — services, repositories, tools, tests (green gate)

| File(s) | Changes |
|---|---|
| `services/Base_Service.java` | `getMainConfigurations().APP_NAME` → `getMainModule().APP_NAME`; `getNetworkConfigurations().APP_PORT` → `getNetworkModule().APP_PORT` (:11-13). |
| `repositories/implementations/*.java` (5) + `tools/QuickEntitiesAccess.java` | `core.main.ModuleManager` → `core.core.ModuleManager` only; `addModule(Class,T)`, `requireModule`, `getAdditionalModules`, `existAdditionalModules` signatures unchanged (ModuleManager.java:255-330). |
| `tools/saved_entities/*.java`, `tools/AuthHashSupport.java`, `tools/BatchingSupport.java`, models | `ModuleManager` package move only where imported; `tools.Parse.toSha256`, `tools.security.Sensitive` unchanged. |
| `src/test` (5 files) | `core.main.ModuleManager` → `core.core.ModuleManager`; `core.tools.Environment` → `core.interfaces.LxEnvironmentInt` (or `tools.EnvironmentModule` where `Environment.of(...)` is used → `EnvironmentModule.of(...)`); `InfraPlanePerformanceConfigurations` import updates if rb-08/09 lands first — otherwise plain package move. |

Unchanged APIs confirmed (no action): `ProcessingResult`/`LogStatus`,
`tools.Output`, `tools.Parse`, `LxCommandInt`, `LxNonInteractiveCommandInt`,
`LxAppStarterInt` (`void processing()` kept), `ModuleManager.getScanner`,
`setEnvironmentVariable`, `initTerminal()`, `initTerminalProgressController`,
`getTerminalProgressController` (new `LxProgressControllerInt` type).

**Acceptance gate:** `mvn -B -ntp -f infra-plane/pom.xml clean verify` GREEN +
`git diff --check` clean. Expected interim state: rb-05/rb-06 leave the build
red; `mvn compile` errors must be confined to files owned by later steps.

---

## D. Convention refactor of infra-plane's own classes

Canonical target = SDK layout (`sdks/infra-plane-integration-sdk` on core 2.0):
flat top-level packages `main/`, `modules/`, `builders/env/modules/`,
`loaders/{env,remote}`, `setters/`, `commands/{main,...}`, `tools/`. The current
`additional_modules/` umbrella (with `configs/`, singular `command/`) does not
match the migrated-consumer shape and is dissolved. `controllers/`,
`services/`, `repositories/`, `models/`, `security/`, `tools/` (Spring layer)
stay put.

### Step rb-08 — package restructure (pure `git mv` + import rewrites)

- `additional_modules/L2AppStarterImpl.java` → `main/L2AppStarterImpl.java`
  (SDK: `main/L1AppStarter.java`).
- `additional_modules/configs/**` → `modules/**` (class renames in rb-09a).
- `additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java`
  → `builders/env/modules/InfraPlanePerformanceModuleBuilder.java` (rename in rb-09a).
- `additional_modules/loaders/env/*` → `loaders/env/`; `loaders/remote/*` →
  `loaders/remote/`.
- `additional_modules/setters/*` → `setters/`.
- `additional_modules/command/**` → `commands/**`; rename singular `command/`
  → plural `commands/`; regroup subpackages to SDK style: `commands/main/`
  (`L1HelpCommand`), `commands/entities/list/`, `commands/entities/reload/`,
  `commands/entities/purge/` (keep `Saved*ListCommandBase` shared base).
- `AdditionalDataLoadController_Impl.java` → `loaders/L2DataLoadController.java`
  (SDK: `loaders/L1DataLoadController.java`) — rename `_Impl` suffix away per
  `*Module`/role-contract convention; it already implements
  `LxDataLoadControllerInt` so the `Int` contract is the abstraction and the
  concrete class takes a plain name. **Open question Q3 below.**

### Step rb-09 (split) — own `*Configurations` → `*Module` + builders + registries
> Split into rb-09a (renames) + rb-09b (builders/registry) per PLAN.md §10; see step schemas below.

| Old | New | Notes |
|---|---|---|
| `configs/MongoDBConfgurations.java` | `modules/MongoDBModule.java` | RENAME-ONLY per PLAN.md §10 decision: keep the existing static mutable holder shape populated imperatively by `MongoDBConfigurations_EnvLoader` (~51 static reads across ~14 files; no builder exists). Do NOT convert to a POJO+builder in this initiative — deferred, recorded deviation. Typo `Confgurations` fixed by the rename. |
| `configs/InfraPlanePerformanceConfigurations.java` | `modules/InfraPlanePerformanceModule.java` | Same POJO shape; keep app-owned (NOT core `PerformanceTuningModule` — different concern, see §E). |
| `configs/EndPointConfigurations.java` | `modules/EndPointModule.java` | Constants-only, mirrors SDK `EndPointModule`. |
| `configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java` | `builders/env/modules/InfraPlanePerformanceModuleBuilder.java` | Implement `LxBuildableInt<InfraPlanePerformanceModule>` — `ProcessingResult<InfraPlanePerformanceModule> build()` (core 2.0 contract, migration.md §5.2); parse via `LxEnvironmentInt.parseX`; keep all-or-nothing group semantics (existing tests cover this). Do NOT add a `MongoDBModuleBuilder` — MongoDBModule stays a static holder (rename-only decision). |
| string key `"infra-plane-performance-config"` | typed registration preferred | `ModuleManager.addModule(Class,T)` is already used by repositories; migrate `InfraPlanePerformanceModule`/`MongoDBModule` lookups from `getAdditionalModules(String)` casts to `requireModule(Class)`/`addModule(Class,T)` where feasible; keep a kebab-case additional-module key ONLY where typed registration does not fit. |

**BuilderRegistry adoption:** register infra-plane's env builders in
`ModuleManager.getBuilderRegistry()` under kebab-case module keys (e.g.
`infra-plane-performance`, `mongo-db`) for `BuilderRegistry` registration — NOTE: core's
`$ rb-modules` iterates fixed module-key lists only, so L2 builders are registered but NOT
rebuildable via it (documented limitation). This is
the cheap, aligned adoption from §E. Verify `BuilderRegistry` API
(`core/core/BuilderRegistry.java`) during implementation; core registers its 9
module builders + 3 HTTP client builders at
`builders/ModuleBuilderControllerModule.java:328-336` — mirror that call shape.

**Env vars:** app-owned vars keep existing names — `INFRA_PLANE_*`,
`MONGO_DB_*`, `ADDITIONAL_VAULT_*`, `SERVICES_*`, `CONFIGS_*`, `TOKENS_*`
already carry module identity and are unaffected by core's minimal-prefix
renames (research/core-2.0-delta.md §1.8, §6). The 13 renamed CORE-owned vars
(`APP_NAME`→`MAIN_MODULE_APP_NAME`, `APP_PORT`→`MAIN_MODULE_APP_PORT`,
`CORE_AUTO_START`→`MAIN_MODULE_CORE_AUTO_START`, `IS_APP_ACTIVE`→
`MAIN_MODULE_IS_APP_ACTIVE`, `INFO_OUT_PUT`→`DEBUGGING_MODULE_INFO_OUT_PUT`, …)
are a deployment-config concern documented in CHANGELOG + docs migration note —
no in-repo `.env` templates carry them.

### Step rb-10 — terminal command layer rewrite

- `setters/L1CommandSetter.java` → SDK shape: `processing()` delegates to
  private per-group methods (`setHelpCommand`, `setListCommands`,
  `setReloadCommands`, `setPurgeCommands`) each returning
  `ProcessingResult<Boolean>`; check every `placeCommand`/`replaceCommand`
  return value (they now return `ProcessingResult<Boolean>`,
  `LxTerminalInt`/TerminalModule.java:104-200) instead of ignoring them.
- Command classes keep `$ ls-*`/`$ rl-*`/`$ pg-*` names and `*Command` class
  suffixes — **decision: do NOT rename command strings**; they are operator
  muscle memory and not part of any wire contract, but gratuitous renames add
  risk with zero parity gain (core's own names are already kebab-case and
  infra-plane's are too).
- `L1HelpCommand` help text updated for any renamed modules/commands; verify
  `$ help` output lists new core commands (`$ rb-modules`, `$ exe-stats`,
  `$ log-sessions`, …) — core's `HelpCommand.fetchCommandText()` is unchanged.

---

## E. New core 2.0 feature adoption — explicit decisions

| Feature | Decision | Justification / implementation |
|---|---|---|
| Execution framework (`ExecutionManagerModule`, `getExecutionManager()`, `$ exe-stats`/`$ exe-status`, `EXECUTION_MODULE_*`) | **DEFER** | infra-plane has no scheduled/batch workloads — reload/purge/list are interactive terminal commands over MongoDB, not `LxWorkloadInt`/`LxTaskInt` units. `$ exe-*` commands arrive free via core's `CommandSetterModule`. Revisit if chunked `Universal_RepositoryImpl` ops or reload/purge become async workloads (natural future fit per research §3.1). |
| Performance module (`PerformanceTuningModule` config, `getPerfModule()` returning `LxPerfModuleInt` facade, `$ prf-stats`, `$ gc`, 35 `PERF_*` vars) | **ADOPT-BY-DEFAULT (no code)** | `CoreStarterModule` auto-assembles it (`assemblePerfModuleWithResult`, CoreStarterModule.java:184-191); operators tune via `PERF_*` env. infra-plane's own `InfraPlanePerformanceModule` stays an app-owned additional module — it tunes L2 entity caches, NOT JVM perf policies; do not conflate. Document `PERF_*` family pointer in docs. |
| Per-task logging (`tasks/` dir, `FILE_LOGGING_TASK_LOGS_ENABLED`) | **DEFER (with execution engine)** | Emitted only by the execution engine (docs/2.0.0/logging/per-task-logs.md); empty without workloads. |
| File-logging session tree (`<base>/<app-session>/<date-session>/`, `current-run`, `!`-recovered) | **ADOPT (automatic)** | Core built-in; breaking for external log shippers keyed on old flat layout — record in CHANGELOG `[2.0.0-beta-01]` + README deployment note. `FILE_LOGGING_*` var names unchanged. |
| `$ log-sessions` / reworked `$ log-audit` | **ADOPT (automatic)** | Registered by core `CommandSetterModule` (:125-126); document in command docs. |
| `$ env` / `$ env-var` / `$ env-edit` | **ADOPT (automatic) + document caveat** | Runtime env editing works, but `$ rb-modules` re-runs only builders registered in `BuilderRegistry` — infra-plane's MongoDB/secret loaders are bootstrap-only and will NOT re-run (open question Q2). rb-09b registers what it can; document the limitation. |
| `BuilderRegistry` / `ModuleFactoryRegistry` | **ADOPT** | Register infra-plane env builders (rb-09b) per convention for future rebuild support; accessors `getBuilderRegistry()`/`getModuleFactoryRegistry()` (ModuleManager.java:80-86). CAVEAT: `$ rb-modules` iterates core's fixed `BASIC_MODULE_KEYS`/`ADDITIONAL_MODULE_KEYS` lists only — L2 builders are registered but NOT rebuildable via it; document the limitation. |
| `NetworkRequestSenderModule` / `LxNetworkClientInt` / `NetworkRequestStage` taxonomy | **NO ACTION / DEFER** | infra-plane performs no core-managed HTTP requests; its only HTTP path is `VaultServerAdapterModule.fetchSecrets(HttpClient, LxSecretStoreInt, …)` fed by `ModuleManager.getCustomHttpClient()`/`getDefaultHttpClient()`/`getTrustEveryOneHttpClient()` (still present, ModuleManager.java:397-417). Failure-taxonomy benefits apply only to `trySend` users — none here. |
| `LxBuildableInt<T>.build()` builder contract | **ADOPT** | infra-plane's env builders implement it (rb-09b), matching core's `XModuleBuilder`s and enabling `BuilderRegistry`. |
| `$ rb-config` → `$ rb-modules` | **ADOPT (automatic)** | Core renamed the command; infra-plane never exposed `$ rb-config` itself. |

Net new-feature work for infra-plane = **BuilderRegistry registration** (rb-09b)
+ documentation of the automatically-adopted surface (rb-12/rb-13). Everything
else is defer-or-nothing with recorded reasons.

---

## F. Step decomposition

> **SUPERSEDED (r1 critic fix, 2026-12-15):** steps rb-12, rb-13, rb-14, rb-15 below are
> SUPERSEDED by section-02's doc-01…doc-05 (split doc-04a/doc-04b), expl-01, docker-01,
> verify-01/02, pub-01. Do NOT implement rb-12…rb-15. rb-09 is split into rb-09a/rb-09b per
> PLAN.md §10 resolutions. Steps rb-01…rb-11 remain canonical (rb-09 → see PLAN.md).

Verification commands used below: `MVN = mvn -B -ntp -f infra-plane/pom.xml`;
`COREMVN = mvn -B -ntp -f /tmp/core-2.0-build/core/pom.xml` (worktree path from rb-01).

### Wave 1 — foundation (parallel; no interdependencies)

#### Step rb-01 — Install core `2.0.0-beta-01-SNAPSHOT` from clean `main` @ `035aeac`
- id: rb-01
- stage: implementation
- title: Rebuild and install core 2.0.0-beta-01-SNAPSHOT into ~/.m2
- goal: Produce a clean, committed-code core snapshot for infra-plane to compile against. The existing `~/.m2` jar predates latest commits (STATUS planning log), and the core working tree on `dev` has an **uncommitted** 164-line modification to `ExecutionManagerModule.java` plus untracked `AGENTS.md`/`orch/` — building from that tree would leak uncommitted code.
- depends_on: []
- touches: [external: ~/.m2, /tmp/core-2.0-build git worktree] — no infra-plane files
- inputs: [research/core-2.0-delta.md §header, STATUS.md planning log, sdks/core git state]
- outputs: [fresh `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` jar+pom in ~/.m2]
- acceptance:
  - `git -C /home/main/Projects/Repositories/own/sdks/core worktree add /tmp/core-2.0-build 035aeac` succeeds (detached at `main` tip; `035aeac` = "Fixed CI-order-sensitive test isolation issues.").
  - `mvn -B -ntp -f /tmp/core-2.0-build/core/pom.xml clean install -DskipTests` exits 0. (`core/` is the Maven module dir — confirmed `core/core/pom.xml:10` = `2.0.0-beta-01-SNAPSHOT`.)
  - `ls -la ~/.m2/repository/io/github/dp-3510/core/2.0.0-beta-01-SNAPSHOT/core-2.0.0-beta-01-SNAPSHOT.jar` shows a jar newer than the pre-existing one.
  - Do NOT run `mvn install` inside the dirty `dev` working tree; do NOT commit/stash anything in the core repo (out of scope, read-only root).
- size: one concern (single external build)

#### Step rb-02 — Root OSS files and `.github` parity
- id: rb-02
- stage: implementation
- title: Add AGENTS.md/NOTICE, fix .gitignore and GitHub templates/CI triggers
- goal: Repo root matches the public-ready core/SDK file set and CI watches `dev`.
- depends_on: []
- touches: [AGENTS.md, NOTICE, .gitignore, .github/workflows/ci.yml, .github/PULL_REQUEST_TEMPLATE.md, .github/ISSUE_TEMPLATE/*]
- inputs: [§A of this section, sdks/core/AGENTS.md, sdks/core/NOTICE, sdks/core/.gitignore, sdks/core/.github/*]
- outputs: [new AGENTS.md, NOTICE; updated .gitignore, ci.yml, PR/issue templates]
- acceptance:
  - `test -f AGENTS.md && test -f NOTICE && grep -q "dev" AGENTS.md` exits 0.
  - `grep -n "branches: \[main, dev\]" .github/workflows/ci.yml` matches both push and pull_request blocks.
  - `grep -n "infra-plane/pom.xml" .github/PULL_REQUEST_TEMPLATE.md` present; `grep -n "\-f core/pom.xml" .github/PULL_REQUEST_TEMPLATE.md` absent.
  - `grep -n "2.0.0-beta-01-SNAPSHOT" .github/ISSUE_TEMPLATE/*.yml` where version placeholders exist; no stale `1.5.1-beta-01-SNAPSHOT` remains (`grep -rn "1.5.1-beta-01-SNAPSHOT" .github/` empty).
  - `git diff --check` clean.
- size: one concern (root/community file set)

#### Step rb-03 — Community and release docs rewrite
- id: rb-03
- stage: docs
- title: Rewrite README/CONTRIBUTING/SECURITY/RELEASING/CHANGELOG for 2.0.0 release
- goal: Root docs describe the 2.0.0-beta-01 service, release process, and breaking changes; "private repository" wording removed.
- depends_on: []
- touches: [README.md, CONTRIBUTING.md, SECURITY.md, RELEASING.md, CHANGELOG.md]
- inputs: [§A of this section, sdks/core/{README,CONTRIBUTING,SECURITY,RELEASING,CHANGELOG}.md, research/infra-plane-state-and-parity.md §2,§5]
- outputs: [rewritten five root docs]
- acceptance:
  - `grep -rn "private" README.md CONTRIBUTING.md` returns no "private repository/product line" claims.
  - `grep -n "2.0.0-beta-01" CHANGELOG.md RELEASING.md README.md` present in each.
  - CHANGELOG `[2.0.0-beta-01]` section lists: core dep bump, `core.configs`→`core.modules` renames, file-logging session-tree change, env-var renames, infra-plane `*Module` renames, carried-forward fetch-all removal.
  - RELEASING.md contains the six maintainer prerequisites, `-Prelease -Dgpg.skip=true` validation command, and artifact checklist (mirroring sdks/core/RELEASING.md structure).
- size: one concern (root doc set)

#### Step rb-04 — Pom release machinery + version resource (core dep stays 1.5.1)
- id: rb-04
- stage: implementation
- title: Port core pom machinery, bump artifact version, add filtered version properties
- goal: `infra-plane/pom.xml` has core's enforcer/lint/pinned-plugins/jacoco/central-publishing/release-profile machinery, metadata block, version `2.0.0-beta-01-SNAPSHOT`, and a filtered `infra-plane-version.properties`; build stays green on core 1.5.1.
- depends_on: []
- touches: [infra-plane/pom.xml, infra-plane/src/main/resources/infra-plane-version.properties, infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/InfraPlaneVersion.java]
- inputs: [§B of this section, sdks/core/core/pom.xml, sdks/core/core/CoreVersion.java]
- outputs: [updated pom, new resource, new InfraPlaneVersion class]
- acceptance:
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0 (GREEN — core dep still `1.5.1-beta-01-SNAPSHOT`).
  - `grep -n "2.0.0-beta-01-SNAPSHOT" infra-plane/pom.xml` shows artifact version; core dep line still `1.5.1-beta-01-SNAPSHOT`.
  - `cat infra-plane/target/classes/infra-plane-version.properties` → `infra-plane.version=2.0.0-beta-01-SNAPSHOT`.
  - `mvn -B -ntp -f infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify` produces `infra-plane/target/*-sources.jar` and `*-javadoc.jar`.
  - `test -f infra-plane/target/site/jacoco/index.html`.
  - `git diff --check` clean; no `-Werror` warnings remain unaddressed.
- size: one module boundary (build config + one small class)

### Wave 2 — core 2.0 API migration (sequential; build intentionally red rb-05→rb-06, green at rb-07)

#### Step rb-05 — Bump core dep + migrate bootstrap/entry points
- id: rb-05
- stage: implementation
- title: Core dep → 2.0.0-beta-01-SNAPSHOT; migrate Main, L2AppStarterImpl, data-load controller, command setter/help
- goal: All composition-root and contract-boundary classes compile against core 2.0 (`CoreBootstrapModule`, `LxEnvironmentInt`, `LxProgress*`, `ProcessingResult<Boolean>` load contract, `TerminalModule`, `LogOutputModule`, `InfraPlaneVersion`).
- depends_on: [rb-01, rb-04]
- touches: [infra-plane/pom.xml (core dep line only), Main.java, main/L2AppStarterImpl.java or additional_modules/L2AppStarterImpl.java (pre-move path), AdditionalDataLoadController_Impl.java, setters/L1CommandSetter.java or additional_modules/setters/L1CommandSetter.java, L1HelpCommand.java]
- inputs: [§C rb-05 table, research/core-2.0-delta.md §1.6,§4,§6, sdks/infra-plane-integration-sdk main/L1AppStarter.java + setters/L1CommandSetter.java]
- outputs: [migrated entry-point classes; pom core dep `2.0.0-beta-01-SNAPSHOT`]
- acceptance:
  - `grep -n "2.0.0-beta-01-SNAPSHOT" infra-plane/pom.xml` on the core dependency line.
  - `grep -rn "core.main\|core.configs\|core.tools.Environment\|core.secrets.SecretManager\|core.terminal.Terminal\|TerminalProgressRunner\b\|LxTerminalProgress" infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/L2AppStarterImpl.java infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/AdditionalDataLoadController_Impl.java` returns nothing.
  - `AdditionalDataLoadController_Impl` has exactly four `ProcessingResult<Boolean> load*()` overrides matching `LxDataLoadControllerInt` (verify against `sdks/core/core/src/main/java/io/github/dp3510/core/interfaces/LxDataLoadControllerInt.java`).
  - `mvn -B -ntp -f infra-plane/pom.xml compile` errors are confined to files owned by rb-06/rb-07 (loaders, MongoDBSetter, services, repositories, tests) — no errors in the five files above.
- size: one class group (bootstrap boundary)

#### Step rb-06 — Migrate loaders and MongoDBSetter
- id: rb-06
- stage: implementation
- title: Migrate four loaders + MongoDBSetter to core 2.0 secrets/config/network APIs
- goal: All `loaders/**` and `setters/MongoDBSetter.java` compile on `LxSecretStoreInt`, `VaultModule`, `ClientsModule`, `NetworkModule`, `VaultServerAdapterModule`.
- depends_on: [rb-05]
- touches: [additional_modules/loaders/env/MongoDBConfigurations_EnvLoader.java, additional_modules/loaders/env/MongoDBSecrets_EnvLoader.java, additional_modules/loaders/env/AdditionalVautlSecrets_EnvLoader.java, additional_modules/loaders/remote/AdditionalSecrets_Loader.java, additional_modules/setters/MongoDBSetter.java] (paths pre-move; see rb-08)
- inputs: [§C rb-06 table, research/core-2.0-delta.md §1.10,§6, sdks/core VaultServerAdapterModule.java + modules/{VaultModule,ClientsModule,NetworkModule}.java]
- outputs: [migrated loader/setter classes]
- acceptance:
  - `grep -rn "core.configs\|core.secrets.SecretManager\|core.main.ModuleManager\|tools.adapters.VaultServerAdapter\b" infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/loaders infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/setters/MongoDBSetter.java` returns nothing (allow `core.core.ModuleManager`, `core.modules.*Module`, `core.secrets`→`interfaces.LxSecretStoreInt`, `tools.adapters.VaultServerAdapterModule`).
  - `AdditionalSecrets_Loader` calls `VaultServerAdapterModule.fetchSecrets(HttpClient, LxSecretStoreInt, String, String)`.
  - `mvn -B -ntp -f infra-plane/pom.xml compile` errors confined to rb-07 files only.
- size: one class group (loaders + one setter)

#### Step rb-07 — Migrate services/repositories/tools/tests; green gate
- id: rb-07
- stage: implementation
- title: Sweep remaining ModuleManager/Environment usages and restore green build
- goal: Every remaining `core.main.ModuleManager`/`core.tools.Environment` import migrated; full verify green on core 2.0.
- depends_on: [rb-06]
- touches: [services/Base_Service.java, repositories/implementations/*.java, tools/**, all 5 src/test files, any stragglers from `grep -rn "io.github.dp3510.core" infra-plane/src`]
- inputs: [§C rb-07 table, research/core-2.0-delta.md §1.10 accessor table]
- outputs: [fully migrated codebase on core 2.0.0-beta-01-SNAPSHOT]
- acceptance:
  - `grep -rn "io.github.dp3510.core.main\|io.github.dp3510.core.configs\|core.tools.Environment\b\|LxTerminalProgress\|TerminalProgressRunner\b" infra-plane/src` returns nothing.
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0 — all 5 existing tests pass, jacoco report generated.
  - `git diff --check` clean.
- size: one concern (final API sweep + gate)

### Wave 3 — own-class convention refactor (sequential)

#### Step rb-08 — Dissolve `additional_modules/` into SDK-style top-level packages
- id: rb-08
- stage: implementation
- title: git mv additional_modules/** to main/, modules/, builders/env/modules/, loaders/, setters/, commands/
- goal: Package layout matches the migrated SDK (`sdks/infra-plane-integration-sdk`): `main/`, `modules/`, `builders/env/modules/`, `loaders/{env,remote}/`, `setters/`, `commands/{main,entities/...}/`.
- depends_on: [rb-07]
- touches: [all files under additional_modules/** (moves), every file importing them (Main.java, tests, Spring component scan unaffected — package rename only)]
- inputs: [§D rb-08, SDK package listing]
- outputs: [moved tree; deleted empty additional_modules/]
- acceptance:
  - `test ! -d infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules` exits 0.
  - `find infra-plane/src/main/java/io/github/dp3510/infra_plane -maxdepth 1 -type d` shows `main modules builders loaders setters commands` among top-level packages.
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0.
  - `git diff --check` clean; moves done via `git mv` so history is preserved.
- size: one module boundary (package restructure)

#### Step rb-09a — `*Configurations`→`*Module` renames (rename-only for static holders)
- id: rb-09a
- stage: implementation
- title: Rename own config classes to `*Module` names; MongoDBModule stays a static holder
- goal: All infra-plane `*Configurations` classes renamed to `*Module` per core 2.0 vocabulary; `MongoDBConfgurations` typo fixed via `MongoDBModule`.
- depends_on: [rb-08]
- touches: [modules/*.java (renames), all files referencing old class names — loaders, setters, services, repositories, tools, tests]
- inputs: [§D rb-09, PLAN.md §10 r1 resolutions — MongoDBModule rename-only decision]
- outputs: [renamed module classes; zero `*Configurations` identifiers]
- acceptance:
  - `find infra-plane/src -name "*Configurations*.java"` empty; `grep -rn "Confgurations" infra-plane/src` empty.
  - `MongoDBModule` keeps its existing static mutable holder shape (rename-only — ~51 static reads, NO builder conversion; deferred per PLAN decision).
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0.
- size: one class group (mechanical renames)

#### Step rb-09b — `LxBuildableInt` builders, BuilderRegistry, typed module lookups
- id: rb-09b
- stage: implementation
- title: Convert eligible configs to `LxBuildableInt` builders, register in BuilderRegistry, prefer typed module access
- goal: infra-plane's builder-backed configs follow core 2.0 module conventions; builders registered in `BuilderRegistry` for future rebuild support.
- depends_on: [rb-09a]
- touches: [builders/env/modules/*.java, modules/{InfraPlanePerformanceModule,EndPointModule}.java, loaders/L2DataLoadController.java (registration call sites), tools/saved_entities/* + repositories (getAdditionalModules→requireModule/getXModule where applicable), src/test config tests]
- inputs: [§D rb-09, §E registry row, sdks/core BuilderRegistry.java + ModuleBuilderControllerModule.java:52-66,88-127,88-127 (fixed key lists — $ rb-modules does NOT cover L2 builders), SDK builders/env/modules/InfrastructureModuleBuilder.java]
- outputs: [LxBuildableInt builders, registry registrations, typed lookups]
- acceptance:
  - `grep -rn "LxBuildableInt" infra-plane/src/main/java` non-empty; builders return `ProcessingResult<XModule>` from `build()`.
  - `grep -rn "getBuilderRegistry\|BuilderRegistry" infra-plane/src/main/java` shows registration call(s).
  - `MongoDBModule`/secret loaders NOT claimed as `$ rb-modules`-rebuildable (they are bootstrap-only — documented limitation).
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0 (config tests updated to new names/packages).
- size: one class group (builders + registration)

#### Step rb-10 — Terminal command setter rewrite
- id: rb-10
- stage: implementation
- title: Grouped L1CommandSetter returning ProcessingResult<Boolean>, checked placeCommand results, help text refresh
- goal: Command registration follows SDK `setters/L1CommandSetter.java` shape and checks `placeCommand`/`replaceCommand` return values.
- depends_on: [rb-08, rb-09b]
- touches: [setters/L1CommandSetter.java, commands/** (imports only unless help text changes), L1HelpCommand if text lists modules]
- inputs: [§D rb-10, SDK setters/L1CommandSetter.java, core interfaces/LxTerminalInt.java]
- outputs: [rewritten setter; verified command table]
- acceptance:
  - `grep -n "placeCommand\|replaceCommand" infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java` shows each call's `ProcessingResult<Boolean>` checked (no bare statement calls).
  - Setter has private per-group methods returning `ProcessingResult<Boolean>`.
  - Command strings unchanged: `grep -rn '"\$ ' infra-plane/src/main/java/.../setters/` still lists `$ ls-services`, `$ rl-*`, `$ pg-*`, `$ help`.
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0.
- size: one class (setter) + verification

### Wave 4 — docs / examples (parallel where noted)

#### Step rb-11 — STYLE_GUIDE vocabulary update
- id: rb-11
- stage: docs
- title: Update STYLE_GUIDE.md to *Module/modules/builders.env.modules conventions
- goal: Style guide teaches the new vocabulary so future code matches.
- depends_on: [rb-10]
- touches: [STYLE_GUIDE.md]
- inputs: [post-refactor tree, §D]
- outputs: [updated STYLE_GUIDE.md]
- acceptance: `grep -n "Configurations\|additional_modules" STYLE_GUIDE.md` shows only intentional legacy mentions; `grep -n "Module\b" STYLE_GUIDE.md` present.
- size: one doc

#### Step rb-12 — `docs/2.0.0/` skeleton + full env-var arguments coverage
- id: rb-12
- stage: docs
- title: Create versioned docs tree: index, getting-started, platform-support, known-issues, arguments/ for ALL env families
- goal: `docs/1.5.1/` retired; `docs/2.0.0/` mirrors core's structure with per-env-var pages for every infra-plane family (`INFRA_PLANE_*`, `MONGO_DB_*`, `ADDITIONAL_VAULT_*`, collection/service vars) plus a core-managed-vars note (13 renames, `PERF_*`, `EXECUTION_MODULE_*`, `FILE_LOGGING_*`).
- depends_on: [rb-10]
- touches: [docs/**]
- inputs: [research/infra-plane-state-and-parity.md §6, sdks/core/docs/2.0.0/ tree + arguments format]
- outputs: [docs/2.0.0/** tree; docs/README.md real index]
- acceptance: `test -d docs/2.0.0 && test ! -d docs/1.5.1`; `find docs/2.0.0/arguments -name '*.md' | wc -l` ≥ number of documented env vars; `grep -rn "1.5.1" docs/README.md` empty.
- size: one docs tree (may be split further by the docs planner if assigned separately)

#### Step rb-13 — Usage/migration/feature-adoption docs
- id: rb-13
- stage: docs
- title: REST API usage doc, 1.5.1→2.0.0 migration note, adopted/deferred core 2.0 features doc
- goal: Document the wire contract (endpoint paths unchanged for SDK 1.5.1 clients), consumer-facing migration notes (env renames, file-logging layout, command changes), and the §E adopt/defer table as operator documentation.
- depends_on: [rb-10, rb-12]
- touches: [docs/2.0.0/{usage,migration.md,known-issues.md,README.md or equivalents}]
- inputs: [§E table, research/ecosystem-core-2.0.md Q3/Q6, EndPointModule paths]
- outputs: [usage + migration + feature docs]
- acceptance: `docs/2.0.0` contains a migration note listing the 13 core env renames and the file-logging session-tree change; usage doc lists REST endpoints matching `modules/EndPointModule.java` constants.
- size: one docs concern

#### Step rb-14 — `expl/` env examples + docker decision
- id: rb-14
- stage: expl
- title: Expand expl/ environment examples and decide docker template
- goal: `expl/environment/` gains MongoDB, Vault/secrets, collections/service, and performance env examples; `expl/README.md` becomes an operator guide; `docker/` either gains an infra-plane compose/env template or a documented decision to keep deferring to `docker-images`.
- depends_on: [] (env var names are stable; can run any wave)
- touches: [expl/**, docker/**]
- inputs: [research/infra-plane-state-and-parity.md §5 docker/expl rows, loaders' env var names]
- outputs: [new .env.example files, expl/README.md, docker/README.md decision or template]
- acceptance: `ls expl/environment/*.env.example | wc -l` ≥ 4; every documented var name matches a `parse*` call in `builders/env/modules/` + loaders (spot-check `MONGO_DB_`, `ADDITIONAL_VAULT_`, `INFRA_PLANE_` prefixes); `docker/README.md` states the decision explicitly.
- size: one examples concern

### Wave 5 — closing gate

#### Step rb-15 — Final verification sweep and STATUS evidence
- id: rb-15
- stage: tests
- title: Full clean verify, coverage artifact check, smoke test, diff hygiene
- goal: Repo is green end-to-end on core 2.0 with jacoco coverage produced and all acceptance evidence recorded.
- depends_on: [rb-10, rb-11, rb-12, rb-13, rb-14]
- touches: [none expected — verification only; fixes go back to owning steps]
- inputs: [all prior step outputs]
- outputs: [verification evidence for STATUS.md]
- acceptance:
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` exits 0.
  - `test -f infra-plane/target/site/jacoco/index.html` and `test -f infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar` (boot jar).
  - `mvn -B -ntp -f infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify` exits 0 with sources+javadoc jars.
  - `git diff --check` clean; `git status --porcelain` shows only intended files (plan/ ignored).
  - Evidence appended to `plan/core-2.0-release/STATUS.md` verification log.
- size: one concern (verification gate)

**Step count (this section): 12 canonical** — rb-01…rb-08, rb-09a, rb-09b, rb-10, rb-11.
rb-12…rb-15 SUPERSEDED (see banner above). Waves: W1 = rb-01/02/03/04 parallel;
W2 = rb-05→06→07 sequential red→green chain; W3 = rb-08→09a→09b→10 sequential;
W4 = rb-11 + section-02 doc/expl/verify/pub steps.

---

## Open questions / assumptions

- **Q1 — Core build ref:** STATUS intake said "core `main`"; core `dev` =
  `main`+1 (CI-trigger commit `84e9dd0`) and has an uncommitted
  `ExecutionManagerModule.java` change. rb-01 builds detached `main` @
  `035aeac` via worktree — confirm this is the intended ref (alternative:
  committed `dev` @ `84e9dd0`, which would require core-side commit/stash —
  out of our scope).
- **Q2 — `$ rb-modules` vs L2 loaders:** core rebuild covers only registered
  `BuilderRegistry` builders. rb-09b registers infra-plane's *module* builders,
  but `MongoDBModule`/secret *loaders* are bootstrap-only; `$ env-edit` of
  `MONGO_DB_*` won't take effect without an L2 rebuild path. Accept as
  documented limitation, or add an infra-plane `$ rb-l2`-style command later —
  decision deferred (recommend document-only for this release).
- **Q3 — `AdditionalDataLoadController_Impl` rename:** proposed
  `loaders/L2DataLoadController.java` mirroring SDK `L1DataLoadController`.
  It implements core's `LxDataLoadControllerInt`, so either name compiles;
  confirm naming preference at review (low risk either way).
- **Q4 — Typed vs string-keyed module registration:** rb-09a/rb-09b prefer
  `addModule(Class,T)`/`requireModule(Class)`; the string key
  `infra-plane-performance-config` may survive where typed registration does
  not fit (e.g., lookups by non-class key). Implementer decides per call site,
  documented in deviation log if mixed.
- **Q5 — Issue-template branch targets:** infra-plane templates currently
  reference `dev`; core's reference `main`. Dev-first rule implies `dev` is
  correct until public-release flip — rb-02 implementer mirrors core's current
  template text and notes any divergence.
- **Q6 — docs//expl/ depth ownership:** this section covers skeleton +
  env-var coverage + migration/usage essentials; if another planner owns full
  docs parity (196-file core tree analog), rb-12/rb-13 should be scoped down
  to avoid double-booking — flagged for orchestrator merge.
- **Assumption:** `spring-boot-maven-plugin` repackage binds by default under
  the Boot parent (it does — repackage's default phase is `package`); verified
  implicitly since current pom produces a boot jar.
