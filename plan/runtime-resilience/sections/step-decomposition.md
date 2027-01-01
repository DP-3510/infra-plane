# Step decomposition notes

Waves respect the disjoint-`touches` rule; file-level conflicts on
`setters/L1CommandSetter.java`, `modules/SpringRuntimeModule.java`, and
`commands/main/L1HelpCommand.java` are serialized through `depends_on`
(L1HelpCommand is touched by spring-restart → status-commands →
rb-modules-app, which are already chained).

## Wave 1 — independent hardening (parallel)

- `repos-lazy-collections` — 4 repository impls + 4 service impls.
- `mongo-setter-hardening` — `setters/MongoDBSetter.java` only.
- `saved-entities-guards` — `execution/SavedEntitiesExecutor.java` +
  `tools/QuickEntitiesAccess.java`; reload precondition checks EFFECTIVE
  mongo availability via statics (`MONGO_DB_USE && WERE_LOADED`) — not
  `WERE_LOADED` alone (client-availability probe deferred: `getBean`
  lands in wave 3; declared limitation).

## Wave 2 — lifecycle

- `spring-restart` — `modules/SpringRuntimeModule.java` (restart +
  performStop/performStart refactor; getBean NOT here; coupling comment
  on `removeStaleRepositoryModules`),
  `commands/lifecycle/SpringRestartCommand.java`,
  `commands/main/L1HelpCommand.java` (`$ spring-restart` help row),
  `setters/L1CommandSetter.java`.

## Wave 3 — status surface

- `status-commands` — depends on `mongo-setter-hardening` (needs
  `checkConnection`/`isClientAvailable`) and `spring-restart` (shared
  files). Adds `SpringRuntimeModule.getBean`, `commands/status/
  MongoStatusCommand.java`, `commands/status/
  InfraPlanePerformanceStatsCommand.java`,
  `commands/main/L1HelpCommand.java` (status-command help rows),
  `L1CommandSetter`.

## Wave 4 — rebuild coverage

- `rb-modules-app` — depends on `status-commands` (shared
  `SpringRuntimeModule`/`L1CommandSetter`/`L1HelpCommand`) and
  `repos-lazy-collections`
  (conceptually builds on lazy resolution; files are disjoint so the
  dependency is ordering hygiene, not a hard conflict — kept explicit).
  Adds `commands/modules/InfraPlaneBuildModulesCommand.java`,
  `SpringRuntimeModule.rebuildConfigurationModules()` (envData →
  clearSecrets → reseedSecrets → clearSecrets) + env-refresh,
  `resetPerformanceConfig()` on `Universal_RepositoryImpl`
  + 4 `Saved*` classes, `L1HelpCommand` `$ rb-modules` overlay note.

## Wave 5 — tests

- `tests-runtime-hardening` — repo lazy-resolution, MongoDBSetter/
  factory guards, SavedEntitiesExecutor guard, QuickEntitiesAccess.
- `tests-commands` — restart/status/rebuild command tests +
  SpringRuntimeModule restart/rebuild/env-refresh tests.

## Wave 6 — docs

- `docs-registry` — command registry/count/guarantee pages, terminal
  command list, known-issues, changelog-adjacent.
- `docs-narrative` — architecture, service, guides, env examples,
  docker notes; full-repo stale-claim sweep.

## Publication

Split commits on `dev` in implementation order (see PLAN.md §13), push
`dev`, PR, merge to `main` only on explicit user request after green CI.
