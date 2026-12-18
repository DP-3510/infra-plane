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

1. `Main.main` calls `ModuleManager.initTerminal()` after core bootstrap
   (`Main.java:42`); the `TerminalModule` constructor immediately registers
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

## Infra-plane commands (16 registrations)

Registered by `L1CommandSetter` in four groups; descriptions are verbatim
from `L1HelpCommand` (`commands/main/L1HelpCommand.java:22-46`). The five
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
| `$ rb-modules` | rebuilds core modules from the current environment — **see limitation below** |
| `$ ld-ntw-sec` | loads network secrets (Vault path, Phase 2) |
| `$ rm-sec` | removes secrets from the secret store |

### Phase-2 gating note

Commands that inspect Phase-2 modules — `$ ntw-stats`, `$ vlt-stats`,
`$ cli-stats`, `$ ld-ntw-sec`, `$ rm-sec` — reflect that `network-module`,
`vault-module`, and `clients-module` are **not built** while
`MAIN_MODULE_CORE_AUTO_START=false` (the default). Set the flag to enable
them; see [../guides/configuration.md](../guides/configuration.md).

### `$ rb-modules` limitation for infra-plane

`$ rb-modules` (`BuildModulesCommand`) calls core's
`buildBasicModulesWithResult()` + `buildAdditionalModulesWithResult()`,
which iterate only core's fixed module-key lists
(`ModuleBuilderControllerModule` `BASIC_MODULE_KEYS` +
`ADDITIONAL_MODULE_KEYS`). The infra-plane performance builder **is**
registered in `BuilderRegistry` under key `infra-plane-performance`, but it
is not in either key list — so `$ rb-modules` **cannot rebuild the
infra-plane performance module**. `INFRA_PLANE_*` values are read once at
bootstrap; redeploy to change them (also noted in
[../guides/configuration.md](../guides/configuration.md)).

## Quick reference

```text
infra-plane layer : $ help (L1HelpCommand) $ ls-{services,configs,reports,tokens,entities}
                    $ rl-{services,configs,reports,tokens,entities}
                    $ pg-{services,configs,reports,tokens,entities}
core layer        : $ clear $ gc $ start $ stop $ interrupt $ terminate
                    $ all-stats $ main-stats $ rtm-stats $ dbg-stats $ ntw-stats
                    $ vlt-stats $ cli-stats $ sec-stats $ prf-stats $ mod-stats
                    $ log-sessions $ log-audit $ exe-stats $ exe-status
                    $ env $ env-var $ env-edit $ rb-tools $ rb-modules
                    $ ld-ntw-sec $ rm-sec
```

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
