# spring-lifecycle-commands — PLAN

- Slug: `spring-lifecycle-commands`
- Created: 2026-12-19
- Last updated: 2026-12-19
- STATUS: DRAFT

## 2. Goal

Add `$ spring-start` and `$ spring-stop` terminal commands to the infra-plane
L2 layer so operators can gracefully stop the embedded Spring Boot web layer
at runtime (in-flight HTTP requests finish, new ones refused) and fully relaunch
it later, while core, the terminal, and all other commands keep working.

One-sentence outcome: infra-plane gains runtime control of its Spring Boot
layer — graceful stop/start commands backed by a small holder module — with
the JVM kept alive after Tomcat threads exit.

## 3. Scope

Confirmed scope (user-confirmed at intake):

- `$ spring-stop`: gracefully shut down the embedded Spring Boot web layer —
  wait for in-flight HTTP requests, refuse new ones
  (`server.shutdown=graceful` + `spring.lifecycle.timeout-per-shutdown-phase`),
  close the `ApplicationContext`, then remove stale typed-module registrations
  (`Configs_RepositoryInt`, `Services_RepositoryInt`,
  `ServiceReports_RepositoryInt`, `Tokens_RepositoryInt`) so a later start is
  clean. Core + terminal + all other commands keep working while Spring is down.
- `$ spring-start`: relaunch Spring Boot in-process (new
  `SpringApplication.run`), re-seeding secrets first — BOTH layers, in boot
  order: core `DataLoadControllerModule` (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/
  Vault coordinates, wiped by `clearSecrets()`) then `L2DataLoadController`
  (`MONGO_DB_AUTH_*`) — then clearing them again.
- Spring keeps AUTO-STARTING at boot (current behavior preserved); the commands
  are runtime control only.
- JVM-exit trap solved: all core threads are daemon and Tomcat threads are the
  only non-daemon threads — after `spring-stop` the JVM would exit. Use
  `ModuleManager.initTerminal(false)` (documented core intent,
  `core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:1123-1125`)
  so the terminal thread is non-daemon.
- Stop/start race-guarded by one lock inside the holder module (commands run on
  separate `terminal-command-*` threads).
- Holder design: small module holding `volatile ConfigurableApplicationContext`
  + lifecycle lock, registered via the `ModuleManager` additional-modules
  registry under a kebab-case key.
- Command style: DP-3510 conventions (`LxNonInteractiveCommandInt` for the long
  ops, `ProcessingResult` logging, kebab-case names, `commands/` package
  layout, `L1CommandSetter` registration group, `L1HelpCommand` group entries).

Explicit non-goals:

- No change to core (`DP-3510/core`) — no core API additions; `initTerminal(false)`
  and `removeModule` already exist.
- No `$ spring-restart` composite command, no status/health command
  (`$ spring-status`) — only start/stop were confirmed.
- No graceful shutdown of the whole JVM (`ShutdownControllerModule.shutdown`)
  — explicitly forbidden; it latches `TERMINATED` and exits the JVM
  (`core/.../lifecycle/ShutdownControllerModule.java:246-319`).
- No new env var for the shutdown timeout in this initiative (decision below;
  default property used). Revisit only if ops needs it tunable.
- No changes to sibling repos (SDK, QRE, market-data-collector).
- No docker/env-presets changes (no new env var introduced).

## 4. Current-state constraints

Evidence from `plan/spring-lifecycle-commands/research/target-repo.md` and
`research/ecosystem.md`; all paths relative to the repo root unless noted.

- `Main.main` flow (`infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`):
  `CoreBootstrapModule.start()` → `ModuleManager.initTerminal()` (daemon
  default, `Main.java:42`) → `L2AppStarterImpl.processingWithResult()` →
  `springBootStart(args)` → `clearSecrets()` → `terminal.start()` → main exits.
- `springBootStart` (`Main.java:71-83`) builds `new SpringApplication(Main.class)`,
  disables banner/startup logs, calls `app.run(args)` and DISCARDS the returned
  `ConfigurableApplicationContext` (`Main.java:82`). `run()` does not block —
  it returns after context refresh; embedded Tomcat keeps running on its own
  non-daemon threads.
- JVM-exit trap: all core threads are daemon (terminal-thread, execution
  workers, watchdogs); only Tomcat threads are non-daemon. Closing the context
  with no other non-daemon thread → JVM exits and the terminal dies.
  `ModuleManager.initTerminal(boolean daemonThread)` exists
  (`core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:1130-1143`);
  `initTerminal()` delegates with `true` (`:1126-1128`).
- Command threading: each `$` invocation runs on a dedicated
  `terminal-command-<name>` thread
  (`core/.../TerminalCommandControllerModule.java:106-148`); blocking
  `close()`/`run()` inside `processing()` blocks only that command thread.
  `LxNonInteractiveCommandInt` bypasses the input latch and is always
  concurrent (`core/.../TerminalCommandControllerModule.java:97-128`).
- Command registration: `L1CommandSetter.processingWithResult()`
  (`infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java:21-57`)
  runs during L2 bootstrap (`main/L2AppStarterImpl.java:74`), registers groups
  via `terminal.placeCommand("$ name", new XCommand())`; `$ help` replaced via
  `terminal.replaceCommand` (`L1CommandSetter.java:63`). Runtime registration
  is first-class — resolved at invoke time
  (`core/.../TerminalModule.java:28-33,137-210`).
- `L1HelpCommand` (`commands/main/L1HelpCommand.java:22-46`) builds
  `LinkedHashMap` command groups printed via `Output.formatSection` — add a new
  group.
- No `application.*` properties in `infra-plane/src/main/resources` (only
  `infra-plane-version.properties`). Graceful-shutdown properties are set via
  `SpringApplication.setDefaultProperties(Map)` inside the launch path.
  CORRECTED (critic finding 4): `infra-plane/pom.xml:9-11` uses
  `spring-boot-starter-parent` **4.2.0**, which ALREADY defaults
  `server.shutdown=GRACEFUL` and `spring.lifecycle.timeout-per-shutdown-phase=30s`
  (verified in `~/.m2` artifacts) — the earlier "default is immediate" claim
  was wrong. The explicit pin is kept as redundant-but-harmless drift
  protection; `30s` matches upstream.
- Port/SSL are applied programmatically by core's `SslSetterModule`
  (`factory.setPort`, core `SslSetterModule.java:65`) — not via properties.
- STALE TYPED-MODULE BUG: `Configs_RepositoryImpl`,
  `Services_RepositoryImpl`, `ServiceReports_RepositoryImpl`,
  `Tokens_RepositoryImpl` constructors call
  `ModuleManager.addModule(X_RepositoryInt.class, this)` which is
  putIfAbsent (`core/.../ModuleManagerModule.java:294-313`). A second
  `app.run()` silently keeps the OLD repository bound to the closed
  `MongoClient`. `ModuleManager.removeModule(Class)` exists
  (`ModuleManagerModule.java:371-399`) and rejects only fixed-root types.
  `Universal_RepositoryImpl` does NOT self-register.
- SECRETS WIPED — TWO LAYERS (critic finding 1): `Main.clearSecrets()`
  (`Main.java:85-94`) removes `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`,
  `MONGO_DB_AUTH_PWD`, `KEY_STORE_PWD`, `TRUST_STORE_PWD`. The MONGO_DB_AUTH_*
  keys are loaded by `L2DataLoadController` (`loaders/L2DataLoadController.java:78-99`)
  but `KEY_STORE_PWD`/`TRUST_STORE_PWD` are loaded ONLY by CORE loaders —
  `NetworkSecretsEnvLoaderModule` (`core/.../loaders/env/secrets/
  NetworkSecretsEnvLoaderModule.java:47-60`) and `NetworkSecretsLoaderModule`
  (`core/.../loaders/remote/secrets/NetworkSecretsLoaderModule.java:128-143`),
  orchestrated by core `DataLoadControllerModule`
  (`core/.../loaders/DataLoadControllerModule.java:13-66`, public, takes
  `LxEnvironmentInt`) during `CoreStarterModule.java:192-243`. A restart must
  reseed BOTH controllers in boot order (core first, then L2), then
  `clearSecrets()` again. `MongoDBSetter` builds credentials only if secrets
  exist (`setters/MongoDBSetter.java:61-66`); missing `KEY_STORE_PWD`/
  `TRUST_STORE_PWD` → broken SSL silently (core `SslSetterModule.java:39-51`).
- BOOT-FAILURE SEMANTICS TODAY: `springBootStart` lets `app.run(args)` throw;
  the exception propagates to `main`'s catch →
  `ShutdownControllerModule.shutdown(1)` (`Main.java:65-68`) — fail-fast, and
  `clearSecrets()` is skipped on that path (`Main.java:54` never reached).
  `launchInitial` returning `ProcessingResult` must preserve this contract.
- `SavedTokens`/`SavedServices`/`SavedConfigs`/`SavedServiceReports` static RAM
  caches are context-independent and survive restart; `SavedX.reloadAll`
  heals once repository registrations are corrected.
- Spring shutdown hook per context is removed on `close()` — repeated
  run/close cycles are safe. `context.close()` → SmartLifecycle reverse order →
  bean destruction (`MongoClient.close()`).
- No `@PreDestroy`/`@PostConstruct`/`DisposableBean` anywhere in infra-plane.
- Tests: JUnit 5 only (no Mockito), surefire `useModulePath=false`,
  `-Xlint:all -Werror` (`infra-plane/pom.xml:108-111,179-182,206-213`).
  `ModuleManager.resetForTests()` and `EnvironmentModule.of(Map)` exist and
  are used by loader tests (e.g.
  `src/test/java/.../loaders/env/MongoDBSecrets_EnvLoaderTest.java:28-34`).
  No Spring context tests exist; plain JUnit + fakes is the established
  pattern. jcstress is opt-in via `-Pjcstress`.
- CI (`.github/workflows/ci.yml`): verify job runs
  `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` (:68); docs job runs
  `bash tools/docs/check-docs.sh` (:102); docs pages need a
  `**Last verified:**` footer.

## 5. Conventions implementation must follow

- DP-3510 Java style (canonical: `/home/main/.codex/skills/dp3510-java-style/SKILL.md`):
  4 spaces, no tabs, LF, brace on same line, `catch`/`else` on new line;
  one parameter per line with `) {` on its own line; single-statement `if`
  without braces on next line; `// SECTION` comments; member order
  VARIABLES → CONSTRUCTORS → GETTERS & SETTERS → VALIDATORS → rest;
  validator functions immediately after getters/setters.
- `ProcessingResult<T>` for every fallible operation, public or private;
  `ProcessingResult.error(LogStatus.EXCEPTION, "...", e)` in catch blocks;
  result variables end with `Result`; English messages ending with a period,
  values in `[...]`.
- No exceptions escaping module internals; no Javadoc, Lombok, records,
  `var`, streams, lambdas, `Optional`, enhanced-for (use indexed `for`),
  checked `throws`.
- Commands: `implements LxNonInteractiveCommandInt`, single
  `public void processing()` wrapped in try/catch, kebab-case `$` names,
  one class per command under `commands/<group>/`.
- Registration: new private `setSpringCommands(TerminalModule)` group method
  in `L1CommandSetter`, invoked from `processingWithResult()` with the same
  null-check/error-propagation pattern; `placeCommand` per command with
  per-command failure checks.
- Help: new `LinkedHashMap` group in `L1HelpCommand` constructor + entry in
  `commandGroups`.
- Holder registered via `ModuleManager.addAdditionalModule("spring-runtime", holder)`
  / fetched via `(SpringRuntimeModule) ModuleManager.getAdditionalModules("spring-runtime")`
  (kebab-case key, QRE precedent `"infra-plane-adapter"`).
- Secrets stay `char[]`-only in the secret store; never log secret material.
- Concurrency: all lifecycle transitions serialized on one lock inside the
  holder; `volatile` for the context reference; ship a concurrency unit test.
- Commit messages: short capitalized English sentence ending with a period.
- All changes on `dev` branch first; never commit to `main`.

## 6. Proposed structure

New files:

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java`
  — holder/lifecycle module holding `volatile ConfigurableApplicationContext`
  + lifecycle lock + TWO `LxDataLoadControllerInt`s (core
  `DataLoadControllerModule` for `KEY_STORE_PWD`/`TRUST_STORE_PWD`/Vault,
  `L2DataLoadController` for `MONGO_DB_AUTH_*`) — see
  `sections/architecture-lifecycle.md`.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringApplicationRunnerInt.java`
  — narrow seam interface `ConfigurableApplicationContext run(String[] args)`
  so the holder is unit-testable without a real Spring context.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringBootApplicationRunner.java`
  — production runner: builds `SpringApplication(Main.class)`, sets banner/
  startup-log suppression (moved from `Main.springBootStart`), pins
  `setDefaultProperties` via an exposed `DEFAULT_PROPERTIES` constant
  (`server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s` —
  redundant on Boot 4.2.0, kept as drift protection), calls `run(args)`.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStopCommand.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStartCommand.java`

Changed files:

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`
  - `ModuleManager.initTerminal()` → `ModuleManager.initTerminal(false)` (:42).
  - `springBootStart` delegates to `SpringRuntimeModule`: creates holder,
    `ModuleManager.addAdditionalModule("spring-runtime", holder)`, calls
    `launchInitial(args)` (no secret reseed at boot), and on
    `!getSuccess()` calls `ShutdownControllerModule.shutdown(1)` —
    preserving today's fail-fast (`Main.java:65-68`); `clearSecrets()` is
    skipped on boot failure, same as today; on success Main calls
    `holder.clearSecrets()` (moved from `Main.clearSecrets`), keeping
    `char[]` wipe discipline.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java`
  - new `setSpringCommands(terminal)` group; import `commands.lifecycle.*`.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/main/L1HelpCommand.java`
  - new `springCommands` LinkedHashMap + `"Spring lifecycle"` group entry.

Docs files (full inventory in steps `docs-registry`/`docs-narrative`):
`docs/operations/terminal.md`, `docs/reference/conventions/command-naming.md`,
`docs/service/saved-entities.md`, `docs/testing/guarantees-registry.md`,
`docs/2.0.0/components/README.md`, `docs/2.0.0/getting-started.md`,
`docs/architecture/{README,module-orientation,boot-sequence}.md`,
`docs/operations/{README,known-issues}.md`, `docs/guides/{getting-started,
configuration}.md`, `CHANGELOG.md`, `docker/README.md`,
`docker/development/README.md`, `docker/production-balanced/README.md`,
`docker/production-memory-bound/README.md`. Confirmed NO changes:
`docker/*/docker-compose.md`, `core-env/*.md`, `env-presets/*` (9 dirs, `.env`
only), `docker/java-21/*`, `expl/*` — no new env var (gap inventory verified).

New test files:

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java`
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringCommandsTest.java`
  (or folded into the module test file's package layout per repo convention —
  implementer places command tests under `commands/lifecycle/`).

Detailed design: `sections/architecture-lifecycle.md`, `sections/commands.md`.

## 7. Ecosystem integration

- Core (`DP-3510/core`, read-only): uses existing contracts only —
  `ModuleManager.initTerminal(boolean)` (`ModuleManager.java:1130`),
  `ModuleManager.addAdditionalModule/getAdditionalModules/removeAdditionalModule`
  (`ModuleManager.java:549-589`), `ModuleManager.removeModule(Class)`
  (`ModuleManagerModule.java:371`), `LxNonInteractiveCommandInt`,
  `LxDataLoadControllerInt`, `LxSecretStoreInt`, `ProcessingResult`/`LogStatus`.
  NO core changes, NO core release needed.
- infra-plane-integration-sdk: untouched.
- Sibling services (QRE, market-data-collector, feature-engine): untouched;
  QRE `$ g-stop` is the drain/await precedent only — no restart precedent
  exists in the ecosystem (research/ecosystem.md:64-68).
- Cross-repo effect: none; infra-plane `dev` branch only.

## 8. Data contracts

Not relevant — no remote-config keys, no remote-report documents, no new
persistent collections, no env vars. The only "contract" is the internal
additional-module key `"spring-runtime"` and the in-memory holder state.
(If the open question on a configurable shutdown timeout is later approved,
that would introduce an env var + builder + docs contract — explicitly out of
scope now.)

## 9. Deployment plan

Not a deployment change — runtime feature inside the existing infra-plane
artifact. No Dockerfile/image/compose/env-preset changes and no new env vars;
the only `docker/` edits are one-line operator notes in four READMEs
(`docker/README.md`, `docker/development/README.md`,
`docker/production-balanced/README.md`,
`docker/production-memory-bound/README.md`) — verified no changes needed in
`docker/*/docker-compose.md`, `core-env/*.md`, `env-presets/*` (9 dirs,
`.env` only), `docker/java-21/*`, `expl/*`. The service keeps auto-starting Spring at
boot; operators gain two terminal commands. Deployment = normal `dev` → CI →
`main` promotion per repo AGENTS.md.

## 10. Control and operational surface

- New terminal commands (registered in `L1CommandSetter`, listed in `$ help`
  under a "Spring lifecycle" group):
  - `$ spring-stop` — graceful context close; unconditional idempotent
    removal of the four stale typed repository modules; logs `MESSAGE`
    milestones (draining, context closed, stale modules removed); WARNING
    when already stopped (cleanup still runs — heals failed-start residue);
    blocks the invoking `terminal-command-*` thread until close finishes or
    the shutdown-phase timeout elapses.
  - `$ spring-start` — reseeds secrets on BOTH layers in boot order (core
    `DataLoadControllerModule` env+remote, then `L2DataLoadController`
    env+remote), launches a new `SpringApplication`, captures the context,
    clears secrets; ERROR when already running or when secret reload / launch
    fails (launch failure also cleans stale modules — retryable).
- After `$ spring-stop`: HTTP port refuses new connections; all other `$`
  commands (`$ ls-*`, `$ rl-*`, `$ pg-*`, core built-ins) keep working; the
  JVM stays alive because the terminal thread is non-daemon.
- Logs via `ProcessingResult` only (INFO/WARNING/ERROR/EXCEPTION), values in
  `[...]`; no secret material ever logged.
- No new endpoints, stats, or collections.

## 11. Step decomposition

Wave 1: `holder-module`. Wave 2 (parallel, disjoint touches): `main-wiring`,
`commands`. Wave 3: `tests`. Wave 4 (parallel, disjoint touches):
`docs-registry`, `docs-narrative`. Live state table: `STATUS.md`.

### Step holder-module — SpringRuntimeModule + runner seam
- id: holder-module
- stage: implementation
- title: Spring runtime holder module and SpringApplication runner seam
- goal: a thread-safe holder owning the volatile `ConfigurableApplicationContext`,
  the lifecycle lock, BOTH secret-reload layers (core `DataLoadControllerModule`
  then `L2DataLoadController`, boot order), `clearSecrets`, unconditional
  idempotent `removeStaleRepositoryModules()` cleanup (stop + every launch
  failure path), and a narrow `SpringApplicationRunnerInt` seam with the
  production `SpringBootApplicationRunner` exposing `DEFAULT_PROPERTIES`.
- depends_on: []
- touches: [infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java, infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringApplicationRunnerInt.java, infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringBootApplicationRunner.java]
- inputs: [PLAN.md §3/§4/§6, sections/architecture-lifecycle.md, research/target-repo.md, research/ecosystem.md, reviews/critic-ecosystem.md findings 1-2]
- outputs: the three new module classes; `SpringRuntimeModule` API:
  `start()` (core secrets env+remote → L2 secrets env+remote → launch →
  capture context → clearSecrets; launch failure runs module cleanup),
  `stop()` (graceful close → unconditional idempotent removeModule ×4 →
  clear ref), `launchInitial(String[] args)` (boot path, no reseed, error
  `ProcessingResult` on failure — never throws), `clearSecrets()`,
  `isRunning()`, `get()`, constant `ADDITIONAL_MODULE_KEY = "spring-runtime"`;
  `SpringBootApplicationRunner.DEFAULT_PROPERTIES` static map.
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` succeeds (module compiles standalone).
  - `DEFAULT_PROPERTIES` contains `server.shutdown=graceful` and
    `spring.lifecycle.timeout-per-shutdown-phase=30s`.
  - All lifecycle transitions synchronized on one lock; context field volatile.
  - `start()` invokes core controller before L2 controller before `run()`.
  - `removeStaleRepositoryModules()` runs on `stop()` (post-close or
    already-stopped) AND on every `launch` failure path.
- size: one module boundary (new holder + two runner classes)

### Step main-wiring — Main.java non-daemon terminal + holder bootstrap
- id: main-wiring
- stage: implementation
- title: Wire holder into Main and keep JVM alive via non-daemon terminal
- goal: `Main.main` calls `ModuleManager.initTerminal(false)`; `springBootStart`
  creates/registers the holder (`addAdditionalModule("spring-runtime", ...)`),
  calls `launchInitial(args)` (no secret reseed at boot), checks the result —
  on `!getSuccess()` calls `ShutdownControllerModule.shutdown(1)` preserving
  today's fail-fast and skips `clearSecrets()` (same as today's exception
  path); on success calls `holder.clearSecrets()`.
- depends_on: [holder-module]
- touches: [infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java]
- inputs: [PLAN.md §3/§4/§6, sections/architecture-lifecycle.md (boot-failure
  contract), holder-module outputs]
- outputs: modified Main.java only.
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` succeeds.
  - `initTerminal(false)` present; `launchInitial` result checked with
    `shutdown(1)` on failure; `clearSecrets()` runs only on success and is
    owned by the holder (no duplicate wipe logic left in Main).
  - Boot path performs NO secret reload (secrets loaded once by core+L2
    bootstrap).
- size: one file

### Step commands — spring-start/spring-stop commands + registration + help
- id: commands
- stage: implementation
- title: Lifecycle command classes, setter group, help entries
- goal: `commands/lifecycle/SpringStopCommand` and `SpringStartCommand`
  (`LxNonInteractiveCommandInt`) resolving the holder via
  `ModuleManager.getAdditionalModules("spring-runtime")`; new
  `setSpringCommands(terminal)` in `L1CommandSetter`; new "Spring lifecycle"
  group in `L1HelpCommand`.
- depends_on: [holder-module]
- touches: [infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStopCommand.java, infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/lifecycle/SpringStartCommand.java, infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/L1CommandSetter.java, infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/main/L1HelpCommand.java]
- inputs: [PLAN.md §4/§9, sections/commands.md, holder-module outputs]
- outputs: two command classes + modified setter/help.
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` succeeds.
  - Commands registered as `$ spring-stop` / `$ spring-start` via
    `placeCommand`; `$ help` shows a "Spring lifecycle" group.
  - Null-holder path logs ERROR and returns; no exceptions escape `processing()`.
- size: one command group

### Step tests — holder + command unit tests
- id: tests
- stage: tests
- title: Unit and concurrency tests for SpringRuntimeModule and commands
- goal: JUnit 5 tests covering stop-on-empty (still runs idempotent cleanup),
  stop closes context + removes the four typed repository modules,
  stop-while-stopped cleanup heal, start-when-running rejection, BOTH-layer
  secret reseed ordering (core env → core remote → L2 env → L2 remote before
  `run()`), `clearSecrets` after success, each reseed-step failure aborts
  before `run()`, `launchInitial` performs no reseed, launch failure runs
  `removeStaleRepositoryModules()` and leaves retryable STOPPED state,
  `DEFAULT_PROPERTIES` content assertion, concurrent stop/start
  serialization, and command null-holder error paths — using fake
  `SpringApplicationRunnerInt` (returns `AnnotationConfigApplicationContext`
  or `GenericApplicationContext`), TWO recording `LxDataLoadControllerInt`
  fakes, and `ModuleManager.resetForTests()`.
- depends_on: [holder-module, main-wiring, commands]
- touches: [infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java, infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/lifecycle/]
- inputs: [sections/verification.md, all implementation outputs]
- outputs: new test files; all green under `mvn verify`.
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` passes with new tests.
  - Concurrency test demonstrates serialized lifecycle transitions.
  - Both-layer reseed order asserted via recording fakes.
- size: one test concern group

### Step docs-registry — command registry, counts, guarantees, changelog-adjacent registry pages
- id: docs-registry
- stage: docs
- title: Update command registry pages and hard-count references
- goal: every page that enumerates infra-plane commands/counts reflects the
  two new registrations (16→18 total, 15→17 placeCommand) with verbatim help
  text in lockstep with `L1HelpCommand`.
- depends_on: [tests]
- touches: [docs/operations/terminal.md, docs/reference/conventions/command-naming.md, docs/service/saved-entities.md, docs/testing/guarantees-registry.md, docs/2.0.0/components/README.md, docs/operations/README.md, CHANGELOG.md]
- inputs: [sections/commands.md, sections/verification.md (gap inventory), landed code state]
- outputs: updated registry/count pages + CHANGELOG `## [2.0.0-beta-01] - Unreleased` → Added entries (`$ spring-start`, `$ spring-stop`) and Changed entry (`initTerminal(false)` non-daemon terminal).
- acceptance:
  - `bash tools/docs/check-docs.sh` passes.
  - `command-naming.md` I2 prefix-family rule deliberately amended for the
    `spring-` lifecycle family (it violates "<verb>-<entity>" — record the
    design decision), I3/I6/I7 counts and registry table rows added.
  - `guarantees-registry.md` gains a spring-lifecycle guarantee row with a
    valid Status value; `terminal.md` count + quick-reference updated;
    `saved-entities.md` count fixed; every touched page footer is
    `**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>`.
- size: one docs concern (registry/count pages)

### Step docs-narrative — architecture, guides, docker notes
- id: docs-narrative
- stage: docs
- title: Update narrative docs, boot-sequence diagram, guides, docker READMEs
- goal: narrative/architecture pages describe the landed lifecycle behavior
  accurately, including the JVM-keep-alive nuance and secret-reseed semantics.
- depends_on: [tests]
- touches: [docs/architecture/boot-sequence.md, docs/architecture/README.md, docs/architecture/module-orientation.md, docs/2.0.0/getting-started.md, docs/guides/getting-started.md, docs/guides/configuration.md, docs/operations/known-issues.md, docker/README.md, docker/development/README.md, docker/production-balanced/README.md, docker/production-memory-bound/README.md]
- inputs: [sections/architecture-lifecycle.md, sections/verification.md (gap inventory), landed code state]
- outputs: updated narrative pages; boot-sequence mermaid + Phase 2/3 text
  reflect context capture in holder and post-`spring-stop` JVM keep-alive via
  non-daemon terminal threads; `configuration.md` "redeploy to change config"
  claim verified against actual restart env/config behavior and carved out if
  needed; `known-issues.md` design-constraint entry (code-default 30s
  graceful timeout; both-layer secret reseed); one-line operator notes in the
  four docker READMEs.
- acceptance:
  - `bash tools/docs/check-docs.sh` passes (mermaid still valid —
    `check-mermaid.mjs`).
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` still passes.
  - No claims about behavior that is not in the landed code (docs-sync
    invariant); footers `**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>`.
- size: one docs concern (narrative pages)

## 12. Verification plan

Exact commands (from CI `.github/workflows/ci.yml` + `infra-plane/pom.xml`):

```bash
cd /home/main/Projects/Repositories/own/apps/infra-plane
mvn -B -ntp -f ./infra-plane/pom.xml clean verify   # CI verify job (:68)
bash tools/docs/check-docs.sh                      # CI docs job (:102)
```

Manual/exploratory verification (runbook captured in `sections/verification.md`,
executed by reviewer/operator, not CI): boot → auto-start confirmed →
`$ spring-stop` → port refuses, `$ ls-*` works, JVM alive → `$ spring-start` →
port serves, repositories healthy.

## 13. Publication plan

- Purpose branch: `dev` (repo public GPLv2; `dev` first — never `main`).
- Commit split (short capitalized sentence ending with a period):
  1. implementation — `Added Spring runtime lifecycle module.` /
     `Added spring-start and spring-stop commands.` /
     `Kept terminal non-daemon for spring-stop JVM survival.`
  2. tests — `Added SpringRuntimeModule tests.`
  3. docs-registry — `Updated command registry docs for spring lifecycle commands.`
  4. docs-narrative — `Documented spring lifecycle operations and boot sequence.`
- Push + PR to `dev`: ONLY on explicit user request. Merge to `main` only on
  explicit user request AND after a green CI run on `dev`.

## 14. Open questions

Confirmed decisions are in §2/§3/§11; these remain open:

1. **Shutdown timeout value**: mostly resolved by the critic finding —
   Spring Boot 4.2.0 already defaults `server.shutdown=GRACEFUL` +
   `timeout-per-shutdown-phase=30s`, and the plan pins exactly those values
   as drift protection. Only confirm `30s` is the desired drain bound (vs.
   e.g. 60s); no env var is introduced either way.
2. **Naming**: proposed `SpringRuntimeModule` + `"spring-runtime"` key +
   `commands/lifecycle/` package. Alternatives `"spring-context"` /
   `commands/spring/` — flag if different names are preferred. NOTE: the
   `spring-` prefix is a NEW command-prefix family that violates the
   `command-naming.md` I2 "<verb>-<entity>" rule — the docs-registry step
   amends that rule deliberately; naming alternatives should be weighed
   against that convention.
3. **jcstress**: repo has opt-in jcstress (`-Pjcstress`). The holder has one
   `synchronized` lifecycle lock; plan requires a JUnit concurrency test but
   leaves a jcstress scenario optional — confirm whether one is wanted.

Env-var trade-off (decision RECORDED as "default property", reopenable):
a new env var would require a `builders/env/modules/*` builder +
`L2DataLoadController` wiring + docs page + every `docker/*/infra-plane.env`
and `expl/environment/*.env.example` entry
(research/target-repo.md:78-84). A `SpringApplication.setDefaultProperties`
entry is one line, needs no plumbing, and matches the repo's "no
application.* properties" reality. Cost: the timeout is not operator-tunable
without a rebuild; if ops needs it, add an `INFRA_PLANE_*`-style var later via
the standard builder path.
