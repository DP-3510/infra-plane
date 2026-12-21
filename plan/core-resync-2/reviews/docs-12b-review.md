# docs-12b review — round 1

- **Step:** docs-12b (docs stage) — full gap scan of `docs/2.0.0/**` + root meta files + `expl/` + `docker/` vs code@HEAD + core@9a6d653.
- **Date:** 2026-12-18
- **Verdict:** CHANGES_REQUESTED

## Evidence inspected (all produced by this reviewer)

### Fix re-verification (all 6 confirmed)

1. **README endpoint-reference wording** — `README.md:88-95` now names `docs/api/interfaces/endpoints.md` the canonical per-endpoint reference and `docs/2.0.0/usage/rest-api.md` the release-line summary. Accurate.
2. **CHANGELOG "integration" claim** — `CHANGELOG.md:67-68` now reads "usage (REST contract, migration, platform support), components, and the version-scoped guides"; `docs/2.0.0/` indeed has no integration section.
3. **Stale `core@646502d` refs** — `docker/README.md:39` now says core `9a6d653`; repo-wide grep for `646502d` outside `plan/` returns zero hits.
4. **docker env-groups table sync** — `docker/README.md:47` claims `SECURITY_TOKEN_*` commented in `main.env` (verified `main.env.example:31-32`) and `TERMINAL_PROGRESS_*` commented in `file-logging.env` (verified `file-logging.env.example:41-48`, all 8 vars). Table rows otherwise match file contents (`vault.env` = VAULT_* + commented HTTP policy block; `perf.env` = 35 `PERF_*` + 2 `PERFORMANCE_MODULE_*`; `execution.env` = 15 `EXECUTION_MODULE_*`; `infra-plane.env` = 3 commented `INFRA_PLANE_*` at defaults 600000/10000/1000).
5. **`DEBUGGING_MODULE_CORE_EVENT_OUT_PUT`** — exists in core `DebuggingModuleBuilder.java:30` (`parseBoolean(..., true)`, default `true`) at core@9a6d653 (HEAD = 9a6d653f0d10). Present in all 4 expl env files: `file-logging.env.example:31`, `minimal-mongo.env.example:33`, `mongo-auth.env.example:32`, `vault-secrets.env.example:43`. Each file's DEBUGGING block is now the complete 9-var set matching the builder.

### Independent spot-checks vs code (far exceeding the ≥4-claims bar)

- **getting-started.md**: `/infra-plane` base path (EndPointModule.ROOT_END_POINT); Java 21 (`maven.compiler.release=21`) + Spring Boot parent `4.2.0` (infra-plane/pom.xml:8-11,53); `MONGO_DB_USE` no default + 8-var all-or-nothing (MongoDBModule_EnvLoader.java:42,91 — HOST/PORT/AUTH + 5 names); `MAIN_MODULE_*` defaults (`"not-set"`/`false`/`false`, MainModuleBuilder.java:28-30; `DEFAULT_APP_PORT=8080`, NetworkModuleBuilder.java:26,63); `/status` HTTP 500 (Base_Service.java:13 dereferences `getNetworkModule().APP_PORT`); all §9 error strings verbatim in loaders; `clearSecrets` wipes exactly MONGO_DB_AUTH_*+KEY_STORE_PWD+TRUST_STORE_PWD (Main.java:85-93); boot milestones verbatim (L2AppStarterImpl.java:52,77); `$ ls-*`/`$ rl-*`/`$ pg-*` ×5 each + `$ help` replace (L1CommandSetter.java:63-176).
- **migration.md**: 13-row env-rename table count matches CHANGELOG "Thirteen"; all 9 "new core commands" exist in core `CommandSetterModule.java` (`$ env`, `$ env-var`, `$ env-edit`, `$ log-sessions`, `$ log-audit`, `$ exe-stats`, `$ exe-status`, `$ prf-stats`, `$ gc`); file-logging tree claims match `LogSessionDirectoryNaming.java:15-27` (`current-run`, `!yyyy.MM.dd-NN`, `<slug>-<yyyy.MM.dd-HHmmss>`); `WORKLOAD_RUN_ID` printed by rl-*/pg-* commands (8 files; `rl-entities`/`pg-entities` are composites delegating to the 4 sub-commands).
- **known-issues.md**: `$ rb-modules` → `BuildModulesCommand` iterates only `BASIC_MODULE_KEYS`(9)/`ADDITIONAL_MODULE_KEYS`(3) fixed lists (ModuleBuilderControllerModule.java:55-71); `infra-plane-performance` registered via BuilderRegistry but absent from both lists — claim accurate. `fetchOwnedList` always-error quirk confirmed (ServiceReports_Service.java:~152 unconditional `ProcessingResult.error`). `allowedEndPoints` asymmetry shape confirmed (place/replaceById append `AllowedEndPoints_Model`, fetchById decodes `getList("allowedEndPoints", String.class)`, Tokens_RepositoryImpl.java:87,128,170) — correctly framed as open question.
- **arguments/core/README.md**: all 13 pointer paths exist at core@9a6d653 (`docs/2.0.0/arguments/{main,debugging,file-logging,performance,perf-module,execution,root-protection,security,progress,network,vault,clients,secrets}/` + per-var pages for security/progress/main).
- **usage/rest-api.md**: endpoint census independently recounted — 1+5+7+6+8+10 = 37 across 6 controllers; every path constant verified in `EndPointModule.java:9-81`; `Request-Maker-Id`/`Auth-Clear-Key` headers, tokens `id`/`Token-Owner`/`Id` headers, `@RequestParam("id")` on collection GETs, universal `dataBaseName`/`collectionName` params + raw-string body, zero `@ResponseStatus`, `Parse.toSha256` lowercase-hex (Parse.java:285-298).
- **components/README.md**: 16 commands, `InfraPlanePerformanceModule implements LxModuleSecInt` (:34), `SecurityController` 8 public methods, 6 `@RestController`s (incl. `Base_Controller`), workload ids `saved-<key>-reload`/`-purge`.
- **arguments/README.md + per-var pages**: all-or-nothing/non-fatal-fallback semantics match `InfraPlanePerformanceModuleBuilder.java:40-58` + `L2DataLoadController.java:54-63`; `ADDITIONAL_VAULT_SECRET_*` gating (VAULT_USE && MONGO_DB_AUTH, SECURITY error, coordinates removed post-fetch — AdditionalSecrets_Loader.java:76-106); env loader skips when Vault enabled and never overwrites existing secrets (MongoDBSecrets_EnvLoader.java:36-58,91).
- **platform-support.md**: CI jobs `verify`/`docs`/`vulnerability-scan` confirmed in `.github/workflows/ci.yml:18,77,104`.
- **expl/**: minimal-mongo (USE=true + 8 dependents + AUTH=false + AUTO_START=true), file-logging (AUTO_START=false Phase-1-only), vault-secrets (AUTO_START=true "REQUIRED" comment), execution-module exactly 15 `EXECUTION_MODULE_*` vars, vault expectations (VAULT_PROTOCOL https-default/http+https-only, PORT 8200, HOST required when USE — VaultModuleBuilder.java:26-28,37-40,62; `/v1/`+path, `X-Vault-Token`, `/data/data` pointer — VaultServerAdapterModule.java:94,135,142; `getPreferredHttpClient` custom→default→trust-all order — ModuleManager.java:570-580); `.http` collection matches controller signatures; canonical layout listing matches actual files.
- **docker/**: compose matches README description (temurin:21-jre, tty/stdin_open, UID:GID, 9 env_file entries all `required:false`, app+logs volumes, entrypoint); `.env.example` vars are compose-substitution-only; `docker/java-21/core-env/` pointer target verified to exist in core repo.

### Remaining-gap hunt

- `646502d`: zero hits outside `plan/`. `GPLv2`: only the intentional CHANGELOG relicensing note. `127`/`122` variable counts: none. `fetch-all`: only removal references; zero in `src/`. `additional_modules`/`Configurations` class names: only CHANGELOG historical notes. `in flight`/`planned`/`pending` markers: only known-issues.md:81 "Release publication is not yet complete" (true — pub-02 commits are local-only per STATUS).
- **Env-var fabrication check**: extracted all env names from `expl/`+`docker/` examples (144 unique incl. commented), diffed against all quoted var names in core `builders/env/modules/*.java` (135) — every app var resolves to a core builder or an infra-plane loader; remainder are compose-substitution vars (`APP_*`, `CONTAINER_*`, `UID`, `GID`, `JAR_NAME`, `JAVA_OPTS`), Spring's `SERVER_PORT`, or comment prose (`WERE_LOADED`). No fabricated vars. Absent families (`ROOT_PROTECTION_*`, network `SSL_*`/`KEY_STORE_*`/`TRUST_STORE_*`, per-client `*_HTTP_CLIENT_*`/`HTTP_REQUESTS_*` tuning) are explicitly delegated to core's `docker/java-21/core-env/` examples by `docker/README.md:57-61` — verified those files exist.
- **`bash tools/docs/check-docs.sh` → EXIT 0** (reviewer-run: markdownlint 0 issues/93 files, links OK, mermaid 16 blocks OK, freshness 0 warnings).

## Findings

### Blocking

1. **Misquoted code marker in two root meta files (docs-12b scope).** `README.md:101` and `SECURITY.md:66` quote the `Universal_Controller` marker as `"TEMPORARILY NO SECURE LAYERS"`, but the actual code comment is `// TEMPORALLY NO SECURE LAYERS` (`infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java:23`). Every other doc in the repo quotes it correctly (`docs/2.0.0/known-issues.md:46`, `docs/2.0.0/usage/rest-api.md:58`, `docs/operations/known-issues.md:73`, `docs/service/security-model.md:156`, `docs/api/interfaces/endpoints.md:208`, `docs/api/components/universal-repository.md:69`, `docs/architecture/request-flow.md:91`). For a step whose mandate is docs-describe-what-code-IS, a misquoted verbatim marker in a security note is a correctness defect. Fix: change `TEMPORARILY` → `TEMPORALLY` in both files.

### Non-blocking observations

- `expl/docker/java-21-template-expectations.md` item 5 enumerates 8 env-file families and omits `perf.env` (performance tuning) which the landed template ships; the file hedges ("verify the actual compose file and env groups against this list"), so not blocking.
- `README.md:77` lists `SERVICES_*`, `CONFIGS_*`, `TOKENS_*` as "service-specific settings"; these are collection-name variables already covered by the `MONGO_DB_*`/collection family — loose but harmless wording.

## Required after fixes

One more review pass on the two-line correction (trivial re-check; full re-audit not needed).
