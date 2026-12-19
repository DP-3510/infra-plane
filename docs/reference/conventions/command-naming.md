# Command naming conventions

Canonical rules and registry for the `$` terminal commands registered by
infra-plane (`io.github.dp3510.infra_plane`). The **general** naming rules
(format, suffix vocabulary, hidden-alias policy, removal policy) are owned by
the core convention page — see
`core/docs/reference/conventions/command-naming.md` in the core repository —
and apply here unchanged. This page owns the **infra-plane command registry**
and the layer-specific prefix families (`ls-`, `rl-`, `pg-`, `spring-`).

Commands are placed by `io.github.dp3510.infra_plane.setters.L1CommandSetter`
(`setters/L1CommandSetter.java`) on the `TerminalModule` from
`ModuleManager.getTerminal()` during the L2 bootstrap step
(`L2AppStarterImpl.java:74`). `processing()` delegates to
`processingWithResult()`; a null terminal logs
`success(WARNING, ..., false)` and skips registration
(`L1CommandSetter.java:26-27`). Registration is grouped into eight private
`ProcessingResult<Boolean>` methods — `setMainCommands`,
`setEntitiesListCommands`, `setEntitiesReloadCommands`,
`setEntitiesPurgeCommands`, `setSpringCommands`, `setStatusCommands`,
`setModulesCommands` — and every `placeCommand`/`replaceCommand` result is
checked; the first failure stops the group with `error(ERROR, ...)`
(`L1CommandSetter.java:30-71`). `setModulesCommands` uses
`replaceCommand("$ rb-modules", ...)` to overlay core's command with the
infra-plane variant.

Core's own commands (`$ help` family, `$ env*`, `$ rb-*`, `$ log-*`,
`$ exe-*`, `$ *-stats`, lifecycle commands) are registered by core's
`CommandSetterModule` and are available in the same terminal; their naming is
documented in the core convention page, not duplicated here.

## Infra-plane rules

- **I1. Format**: `$ <kebab-case>` — inherited from core R1. All infra-plane
  commands are lowercase kebab-case with `-` separators.
- **I2. Prefix families**: infra-plane commands are `<verb>-<entity>` where the
  verb prefix selects the operation over the saved-entities caches:
  - `ls-` — list: prints the ids (and last-activity data) of entities held in
    the in-RAM saved-entities stores.
  - `rl-` — reload: re-reads the entity kind from MongoDB into the saved-entities
    store.
  - `pg-` — purge: evicts all entries of the entity kind from the saved-entities
    store (RAM only — the database is untouched).
  - `spring-` — **deliberate exception** to the `<verb>-<entity>` shape
    (recorded design decision): the `spring-` prefix names the
    application-lifecycle family (`$ spring-stop`, `$ spring-start`,
    `$ spring-restart`) that controls the embedded Spring Boot context at
    runtime. The prefix is the subject (`spring`), not a verb over an
    entity — lifecycle commands are not saved-entity operations and do not
    fit the verb-entity matrix. New lifecycle commands keep the `spring-`
    prefix rather than forcing a `verb-spring` shape.
  - status/configuration commands do not fit the `<verb>-<entity>` matrix
    either: `$ mongo-status` reports live MongoDB state (naming follows the
    `$ exe-status` live-probe precedent; core's module-state commands mostly
    use `-stats`), `$ iperf-stats` reports the `InfraPlanePerformanceModule`
    knobs (`iperf-` avoids clashing with core's `$ prf-stats`), and
    `$ rb-modules` is a core-owned name overlaid by infra-plane — none of
    these introduce a new prefix family.
- **I3. Entity names**: the five entity kinds are `services`, `configs`,
  `reports`, `tokens`, and the aggregate `entities` (all kinds at once).
  Commands exist for every combination of the three entity verbs × five
  entities (15 entity commands), plus the `$ help` override, the three
  `spring-` lifecycle commands, the two status commands, and the
  `$ rb-modules` overlay — **20 `placeCommand` + 2 `replaceCommand`
  (`$ help`, `$ rb-modules`) registration calls covering 22 command names**
  in total.
- **I4. `$ help` replacement**: `L1CommandSetter` uses
  `terminal.replaceCommand("$ help", new L1HelpCommand())`
  (`L1CommandSetter.java:63`). `L1HelpCommand` prints core's command text
  (`HelpCommand().fetchCommandText()`) followed by an `INFRA-PLANE commands`
  section — infra-plane does not shadow core's help content, it extends it.
- **I5. No aliases**: no hidden aliases are registered (core R7 end state).
- **I6. Interactive vs snapshot**: all 22 registrations are
  non-interactive — none reads `ModuleManager.getScanner()`. The reload
  commands implement the interactive-capable `LxCommandInt` contract while
  the list/purge/help/lifecycle/status/overlay commands implement
  `LxNonInteractiveCommandInt`; the contract choice is historical, behavior
  is snapshot-only.
- **I7. New-command checklist**: pick the prefix family per I2 (`ls-`/`rl-`/`pg-`
  for saved-entity operations, `spring-` for application-lifecycle commands)
  → kebab-case entity name per I3 (lifecycle commands use the `spring-`
  subject prefix; status/config commands follow the `mongo-status`/
  `iperf-stats` precedent) → add the class under `commands/entities/<verb>/`,
  `commands/lifecycle/`, `commands/status/`, or `commands/modules/` →
  register in the matching `setEntities*Commands`/`setSpringCommands`/
  `setStatusCommands`/`setModulesCommands` method of `L1CommandSetter` with
  a checked `placeCommand`/`replaceCommand` result → add the row to the
  registry below → add the description to `L1HelpCommand`'s `commandGroups`.
- **I8. `$ rb-modules` overlay**: core's `$ rb-modules` iterates only its
  own fixed module-key lists, so infra-plane's `infra-plane-performance`
  builder key is outside the core rebuild. `L1CommandSetter` therefore
  **replaces** `$ rb-modules` with `InfraPlaneBuildModulesCommand`
  (`commands/modules/`), which delegates to core's `BuildModulesCommand`
  first and then rebuilds the infra-plane configuration modules (env data,
  secrets clear→reseed→clear, performance-cache invalidation) via
  `SpringRuntimeModule.rebuildConfigurationModules()`. New app
  configuration modules must be wired into that rebuild path — do not rely
  on the core command alone.

## Command registry

Every registration in `L1CommandSetter` as of `2.0.0-beta-01` (22 calls: 2
`replaceCommand` — `$ help` and the `$ rb-modules` overlay — + 20
`placeCommand`). Descriptions are verbatim from `L1HelpCommand`
(`commands/main/L1HelpCommand.java:22-65`).

### Main

| Command | Kind | Contract | Class | Description |
|---------|------|----------|-------|-------------|
| `$ help` | action (replace) | `LxNonInteractiveCommandInt` | `L1HelpCommand` | outputs all available commands (core text + INFRA-PLANE section) |

### List entities (`ls-`)

| Command | Contract | Class | Description |
|---------|----------|-------|-------------|
| `$ ls-services` | `LxNonInteractiveCommandInt` (via `SavedEntitiesListCommandBase`) | `SavedServicesListCommand` | outputs saved services stored in RAM. |
| `$ ls-configs` | same | `SavedConfigsListCommand` | outputs saved configs stored in RAM. |
| `$ ls-reports` | same | `SavedReportsListCommand` | outputs saved reports stored in RAM. |
| `$ ls-tokens` | same | `SavedTokensListCommand` | outputs saved tokens stored in RAM. |
| `$ ls-entities` | `LxNonInteractiveCommandInt` (implemented directly, not via the base) | `SavedEntitiesListCommand` | outputs all saved entities stored in RAM. |

### Reload entities (`rl-`)

| Command | Contract | Class | Description |
|---------|----------|-------|-------------|
| `$ rl-services` | `LxCommandInt` | `ReloadSavedServicesCommand` | reloads saved services from the database into RAM. |
| `$ rl-configs` | `LxCommandInt` | `ReloadSavedConfigsCommand` | reloads saved configs from the database into RAM. |
| `$ rl-reports` | `LxCommandInt` | `ReloadSavedReportsCommand` | reloads saved reports from the database into RAM. |
| `$ rl-tokens` | `LxCommandInt` | `ReloadSavedTokensCommand` | reloads saved tokens from the database into RAM. |
| `$ rl-entities` | `LxCommandInt` | `ReloadSavedEntitiesCommand` | reloads all saved entities from the database into RAM. |

### Purge entities (`pg-`)

| Command | Contract | Class | Description |
|---------|----------|-------|-------------|
| `$ pg-services` | `LxNonInteractiveCommandInt` | `PurgeSavedServicesCommand` | purges saved services from RAM. |
| `$ pg-configs` | `LxNonInteractiveCommandInt` | `PurgeSavedConfigsCommand` | purges saved configs from RAM. |
| `$ pg-reports` | `LxNonInteractiveCommandInt` | `PurgeSavedReportsCommand` | purges saved reports from RAM. |
| `$ pg-tokens` | `LxNonInteractiveCommandInt` | `PurgeSavedTokensCommand` | purges saved tokens from RAM. |
| `$ pg-entities` | `LxNonInteractiveCommandInt` | `PurgeSavedEntitiesCommand` | purges all saved entities from RAM. |

### Spring lifecycle (`spring-`)

| Command | Contract | Class | Description |
|---------|----------|-------|-------------|
| `$ spring-stop` | `LxNonInteractiveCommandInt` | `SpringStopCommand` | gracefully stops the embedded spring application context. |
| `$ spring-start` | `LxNonInteractiveCommandInt` | `SpringStartCommand` | relaunches the embedded spring application context. |
| `$ spring-restart` | `LxNonInteractiveCommandInt` | `SpringRestartCommand` | atomically stops and relaunches the embedded spring application context. |

### Status (`mongo-status`, `iperf-stats`)

| Command | Contract | Class | Description |
|---------|----------|-------|-------------|
| `$ mongo-status` | `LxNonInteractiveCommandInt` | `MongoStatusCommand` | outputs mongo-db configuration and per-collection availability status. |
| `$ iperf-stats` | `LxNonInteractiveCommandInt` | `InfraPlanePerformanceStatsCommand` | outputs infra-plane performance module registration and tuning knobs. |

### Modules overlay (`rb-modules`)

| Command | Kind | Contract | Class | Description |
|---------|------|----------|-------|-------------|
| `$ rb-modules` | action (replace — overlays the core command of the same name) | `LxNonInteractiveCommandInt` | `InfraPlaneBuildModulesCommand` | rebuilds core modules and also rebuilds infra-plane configuration modules (env data, secrets, performance caches). |

The `spring-`/status/overlay commands are thin adapters over
`SpringRuntimeModule` (`modules/SpringRuntimeModule.java`), which owns the
lifecycle lock, the `volatile` context reference, the both-layer secret
reseed, the env-identity controller refresh, and the stale
typed-repository cleanup — see
[../../operations/terminal.md](../../operations/terminal.md#spring-lifecycle-commands).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
