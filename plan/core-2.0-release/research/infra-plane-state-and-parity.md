# infra-plane current state and core-parity gap report

Research date: 2026-12-15 (working tree state). Target repo:
`/home/main/Projects/Repositories/own/apps/infra-plane` (read-only during research).
Reference repo: `/home/main/Projects/Repositories/own/sdks/core` (read-only).

## 1. Core API usage inventory

infra-plane is a single Maven module at `infra-plane/` (artifact
`io.github.dp-3510:infra-plane`, package root `io.github.dp3510.infra_plane`).
70 main-source Java files; 65 files (60 main + 5 test) import
`io.github.dp3510.core.*`. There are **no fully-qualified `io.github.dp3510.core.*`
references outside import statements** (verified by grep). The only core dependency
is declared in `infra-plane/pom.xml:40-44` (`io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT`);
there is **no SDK dependency**.

Import counts are per-import-statement occurrences across `infra-plane/src` (main +
test). Grouped by core package:

| Core package / class | Imports | Notes |
|---|---|---|
| `core.tools.debugging.ProcessingResult` (+ nested `LogStatus`) | 62 + 50 | Ubiquitous; every service/repository/controller/tool returns it. |
| `core.main.ModuleManager` | 19 (17 main + 2 test) | Static shared-state access everywhere. |
| `core.tools.Output` | 10 | Help/stats text output. |
| `core.tools.Environment` | 8 total (7 main + 1 test) | Env access; also imported by one test file. |
| `core.interfaces.LxNonInteractiveCommandInt` | 8 | All saved-entities commands implement it. |
| `core.secrets.SecretManager` | 5 | Secret clearing in `Main.java:87`, loaders, configs. |
| `core.interfaces.LxCommandInt` | 5 | Terminal commands. |
| `core.configs.VaultConfigurations` | 3 | Remote secrets loader / env loader. |
| `core.tools.security.Sensitive` | 2 | Redaction annotations on models/configs. |
| `core.terminal.Terminal` | 2 | `Main.java:16,57`, `L1CommandSetter`. |
| `core.tools.progress.TerminalProgressRunner` | 1 | Bootstrap progress bar. |
| `core.tools.Parse` | 1 | Env parsing in `InfraPlanePerformanceConfigurationsBuilder`. |
| `core.tools.debugging.LogOutput` | 1 | Output plumbing. |
| `core.tools.adapters.VaultServerAdapter` | 1 | Vault secret loading (`AdditionalSecrets_Loader`). |
| `core.terminal.available_commands.main.HelpCommand` | 1 | Help wiring. |
| `core.main.CoreBootstrap` | 1 | `Main.java:13,30` — app bootstrap facade. |
| `core.lifecycle.ShutdownController` | 1 | `Main.java:12,39,50,60,68`. |
| `core.interfaces.LxTerminalProgress{Int,TaskInt,ControllerInt}` | 1 each | Progress support interfaces. |
| `core.interfaces.LxDataLoadControllerInt` | 1 | `AdditionalDataLoadController_Impl`. |
| `core.interfaces.LxAppStarterInt` | 1 | `L2AppStarterImpl`. |
| `core.configs.NetworkConfigurations` | 1 | `MongoDBSetter` / network wiring. |
| `core.configs.ClientsConfigurations` | 1 | HTTP client configs. |

Test-source imports (`src/test`, 5 files): `ModuleManager` (2),
`ProcessingResult` (2), `Environment` (1) — used by
`BatchingSupportTest`, `SavedEntitiesBoundsTest`,
`InfraPlanePerformanceConfigurationsTest`,
`InfraPlanePerformanceConfigurationsBuilderTest`.

### Migration-sensitive touchpoints (core 2.0.0 renames)

Core's `CHANGELOG.md` `[2.0.0-beta-01]` "Breaking" section
(`/home/main/Projects/Repositories/own/sdks/core/CHANGELOG.md:6-77`) records:

- `io.github.dp3510.core.configs` package → `io.github.dp3510.core.modules`;
  `*Configurations` classes → `*Module` (`MainModule`, `VaultModule`,
  `ClientsModule`, `NetworkModule`, `PerformanceModule`, `DebuggingModule`,
  `FileLoggingModule`).
  - infra-plane imports `core.configs.VaultConfigurations` (3×),
    `NetworkConfigurations`, `ClientsConfigurations` → **all must be rewritten**
    to `core.modules.*Module`.
  - infra-plane's own `additional_modules/configs/` package and
    `InfraPlanePerformanceConfigurations*` class names use the old
    "Configurations" vocabulary; STYLE_GUIDE.md:31,42-46 still teaches
    `*Configurations` naming — needs a parallel rename decision.
- Builders moved to `builders/env/modules/`; env-var prefixes gained module
  prefixes (`MAIN_MODULE_*`, `PERFORMANCE_MODULE_*`, `DEBUGGING_MODULE_*`).
  infra-plane env vars use `INFRA_PLANE_*` and core-side keys like
  `PERFORMANCE_MODULE_STATS_LOG_*` may be affected — check
  `docs/2.0.0/migration.md` for the full env rename table.
- `ModuleManager` plural additional-module APIs, deprecated `CoreStarter.processing()`,
  and no-arg builder entry points **removed** — infra-plane uses
  `CoreBootstrap.builder()` (result-returning, still present) and
  `ModuleManager` getters; verify no removed API is used (e.g.
  `addAdditionalModules` plural — grep shows only standard getters; the L2
  starter registers via `ModuleManager.addAdditionalModules`? — **open
  verification item**, see §8).
- `LxDataLoadControllerInt` methods now return `ProcessingResult<Boolean>`;
  loaders implement `LxExecutableInt.execute()` — infra-plane's
  `AdditionalDataLoadController_Impl` and `loaders/` must be checked against
  the new signatures.
- File logging session tree, `$ log-sessions`/`$ log-audit` split,
  `NetworkRequestSenderModule` move — infra-plane does not appear to use
  `HttpRequestSender` directly (no import found), but `VaultServerAdapter`
  usage should be rechecked against `tools/network/` changes.

## 2. Repo layout parity

### Top-level comparison

| Entry | core | infra-plane | Parity note |
|---|---|---|---|
| `AGENTS.md` | present (untracked locally, `??` in git status) | **missing** | Needed if repo goes public/GPLv2 dev-first like core. Content is core-specific ("DP-3510/core ... PUBLIC under GPLv2, dev-first") and must be adapted to infra-plane. |
| `CHANGELOG.md` | 394 lines, versioned sections `[2.0.0-beta-01]`, `[1.5.1]`… | 28 lines, single `[Unreleased]`, "private product line" wording | Needs release-style versioning + breaking-change records (it already documents the fetch-all removal as breaking). |
| `CODE_OF_CONDUCT.md` | present | present | `diff` → **identical**. |
| `CONTRIBUTING.md` | 5 KB, detailed | 681 B, minimal | infra-plane version says "This is a private DP-3510 repository" and lacks core's style-guide detail, secrets section, release-process pointer, issue-reporting guidance. Must be expanded/adapted. |
| `docker/` | `java-21/` with `docker-compose.yml`, `.env.example`, `core-env/*.env.example` (6 files), `add-env/*.env.example` (2 files) | only `docker/README.md` saying images live in `docker-images` repo | infra-plane is an application (not a library), so it arguably needs a real compose/env template for its own service — currently absent. |
| `docs/` | `docs/2.0.0/` full tree (196 files) | `docs/README.md` + `docs/1.5.1/arguments/` (4 files) | Major gap — see §6. |
| `expl/` | README + `consumer-maven/` (compilable Maven consumer w/ test), `docker/`, `downstream/`, `environment/` (4 env examples), `vault/` | README + `environment/infra-plane-performance.env.example` only | infra-plane needs runnable/service-oriented examples (env templates for MongoDB, Vault, collections, docker). |
| `LICENSE` | GPLv2, 17 985 B | GPLv2, 17 985 B | `diff -q` → **identical**. |
| `NOTICE` | present ("DP-3510 Core / Copyright 2026 Dmytro Pylypenko") | **missing** | Needed for Maven Central artifact-content checklist (RELEASING.md "LICENSE/NOTICE inclusion expectations"). Must say infra-plane. |
| `orch/` | present locally but **untracked** (`?? orch/` in core git status; contains README/inbox/outbox/archive — builder mailbox) | absent | Local-only protocol dir, not committed in core either. Not a publication-parity item; decide whether infra-plane needs a mailbox. |
| `plan/` | present, gitignored | present (`plan/core-2.0-release/`, `plan/qre-patterns-rollout/`), gitignored | Parity OK — both ignore `plan/`. |
| `README.md` | 16.8 KB comprehensive (identity, migration frame, feature highlights, requirements, build, install, bootstrap examples, links) | 1 KB minimal (identity, build/test, layout, doc links) | Needs full rewrite for release: Maven coordinates, Java 21, Spring Boot/MongoDB deps, env config, terminal, security, docs links. |
| `RELEASING.md` | 7.7 KB: status, maintainer prerequisites (namespace `io.github.dp-3510`, GPG, Central token), release-time version decision, local validation (`-Prelease -Dgpg.skip=true`), publication outline, artifact checklist, immutability | 685 B stub: status + prerequisites only | Must be expanded to core's shape once infra-plane's pom gains release-profile plugins (§5). |
| `SECURITY.md` | 3.3 KB: supported versions, private vuln reporting for `DP-3510/core`, response scope, security notes | 622 B minimal for `DP-3510/infra-plane` | Needs core-level detail adapted to infra-plane (MongoDB, Vault, tokens/authz, REST API). |
| `STYLE_GUIDE.md` | 12.7 KB "Core Style Guide" | 13 KB "infra-plane Style Guide" — already adapted (Spring annotations section, `// core` import-section semantics) | Mostly done; residual diffs: `Configurations` vs `Module` naming examples, `configurationsResult` vs `modulesResult`. |
| `.github/` | dependabot (`directory: /core`), 3 issue templates, `PULL_REQUEST_TEMPLATE.md`, `workflows/ci.yml` | same file set; dependabot `directory: /infra-plane`; issue templates reference `dev` branch + `1.5.1-beta-01-SNAPSHOT`; **PR template still references `mvn ... -f core/pom.xml`** (copy-paste bug — should be `infra-plane/pom.xml`) | File set is at parity; contents need branch/version/path fixes. Note core has **no** `PULL_REQUEST_TEMPLATE`? — corrected: both repos DO have `.github/PULL_REQUEST_TEMPLATE.md` tracked. |
| `.gitignore` | `**/target/`, `.m2/`, `.env`, `*.env`, `plan/`; no `.idea/`/`*.iml` | `*.class`, `target/`, `.idea/`, `*.iml`, `*.iws`, `plan/`, `*.env` | Minor drift: infra-plane keeps IntelliJ ignores core dropped, lacks `**/target/` and `.m2/`. |
| `.vscode/` | directory exists locally, **untracked** | absent | Non-issue (gitignored/untracked in core). |
| project subdir | `core/` (Maven module) | `infra-plane/` (Maven module) | Parity OK — same single-module layout. |

### Shared-file content notes (core-specific vs generic)

- `CODE_OF_CONDUCT.md`, `LICENSE`: byte-identical — reuse as-is.
- `STYLE_GUIDE.md`: infra-plane copy is already repo-adapted; only rename-vocabulary
  drift remains (see §1).
- `SECURITY.md`: infra-plane's is a thin stub; core's has reporting-channel
  prerequisites ("owner enablement of GitHub private vulnerability reporting is a
  pre-public-release prerequisite") that apply equally to infra-plane going public.
- `RELEASING.md`: infra-plane stub must gain core's prerequisites (namespace
  ownership `io.github.dp-3510`, GPG key, Central token, `settings.xml` shape),
  release-shape validation commands, artifact checklist, immutability section.
- `README.md`: core's is library-focused; infra-plane's must describe a Spring
  Boot + MongoDB service instead.
- `CHANGELOG.md`: infra-plane preamble calls itself "a private product line" —
  must switch to core's "semantic versioning once published" framing.

## 3. CI parity

Files: both repos have exactly one workflow,
`.github/workflows/ci.yml`. Diff (infra-plane vs core):

| Aspect | infra-plane `.github/workflows/ci.yml` | core `.github/workflows/ci.yml` |
|---|---|---|
| Triggers | `push`/`pull_request` on `[main]` + `workflow_dispatch` (lines 3-8) | same but `[main, dev]` (lines 4-8) |
| Permissions | `contents: read` | identical |
| Jobs | single `verify` job, `ubuntu-latest` | identical |
| Whitespace check | `git diff --check` + base-sha diff (lines 24-40) | identical |
| Java | setup-java@v4 temurin 21, `cache: maven` (lines 42-47) | identical |
| Build | `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` (line 50) | `mvn -B -ntp -f core/pom.xml clean verify` (line 50) |
| Coverage upload | `actions/upload-artifact@v4` → `./infra-plane/target/site/jacoco/` (lines 52-57) | same shape → `core/target/site/jacoco/` |
| Footer comment | explains main-only trigger scope, local verify commands | identical text with `core/pom.xml` |

**What infra-plane's CI lacks vs core's:**

1. **`dev` branch triggers** — core CI runs on push/PR to `main` *and* `dev`
   (required by the dev-first public-repo rule). infra-plane CI only watches
   `main`. Since infra-plane's active branch is `dev`, pushes there currently
   get **no CI at all**.
2. **Working JaCoCo** — both workflows upload `target/site/jacoco/`, but
   infra-plane's pom has **no jacoco plugin** (see §4), so the artifact step
   silently no-ops (`if-no-files-found: ignore`). Core's pom has jacoco
   0.8.16 (core/core/pom.xml:167-185).
3. No codecov/other coverage upload in either — parity there.

Everything else (Java version, Maven command shape, caching, permissions,
whitespace gate) is already identical modulo the pom path.

## 4. Coverage / testing

- **Core**: `core/core/pom.xml:167-185` configures `jacoco-maven-plugin` 0.8.16
  (`prepare-agent` + `report` at `test` phase); report lands at
  `core/target/site/jacoco/index.html` (README "Build and test" section).
  Surefire 3.6.1 pinned with `useModulePath=false` (pom.xml:145-152).
  Core has 121 test files vs 311 main files.
- **infra-plane**: `infra-plane/pom.xml` has **no jacoco, no surefire pinning,
  no enforcer, no `-Werror` lint** — only `spring-boot-maven-plugin` in
  `<build>` (pom.xml:66-72) and `junit-jupiter` test dep (pom.xml:60-64).
  The CI "Upload coverage report" step therefore never finds files.
- **infra-plane tests** (5 files, 612 lines total, all JUnit 5):
  - `TestInfrastructureSmokeTest.java` (24 lines) — bootstrap smoke test.
  - `tools/BatchingSupportTest.java` (101) — chunked batch sizing.
  - `tools/saved_entities/SavedEntitiesBoundsTest.java` (270) — cache
    bounds/eviction for `Saved*` entities.
  - `additional_modules/configs/InfraPlanePerformanceConfigurationsTest.java` (84)
    and `.../builders/env/InfraPlanePerformanceConfigurationsBuilderTest.java` (133)
    — env parsing/all-or-nothing group behavior.
  - Nothing covers controllers/services/repositories (Spring + MongoDB
    integration is untested).

## 5. Build / release mechanics

### Versioning

- **Core**: pom version `2.0.0-beta-01-SNAPSHOT`
  (`core/core/pom.xml:8`); runtime version comes from filtered resource
  `core/src/main/resources/core-version.properties`
  (`core.version=${project.version}`, resource filtering enabled at
  pom.xml:91-96) read by `CoreVersion.get()` into
  `MainModule.CORE_VERSION` (`core/src/main/java/io/github/dp3510/core/modules/MainModule.java:10`),
  surfaced via `CoreRuntimeStatus.CORE_VERSION`
  (`core/core/CoreRuntimeStatus.java:19,61`) and `$ rtm-stats`/`MainStatusCommand`.
- **infra-plane**: pom version `1.5.1-beta-01-SNAPSHOT`
  (`infra-plane/pom.xml:14`); **version is hardcoded** as
  `APP_VERSION = "1.5.1-beta-01-SNAPSHOT"` in
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java:24`
  and passed to `CoreBootstrap.builder().appVersion(APP_VERSION)` (line 31).
  `Base_Service.java:11` prints `ModuleManager.getMainConfigurations().CORE_VERSION`
  (the *core* version, not infra-plane's). **There is no
  `src/main/resources` directory at all** — no filtered version properties.
  → For parity infra-plane needs the same `*-version.properties` +
  `CoreVersion`-style mechanism (or equivalent) so pom and runtime version
  cannot drift.

### POM shape differences (infra-plane/pom.xml vs core/core/pom.xml)

infra-plane pom **lacks** everything core has for release:

- No `<name>`/`<description>`/`<url>`/`<licenses>`/`<developers>`/`<scm>`/
  `<issueManagement>` metadata (core pom.xml:11-47).
- Parent is `spring-boot-starter-parent:4.2.0` (pom.xml:7-10); core instead
  imports `spring-boot-dependencies` BOM via `dependencyManagement`
  (core pom.xml:61-67) and pins `spring-boot.version` property.
- No `maven-enforcer-plugin` (Java `[21,22)`, Maven `[3.8,)` —
  core pom.xml:99-121).
- No `maven-compiler-plugin` `-Xlint:all -Werror` (core pom.xml:132-143).
- No pinned surefire/jar/jacoco plugin versions (core pom.xml:145-185).
- No `Automatic-Module-Name` manifest entry (core pom.xml:154-165) — probably
  N/A for an application, but jar-plugin config may still be wanted.
- No `central-publishing-maven-plugin` (core pom.xml:187-195).
- No `release` profile with source/javadoc/gpg plugins
  (core pom.xml:199-254).
- infra-plane adds `spring-boot-starter-web`, `mongodb-driver-sync`,
  jackson-bom 3.3.0 import — service deps core doesn't have (expected).

### RELEASING.md

Core's (7695 B) documents: current status (`2.0.0-beta-01-SNAPSHOT` not on
Central), 6 maintainer prerequisites (namespace `io.github.dp-3510`, GPG key +
public-key distribution, Central token, `settings.xml` shape matching
`publishingServerId=central`, credential-shape examples), release-time version
decision (non-SNAPSHOT required; `2.0.0-beta-01` or later `2.0.0`), local
validation (`clean verify` + `-Prelease -Dgpg.skip=true clean verify` expecting
`-sources.jar`/`-javadoc.jar`), real publication outline (`-Prelease clean
deploy`, manual portal publish since `autoPublish` unset), artifact-content
checklist, immutability/rollback. infra-plane's (685 B) covers only status +
prerequisites — everything else must be written once the pom gains the release
machinery.

### docker/

- Core `docker/java-21/`: `docker-compose.yml` template for a *consuming*
  Java-21 app (env_file list of `core-env/*.env` + optional `add-env/*.env`,
  volume mounts for data/tls/logs/shared-data, optional static IP, temurin
  entrypoint) plus 8 `.env.example` files (main, debugging, network, clients,
  vault, secrets, infr, add) and `.env.example`.
- infra-plane `docker/`: only `README.md` deferring to the `docker-images`
  repo. Since infra-plane is itself a deployable service, it has **no
  compose/env template of its own** — a gap if release parity includes
  deployment examples (its `expl/environment/` has exactly one env example).

### expl/

- Core `expl/` (README 80+ lines operator guide + canonical layout):
  `consumer-maven/` compilable Maven consumer with `Main.java`,
  `TerminalProgressExample.java`, and a JUnit test; `environment/` 4 env
  examples (basic-bootstrap, file-logging, plain-http, vault-mtls);
  `downstream/` integration expectations + maven-dependency + spring-import
  snippets; `docker/java-21-template-expectations.md`; `vault/` secret JSON
  example + expectations. README explicitly documents artifact categories
  *intentionally absent* (remote-config, remote-report, databases — library
  scope).
- infra-plane `expl/`: README (5 lines) + one file,
  `environment/infra-plane-performance.env.example` (3 commented vars).
  Missing: MongoDB connection env example, Vault/secrets env example,
  collections/service env examples, docker template, runnable example or
  smoke-test consumer, README operator guide. As an application it should
  document *its own* env surface (MongoDB_*, collection names, token/auth
  config, performance group) — currently only 3 of presumably many vars are
  exemplified.

## 6. Docs parity

Core `docs/` = `docs/2.0.0/` only (196 files):

- Top-level: `README.md`, `getting-started.md`, `migration.md`,
  `known-issues.md`, `platform-support.md`.
- `arguments/` (104 files): per-env-var docs grouped by module
  (`clients/`, `debugging/`, `execution/`, `file-logging/`, `main/`,
  `network/`, `perf-module/`, `performance/`, `secrets/`, `vault/`).
- `components/` (42): per-class/module reference docs.
- `conventions/` (3), `execution/` (10), `integration/` (5),
  `logging/` (4), `network/` (2), `performance/` (10), `terminal/` (1),
  `usage/` (8), `architecture/` (2).

infra-plane `docs/` = `docs/README.md` (4-line stub) +
`docs/1.5.1/arguments/` containing `README.md` (env-var index for the
`INFRA_PLANE_*` performance group) + 3 per-var docs
(`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`,
`INFRA_PLANE_UNIVERSAL_BATCH_SIZE`). The arguments README explicitly notes other
families (MongoDB, collections, Vault secrets, terminal daemon) are "not
listed here yet."

For a 2.0.0-aligned release infra-plane docs must become (minimum):

1. Rename/re-version `docs/1.5.1/` → `docs/2.0.0/` (or next release version).
2. `docs/<ver>/README.md` index + `getting-started.md`,
   `platform-support.md`, `known-issues.md` equivalents.
3. `arguments/` coverage for **all** env families, not just the 3
   performance vars: MongoDB (`MONGO_DB_*`), Vault/secrets, collections,
   auth/token settings, terminal — mirroring core's per-var file format.
4. Sections analogous to core's `usage/` (REST API usage), `integration/`
   (SDK consumption, lx-layers position), `components/` or service reference,
   `architecture/` — content is service-specific, structure should mirror.
5. `migration.md`-style doc if the core 2.0.0 package renames force
   infra-plane consumer-visible changes (env prefixes, command names).
6. Update `docs/README.md` stub into a real index.

## 7. Git state of infra-plane

- Branch: `dev`, tracking `origin/dev`, **clean working tree**
  (`git status --porcelain` empty), in sync with origin (no ahead/behind).
- `dev` is **3 commits ahead of `main`**, 0 behind:
  - `e770435` Relicensed under GPLv2.
  - `569e16f` Relicensed under MIT License.
  - `6d47913` Renamed entity commands to unified short names.
  - (plus earlier shared history; `main` tip `1517052`.)
- Recent dev commits (newest first): `e770435` GPLv2 relicensing,
  `569e16f` MIT relicensing, `6d47913` command renames, `1517052` bootstrap
  progress description, `49b7128` STYLE_GUIDE correction, `eec2ba0` perf env
  docs, `22f4792` fetch-all endpoint removal (breaking), `b398689` unit tests,
  `4226be3` auth hash check, `b95f8ec` bounded caches.
- Stash: one entry `stash@{0}: On feature/core-1.5.0: wip: version bump to
  1.5.0-beta-01 on feature/core-1.5.0` — old, unrelated to current dev work.
- Remote: `https://github.com/DP-3510/infra-plane.git`; branches `main`,
  `dev` locally and on origin.
- Note: `plan/` is gitignored in infra-plane, so `plan/core-2.0-release/`
  artifacts (including this report) are local-only — same as core.

## Parity checklist (concrete gaps to close)

**Must-do for "release as core and sdk were":**

1. **CI triggers**: add `dev` to push/PR branches in
   `.github/workflows/ci.yml` (match core lines 4-8).
2. **Build plugins**: port core's pom machinery into `infra-plane/pom.xml` —
   enforcer (Java 21/Maven 3.8+), compiler `-Xlint:all -Werror`, pinned
   surefire/jar/jacoco, metadata block (name/description/url/licenses/
   developers/scm/issueManagement), `central-publishing-maven-plugin`,
   `release` profile (sources/javadoc/gpg). Decide whether to keep
   `spring-boot-starter-parent` or switch to BOM import like core.
3. **JaCoCo**: adding the plugin makes the existing CI coverage-upload step
   functional.
4. **Core 2.0.0 API migration**: rewrite all `core.configs.*Configurations`
   imports to `core.modules.*Module`; audit `LxDataLoadControllerInt`,
   `LxExecutableInt`, `ModuleManager` plural APIs, `CoreBootstrap` builder,
   `VaultServerAdapter`, env-var prefix changes against core
   `docs/2.0.0/migration.md`; update `additional_modules/configs/` naming +
   STYLE_GUIDE vocabulary if the `Configurations`→`Module` rename is adopted
   service-side.
5. **Version source**: replace hardcoded `Main.java:24` `APP_VERSION` with a
   filtered `*-version.properties` mechanism like core's
   `core-version.properties` + `CoreVersion`.
6. **Community/release files**: add `NOTICE`; expand `README.md` (full
   service documentation), `CONTRIBUTING.md` (drop "private repository"
   wording, add core-equivalent sections), `SECURITY.md` (supported-version
   matrix + reporting prerequisites + infra-plane security notes),
   `RELEASING.md` (full maintainer prerequisites, release-shape validation,
   publication outline, artifact checklist), `CHANGELOG.md` (versioned
   sections, drop "private product line" preamble).
7. **AGENTS.md**: add dev-first/GPLv2 workflow rules adapted for
   `DP-3510/infra-plane` (mirror core's AGENTS.md).
8. **`.github` content fixes**: issue templates → `main`/`dev` branch URLs and
   `2.0.0-beta-01-SNAPSHOT` placeholders; **fix PR template's stale
   `-f core/pom.xml`** → `-f infra-plane/pom.xml`; dependabot already correct
   (`/infra-plane`).
9. **`.gitignore`**: align with core (`**/target/`, `.m2/`; decide on
   `.idea/`/`*.iml` drift).
10. **docs/**: create `docs/<release>/` tree with index, getting-started,
    platform-support, known-issues, per-env-var `arguments/` for ALL env
    families (currently only 3 perf vars documented), usage/integration/
    components sections as appropriate; retire or fold `docs/1.5.1/`.
11. **expl/**: expand beyond one env file — MongoDB/Vault/secrets env
    examples, docker template or pointer, runnable example/smoke test,
    operator-guide README.
12. **docker/**: decide whether infra-plane needs its own compose/env
    template (it is a deployable service, unlike library core) or keeps
    deferring to `docker-images`.
13. **Tests/coverage**: consider jacoco thresholds and broader test coverage
    (currently only 5 unit-test files; no controller/service/repository or
    Spring context tests).

**Probably-not-needed / decide:**

- `orch/` mailbox: untracked local-only in core; not required for
  publication parity.
- `.vscode/`: untracked in core; ignore.
- `NOTICE`: required only if publishing to Maven Central (RELEASING artifact
  checklist) — cheap to add regardless.

## Contradictions / risks / open questions

- **Core repo working tree is dirty**: `AGENTS.md` and `orch/` are untracked
  (`??`) in `/home/main/Projects/Repositories/own/sdks/core` — they exist on
  disk but are not committed. If infra-plane parity copies them, decide
  whether they should be committed anywhere (core's AGENTS.md rule file
  references the public-repo workflow; infra-plane AGENTS.md would be the
  first committed copy of that pattern).
- **Version-line tension**: core's CHANGELOG justifies `2.0.x` despite breaking
  changes as a "pre-first-public-release/product decision." infra-plane's
  breaking fetch-all REST removal is already recorded; whether infra-plane
  releases as `2.0.0-beta-01` aligned with core, or keeps `1.5.1`/`1.6.0`, is
  an undecided product/versioning question (its pom is still `1.5.1-beta-01`).
- **`ModuleManager.addAdditionalModules` (plural)**: core changelog says the
  deprecated plural APIs were *removed* in 2.0.0. infra-plane's
  `L2AppStarterImpl`/setters must be audited for removed-API usage — I did not
  fully trace every `ModuleManager` call site (19 import sites); flag for the
  migration step.
- **Spring Boot parent vs BOM**: infra-plane uses
  `spring-boot-starter-parent`; core uses plain `dependencyManagement` import.
  Keeping the parent is fine for an app but diverges from core's pom shape —
  planner decision.
- **License history**: dev history shows MIT relicensing commit *after* GPLv2
  ordering confusion (`569e16f` MIT then `e770435` GPLv2 on top) — final state
  is GPLv2, matching core. Confirm intended license before release.
- **infra-plane issue templates point at `dev` branch** while core's point at
  `main` — branch-policy decision needed (dev-first implies templates should
  probably reference `dev` for now, or both).

## Sources inspected

- infra-plane: `infra-plane/pom.xml`; all `src/main` + `src/test` Java files'
  import statements (grep); `Main.java`, `Base_Service.java`;
  `.github/workflows/ci.yml`, `dependabot.yml`, `ISSUE_TEMPLATE/*`,
  `PULL_REQUEST_TEMPLATE.md`; `README.md`, `CONTRIBUTING.md`, `SECURITY.md`,
  `RELEASING.md`, `CHANGELOG.md`, `STYLE_GUIDE.md`, `CODE_OF_CONDUCT.md`,
  `LICENSE`, `.gitignore`; `docs/**`, `expl/**`, `docker/README.md`;
  `git status/log/stash/branch`.
- core (read-only): `core/pom.xml`, `core/src/main/resources/core-version.properties`,
  `MainModule.java`, `CoreRuntimeStatus.java`, `CoreVersion` usage;
  `.github/workflows/ci.yml`, `dependabot.yml`, `ISSUE_TEMPLATE/*`,
  `PULL_REQUEST_TEMPLATE.md`; `README.md`, `CONTRIBUTING.md`, `SECURITY.md`,
  `RELEASING.md`, `CHANGELOG.md`, `NOTICE`, `AGENTS.md`, `STYLE_GUIDE.md`,
  `CODE_OF_CONDUCT.md`, `LICENSE`, `.gitignore`; `docs/2.0.0/**` tree +
  `migration.md`/`integration/*` greps; `docker/java-21/**`;
  `expl/**`; `git status` (untracked AGENTS.md, orch/).
