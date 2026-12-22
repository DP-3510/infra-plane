# Terminal command reference

Every `$` command available in a running infra-plane service, verified against
the two registration sites: core's `CommandSetterModule`
(`core/setters/CommandSetterModule.java`, run inside the `TerminalModule`
constructor) and infra-plane's `L1CommandSetter`
(`setters/L1CommandSetter.java`, run during the L2 bootstrap step
`L2AppStarterImpl.java:74`).

Naming rules and the infra-plane registry conventions live in
[../reference/conventions/command-naming.md](../reference/conventions/command-naming.md);
core's command mechanics (threading, `$ interrupt`, unknown-command handling)
are documented in the core repository at
`core/docs/operations/terminal.md`.

## How the command set is assembled

1. `Main.main` calls `ModuleManager.initTerminal(false)` after core bootstrap
   (`Main.java:42`); the non-daemon terminal thread is what keeps the JVM alive
   after the embedded Tomcat threads exit on `$ spring-stop` (see
   [Spring lifecycle commands](#spring-lifecycle-commands) below). Under
   `MAIN_MODULE_FAILSAFE_MODE`/`MAIN_MODULE_NEVER_TERMINATE_MODE` core's
   non-daemon `jvm-liveness-sentinel` thread is a second JVM pin — see
   [boot-sequence.md](../architecture/boot-sequence.md). The
   `TerminalModule` constructor immediately registers
   **all core built-ins** via `new CommandSetterModule().setBuildInCommands(this)`
   (`core/terminal/TerminalModule.java:79`).
2. The L2 starter then runs `L1CommandSetter`, which registers infra-plane's
   commands and **replaces** `$ help` with `L1HelpCommand`
   (`L1CommandSetter.java:63`) — the replacement prints core's help text plus
   an `INFRA-PLANE commands` section, so `$ help` covers both layers.
3. Input rules (core-owned): commands are invoked as `$ <kebab-name>`; input
   not starting with `$` is routed to an active input-consuming command or
   rejected; unknown names produce a warning. All infra-plane commands are
   non-interactive/snapshot — none consumes follow-up input.

## Infra-plane commands (22 registration calls over 21 names + 1 overlay)

Registered by `L1CommandSetter` in eight groups; descriptions are verbatim
from `L1HelpCommand` (`commands/main/L1HelpCommand.java:22-65`). Counting
convention: `L1CommandSetter` issues **22 registration calls** — 20
`placeCommand` (5 `ls-*` + 5 `rl-*` + 5 `pg-*` + 3 `spring-*` + 2 status)
plus 2 `replaceCommand` (`$ help` and the `$ rb-modules` overlay, which
replaces a core-registered name rather than adding one). The five
entity kinds are `services`, `configs`, `reports`, `tokens`, and the
aggregate `entities`.

### `$ help` (replacement)

Prints the core command text followed by the `INFRA-PLANE commands`
section. Registered via `terminal.replaceCommand("$ help", ...)`, not
`placeCommand`.

### List commands — synchronous RAM reads

| Command | Description | Implementation |
|---------|-------------|----------------|
| `$ ls-services` | outputs saved services stored in RAM | `SavedServicesListCommand` |
| `$ ls-configs` | outputs saved configs stored in RAM | `SavedConfigsListCommand` |
| `$ ls-reports` | outputs saved reports stored in RAM | `SavedReportsListCommand` |
| `$ ls-tokens` | outputs saved tokens stored in RAM | `SavedTokensListCommand` |
| `$ ls-entities` | outputs all saved entities stored in RAM | `SavedEntitiesListCommand` |

The four per-entity commands extend `SavedEntitiesListCommandBase`; they
print the cached ids plus last-activity data and the
"no saved … in RAM" message when the store is empty. `$ ls-entities` fans
out across all four stores. These are plain reads of the `Saved*`
in-memory caches — no engine involvement.

### Reload commands — execution-engine workloads

| Command | Description | Workload id |
|---------|-------------|-------------|
| `$ rl-services` | reloads saved services from the database into RAM | `saved-services-reload` |
| `$ rl-configs` | reloads saved configs from the database into RAM | `saved-configs-reload` |
| `$ rl-reports` | reloads saved reports from the database into RAM | `saved-reports-reload` |
| `$ rl-tokens` | reloads saved tokens from the database into RAM | `saved-tokens-reload` |
| `$ rl-entities` | reloads all saved entities from the database into RAM | runs the four sub-commands sequentially |

**Reload precondition:** `SavedEntitiesExecutor.reload()` refuses the run
with an `ERROR` result — before any workload is registered — unless the
spring application context is running (`SpringRuntimeModule.isRunning()`)
**and** MongoDB is effectively available
the `MongoDBModule.state()` snapshot's `mongoDbUse`/`wereLoaded` flags).
The second check is deliberately stronger than `wereLoaded` alone: the env
loader reports `wereLoaded=true` even on `MONGO_DB_USE=false` (the group is
skipped with unset config fields). Without this guard a reload while Spring is
stopped would wipe each RAM cache and then fail every per-item refetch —
leaving the caches silently empty. `$ pg-*` commands are unaffected
(purge is RAM-only). Declared residual: with `MONGO_DB_USE=true` but the
`MongoClient` build failed (e.g. `MONGO_DB_AUTH=true` with missing secrets),
the snapshot check still passes and the reload degrades to per-item failures.

### Purge commands — execution-engine workloads

| Command | Description | Workload id |
|---------|-------------|-------------|
| `$ pg-services` | purges saved services from RAM | `saved-services-purge` |
| `$ pg-configs` | purges saved configs from RAM | `saved-configs-purge` |
| `$ pg-reports` | purges saved reports from RAM | `saved-reports-purge` |
| `$ pg-tokens` | purges saved tokens from RAM | `saved-tokens-purge` |
| `$ pg-entities` | purges all saved entities from RAM | runs the four sub-commands sequentially |

Purge removes entries from the in-RAM `Saved*` caches only — the database
is untouched.

### Execution-engine execution and the honest outcome contract

Every `$ rl-*`/`$ pg-*` command (except the `*-entities` fan-out wrappers,
which invoke the four per-entity commands) submits its work to the **core
execution engine** through `SavedEntitiesExecutor`
(`execution/SavedEntitiesExecutor.java`) — not to an inline loop. Consequences
for operators:

- **Progress and cancellation come from the engine**: each run gets its own
  progress bars (nested under any active parent session) and honors
  cooperative cancellation — cancel via `$ interrupt` or the engine's
  cancellation path; a cancelled run reports honestly instead of pretending
  success.
- **`WORKLOAD_RUN_ID` row**: successful command output prints a section
  containing `WORKLOAD_RUN_ID` (the engine run id) plus the result count —
  `TOTAL_ELEMENTS` for reload, `PURGED_ELEMENTS` for purge.
- **Outcome honesty**: the executor reports success **only** on
  `WorkloadOutcome.COMPLETED`. `FAILED`/`CANCELLED`/`TERMINATED` outcomes
  surface as `ProcessingResult.error` and the command prints no success
  section; if the bounded sync-drain wait expires before the outcome is
  known, the command reports an honest `WARNING` ("outcome unknown — check
  `$ exe-status`") rather than guessing. Inspect any run afterwards with
  `$ exe-status` / `$ exe-stats`.
- **Serialization**: a static `ENGINE_LOCK` allows one saved-entity engine
  run in flight at a time, so concurrent `$ rl-*`/`$ pg-*` invocations are
  queued, not interleaved; run-id → outcome correlation stays correct.
- **Workload registration**: each workload registers once per engine
  instance (identity-checked; re-registers cleanly if the engine is
  recreated) and one shared run-result collector listener stays attached —
  repeated calls never mix outcomes.

### Spring lifecycle commands

| Command | Description | Implementation |
|---------|-------------|----------------|
| `$ spring-stop` | gracefully stops the embedded spring application context | `SpringStopCommand` → `SpringRuntimeModule.stop()` |
| `$ spring-start` | relaunches the embedded spring application context | `SpringStartCommand` → `SpringRuntimeModule.start()` |
| `$ spring-restart` | atomically stops and relaunches the embedded spring application context | `SpringRestartCommand` → `SpringRuntimeModule.restart()` |

All three commands are `LxNonInteractiveCommandInt` adapters over the
`spring-runtime` holder module (`modules/SpringRuntimeModule.java`),
registered in the `setSpringCommands` group of `L1CommandSetter` and listed
under the `Spring lifecycle` group of `$ help`. All lifecycle transitions
are serialized on one lock inside the holder; the context reference is
`volatile`.

- **Graceful drain, then close**: `$ spring-stop` closes the Spring
  `ConfigurableApplicationContext` with `server.shutdown=graceful` and
  `spring.lifecycle.timeout-per-shutdown-phase=30s` pinned as default
  properties by `SpringBootApplicationRunner.DEFAULT_PROPERTIES` — a code
  default with **no env var**, kept as drift protection over the Spring Boot
  4.2.0 built-ins. In-flight HTTP requests finish (bounded by the 30s
  shutdown-phase timeout), new connections are refused, then the context
  closes. The invoking `terminal-command-*` thread blocks for the duration.
- **What stays alive**: core, the terminal, and every other `$` command keep
  working while Spring is down. The JVM does not exit because
  `Main.main` initializes the terminal with `initTerminal(false)` — a
  non-daemon terminal thread outlives the Tomcat threads. When
  `MAIN_MODULE_FAILSAFE_MODE` or `MAIN_MODULE_NEVER_TERMINATE_MODE` is set,
  core's `jvm-liveness-sentinel` thread is a second non-daemon pin that
  keeps the JVM alive even over an all-daemon thread set; it never
  initiates shutdown itself.
- **Stale repository cleanup**: on every stop — and on every failed launch —
  the holder unconditionally removes the four typed repository modules
  (`Configs_RepositoryInt`, `Services_RepositoryInt`,
  `ServiceReports_RepositoryInt`, `Tokens_RepositoryInt`) via
  `ModuleManager.removeModule`, healing putIfAbsent registrations that would
  otherwise route to a dead `MongoClient`. Stopping an already-stopped
  context still runs this cleanup and reports a `WARNING`.
- **Relaunch**: `$ spring-start` first reseeds secrets on both layers in
  boot order — core `DataLoadControllerModule` (`KEY_STORE_PWD`,
  `TRUST_STORE_PWD`, Vault coordinates), then `L2DataLoadController`
  (`MONGO_DB_AUTH_*`) — then launches a fresh `SpringApplication` and clears
  the secrets again. Starting while already running is rejected with a
  `WARNING`; a secret-reload or launch failure aborts before `run()` and
  leaves the holder in a retryable stopped state (cleanup already ran).
- **Atomic restart**: `$ spring-restart` (`SpringRuntimeModule.restart()`)
  performs the whole stop+start sequence under the same `lifecycleLock` —
  no other lifecycle command can interleave. It snapshots the original
  launch args before stopping (so the new context is launched with the
  same arguments), refreshes the data-load controllers first if the
  registered environment instance changed (an `$ env-edit` since boot is
  honored), then runs the same reseed→launch→clear cycle as
  `$ spring-start`. On a stopped holder it degrades to a start; a stop
  failure aborts before relaunch, and a relaunch failure leaves an honest
  stopped state.
- **Environment freshness**: before every `start()`/`restart()`/
  `rebuildConfigurationModules()` the holder compares the registered
  `LxEnvironmentInt` instance by identity; if `$ env-edit` replaced it,
  both data-load controllers are rebuilt against the new environment —
  env edits to `MONGO_DB_*`/`INFRA_PLANE_*` take effect on the next
  `$ spring-start`/`$ spring-restart`/`$ rb-modules` without a process
  restart. (The running `MongoClient` bean itself is bound at context
  creation, so changed mongo coordinates reach it only after a context
  relaunch — `$ rb-modules` prints a `$ spring-restart` advisory when the
  context is running.)
- Spring still **auto-starts at boot** — `launchInitial` performs no secret
  reseed because secrets are loaded once by the core and L2 bootstrap; the
  commands are runtime control only.

### Status commands

| Command | Description | Implementation |
|---------|-------------|----------------|
| `$ mongo-status` | outputs mongo-db configuration and per-collection availability status | `MongoStatusCommand` |
| `$ iperf-stats` | outputs infra-plane performance module registration and tuning knobs | `InfraPlanePerformanceStatsCommand` |

Both are `LxNonInteractiveCommandInt` thin adapters registered in the
`setStatusCommands` group of `L1CommandSetter` and listed under the
`Status` group of `$ help`.

- **`$ mongo-status`** always prints the `MongoDBModule` configuration
  snapshot (`MONGO_DB_USE`, `WERE_LOADED`, host, port, `MONGO_DB_AUTH` flag —
  never secret values — and `INFRASTRUCTURE_DATA_BASE_NAME`), then
  `CLIENT_AVAILABLE`/`CONNECTION` rows and one row per collection
  (`SERVICES COLLECTION`, `CONFIGS COLLECTION`, `SERVICES REPORTS
  COLLECTION`, `TOKENS COLLECTION`). The collection factory bean is
  resolved from the running spring context via
  `SpringRuntimeModule.getBean`; when mongo is disabled or not loaded the
  probe rows print `SKIPPED`, when the probe cannot determine existence
  (no context, no bean, client down, failed connection, null names) they
  print `UNKNOWN`, and only a live client prints `EXISTS`/`MISSING` — a
  client-down state never reads as "collections absent".
- **`$ iperf-stats`** prints `REGISTRATION` (`REGISTERED`/`NOT_REGISTERED`)
  for the `InfraPlanePerformanceModule` typed module plus `ARE_SET` and
  the four knobs (`SAVED_ENTITIES_IDLE_TTL_MS`,
  `SAVED_ENTITIES_MAX_SIZE`, `UNIVERSAL_BATCH_SIZE`,
  `UNIVERSAL_SCAN_PAGE_SIZE`).

## Core built-in commands (28)

Registered by core's `CommandSetterModule` for every core-based application,
including infra-plane. Descriptions are grouped as in
`CommandSetterModule.java:82-139`; per-command detail lives in the core
repository (`core/docs/operations/terminal.md`,
`core/docs/reference/conventions/command-naming.md`).

### Main / session (7)

| Command | Function |
|---------|----------|
| `$ help` | prints the registered command surface — **replaced by infra-plane's `L1HelpCommand`**, which prepends core's help text |
| `$ clear` | clears the terminal screen |
| `$ gc` | requests a garbage collection |
| `$ start` | marks the application active (`MAIN_MODULE_IS_APP_ACTIVE` propagation) |
| `$ stop` | marks the application inactive |
| `$ interrupt` | cooperatively interrupts the active input-consuming command |
| `$ terminate` | terminates the application |

### Status / diagnostics (14)

| Command | Function |
|---------|----------|
| `$ all-stats` | aggregate status snapshot across modules |
| `$ main-stats` | main-module status (`MAIN_MODULE_*` values) |
| `$ rtm-stats` | runtime status |
| `$ dbg-stats` | debugging-module status |
| `$ ntw-stats` | network-module status (Phase 2) |
| `$ vlt-stats` | vault-module status (Phase 2) |
| `$ cli-stats` | HTTP-clients-module status (Phase 2) |
| `$ sec-stats` | secrets-store status overview |
| `$ prf-stats` | performance-module status; toggles the metrics row in enhanced mode |
| `$ mod-stats` | additional-modules registry status |
| `$ log-sessions` | file-logging session list |
| `$ log-audit` | file-logging audit view |
| `$ exe-stats` | execution-engine statistics |
| `$ exe-status` | execution-engine run states — use it to inspect `$ rl-*`/`$ pg-*` workload runs |

### Modules & secrets management (7)

| Command | Function |
|---------|----------|
| `$ env` | lists environment variables from the boot snapshot |
| `$ env-var` | inspects a single environment variable |
| `$ env-edit` | edits an environment variable in the runtime snapshot |
| `$ rb-tools` | rebuilds core tools |
| `$ rb-modules` | rebuilds core modules **and** infra-plane configuration modules — see below |
| `$ ld-ntw-sec` | loads network secrets (Vault path, Phase 2) |
| `$ rm-sec` | removes secrets from the secret store |

### Phase-2 gating note

Commands that inspect Phase-2 modules — `$ ntw-stats`, `$ vlt-stats`,
`$ cli-stats`, `$ ld-ntw-sec`, `$ rm-sec` — reflect that `network-module`,
`vault-module`, and `clients-module` are **not built** while
`MAIN_MODULE_CORE_AUTO_START=false` (the default). Set the flag to enable
them; see [../guides/configuration.md](../guides/configuration.md).

### Infra-plane modules rebuild (`$ rb-modules` overlay)

`$ rb-modules` is registered by core's `CommandSetterModule`, then
**overlaid** by `L1CommandSetter` via
`terminal.replaceCommand("$ rb-modules", new InfraPlaneBuildModulesCommand())`
(`commands/modules/InfraPlaneBuildModulesCommand.java`). One invocation now
does four things, in order:

1. **Core rebuild** — delegates verbatim to core's `BuildModulesCommand`,
   which iterates core's fixed `BASIC_MODULE_KEYS` + `ADDITIONAL_MODULE_KEYS`
   lists (`ModuleBuilderControllerModule`). The core outcome is printed by
   the core command itself; the overlay does not gate on it.
2. **App env-data rebuild** — `SpringRuntimeModule.rebuildConfigurationModules()`
   first refreshes the data-load controllers if the registered environment
   instance changed (an `$ env-edit` since boot is picked up), then runs
   `L2DataLoadController.loadEnvData()`: the `MongoDBModule` configuration is
   fully republished as one atomic `MongoDBModuleState` snapshot from the
   current environment (assemble → validate → single volatile publish; a
   failed load publishes the empty snapshot — fail closed) and
   `InfraPlanePerformanceModule` is rebuilt and upserted under its
   `infra-plane-performance` builder key.
   A failed env-data load aborts **before** any secret is cleared.
3. **Secrets clear → reseed → clear** — the five spring secrets
   (`MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD`) are cleared, both
   secret layers are reseeded in boot order (core env → core remote → L2
   env → L2 remote), then cleared again. The leading clear defeats the
   fill-if-absent env secret loaders so `$ env-edit`-ed values overwrite;
   the trailing clear preserves the boot invariant that those secrets are
   absent at steady state. `VAULT_USE` gating is unchanged — with Vault on,
   remote fetch wins over env values. A reseed failure after the clear
   leaves a partially-empty store with an honest error advising to re-run
   `$ rb-modules` or `$ spring-start`.
4. **Performance-cache invalidation + advisory** — every cached
   `InfraPlanePerformanceModule` consumer is reset (`Saved*` static caches
   plus the live `Universal_RepositoryImpl` bean when the context runs) so
   the rebuilt instance is picked up lazily. When the spring context is
   running, an INFO advisory prints: run `$ spring-restart` so the context
   picks up changed mongo-db coordinates — the `MongoClient` bean is bound
   at context creation and is not rebuilt by `$ rb-modules`.

Net effect: `INFRA_PLANE_*` values and `MONGO_DB_*`/collection-name
configuration are now runtime-rebuildable via `$ rb-modules` (previously
bootstrap-only);
env-sourced secret edits take effect on the next rebuild/restart while
Vault-fetched values are re-fetched on every reseed.

## Quick reference

```text
infra-plane layer : $ help (L1HelpCommand) $ ls-{services,configs,reports,tokens,entities}
                    $ rl-{services,configs,reports,tokens,entities}
                    $ pg-{services,configs,reports,tokens,entities}
                    $ spring-stop $ spring-start $ spring-restart
                    $ mongo-status $ iperf-stats
                    ($ rb-modules is a core name overlaid by infra-plane)
core layer        : $ clear $ gc $ start $ stop $ interrupt $ terminate
                    $ all-stats $ main-stats $ rtm-stats $ dbg-stats $ ntw-stats
                    $ vlt-stats $ cli-stats $ sec-stats $ prf-stats $ mod-stats
                    $ log-sessions $ log-audit $ exe-stats $ exe-status
                    $ env $ env-var $ env-edit $ rb-tools $ rb-modules
                    $ ld-ntw-sec $ rm-sec
```

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
