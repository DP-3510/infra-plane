# verify-02 — final verification gate evidence

Step: verify-02 (N6) — full verify + docs gate + compose config + boot smoke + link/var cross-check.
Repo: `/home/main/Projects/Repositories/own/apps/infra-plane` on `dev`.
Date: 2026-12-18. All depends_on steps DONE+APPROVED per STATUS amendment table.

## Gate results summary

| # | Gate | Command | Result |
|---|------|---------|--------|
| 1 | Full build+test | `mvn -B -ntp -f infra-plane/pom.xml clean verify` | **PASS** — BUILD SUCCESS, Tests run: 110, Failures: 0, Errors: 0, Skipped: 0 |
| 2 | Docs gate | `bash tools/docs/check-docs.sh` | **PASS** — EXIT 0 (markdownlint 93 files 0 issues; links OK 93 files 0 KNOWN-VIOLATIONs; mermaid 16 blocks OK; freshness 50 scanned / 28 exemptions / 0 warnings) |
| 3 | Compose config | `docker compose -f docker/java-21/docker-compose.yml config` | **PASS** — EXIT 0, valid rendered config |
| 4 | Boot smoke (OQ-2) | `mvn -B -ntp -f infra-plane/pom.xml spring-boot:run` ×2 minimal-env runs | **PASS (documented failure)** — both runs fail exactly where docs say they must |
| 5 | Env-var cross-check | grep var names in `expl/`, `docker/java-21/`, docs vs `Parse.toX`/core builders | **PASS** — all sampled vars resolve; no fabricated names |
| 6 | Git hygiene | `git status --porcelain`, `git check-ignore` | **PASS** — `plan/` ignored; jcstress blob ignored; no stray tracked artifacts |

## Gate 1 — mvn clean verify

```
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

- `Tests run: 110, Failures: 0, Errors: 0, Skipped: 0` (matches fix-01 count of 110).
- jacoco: `Analyzed bundle 'DP-3510 infra-plane' with 83 classes`.
- spring-boot repackage: `infra-plane-2.0.0-beta-01-SNAPSHOT.jar` produced.
- `BUILD SUCCESS`, Total time 11.692 s, finished 2026-12-18T10:00:18+01:00.

## Gate 2 — docs gate

```
bash tools/docs/check-docs.sh
```

```
== markdownlint (93 files) ==  Summary: 0 issues in 0 files
== internal link check ==     check-links: OK (93 files scanned, 0 known violation(s) excluded)
== mermaid syntax check ==    check-mermaid: OK (16 block(s) in 93 files)
== freshness check ==         check-freshness: OK (50 files scanned, 28 exemptions, 0 known violation(s), 0 warning(s))
docs checks: OK   → EXIT 0
```

Note: PLANNED_TARGETS in check-links.py is now empty (docs-10b emptied it) — 0 KNOWN-VIOLATIONs is the correct post-amendment state, not a regression.

## Gate 3 — docker compose config

```
docker compose -f docker/java-21/docker-compose.yml config
```

- EXIT 0. Rendered service: `image: eclipse-temurin:21-jre`, `container_name: infra-plane`, port `8080:8080/tcp`, `user: 1000:1000`, `stdin_open`/`tty` true, two bind mounts (`/opt/infra-plane/app`→`/app/data`, `/opt/infra-plane/logs`→`/app/logs`), entrypoint `sh -c 'java -jar /app/data/infra-plane-2.0.0-beta-01-SNAPSHOT.jar'`, default network `infra-plane_default`.
- Daemon not required — config render only, per spec.

## Gate 4 — boot smoke (two runs, both documented outcomes)

Both runs used `env -i PATH HOME MAVEN_OPTS=-Xmx1g MAIN_MODULE_APP_PORT=18099` so no stray user env leaked in.

### Run A — `MONGO_DB_USE=false` (the OQ-2 path)

Command:
```
env -i PATH="$PATH" HOME="$HOME" MAVEN_OPTS="-Xmx1g" MONGO_DB_USE=false MAIN_MODULE_APP_PORT=18099 \
  timeout 120 mvn -B -ntp -f infra-plane/pom.xml spring-boot:run
```

Milestones observed in log (chronological):
- `The app-activity watchdog was started; watch interval [250] ms.`
- `<=== L0 CORE STARTED ===>`
- `Core basic bootstrap completed. Full bootstrap is disabled.` (MAIN_MODULE_CORE_AUTO_START unset → Phase-2 families skipped — documented in docs-10a)
- Terminal command registry populated ($ help, $ clear, $ gc, $ start, $ stop, $ interrupt, $ terminate, $ *-stats ×8, $ log-sessions, $ log-audit, $ exe-stats, $ exe-status, $ env, $ env-var, $ env-edit, $ rb-tools, $ rb-modules, $ ld-ntw-sec, $ rm-sec)
- `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>`
- L2 commands registered ($ ls-*/$ rl-*/$ pg-* for services/configs/reports/tokens/entities)
- `L2 bootstrap completed successfully.` — `l2-bootstrap` progress bar 100%
- Then Spring context refresh failed: `UnsatisfiedDependencyException` chain `configs_Controller → configs_Service → configs_RepositoryImpl → mongoCollectionFactory → mongoClient`
- Root cause: `java.lang.NullPointerException: Cannot invoke "java.lang.Integer.intValue()" because "io.github.dp3510.infra_plane.modules.MongoDBModule.MONGO_DB_PORT" is null` at `MongoDBSetter.java:48` (lambda inside `mongoClient` factory method)
- `Main.main(Main.java:66)` logged `Failed to start up [not-set]` + `Reported at: io.github.dp3510.infra_plane.Main.main(Main.java:66)`; core shutdown sequence ran with status [1]; process exit 1; BUILD FAILURE in 3.580 s.

Interpretation: `MONGO_DB_USE=false` skips `MongoDBModule_EnvLoader` → `MongoDBModule` statics stay null → `MongoDBSetter.mongoClient` NPEs. Exactly the documented OQ-2 caveat ("MONGO_DB_USE=false skips the group but repositories need a MongoClient so the service cannot stay up — unsupported-for-persistence"). L0+L2 bootstrap layers both completed cleanly before the Spring bean failure — the failure is the documented persistence-boundary one, not a regression.

### Run B — `MONGO_DB_USE` unset entirely

Same minimal env minus `MONGO_DB_USE`:
- L0 boot + basic bootstrap completed identically.
- `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` then:
  - `[ERROR] Variable [MONGO_DB_USE] is null or empty; expected type is [Boolean].`
  - `[ERROR] Failed to load MONGO_DB_USE configuration.`
  - `[ERROR] Cannot proceed, failed to load MongoDB configurations.`
  - `[ERROR] Cannot proceed, failed to load L2 environment data.`
  - `l2-bootstrap` progress bar failed at 25%; `Final state: completed [1], skipped [0], total [4].`
  - `[ERROR] Cannot proceed, failed to start L2 application layer.` → core shutdown(1), BUILD FAILURE in 1.230 s.

Interpretation: matches docs claim verbatim — `MONGO_DB_USE` has no default; unset → parse error → boot fails during `loadEnvData`, before Spring context even starts. Fail-fast, clean ProcessingResult error chain, no exception escape.

### Honest summary

No real MongoDB was available in this environment, so a "reaches started" outcome was impossible; per spec the documented failure modes were exercised instead. Both failure points match the documented contract precisely (env-loader gate for unset var; MongoClient bean NPE for USE=false). Boot smoke: PASS as documented-failure.

## Gate 5 — docs/expl/docker env-var cross-check

Method: extracted all UPPER_SNAKE tokens from `expl/**` and `docker/java-21/**`, then grep-verified each candidate against `Parse.toX("VAR")`/`parseX("VAR")` call sites in `infra-plane/src/main/java` (17 infra-plane-owned vars) and quoted literals in core @646502d `sdks/core/core/src/main/java` (core-owned vars).

Infra-plane-owned vars — all 17 verified at parse call sites:
- `MongoDBModule_EnvLoader.java`: `MONGO_DB_USE` (parseBoolean:40), `MONGO_DB_AUTH` (parseBoolean), `MONGO_DB_HOST`, `MONGO_DB_PORT` (parsePort), `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_COLLECTION_NAME`, `CONFIGS_COLLECTION_NAME`, `SERVICES_REPORTS_COLLECTION_NAME`, `TOKENS_COLLECTION_NAME` (parseString)
- `MongoDBSecrets_EnvLoader.java` + `AdditionalVaultSecrets_EnvLoader.java`: `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`, `MONGO_DB_AUTH_DATA_BASE`, `ADDITIONAL_VAULT_SECRET_PATH`, `ADDITIONAL_VAULT_SECRET_TOKEN` (parseCharArray)
- `InfraPlanePerformanceModuleBuilder.java`: `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` (parseInt), `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (parseInt), `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` (parseLong)

Core-owned vars — 38 sampled, all resolve to core builders/loaders:
- `MAIN_MODULE_APP_PORT`/`APP_NAME`/`CORE_AUTO_START`/`IS_APP_ACTIVE` → `MainModuleBuilder`/`NetworkModuleBuilder`
- `FILE_LOGGING_*` family (ENABLED, BASE_DIRECTORY, MODE, *_OUT_PUT, CORE_EVENT_*, TASK_*, TERMINAL_CAPTURE) → `FileLoggingModuleBuilder`
- `DEBUGGING_MODULE_*_OUT_PUT`, `EXECUTION_MODULE_*` (ENABLED, MAX_WORKLOADS, QUEUE_CAPACITY, SHUTDOWN_DRAIN_MS, FAILURE_POLICY, …), `PERF_*`/`PERFORMANCE_MODULE_*`, `VAULT_*`, `NTW_VAULT_SECRET_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `SSL_ENABLED`, `HTTP_REQUESTS_TIME_OUT_MS`, `BUILD_CUSTOM_HTTP_CLIENT` → respective core `builders/env/modules/*Builder.java`, `loaders/env/secrets/*`, `setters/SslSetterModule.java`

Non-code names checked and confirmed legitimate:
- `SERVER_PORT` — Spring Boot relaxed-binding var for `server.port` (referenced in `docker/java-21/infra-plane-env/main.env.example` comment + example value), not an app-parsed var.
- `CONTAINER_NAME`, `JAR_NAME`, `JAVA_OPTS`, `APP_DATA_PATH` — docker-compose/.env substitution placeholders with `:-` defaults in `docker-compose.yml:14,47` and `.env.example`; not consumed by the app.
- `EXPL` — grep artifact of the `# EXPL operator guide` heading, not a var.

Docs trees: `docs/2.0.0/` (frozen, exempt from freshness) and evergreen `docs/**` trees pass the check-docs link sweep (93 files, 0 broken, 0 KNOWN-VIOLATIONs) — internal-link integrity confirmed by gate 2.

## Gate 6 — git status sanity

- `git status --porcelain` → 118 entries; top-level distribution: `infra-plane/` 64, `docs/` 27, `expl/` 9, `.github/` 4, `docker/` 2, plus root files (`AGENTS.md`, `NOTICE`, `LICENSE`, `README.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `RELEASING.md`, `SECURITY.md`, `STYLE_GUIDE.md`, `.gitignore`, `.markdownlint-cli2.jsonc`, `tools/`). All are expected step outputs pending pub-01 grouped commits.
- `plan/` — confirmed IGNORED: `git check-ignore -v plan/core-2.0-release/STATUS.md` → `.gitignore:44:plan/`; zero `plan/` entries in porcelain output.
- jcstress artifacts — `infra-plane/jcstress-results-2026-12-18-08-57-11.bin.gz` exists on disk but is ignored via `.gitignore:47:jcstress-results-*.bin.gz`; `infra-plane/target/` ignored via `**/target/`; the untracked `infra-plane/src/test/java/.../jcstress/` entry is feat-05 source code (legit).
- No stray blobs, no modified tracked files outside the expected refactor/docs surface (RM renames + M edits consistent with the landed step set).
- HEAD: `e770435 Relicensed under GPLv2.` — no commits made by this step.

## Conclusion

All six gates pass. verify-02 is IMPLEMENTED; ready for independent review and then pub-01.
