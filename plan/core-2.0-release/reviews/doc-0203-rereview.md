# Review — doc-02 + doc-03 re-review (extended scope)

- Steps: `doc-02` (arguments: mongodb + collections groups, index rewrite), `doc-03` (arguments: secrets + core pointers)
- Stage: docs — Wave 4 re-review after crash loss; scope extended by amendment to cover core @`646502d`
- Review round: re-review r1 (extended)
- Date: 2026-12-18
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

Artifacts (all under `docs/2.0.0/arguments/`):

- `README.md` (index, 97 lines)
- `mongodb/`: `MONGO_DB_USE.md`, `MONGO_DB_HOST.md`, `MONGO_DB_PORT.md`, `MONGO_DB_AUTH.md`
- `collections/`: `INFRASTRUCTURE_DATA_BASE_NAME.md`, `SERVICES_COLLECTION_NAME.md`, `CONFIGS_COLLECTION_NAME.md`, `SERVICES_REPORTS_COLLECTION_NAME.md`, `TOKENS_COLLECTION_NAME.md`
- `secrets/`: `MONGO_DB_AUTH_DATA_BASE.md`, `MONGO_DB_AUTH_USER.md`, `MONGO_DB_AUTH_PWD.md`, `ADDITIONAL_VAULT_SECRET_PATH.md`, `ADDITIONAL_VAULT_SECRET_TOKEN.md`
- `core/README.md` (pointer table)
- `infra-plane/`: 3 pre-existing `INFRA_PLANE_*` pages (moved by doc-01, re-verified here)

Source verification (infra-plane working tree, branch `dev`):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/env/MongoDBModule_EnvLoader.java` — parses exactly 9 vars (`MONGO_DB_USE` via `parseBoolean` no-default at :40; the other 8 only when `MONGO_DB_USE=true`, :51-62); all-or-nothing success check :64-91; `clearDependentModules()` :26-37 on `false`.
- `loaders/env/MongoDBSecrets_EnvLoader.java` — `parseCharArray` for the 3 `MONGO_DB_AUTH_*` (:33,:42,:51); skips when `VAULT_USE` (:89-91) or `MONGO_DB_AUTH` off (:93-94); does not overwrite existing secrets (:32,:41,:50).
- `loaders/env/AdditionalVaultSecrets_EnvLoader.java` — `parseCharArray` for `ADDITIONAL_VAULT_SECRET_{PATH,TOKEN}` (:29-30); gated on `VAULT_USE && MONGO_DB_AUTH` (:44-49).
- `loaders/remote/AdditionalSecrets_Loader.java` — vault fetch via `VaultServerAdapterModule.fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN")` (:107-110); stores `MONGO_DB_AUTH_*` from `/data/data` (:71-81); removes coordinates post-load (:123-124); `LogStatus.SECURITY` when coords missing (:101).
- `Main.java:53-54,85-94` — `clearSecrets()` after `springBootStart`, removes `MONGO_DB_AUTH_*` + `KEY_STORE_PWD`/`TRUST_STORE_PWD`.
- `setters/MongoDBSetter.java:38,48,61-62,76-82,106,122` — `WERE_LOADED` gate, `ServerAddress(HOST, PORT)`, credential build gated on `MONGO_DB_AUTH` + all three secrets, `TRUST_STORE_PWD`/`KEY_STORE_PWD` reads for Mongo TLS.
- `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:40-44,55-58` — defaults `600000`/`10000`/`1000`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE >= 1` range check, all-or-nothing build.
- `repositories/implementations/*_RepositoryImpl.java:30-32` — `factory.getCollection(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME, <COLLECTION>)` in constructors.
- Env-var sweep: `grep -rhoE '"[A-Z][A-Z0-9_]{3,}"' infra-plane/src/main/java` filtered to config names returns exactly the 17 documented vars — **no fabricated or stale vars**.

Source verification (core read-only root @ `646502d`, `git log -1` = `646502d8 Corrected stale registry-lock docs…`):

- Enumerated all env vars via `grep -rhoE 'parse(Boolean|String|Int|Long|Port|Double)\("[A-Z_]+"' core/src/main/java` → **117 vars**; families confirmed in `core/src/main/java/io/github/dp3510/core/builders/env/modules/*.java` and `builders/clients/*.java`.
- `RootProtectionModuleBuilder.java:60-61` — `ROOT_PROTECTION_MODE` (default `STRICT_PROTECTION`), `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` (default `8`).
- `ClientsModuleBuilder.java:118-173` — per-client `BUILD_*`/`CONNECTION_TIME_OUT_MS`/`TLS_VERSION`/`FALLBACK_ENABLED`, `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`, `HTTP_REQUESTS_TIME_OUT_MS`, `HTTP_RESPONSE_MAX_BODY_BYTES`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES` (:154), `HTTP_REQUESTS_RETRY_{DELAY_MS,BACKOFF_BASE_MS,BACKOFF_MAX_MS,JITTER_MS,RETRYABLE_FAILURE_STAGES,NON_IDEMPOTENT_METHODS}` (:157-169), `HTTP_BODY_READER_POOL_SIZE` (:173).
- `ExecutionModuleBuilder.java:99-113` — 13 `EXECUTION_MODULE_*` vars (matches assignment count).
- `DebuggingModuleBuilder.java:27-38` — 10 vars incl. `DEBUGGING_MODULE_CORE_OUT_PUT`, `DEBUGGING_MODULE_CORE_EVENT_OUT_PUT`.
- `FileLoggingModuleBuilder.java:103-120` — 18 vars incl. `FILE_LOGGING_CORE_EVENT_FILE_NAME`, `FILE_LOGGING_CORE_EVENT_OUT_PUT`.
- `PerformanceTuningModuleBuilder.java:91-135` — ~33 `PERF_*` vars; `PerformanceModuleBuilder.java:39-40` — `PERFORMANCE_MODULE_*`.
- `VaultModuleBuilder.java:37-62` — `VAULT_USE`, `VAULT_PROTOCOL`, `VAULT_PORT`, `VAULT_HOST` (4 vars; `VAULT_ADDR` is a `VaultModule` field shown by `VaultStatusCommand`, not an env var — correctly absent).
- `NetworkModuleBuilder.java:63-99` — `MAIN_MODULE_APP_PORT`, `SSL_ENABLED`, `SSL_CONTEXT_NAME`, `TLS_VERSION`, `mTLS_ENABLED`, `KEY_STORE_{PATH,TYPE}`, `TRUST_STORE_{PATH,TYPE}`, `KEY_STORE_ALIAS`.
- Secret env vars: `NetworkSecretsEnvLoaderModule.java:48,57` (`KEY_STORE_PWD`, `TRUST_STORE_PWD`), `VaultSecretsEnvLoaderModule.java:35-36` (`NTW_VAULT_SECRET_PATH/TOKEN`).
- Core docs targets exist: `core/docs/2.0.0/arguments/{main,debugging,file-logging,performance,perf-module,execution,network,vault,clients,secrets,root-protection}/` all present at @646502d.
- License: `core/LICENSE` head = "Apache License Version 2.0"; `core/pom.xml:17-23` `<licenses>` = Apache-2.0.

## Findings (blocking)

1. **`docs/2.0.0/arguments/core/README.md:14-25` — `ROOT_PROTECTION_*` family missing from the pointer table.** Core @646502d parses `ROOT_PROTECTION_MODE` and `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` (`RootProtectionModuleBuilder.java:60-61`) and ships a dedicated docs group `core/docs/2.0.0/arguments/root-protection/` (with per-var pages). The table covers every other family but has no row for it. Add a row, e.g. `ROOT_PROTECTION_*` → `RootProtectionModule` → `core/docs/2.0.0/arguments/root-protection/`.

2. **`docs/2.0.0/arguments/core/README.md:24` — clients row is stale vs core @646502d.** The row lists only `HTTP_REQUESTS_TIME_OUT_MS` and `HTTP_RESPONSE_MAX_BODY_BYTES`. Missing from the family coverage: `HTTP_REQUESTS_RETRY_DELAY_MS`, `HTTP_REQUESTS_RETRY_BACKOFF_BASE_MS`, `HTTP_REQUESTS_RETRY_BACKOFF_MAX_MS`, `HTTP_REQUESTS_RETRY_JITTER_MS`, `HTTP_REQUESTS_RETRYABLE_FAILURE_STAGES`, `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS` (the `HTTP_REQUESTS_RETRY_*` retry family, `ClientsModuleBuilder.java:157-169`), plus `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES` (:154) and `HTTP_BODY_READER_POOL_SIZE` (:173). The `*_HTTP_CLIENT_*` wildcard does not cover these (they do not contain `HTTP_CLIENT_`). Extend the row's variable list or add explicit family entries.

3. **`docs/2.0.0/arguments/core/README.md:10` — wrong license for core.** The page states core is "`DP-3510/core`, GPLv2". Core is now **Apache-2.0** (`core/LICENSE`, `core/pom.xml:17-23` at @646502d). Correct the license mention (fix is already planned under this re-review's scope per the amendment; reviewer does not edit docs).

## Non-blocking observations

- `arguments/README.md:64` — "the `ADDITIONAL_VAULT_*` pair is required only when `VAULT_USE=true` and vault-backed secrets are enabled" is vaguer than the code: the gate is specifically `VAULT_USE && MONGO_DB_AUTH` (`AdditionalVaultSecrets_EnvLoader.java:44-49`). The per-var pages in `secrets/` state it correctly; optional index tightening.
- `core/README.md:11` — "checked out next to this repo under `../sdks/core`" is imprecise as a relative path (from `own/apps/infra-plane` the core root is `../../sdks/core`), though the page explicitly declares the `core/docs/...` notation is repo-relative, not a link. Cosmetic.
- Deviation accepted: doc-02 planned "14 argument pages" but the loader parses exactly 9 vars; implementer documented 9 (4 mongodb + 5 collections). Verified correct against `MongoDBModule_EnvLoader.java:40-62` — the 5 db/collection names are part of the same 9-var group, not additional.

## What verified clean

- All 17 documented env vars exist verbatim in infra-plane source; zero fabricated/stale vars; all defaults (`600000`/`10000`/`1000`, no-default `MONGO_DB_USE`, secret `char[]` handling, post-boot clearing) match code exactly.
- Per-var page template is uniform across all groups: `## Name / Type / Category / Required when / Default / Purpose / Example / Used by / Stored in / Related variables` (+`## Notes` on the perf pages). Links resolve; `Used by`/`Stored in` claims spot-checked against `MongoDBModule_EnvLoader`, `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`, `AdditionalSecrets_Loader`, `Main.clearSecrets`, `MongoDBSetter`, `InfraPlanePerformanceModuleBuilder`, and the four `*_RepositoryImpl` constructors — all accurate.
- doc-02/doc-03 original acceptance (groups exist, index rewritten, pointer-only core group, no duplicated core semantics) is met; the extended-scope findings above are the only gaps.

## Required follow-up

Implementer fixes findings 1-3 in `docs/2.0.0/arguments/core/README.md` (add `root-protection` row, extend clients row with the retry/aggregate/body-reader vars, correct GPLv2→Apache-2.0). After the fix, a focused re-review of that single file suffices — no full re-review needed.
