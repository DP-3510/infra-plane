# Surface-drift audit — env/config, docs, tests, docker presets, expl/, build/CI

**Mandate:** full-repo consistency audit of `DP-3510/infra-plane` (`main-dev` @ `0709fa8`).
**Authorized read-only roots used:** `sdks/core` (checked out `main-dev` @ `bd6d183`, version `2.0.0-beta-01-SNAPSHOT` — matches the dependency infra-plane declares), `sdks/infra-plane-integration-sdk` (spot check only), `apps/quant-research-engine` (docker preset reference convention).
**Method note:** env vars were extracted by grepping every `LxEnvironmentInt.parse*`/`environment.get` call site for literal names, plus flag-name literals passed through core's `isJvmLivenessFlagEnabled`/`isShutdownModeFlagEnabled` helpers. Facts vs inference are marked; unknowns are explicit.

---

## 1. Env vars — code vs local surfaces

### 1.1 Infra-plane-owned env vars actually parsed (20)

All parse sites are in three files; there is no other env access in `infra-plane/src/main`:

| Var | Parse site | Default / required |
|---|---|---|
| `MONGO_DB_USE` | `loaders/env/MongoDBModule_EnvLoader.java:40` | none — **required always** |
| `MONGO_DB_HOST` | `MongoDBModule_EnvLoader.java:51` | none — required when `MONGO_DB_USE=true` |
| `MONGO_DB_PORT` | `MongoDBModule_EnvLoader.java:52` | none — required when `MONGO_DB_USE=true` |
| `MONGO_DB_AUTH` | `MongoDBModule_EnvLoader.java:62` | none — required when `MONGO_DB_USE=true` |
| `INFRASTRUCTURE_DATA_BASE_NAME` | `MongoDBModule_EnvLoader.java:55` | none — required when `MONGO_DB_USE=true` |
| `SERVICES_COLLECTION_NAME` | `MongoDBModule_EnvLoader.java:56` | same |
| `CONFIGS_COLLECTION_NAME` | `MongoDBModule_EnvLoader.java:57` | same |
| `SERVICES_REPORTS_COLLECTION_NAME` | `MongoDBModule_EnvLoader.java:58` | same |
| `TOKENS_COLLECTION_NAME` | `MongoDBModule_EnvLoader.java:59` | same |
| `MONGO_DB_AUTH_DATA_BASE` | `loaders/env/MongoDBSecrets_EnvLoader.java:33` (`parseCharArray`) | secret; env path only when `VAULT_USE=false` |
| `MONGO_DB_AUTH_USER` | `MongoDBSecrets_EnvLoader.java:42` | same |
| `MONGO_DB_AUTH_PWD` | `MongoDBSecrets_EnvLoader.java:51` | same |
| `ADDITIONAL_VAULT_SECRET_PATH` | `loaders/env/AdditionalVaultSecrets_EnvLoader.java:29` | secret; required when `VAULT_USE=true` + `MONGO_DB_AUTH=true` |
| `ADDITIONAL_VAULT_SECRET_TOKEN` | `AdditionalVaultSecrets_EnvLoader.java:30` | same |
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:40` | `600000` |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `:41` | `10000` (`-1` = unlimited) |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `:44` | `1000`, `>=1` |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `:45` | `1000`, `>=1`; request `limit` clamped at 10000 |
| `INFRA_PLANE_BINARY_MAX_BYTES` | `:48` | `536870912` (512 MiB), `>=1` |
| `INFRA_PLANE_ADMIN_DATABASES` | `security/SecurityController.java:35,63` (`environment.get`, per-request, **not** in the builder group) | unset = deny-all for `POST /infra-plane/universal/create-collection` (fail-closed) |

Two additional secret-store names are consumed via `ModuleManager.getSecretManager().get(...)` in `setters/MongoDBSetter.java:150,170` — `TRUST_STORE_PWD`, `KEY_STORE_PWD` — but these are **core-owned env vars** (core parses them into the secret store), not infra-plane env vars.

**All-or-nothing group:** the five `INFRA_PLANE_*` performance vars are built as one group by `InfraPlanePerformanceModuleBuilder`; any parse/range failure fails the whole build and bootstrap continues on `new InfraPlanePerformanceModule()` defaults (`loaders/L2DataLoadController.java:52-60` — non-fatal by design). `INFRA_PLANE_ADMIN_DATABASES` is deliberately outside that group.

### 1.2 Coverage of the 20 vars across local surfaces — CONFIRMED

- **`docs/2.0.0/arguments/`** has exactly one page per var (20 pages across `infra-plane/`×6, `mongodb/`×4, `collections/`×5, `secrets/`×5). No missing, no extra.
- **`expl/environment/`** carries all 20 across 7 scenario files (`infra-plane-admin`, `infra-plane-performance`, `minimal-mongo`, `mongo-auth`, `vault-secrets`, `file-logging`, `execution-module` `.env.example`) — all commented reference style.
- **`docker/env-presets/<9 presets>/infra-plane.env`** carries all six `INFRA_PLANE_*` names; the two optional ones (`BINARY_MAX_BYTES`, `ADMIN_DATABASES`) are present **commented out** in every preset (e.g. `docker/env-presets/minimal/infra-plane.env:11,17`). Same pattern in `docker/{development,production-balanced,production-memory-bound}/app-env/infra-plane.env` and `docker/java-21/infra-plane-env/*.example`.
- **`presets/import.sh`** uses 5 of the vars as its own script namespace (`MONGO_URI`, `INFRASTRUCTURE_DATA_BASE_NAME`, 4×`*_COLLECTION_NAME`) — script-level, documented in its header; consistent.

**No code var is missing from docs/expl/presets. No preset/doc carries an infra-plane var the code no longer parses.**

### 1.3 Dead / non-code vars found in preset surfaces

Every uppercase name in `docker/`, `expl/environment/`, `presets/` was diffed against the code-parsed set (infra-plane 20 + core 152 + SDK `INFR_VAULT_*`). Remaining names are all legitimately non-app or commented placeholders:

- Compose/script vars: `APP_ROOT_PATH`, `APP_DATA_PATH`, `APP_TLS_PATH`, `APP_LOGS_PATH`, `APP_NET_PORT`, `APP_IPV4`, `CONTAINER_NAME`, `CONTAINER_PORT`, `JAR_NAME`, `JAVA_OPTS`, `UID`, `GID`, `SERVER_PORT` (Spring Boot relaxed binding → `server.port`; infra-plane pins only `server.shutdown=graceful` + 30s phase timeout in `SpringBootApplicationRunner.java:18-22`), `MONGO_URI`, `PRESETS_DIR`, `SCRIPT_DIR`, `NAMESPACE_VARS`, `DRY_RUN`.
- `MAIN_MODULE_NEVER_TERMINATE_MODE` — **real core var**, parsed via `parseBoolean(flagName)` inside core's `isJvmLivenessFlagEnabled`/`isShutdownModeFlagEnabled` helpers (`core/.../CoreStarterModule.java:161`, `ShutdownControllerModule.java:204,219`); missed by literal-grep extraction, verified present in core source.
- `INFR_VAULT_SECRET_PATH`/`INFR_VAULT_SECRET_TOKEN` — **SDK-owned** vars (confirmed in `infra-plane-integration-sdk` loaders/tests), present only **commented** in infra-plane `core-env/secrets.env` "for parity with the ecosystem preset convention" (`docker/development/core-env/secrets.md:10`). Not parsed by infra-plane; harmless but worth noting they are client-side vars sitting in a server preset.

**Verdict Q1: no dead app vars, no missing app vars. The only drift is a stale count in prose — see §3.**

---

## 2. Upstream parity — core env vars vs infra-plane presets/docs

### 2.1 Core parses exactly 152 env vars on the checked-out tree — CONFIRMED

- 151 unique names via literal `parse*("NAME"` call sites under `core/src/main/java` (extraction: `/tmp` sweep of `core/src/main/java`, 150 literal names + `MAIN_MODULE_NEVER_TERMINATE_MODE` via flag-helper indirection).
- +1 lowercase-leading `mTLS_ENABLED` (`core/builders/env/modules/NetworkModuleBuilder.java:79`, `parseBoolean("mTLS_ENABLED", false)`) — missed by uppercase-only sweeps; documented correctly in `docker/java-21/infra-plane-env/network.env.example:25-27` ("lowercase-leading and parsed case-sensitively").
- **Total = 152**, matching `docs/reference/configuration/README.md:168` ("Core documents **152 variables**… counted from the core `builders/env/modules/*Builder.java` + `loaders/env/secrets/*LoaderModule.java` call sites at core `1f940de`") and the family-sum 105+43+4=152 at `:171`.
- `docs/2.0.0/arguments/core/README.md` is a pointer table to `core/docs/...` (no duplication) — consistent with the no-duplication convention.

### 2.2 Coverage — CONFIRMED with one structural caveat

- Union of all var names across `docker/{development,production-balanced,production-memory-bound,env-presets,java-21}` + `expl/environment` + `presets/` **contains all 152 core vars** (0 missing from the union).
- Per-preset dirs are intentionally curated subsets: e.g. `docker/env-presets/minimal/` omits ~60 optional Phase-2/client/tuning vars — by design (defaults apply; presets are scenario files, not exhaustive manifests). Each preset's omissions are consistent with its documented scenario in `docker/env-presets/README.md`.
- **Caveat (drift):** `docker/env-presets/README.md` states each preset "contains the **nine** `env_file` entries the compose file references". `docker/java-21/docker-compose.yml:19-40` actually references **11** `env_file` paths (adds `network.env` and `clients.env` beyond the 9 preset files). Every `docker/env-presets/<name>/` ships only 9 files — **no `network.env`, no `clients.env`** — so presets cannot express `NETWORK_MODULE_*`/`SSL_*`/`mTLS_*`/`KEY_STORE_*`/`TRUST_STORE_*` or `CLIENTS_MODULE_*`/`BUILD_*_HTTP_CLIENT`/`HTTP_*` tuning even though presets like `secured/` and `vault/` run with `MAIN_MODULE_CORE_AUTO_START=true` (Phase-2 modules active). The `secured/` preset's own README row says TLS/mTLS "needs real keystore files (see comments in `main.env`/`secrets.env`)" — but the env vars that would enable it live in the files the preset doesn't ship. `docker/java-21/infra-plane-env/` does ship both `network.env.example` and `clients.env.example` (+`.filled`), so the template is complete; only the presets lag.

**Verdict Q2: upstream parity is good; the "152" doc claim is exact. The env-presets are missing the two Phase-2 env files and the README count is stale.**

---

## 3. Docs drift

### 3.1 Confirmed stale count — "18 infra-plane-owned variables" (actual: 20)

Five locations claim **18**; the code parses **20** and `docs/2.0.0/arguments/` ships exactly 20 per-variable pages:

- `docs/reference/configuration/README.md:9` — "the **18 variables owned by this repository**"
- `docs/reference/README.md:10` — "all 18 infra-plane-owned variables"
- `docs/development/onboarding.md:109` and `:162`
- `docs/guides/getting-started.md:66`
- `docs/guides/integration/docker.md:60`

The reference page's own tables enumerate 20 rows (4 Mongo connection + 5 collection + 5 secret + 5 `INFRA_PLANE_*` perf + 1 `INFRA_PLANE_ADMIN_DATABASES` — `docs/reference/configuration/README.md:59-134`), so the page contradicts itself. Inference (high confidence): the count predates `INFRA_PLANE_ADMIN_DATABASES` and `INFRA_PLANE_BINARY_MAX_BYTES`, the two newest app vars. The docs' own freshness lint does not catch numeric-count drift.

### 3.2 Spot-checks of highest-traffic pages — mostly accurate

- `docs/api/interfaces/endpoints.md:5-9` — claims **47 mapped endpoints across 6 controllers**; verified: Base 1 + Configs 7 + ServiceReports 8 + Services 5 + Tokens 6 + Universal 20 = **47** (`controllers/*.java` mapping annotations vs `modules/EndPointModule.java:9-91`). Includes the newest endpoints (`create-collection`, `upsert-by-id`, `increment-field`, 5 GridFS binary). `Last verified: 2026-12-21` — fresh.
- `docs/reference/configuration/README.md` — per-var table line citations match the actual parse line numbers I verified (e.g. `MongoDBModule_EnvLoader.java:40/51/52/55-59/62`, `InfraPlanePerformanceModuleBuilder.java:40-48`, `SecurityController` per-request read). Accurate.
- `docs/2.0.0/` tree is exempt from `Last verified` enforcement by policy (`docs/README.md:26`, `tools/docs/check-freshness.py`); evergreen `docs/` pages all carry `**Last verified:** 2.0.0-beta-01 — <date>` footers dated 2026-12-18…21.
- CHANGELOG `2.0.0-beta-01 — Unreleased` matches pom `2.0.0-beta-01-SNAPSHOT` (`infra-plane/pom.xml:17`) and core dep `2.0.0-beta-01-SNAPSHOT` (`pom.xml:89`) which equals the checked-out core version (`core/core/pom.xml:10`).

### 3.3 Freshness/gate status — CONFIRMED green (locally)

- `python3 tools/docs/check-freshness.py` over all listed md files: **OK** (50 files, 0 violations, 0 warnings).
- `python3 tools/docs/check-links.py`: **OK** (350 files, 0 violations).
- Mermaid + markdownlint stages not run locally (heavier); CI runs the full `tools/docs/check-docs.sh` as a required job (`.github/workflows/ci.yml` docs job).

### 3.4 Planned-but-unlanded features in docs — none found in spot checks

No `TODO`/`planned`/`not yet implemented` markers in `docs/api`, `docs/reference`, `docs/service`, `docs/architecture`. The only forward-looking note found is the deliberate code comment at `loaders/L2DataLoadController.java:44-47` stating the `infra-plane-performance` BuilderRegistry registration is "convention/future-proofing" because core's `$ rb-modules` iterates only its own fixed module-key lists — i.e. the perf builder is **not** independently rebuildable via that command; the actual reload path is `InfraPlaneBuildModulesCommand` → `SpringRuntimeModule.rebuildConfigurationModules()` → re-runs `L2DataLoadController` (`commands/modules/InfraPlaneBuildModulesCommand.java:33-75`, `modules/SpringRuntimeModule.java:222+`). Docs (`docs/guides/configuration.md:115-147`) describe this overlay accurately.

**Minor observability gap (inference, protocol §7):** `INFRA_PLANE_ADMIN_DATABASES` has no `*-stats` command surface — `InfraPlanePerformanceStatsCommand.java:28-33` prints only the five perf knobs. It does have a working reload path (per-request `environment.get`, `SecurityController.java:34-35` comment). Whether a security allowlist "counts" as a knob needing stats output is a judgment call for the planner.

---

## 4. Test coverage

48 test files under `infra-plane/src/test/java`. Coverage is strong on the newest surfaces, thin on the legacy CRUD stack.

### 4.1 Covered (confirmed by file presence)

- **Universal stack (newest, best covered):** `Universal_Controller` (scan cursor, upsert/increment), `Universal_Service` (binary/GridFS, create-collection incl. `INFRA_PLANE_ADMIN_DATABASES` allowlist matrix — `UniversalServiceCreateCollectionTest.java:73-246`), `Universal_RepositoryImpl` (binary, create-collection, scan, upsert-increment), `SecurityController.isServiceAuthorized` hash matrix (`SecurityControllerTest.java:39-123`), `AuthHashSupport`, `BatchingSupport`, `ServicePermissionResolution` (per-call collection-name reads).
- **Saved-entities execution path:** purge/reload workloads+tasks+guards, cache bounds + jcstress concurrency (`tools/saved_entities/*`, `execution/*`, `jcstress/*`).
- **Env loaders/builders:** `MongoDBModule_EnvLoader`, `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`, `AdditionalSecrets_Loader`, `InfraPlanePerformanceModuleBuilder`, `InfraPlanePerformanceModule(+Security)`, `SpringRuntimeModule`, `MongoDBSetter`.
- **Commands:** lifecycle (start/stop/restart), `InfraPlaneBuildModulesCommand`, `InfraPlanePerformanceStatsCommand`, `MongoStatusCommand`, `L1CommandRegistrationTest`.

### 4.2 NOT covered — confirmed gaps

| Area | Files with no dedicated test |
|---|---|
| Controllers | `Base_Controller` (`/infra-plane/status`), `Configs_Controller`, `Services_Controller`, `Tokens_Controller`, `ServiceReports_Controller` — no controller-level tests at all (only `Universal_Controller*` tests exist). |
| Services | `Base_Service`, `Configs_Service`, `ServiceReports_Service`, `Services_Service`, `Tokens_Service` — no `*ServiceTest` for the four CRUD services. |
| Repositories | `Configs_RepositoryImpl`, `ServiceReports_RepositoryImpl`, `Services_RepositoryImpl`, `Tokens_RepositoryImpl` — only `Universal_*` repository tests exist. |
| Security | `SecurityController.hasPermittionToCreateCollection`/`isNamespaceAllowedForCreation` covered indirectly via `UniversalServiceCreateCollectionTest`; but `approveConfigOwnerShip`, `approveServiceReportOwnerShip`, `approveTokenOwnerShip`, `hasPermittionForActionInCollection`, `hasAccessForConfig`, `hasAccessForServiceReport`, `isAuthorizedTokenUsage` (`security/SecurityController.java:84-234`) have **no direct unit tests** — they are exercised only if the untested CRUD services were tested, which they are not. |
| Commands | All 15 `commands/entities/{list,purge,reload}/*Command` classes — the underlying workloads/tasks are tested, the command wrappers are not (partially mitigated by `L1CommandRegistrationTest`). |
| Misc | `L1CommandSetter`, `L2DataLoadController` (orchestration), `EndPointModule`, `InfraPlaneVersion`, `QuickEntitiesAccess`, `ValidateAction`, all `models/*` POJOs. |

### 4.3 In-memory test doubles — CONFIRMED in sync by construction

`execution/Fake{Configs,Services,ServiceReports,Tokens}Repository.java` each `implements` the corresponding `*RepositoryInt`; `FakeSavedEntityStore implements SavedEntityStoreInt`; `RepositoryTestFakes`/`WriteTestFakes`/`BinaryTestFakes` fake at the Mongo-driver layer. Because the fakes implement the interfaces, **interface drift breaks compilation** — the §8 "every new `*RepositoryInt` method MUST be mirrored" rule is compiler-enforced here. Interfaces are small (4-6 methods for CRUD repos, 21 for `Universal_RepositoryInt`).

---

## 5. Docker presets vs QRE reference convention (§10)

### 5.1 Structure parity — CONFIRMED

infra-plane mirrors the QRE layout exactly: `docker/{development,production-balanced,production-memory-bound}` each with `docker-compose.yml` + `.env` + `.env.md` + `docker-compose.md` + `README.md` + `core-env/*.{env,md}` (11 env + 11 md) + `app-env/*.{env,md}`; plus `docker/env-presets/` (9 scenario dirs × 9 files) and `docker/java-21/` template — same shape as QRE's `docker/` tree (which additionally has `production-streaming`/`production-throughput` app presets — N/A here).

### 5.2 Value parity for shared var names — CONFIRMED consistent

Diffed every shared `core-env/*.env` between infra-plane and QRE `production-memory-bound` and `development`/`production-balanced`:

- `execution.env`, `network.env`, `performance.env`, `progress.env`, `root-protection.env`, `secrets.env`, `security.env`, `vault.env`: **0 differing lines** in production presets.
- Intentional diffs only: `MAIN_MODULE_APP_NAME` (app name), log file names, `BUILD_CUSTOM_HTTP_CLIENT`/`TRUST_EVERY_ONE_HTTP_CLIENT_TLS_VERSION` in `clients.env` (preset-specific client policy), dev-tier tuning in `execution.env`/`performance.env` (infra-plane dev runs higher concurrency/heap bands than QRE dev — plausible per-app sizing, flagged as inference not defect).
- `.env` diffs are app-identity only (`APP_ROOT_PATH`, `CONTAINER_NAME`, `JAR_NAME`); QRE has `SHARED_DATA_PATH` which infra-plane lacks (QRE mounts shared market data — N/A).
- `app-env/` differs by design: QRE's `app-env/infra-plane.env` is the **SDK client config** (`IS_SERVICE`, `INFRASTRUCTURE_SERVER_*`); infra-plane's is its own `INFRA_PLANE_*` perf file — same filename, different ownership. infra-plane additionally has `mongodb.env`+`collections.env` (it IS the Mongo backend). No conflict, but the filename collision could confuse cross-repo readers.

### 5.3 `docker compose config` — CONFIRMED plausible

`docker/java-21/docker compose config --quiet` → exit 0 (env_file entries are `required: false`, compose-level vars have `:-` defaults). Dev/prod compose files use `${VAR}` without defaults in `env_file`-adjacent substitutions but `.env` ships filled values — consistent with their `.env.md` docs.

### 5.4 Sibling `.md` accuracy — spot-checked, accurate

`docker/development/.env.md` correctly maps each var to its consumer (`APP_NET_PORT`→`CONTAINER_PORT` publish, `MAIN_MODULE_APP_PORT` in `core-env/network.env:9`, `FILE_LOGGING_BASE_DIRECTORY=/app/logs` in `core-env/debugging.env:25`). Per-file `.md` siblings exist for every `.env` in the three compose presets.

**Drift found:** only the env-presets 9-vs-11 file gap + stale "nine env_file entries" claim (§2.2). `docker/java-21/` has no per-file `.md` siblings, but `docker/README.md:36-60` documents the layout — acceptable by convention.

---

## 6. expl/ and presets/

- `expl/downstream/rest-api.example.http` — endpoint paths verified against `EndPointModule`: covers status, services/configs CRUD, universal exist/fetch/place/upsert/increment/create-collection/remove + all 5 binary endpoints. Current.
- `expl/environment/*.example` — all commented reference vars; union covers the 20 app vars + a core subset. Consistent.
- `expl/vault/network-secret.example.json`, `vault-expectations.md`, `expl/docker/java-21-template-expectations.md`, `downstream/integration-expectations.md` — present; spot-checked headers consistent with code (ProcessingResult envelope, `Request-Maker-Id`/`Auth-Clear-Key` headers match controller signatures).
- `presets/infra-plane/*.json` — 6 valid JSON docs; shapes match repository document models (`_id`, `content`, `isActive`, `owners` for config/report; `authHashKey`, `dataBaseList`, `owned*` for service; `allowedServices`, `owners` for token). Filename prefixes match `import.sh` routing (`service-*`/`config-*`/`report-*`/`token-*`). **Verified:** `authHashKey` = SHA-256(`REPLACE_ME_CLEAR_KEY`) = `e6e2e364…85508` — recomputed and matches all three service presets and the README claim.
- `presets/import.sh` — namespace vars mirror `collections.env` names; `--dry-run` flag; `--mode=insert` semantics documented. Consistent.

---

## 7. Build / CI

- `.github/workflows/ci.yml` — three jobs: `verify` (checkout core@main-dev → `mvn -f core-repo/core/pom.xml clean install -DskipTests` → `mvn -f ./infra-plane/pom.xml clean verify`), `docs` (`npm ci --prefix tools/docs` → `bash tools/docs/check-docs.sh`), `vulnerability-scan` (Trivy fs, HIGH/CRITICAL, fail on non-PR). Matches AGENTS.md build instructions and the repo layout (single module `infra-plane/pom.xml`, no root pom — same as QRE).
- `infra-plane/pom.xml` — version `2.0.0-beta-01-SNAPSHOT`, parent `spring-boot-starter-parent 4.2.0` (`pom.xml:11`), core dep `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` (`:89`), jcstress `0.16` test-scoped, Java `[21,22)` release pin (`:152`). No version claims in docs contradict the pom.
- `tools/docs/check-docs.sh` — 4 stages (markdownlint-cli2, check-links.py, check-mermaid.mjs, check-freshness.py); freshness + link stages verified green locally (§3.3); node_modules already installed in-tree.
- Branch triggers `[main, main-dev]` match the public-repo `main-dev`-first rule.

---

## Implementation implications for planners

1. **Fix the "18 variables" count → 20** in 5 doc locations (§3.1) — trivial docs patch; highest-confidence drift item.
2. **Decide on env-presets Phase-2 coverage:** either add `network.env`/`clients.env` to each `docker/env-presets/<name>/` (9 files → 11) and fix `docker/env-presets/README.md`'s "nine env_file entries" claim, or document the omission as intentional. `secured/`/`vault/` presets run Phase-2 modules but cannot tune their env today.
3. **Test-coverage backlog (optional hardening):** CRUD controllers/services/repositories (`Configs`, `Services`, `Tokens`, `ServiceReports`, `Base`) and `SecurityController`'s ownership/permission methods have zero direct tests; the in-memory fakes already exist and are interface-enforced, so adding tests is low-friction.
4. **Optional:** surface `INFRA_PLANE_ADMIN_DATABASES` in a stats command if the §7 "every tunable" rule is read strictly.

## Contradictions, risks, open questions

- **OPEN (minor):** docs say core owns "152 variables … at core `1f940de`"; I counted 152 on current `main-dev` (`bd6d183`) — consistent today, but the citation is a commit hash that may drift; no contradiction found.
- **OPEN:** whether `docker/env-presets` intentionally exclude `network.env`/`clients.env` (curated-minimal philosophy) or it is an oversight from when compose gained those entries — git history not checked (out of scope/time); the README's stale "nine" count suggests drift rather than intent.
- **OPEN:** dev preset's higher `EXECUTION_MODULE_*`/`PERF_*` values vs QRE dev — assumed intentional per-app sizing; not verified against any sizing doc.
- **Evidence gap:** markdownlint + mermaid stages of `check-docs.sh` not executed locally (link + freshness stages were green); full `mvn verify` not run (read-only mandate; CI covers it).
- Secrets: `.env` files were inspected for variable names and non-secret values only; all secret-looking values observed were `REPLACE_ME`/commented placeholders — no real credentials encountered.

## Sources inspected

- `infra-plane/src/main/java/**` (all parse/getenv call sites, controllers, modules, commands, security, loaders, setters)
- `infra-plane/src/test/java/**` (test inventory)
- `infra-plane/pom.xml`, `.github/workflows/ci.yml`, `tools/docs/*`
- `docker/**` (all presets, compose files, `.env`, `.env.md`, `env-presets/*`)
- `expl/**`, `presets/**`, `docs/**` (81 md files; footers, endpoint/config references)
- `sdks/core/core/src/main/java/**` (env parse call sites, flag helpers, `mTLS_ENABLED`)
- `sdks/infra-plane-integration-sdk` (INFR_VAULT_* ownership spot check)
- `apps/quant-research-engine/docker/**` (preset convention diff)
