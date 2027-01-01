# Review — expl-02 (expl/ parity)

- Step: expl-02 (N5, supersedes expl-01)
- Stage: review r1
- Date: 2026-12-18
- Reviewer: independent reviewer subagent
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

Files read in full:

- `expl/README.md` (rewritten operator index)
- `expl/environment/{minimal-mongo,mongo-auth,vault-secrets,file-logging,execution-module,infra-plane-performance}.env.example`
- `expl/vault/{network-secret.example.json,vault-expectations.md}`
- `expl/docker/java-21-template-expectations.md`
- `expl/downstream/{rest-api.example.http,integration-expectations.md}`

Independent verification performed (all evidence produced by reviewer, not reused):

1. **Env-var verification.** Extracted all 68 distinct variable names from the six `expl/environment/*.env.example` files and verified each against an actual `environment.parse*`/`Parse.toX` call site:
   - infra-plane: `loaders/env/MongoDBModule_EnvLoader.java` (MONGO_DB_USE/HOST/PORT/AUTH + INFRASTRUCTURE_DATA_BASE_NAME + 4 collection names — all-or-nothing group confirmed, no defaults on the 8 vars beyond USE), `loaders/env/MongoDBSecrets_EnvLoader.java` (MONGO_DB_AUTH_{DATA_BASE,USER,PWD} as char[], env path skipped when `vaultModule.VAULT_USE` — lines 89-94), `loaders/env/AdditionalVaultSecrets_EnvLoader.java` (ADDITIONAL_VAULT_SECRET_{PATH,TOKEN}, gated on `VAULT_USE && MONGO_DB_AUTH` — lines 44-49), `builders/env/modules/InfraPlanePerformanceModuleBuilder.java` (3× INFRA_PLANE_*, defaults 600000/10000/1000 confirmed).
   - core @646502d `builders/env/modules/`: MainModuleBuilder (MAIN_MODULE_CORE_AUTO_START default false, APP_NAME, IS_APP_ACTIVE), NetworkModuleBuilder (MAIN_MODULE_APP_PORT default 8080, SSL_ENABLED default false), VaultModuleBuilder (VAULT_USE/PROTOCOL=https default/PORT=8200 default/VAULT_HOST required-when-enabled), ClientsModuleBuilder (BUILD_{CUSTOM,DEFAULT,TRUST_EVERY_ONE}_HTTP_CLIENT, HTTP_REQUESTS_TIME_OUT_MS default 30000), DebuggingModuleBuilder (9 DEBUGGING_MODULE_*), FileLoggingModuleBuilder (17 FILE_LOGGING_* incl. TERMINAL_*/TASK_* knobs, defaults match example values), ExecutionModuleBuilder (13 EXECUTION_MODULE_* — defaults in example all match: MAX_WORKLOADS=8, MAX_PARALLEL_TASKS_PER_WORKLOAD=4, MAX_CYCLES=-1, QUEUE_CAPACITY=1024, SHUTDOWN_DRAIN_MS=5000, FAILURE_POLICY=FAIL_FAST, CANCELLATION_ABANDON_TIMEOUT_MS=0, ACTIVITY_WATCH_INTERVAL_MS=250, METRICS_LOG_INTERVAL_MS=60000, ENABLED/CANCELLATION/METRICS=true, MAX_CONCURRENCY=availableProcessors).
   - **Result: zero fabricated vars.** Every name resolves to a real parse call.
2. **Gating claims.** `ModuleBuilderControllerModule.java:53-67` — BASIC_MODULE_KEYS = debugging/file-logging/main/performance/perf-tuning/execution/root-protection; ADDITIONAL_MODULE_KEYS = vault/network/clients, built only when `mainModule.CORE_AUTO_START` (CoreStarterModule early-returns before `buildAdditionalModules` when false). So vault-secrets "CORE_AUTO_START REQUIRED" and file-logging/execution "Phase-1" claims are correct. `SslSetterModule` (core `setters/SslSetterModule.java:20-23,65`) null-guards `getNetworkModule()` and calls `factory.setPort(APP_PORT)` only when present → CORE_AUTO_START=false ⇒ Spring default port + `/infra-plane/status` HTTP 500 (Base_Service NPE) — all expl claims verified.
3. **network-secret.example.json.** `python3 json.load` → valid. Shape `{"data":{"data":{3 keys},"metadata":{...}}}` matches `VaultServerAdapterModule.fetchSecrets` (`.at("/data/data")`, line 94) and `AdditionalSecrets_Loader.requireText` keys MONGO_DB_AUTH_DATA_BASE/USER/PWD non-empty strings; `X-Vault-Token` header (line 142) and `<VAULT_ADDR>/v1/<path>` URL (line 135; VAULT_ADDR = protocol://host:port per VaultModule.java:45-49) all match vault-expectations.md claims. Coordinates removed post-fetch (AdditionalSecrets_Loader.java:106-107) ✓.
4. **rest-api.example.http.** All 6 requests verified against `EndPointModule` constants + controllers + `docs/api/interfaces/endpoints.md`: `GET /infra-plane/status` (Base_Controller, plain String, unauthenticated), `GET /infra-plane/services/{exist-by-id,fetch-by-id}?id=` (Request-Maker-Id + Auth-Clear-Key headers, `@RequestParam("id")`), `GET /infra-plane/configs/fetch-owned-list` (headers only), `GET /infra-plane/configs/exist-by-id?id=`, `POST /infra-plane/universal/exist-by-id?dataBaseName=&collectionName=` with raw JSON string body (Universal_Controller.java:31-44 — `@RequestBody String id` confirmed). AuthHashSupport → `Parse.toSha256` verified. Envelope claim (ProcessingResult-as-body, HTTP 200) consistent with endpoints.md.
5. **expl vs docker env cross-check.** Extracted var sets from `docker/java-21/infra-plane-env/*.env.example` (93 names) vs expl (68). All shared families use identical names. Asymmetries are documented boundaries, not mismatches: docker omits DEBUGGING_MODULE_*/SSL_ENABLED/BUILD_*_HTTP_CLIENT/HTTP_REQUESTS_TIME_OUT_MS families (docker/README points to core env examples for unlisted families — verified in docker-02 review evidence); expl folds collections/secrets/main vars into scenario files while docker splits them into dedicated group files. No name or comment contradictions found.
6. **`bash tools/docs/check-docs.sh`** — reviewer re-ran: EXIT 0 (markdownlint 93 files 0 issues; check-links OK 0 violations; mermaid 16 blocks; freshness OK).
7. **expl/README.md completeness** — canonical layout lists all on-disk artifacts; every file in environment/ (6), vault/ (2), docker/ (1), downstream/ (2) has a dedicated section; `expl/consumer-maven/` SKIP documented with SDK-repo boundary (README:59-64, integration-expectations.md:7-20). All relative links resolve (check-links gate green).
8. **No src/ changes by this step.** expl/ mtimes 2026-12-18 09:26-09:27; src files touched in that window are exclusively `tools/saved_entities/Saved*.java` + execution tests — fix-01's scope (parallel step), unrelated to expl. expl/ git status: `M expl/README.md` + untracked new dirs/files only.

## Findings (blocking)

1. **`expl/README.md:173` — wrong knob count.** "documents the **fourteen** `EXECUTION_MODULE_*` knobs" — core `ExecutionModuleBuilder` parses exactly **13** `EXECUTION_MODULE_*` variables (verified: ENABLED, MAX_CONCURRENCY, MAX_WORKLOADS, MAX_PARALLEL_TASKS_PER_WORKLOAD, MAX_CYCLES, QUEUE_CAPACITY, SHUTDOWN_DRAIN_MS, FAILURE_POLICY, CANCELLATION_ENABLED, CANCELLATION_ABANDON_TIMEOUT_MS, ACTIVITY_WATCH_INTERVAL_MS, METRICS_ENABLED, METRICS_LOG_INTERVAL_MS), and `execution-module.env.example` documents the same 13. Fix "fourteen" → "thirteen". (The implementer's STATUS agent log repeats "all 14" — historical log, no fix required there.)
2. **`expl/docker/java-21-template-expectations.md:18` — wrong Spring Boot version.** "matching the project's Java 21 / **Spring Boot 3.5** toolchain" — `infra-plane/pom.xml:8-12` parent is `spring-boot-starter-parent` **4.2.0**. Fix to "Spring Boot 4.x" (or "4.2").

## Non-blocking observations

- `docker/java-21/infra-plane-env/mongodb.env.example` claims `MONGO_DB_USE=false` lets "the service boot without a database". Verified against `MongoDBSetter.java:38-51`: `WERE_LOADED` validates true when USE=false while HOST/PORT are cleared to null → `new ServerAddress(null, null)` → context likely fails (docs-10a recorded the same caveat). This file belongs to docker-02 (already APPROVED) — flagging for orchestrator awareness; not an expl-02 defect.
- expl scenario files carry DEBUGGING_MODULE_*/SSL_ENABLED/HTTP-client vars that have no docker `infra-plane-env/` counterpart; consistent with docker-02's documented "pointer to core env examples" boundary. Acceptable per r1 alignment (families that exist in both trees use identical names).
- `minimal-mongo.env.example` "all eight MongoDB variables" phrasing is accurate under the natural reading (8 required vars beyond the MONGO_DB_USE gate: HOST, PORT, db name, 4 collections, AUTH).

## Re-review requirement

Focused re-review required after the two one-line fixes (README count + template-expectations Spring Boot version). No other changes anticipated.
