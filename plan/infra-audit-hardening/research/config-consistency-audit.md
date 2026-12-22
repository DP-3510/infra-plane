# Config-consistency audit — st-27 (§11 protocol, end-of-task)

Date: 2026-12-22. Scope: every env tunable actually read by infra-plane
code, cross-checked against module/stats/reload surfaces, docs argument
pages, `expl/` examples, and docker presets. Method follows
`research/surface-drift-audit.md` §1–2 (env-var coverage matrix).

## 1. Census method

Parse sites enumerated by grepping `environment.parse*`/`environment.get`
across `infra-plane/src/main` (core `LxEnvironmentInt` is the only env
access path; no `System.getenv` in main sources). Per-call keys are held
in `*_ENV_KEY` constants. Stats coverage read from
`InfraPlanePerformanceStatsCommand` (12 knob rows + 4 per-call rows +
`TLS_ENABLED`) and `MongoStatusCommand` (MONGO_DB_* snapshot rows).
Reload path verified in `L2DataLoadController.loadEnvData()`
(`[$ rb-modules]` → `MongoDBModule_EnvLoader` +
`InfraPlanePerformanceModuleBuilder` → `upsertPerformanceModule`) and
`InfraPlaneBuildModulesCommand.invalidatePerformanceCaches()`.

## 2. Coverage matrix — INFRA_PLANE_* (16 vars, all parsed in code)

| Env var | Parse site | Builder knob (def) | Stats row (`$ iperf-stats`) | Reload path | Docs page | expl example | Preset entries |
|---|---|---|---|---|---|---|---|
| INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS | InfraPlanePerformanceModuleBuilder:42 | yes (600000) | yes | rb-modules→loadEnvData→upsert + Saved*.resetPerformanceConfig | arguments/infra-plane/…IDLE_TTL_MS.md | infra-plane-performance.env.example | 9/9 presets + 3 app-env |
| INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE | builder:43 | yes (10000, -1=∞) | yes | same | yes | yes | yes |
| INFRA_PLANE_UNIVERSAL_BATCH_SIZE | builder:46 | yes (1000) | yes | same | yes | yes | yes |
| INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE | builder:47 | yes (1000) | yes | same | yes | yes | yes |
| INFRA_PLANE_BINARY_MAX_BYTES | builder:50 | yes (536870912) | yes | same | yes | yes | yes |
| INFRA_PLANE_COLLECTION_CACHE_TTL_MS | builder:53 | yes (300000) | yes | same + MongoCollectionFactory.resetPerformanceConfig | yes | yes | yes |
| INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE | builder:54 | yes (4096, -1=∞) | yes | same | yes | yes | yes |
| INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS | builder:57 | yes (1000) | yes | same | yes | yes | yes |
| INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST | builder:60 | yes (10000) | yes | same + Universal_Service.resetPerformanceConfig | yes | yes | yes |
| INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST | builder:61 | yes (1000) | yes | same | yes | yes | yes |
| INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES | builder:62 | yes (64) | yes | same | yes | yes | yes |
| INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE | builder:65 | yes (1024, -1=∞) | yes | same | yes | yes | yes |
| INFRA_PLANE_ADMIN_DATABASES | SecurityController:141 (per-call `environment.get`) | no (per-call, st-07 stats row) | yes (`<unset>` fallback) | live per-call read — env-edit/rb-modules honored without restart | yes | infra-plane-admin.env.example | yes |
| INFRA_PLANE_MANAGEMENT_WRITERS | SecurityController:84 + Universal_Service (st-17b) | no (per-call) | yes | live per-call read | yes | yes | yes |
| INFRA_PLANE_SCAN_INDEX_POLICY | Universal_RepositoryImpl:1172 | no (per-call) | yes | live per-call read | yes | yes | yes |
| INFRA_PLANE_SCAN_INDEX_FIELDS | Universal_RepositoryImpl:1185 | no (per-call) | yes | live per-call read | yes | yes | yes |

Preset verification: all 9 `docker/env-presets/*/infra-plane.env` and all
3 `docker/*/app-env/infra-plane.env` contain all 16 vars (grep-verified
per file). **Exception — see gap G1.**

## 3. Coverage matrix — non-INFRA_PLANE infra-plane vars (14 vars)

| Env var | Parse site | Stats/observability | Reload | Docs | expl | Presets |
|---|---|---|---|---|---|---|
| MONGO_DB_USE | MongoDBModule_EnvLoader:37 | `$ mongo-status` row | loadEnvData | mongodb/MONGO_DB_USE.md | minimal-mongo/mongo-auth/vault-secrets | 9/9 |
| MONGO_DB_HOST | :51 | mongo-status | loadEnvData | yes | yes | 9/9 |
| MONGO_DB_PORT | :52 | mongo-status | loadEnvData | yes | yes | 9/9 |
| MONGO_DB_AUTH | :62 | mongo-status | loadEnvData | yes | yes | 9/9 |
| INFRASTRUCTURE_DATA_BASE_NAME | :55 | mongo-status (config snapshot) | loadEnvData | collections/…md | yes | 9/9 |
| SERVICES_COLLECTION_NAME | :56 | mongo-status | loadEnvData | yes | yes | 9/9 |
| CONFIGS_COLLECTION_NAME | :57 | mongo-status | loadEnvData | yes | yes | 9/9 |
| SERVICES_REPORTS_COLLECTION_NAME | :58 | mongo-status | loadEnvData | yes | yes | 9/9 |
| TOKENS_COLLECTION_NAME | :59 | mongo-status | loadEnvData | yes | yes | 9/9 |
| MONGO_DB_AUTH_DATA_BASE | MongoDBSecrets_EnvLoader:34 / AdditionalSecrets_Loader:63 (vault) | secret store (never printed) | loadEnvSecrets | secrets/…md | mongo-auth/vault-secrets | 6/9 — conditional on MONGO_DB_AUTH=true (minimal/dev-trust-all/vault fetch via vault or disable; documented in preset secrets.env comments) |
| MONGO_DB_AUTH_USER | :43 / :64 | same | same | yes | yes | same |
| MONGO_DB_AUTH_PWD | :52 / :65 | same | same | yes | yes | same |
| ADDITIONAL_VAULT_SECRET_PATH | AdditionalVaultSecrets_EnvLoader:30 | secret store | loadEnvSecrets | secrets/…md | vault-secrets | 2/9 — conditional on VAULT_USE=true (dev-trust-all, vault) |
| ADDITIONAL_VAULT_SECRET_TOKEN | :31 | same | same | yes | yes | same |

Core-owned vars consumed but owned/documented by core
(`SSL_ENABLED`, `VAULT_*`, `NTW_VAULT_*`, `SERVER_*`, `DEBUGGING_*`,
`FILE_LOGGING_*`, `MAIN_MODULE_*`, `PERF_*`, `TERMINAL_PROGRESS_*`,
`SECURITY_*`, `HTTP_REQUESTS_TIME_OUT_MS`, client-policy vars) are out of
this repo's tunable surface; they appear in presets/expl and are
documented in `docs/2.0.0/arguments/core/README.md` + the core repo.

## 4. Findings / gaps and dispositions

- **G1 — java-21 docker template missing 10 of 16 INFRA_PLANE vars.**
  `docker/java-21/infra-plane-env/infra-plane.env.example` and
  `infra-plane.filled.env.example` carry only the 6 pre-existing knobs
  (IDLE_TTL_MS, MAX_SIZE, BATCH_SIZE, SCAN_PAGE_SIZE, BINARY_MAX_BYTES,
  ADMIN_DATABASES). Missing: the 7 st-07 builder knobs
  (COLLECTION_CACHE_TTL_MS/MAX_SIZE, SAVED_ENTITIES_SWEEP_INTERVAL_MS,
  UNIVERSAL_MAX_IDS/DOCUMENTS_PER_REQUEST,
  CREATE_COLLECTION_MAX_INDEXES, SCAN_INDEX_CACHE_MAX_SIZE) and the 3
  per-call keys (MANAGEMENT_WRITERS, SCAN_INDEX_POLICY,
  SCAN_INDEX_FIELDS). Disposition: **OPEN — needs follow-up fix or
  explicit acceptance.** All knobs are optional with safe defaults so
  the template is functionally valid, but §11 preset coverage is
  incomplete for this template. Outside st-27 touches
  (plan/-only); flagged to orchestrator for a fix step or user
  acceptance. The 9 env-presets and 3 app-env files are fully covered.
- **G2 — SERVER_TOMCAT_* / SERVER_MAX_HTTP_REQUEST_HEADER_SIZE pins.**
  st-31 pins in `SpringBootApplicationRunner.DEFAULT_PROPERTIES` are
  env-overridable via Spring relaxed binding
  (`SERVER_TOMCAT_THREADS_MAX`, `SERVER_TOMCAT_MAX_SWALLOW_SIZE`,
  `SERVER_MAX_HTTP_REQUEST_HEADER_SIZE`) but documented only in the
  code comment and pinned by `SpringRuntimeModuleTest`; no arguments
  page exists (they are Boot/core surface, not infra-plane-parsed).
  Disposition: **accepted** — documented in-code + guarantees-registry;
  optional docs note can ride a future docs step.
- **G3 — deferred knobs (recorded, not gaps).** Mongo pool knobs
  (`MONGO_DB_*` pool/socket/timeout family) deferred per remediation
  P7 — no such knobs exist in code, docs, expl, or presets; consistent.
  `INFRA_PLANE_AUTH_LOCKOUT_*` correctly absent (st-20 DECLINED, D4/D8).
  Bulk-write ordering is code-fixed (st-09), no knob by design.
- **G4 — known residuals carried from step reviews (not env gaps).**
  st-11 non-blocking: `MongoDBSecrets_EnvLoader` still puts un-wiped
  `parseCharArray` results for the real MONGO_DB_AUTH_* secrets (same
  pattern in core VaultSecretsEnvLoaderModule/
  NetworkSecretsEnvLoaderModule — core-side). `AuthHashSupport.
  hashHeaderValue` retained-but-unused post-st-19 (documented st-26).
  `tokens._id @Sensitive` HASH residual tracked under st-19 notes.
- **Dead vars:** none. Every parsed env var has a live consumer; every
  documented var is parsed. No documented-but-unread vars found.
- **Reload-path completeness:** all 12 builder knobs reload via
  `[$ rb-modules]` → `loadEnvData` → `upsertPerformanceModule` +
  `invalidatePerformanceCaches` (resets Universal_Service, 4 entity
  repos, MongoCollectionFactory, Saved* statics); all 4 per-call keys
  are read per request so `[$ env-edit]` takes effect immediately;
  MONGO_DB_* config reloads via `MongoDBModule_EnvLoader`; secrets via
  `loadEnvSecrets`. No knob lacks a reload path.

## 5. Verification

- `bash tools/docs/check-docs.sh` — GREEN (markdownlint 414 files/0
  issues, links/mermaid/freshness OK) at audit time.
- Matrix completeness: 30 infra-plane-owned env vars censused
  (16 INFRA_PLANE_* + 4 MONGO_DB config + 5 collection/db names +
  3 MONGO_DB_AUTH_* secrets + 2 ADDITIONAL_VAULT_*), each with parse
  site, stats surface, reload path, docs page, expl example, preset
  coverage — one preset gap (G1) recorded above.
