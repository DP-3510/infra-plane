# Review — doc-01 (docs/2.0.0 skeleton + top pages)

- Step: `doc-01` (stage: docs), review round 1, 2026-12-16
- Verdict: **APPROVED**

## Evidence inspected (all produced by this reviewer)

- Read all five new top-level pages: `docs/2.0.0/{README,getting-started,migration,known-issues,platform-support}.md`, `docs/2.0.0/arguments/README.md`, rewritten `docs/README.md`, and the three moved `arguments/infra-plane/INFRA_PLANE_*.md` pages.
- `git status --short docs/` → 4 staged renames `docs/1.5.1/arguments/** -> docs/2.0.0/arguments/**` (RM = rename staged, content updates unstaged), `docs/README.md` modified, 5 new untracked `docs/2.0.0/*.md`. `ls docs/1.5.1` → No such file or directory.
- `git diff --check` and `git diff --cached --check` → clean (no output).
- Link sweep: extracted every `](...)` target under `docs/` (14 unique); manually resolved each — all targets exist (`arguments/` dir, `infra-plane/*.md`, `../README.md`, `../../RELEASING.md`, `../../docker/README.md`, `2.0.0/*.md`). `grep -rn "docs/1.5.1\|](.*1\.5\.1" docs/` → only prose mentions of the old tree/version, no links to removed paths.
- Technical accuracy verified against code (infra-plane working tree):
  - `loaders/env/MongoDBModule_EnvLoader.java:40-91` — `MONGO_DB_USE` parsed with NO default; unset/invalid → `"Failed to load MONGO_DB_USE configuration."`; `false` → `MONGO_DB_USE=false`, dependents cleared, skip. `true` → 8 dependent vars all-or-nothing, else `"Failed to load one or more MongoDB configurations."` (lines 91, 51-62). getting-started §4/§9 claims match verbatim.
  - `MONGO_DB_USE=false` cannot stay up: `setters/MongoDBSetter.java:38-48` builds `MongoClient` with null `MONGO_DB_HOST`/`MONGO_DB_PORT` (NPE) and repositories call `factory.getCollection(...)` in constructors (`repositories/implementations/*_RepositoryImpl.java:30-36`) → context fails. Doc claim accurate.
  - Commands: `setters/L1CommandSetter.java` registers exactly `$ help` (replaceCommand), `$ ls-{services,configs,reports,tokens,entities}`, `$ rl-*` ×5, `$ pg-*` ×5 — matches getting-started §6 and migration §4.
  - `/infra-plane/status`: `modules/EndPointModule.java:9` `ROOT_END_POINT="/infra-plane"`; `controllers/Base_Controller.java:14-19` `@RequestMapping(ROOT)` + `@GetMapping("/status")`, no security check → "no authentication required" accurate.
  - Secrets: `Main.java:85-94` `clearSecrets()` removes `MONGO_DB_AUTH_{DATA_BASE,USER,PWD}`, `KEY_STORE_PWD`, `TRUST_STORE_PWD` after `springBootStart` (line 53-54). `loaders/env/MongoDBSecrets_EnvLoader.java:89-94` skips env secrets when `VAULT_USE`; `loaders/env/AdditionalVaultSecrets_EnvLoader.java:44-49` gates on `VAULT_USE && MONGO_DB_AUTH`; `loaders/remote/AdditionalSecrets_Loader.java:71-81,100-101,123-124` requires vault doc keys `MONGO_DB_AUTH_*`, errors `"Cannot load additional secrets because Vault secret coordinates are missing."`, removes coords after fetch. All doc claims accurate.
  - `modules/InfraPlanePerformanceModule.java` + `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:40-44,70` — 3 vars with defaults 600000/10000/1000, `build()` returns `ProcessingResult`; `loaders/L2DataLoadController.java:37-71` non-fatal fallback to `new InfraPlanePerformanceModule()` on parse failure; `INFRA_PLANE_PERFORMANCE_MODULE_KEY="infra-plane-performance"` registered in `BuilderRegistry` (lines 22,106-123). known-issues `$ rb-modules` limitation and arguments/README all-or-nothing claims accurate.
  - `expl/environment/infra-plane-performance.env.example` exists (referenced by getting-started §4 and arguments/README).
  - pom: Spring Boot parent `4.2.0`, `mongodb-driver-sync`, `spring-boot-maven-plugin`, version `2.0.0-beta-01-SNAPSHOT`; `src/main/resources/` contains only `infra-plane-version.properties` → "no application.properties/YAML" claim true.
  - `main/L2AppStarterImpl.java` order: milestones `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` / `... LAYER LOGS ENDS HERE ===>` (lines 52,77), then `loadEnvData`→`loadEnvSecrets`→`loadRemoteSecrets`→`L1CommandSetter`; `Main.java` then `springBootStart`→`clearSecrets`→`terminal.start()` — getting-started §5 order accurate.
- Core-side claims verified read-only against `/home/main/Projects/Repositories/own/sdks/core`:
  - `docs/2.0.0/migration.md:250-264` — infra-plane migration.md §2 table is the identical 13-row rename set (`INFO_OUT_PUT`→`DEBUGGING_MODULE_INFO_OUT_PUT` … `PERF_STATS_LOG_INTERVAL_MS`→`PERFORMANCE_MODULE_STATS_LOG_INTERVAL_MS`); spot-checks `MAIN_MODULE_APP_NAME` and `DEBUGGING_MODULE_INFO_OUT_PUT` match exactly; kept-name list (`FILE_LOGGING_*`, `VAULT_*`, etc.) matches core text verbatim.
  - `builders/env/modules/NetworkModuleBuilder.java:26,63` — `MAIN_MODULE_APP_PORT` default 8080; `MainModuleBuilder.java:28-30` — `MAIN_MODULE_APP_NAME` default `"not-set"`, `MAIN_MODULE_CORE_AUTO_START`/`MAIN_MODULE_IS_APP_ACTIVE` default `false` (getting-started §4 defaults correct).
  - `docs/2.0.0/platform-support.md:75-82` + `docs/2.0.0/logging/README.md` — two-level `<base>/<app-session>/<date-session>/` tree, `current-run`→`yyyy.MM.dd-NN`, `!`-prefixed recovery — migration.md §3 accurate.
  - `docs/2.0.0/migration.md:286-295` — `$ rb-config`→`$ rb-modules` (no alias), `$ log-audit` retained, new `$ log-sessions`/`$ exe-stats`/`$ exe-status` — infra-plane migration.md §4 accurate (incl. honest "empty/zero state" note for exe commands).
  - `FileLoggingModuleBuilder.java:87-90` — `FILE_LOGGING_ENABLED`/`BASE_DIRECTORY`/`MODE`/`ALL_IN_ONE_FILE_NAME` names used in getting-started §8 example are real; `BASE_DIRECTORY` required-when-enabled is satisfied by the example.
- Acceptance criteria: all four pass (file existence; 13-row env table with both spot-check vars identical to core; `docs/1.5.1` removed; `docs/README.md` links `2.0.0/README.md`; all relative links resolve).
- Moved argument pages were updated to post-rename names (`InfraPlanePerformanceModuleBuilder.build()`, `InfraPlanePerformanceModule.resolve()`, `LxEnvironmentInt.parse*`) — verified against current class/method names; unstaged `git diff` shows the content edits.

## Findings

None blocking. No doc statement found that contradicts the code.

## Non-blocking observations

1. migration.md §2 owner column lists `APP_PORT`→`MAIN_MODULE_APP_PORT` owner as `MainModule`/`NetworkModule` where core's table says `MainModule`; the port is actually parsed by `NetworkModuleBuilder` — the infra-plane wording is arguably more accurate, not an error.
2. getting-started §7 Option B shows only `MONGO_DB_AUTH=true` + `ADDITIONAL_VAULT_*` without repeating the full MongoDB group; acceptable as a credentials fragment but an operator copy-pasting it standalone would still need §4 vars — §4 precedes it, fine.
3. `docs/2.0.0/README.md` and getting-started forward-reference `usage/`/`integration/` sections that don't exist yet (owned by doc-04a/04b); wording is explicitly "added as the line matures" — no broken links.

## Re-review required?

No — verdict APPROVED; no fix cycle needed.
