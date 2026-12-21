# Review — rb-08 (dissolve `additional_modules/` into SDK-style top-level packages)

- Step: rb-08, stage: implementation, review round: r1
- Date: 2026-12-15
- Verdict: **APPROVED**

## Evidence inspected (all produced independently by reviewer)

| Check | Command / inspection | Result |
|---|---|---|
| Tree dissolved | `test ! -d infra-plane/src/main/java/.../additional_modules` and test-tree equivalent | exit 0 both; `find -maxdepth 1 -type d` shows `builders commands controllers loaders main models modules repositories security services setters tools` — all §D targets present |
| Build green | `mvn -B -ntp -f infra-plane/pom.xml clean verify` | BUILD SUCCESS (18.4s); Tests run: 27, Failures: 0, Errors: 0; jacoco report OK; jar repackaged |
| No stale refs | `grep -rn "additional_modules" infra-plane/src` | no matches (exit 1) |
| Package layout | `find` over `builders/ commands/ loaders/ main/ modules/ setters/` | matches plan exactly: `builders/env/modules/`, `commands/{main,entities/{list,reload,purge}}/`, `loaders/{env,remote}/` + `loaders/L2DataLoadController.java`, `main/L2AppStarterImpl.java`, `modules/{EndPoint,InfraPlanePerformance,MongoDBConfgurations}.java`, `setters/{L1CommandSetter,MongoDBSetter}.java`; `SavedEntitiesListCommandBase` kept in `entities/list`; test tree mirrors (`modules/InfraPlanePerformanceConfigurationsTest`, `builders/env/modules/...BuilderTest`) |
| Rename detection | `git status --porcelain` / `git diff --cached -M --summary` | 31 `R`/`RM` entries covering every moved file incl. `AdditionalDataLoadController_Impl.java -> loaders/L2DataLoadController.java` (78% similarity — package/import edits); all others 100% in index |
| Class names | package/class declarations + `find -name "*Module*"` | unchanged: `MongoDBConfgurations` (typo kept), `InfraPlanePerformanceConfigurations{,Builder}`, `EndPointConfigurations`, `AdditionalVautlSecrets_EnvLoader` — correct, renames are rb-09a scope; zero `*Module` classes introduced |
| ComponentScan | `Main.java:21` | `@ComponentScan(basePackages = {"io.github.dp3510.infra_plane", "io.github.dp3510.core"})` unchanged — covers all new top-level packages |
| Diff purity | `git diff` on moved files (`modules/*`, `commands/entities/list/*`, `loaders/L2DataLoadController`, etc.) | package declaration + import rewrites only; one added import `loaders.L2DataLoadController` in `main/L2AppStarterImpl` (was same-package) — as reported |
| Whitespace | `git diff --check` + `git diff --cached --check` | both clean |
| Scope | `git status --porcelain` full listing | rb-08 touched only `additional_modules/**` moves + import rewrites; other `M` entries (docs, pom, controllers, services, repos, tools, Main) belong to earlier approved steps rb-02…rb-07 still uncommitted by design; no out-of-scope edits attributable to rb-08 |

## Findings

None blocking.

## Non-blocking observations

1. The worktree carries cumulative uncommitted changes from rb-02…rb-08, so `git diff` cannot isolate rb-08 hunks; verified instead via staged rename entries (100% similarity in index) + worktree diffs showing package/import-only edits on moved files. Acceptable given the pipeline's commit-later model.
2. Test output contains a pre-existing WARNING/ClassCastException log line from `InfraPlanePerformanceConfigurationsTest` ("module is not registered, using defaults") — test still passes; predates rb-08 (rb-09b will rework registration).
3. `L2DataLoadController` sits at `loaders/` top level (SDK `loaders/L1DataLoadController` shape) rather than a subpackage — matches plan/SDK.

## Follow-up

No further review pass required for rb-08. Next: rb-09a (`*Configurations`→`*Module` renames).
