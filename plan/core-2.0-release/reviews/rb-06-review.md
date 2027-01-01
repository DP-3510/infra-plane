# Review — rb-06 (core-2.0-release)

- Step: rb-06 — Migrate loaders and MongoDBSetter to core 2.0 secrets/config/network APIs
- Stage: implementation (Wave 2)
- Review round: r1
- Date: 2026-12-15
- Verdict: **APPROVED**

## Evidence inspected

- Five target files (uncommitted working tree, `git diff` vs HEAD):
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/loaders/env/MongoDBConfigurations_EnvLoader.java`
  - `.../loaders/env/MongoDBSecrets_EnvLoader.java`
  - `.../loaders/env/AdditionalVautlSecrets_EnvLoader.java`
  - `.../loaders/remote/AdditionalSecrets_Loader.java`
  - `.../setters/MongoDBSetter.java`
- Core 2.0 API sources at `/tmp/core-2.0-build` @ `035aeac` (detached `main` tip, the rb-01 install source):
  - `core/interfaces/LxSecretStoreInt.java`, `core/tools/adapters/VaultServerAdapterModule.java`, `core/core/ModuleManager.java`, `core/modules/{VaultModule,NetworkModule,ClientsModule}.java`, `core/interfaces/LxEnvironmentInt.java`
- `git status --porcelain`, `git diff --check` (clean), implementer evidence log in STATUS.md.

## Verification results (all produced by this reviewer)

1. **Acceptance grep — PASS.** `grep -rn "core\.configs\|core\.secrets\.SecretManager\|core\.main\.ModuleManager\|tools\.adapters\.VaultServerAdapter\b"` over `additional_modules/loaders/**` + `setters/MongoDBSetter.java` → exit 1 (no matches). `VaultServerAdapterModule` correctly does NOT match the `VaultServerAdapter\b` ban (word boundary; the banned non-Module adapter is gone).
2. **fetchSecrets signature — PASS.** `AdditionalSecrets_Loader.java:107-110` constructs `new VaultServerAdapterModule()` and calls `fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN")`. Verified against `VaultServerAdapterModule.java:25-30` (`@Override` of `LxRemoteSecretsSourceInt`): `ProcessingResult<JsonNode> fetchSecrets(HttpClient, LxSecretStoreInt, String, String)` — exact match, instance call as required.
3. **LxSecretStoreInt usage — PASS.** Interface verified: `put(String,char[])→ProcessingResult<Boolean>`, `get(String)→ProcessingResult<char[]>`, `exist(String)→boolean`, `remove(String)→ProcessingResult<Boolean>`, `use(String,SecretAction)→void`, nested `SecretAction.execute(char[])`. All call sites conform: `parseCharArray` results (`ProcessingResult<char[]>`) feed `put` directly; `MongoDBSetter.buildMongoCredential` uses anonymous `LxSecretStoreInt.SecretAction` correctly; `trustStorePwd`/`keyStorePwd` reads unwrap `ProcessingResult<char[]>` with null+success guard (`MongoDBSetter.java:106-107,122-123`) before `KeyStore.load`/`kmf.init`, and the `Arrays.fill(...,'\0')` zeroing in `finally` blocks is preserved.
4. **Compile — PASS.** `mvn -B -ntp -f infra-plane/pom.xml compile` → BUILD FAILURE as expected (intentionally red until rb-07/rb-09). 48 javac error lines across 8 files, ALL confined to rb-07 (`services/Base_Service.java`, `tools/QuickEntitiesAccess.java`, `repositories/implementations/{Configs,ServiceReports,Services,Tokens}_RepositoryImpl.java` — stale `core.main.ModuleManager` imports/usages) and rb-09 (`configs/InfraPlanePerformanceConfigurations.java`, `.../builders/env/InfraPlanePerformanceConfigurationsBuilder.java` — `core.main.ModuleManager`/`core.tools.Environment`). ZERO errors in any of the five rb-06 files.
5. **Secret handling — PASS.** Secrets stay `char[]` end-to-end: env loads via `environment.parseCharArray` → `put(char[])`; Vault path converts response strings via `toCharArray()` before `put`; Mongo credential uses `char[]` password directly into `MongoCredential.createCredential` (username as `String` is inherent to the Mongo driver API and pre-existing). No secret values are logged or concatenated into log messages. `requireText` reads Vault response fields as `String` (non-secret JSON traversal), consistent with prior behavior.
6. **Accessor/module field names — PASS.** Verified against core 2.0 sources: `ModuleManager.getEnvironment()→LxEnvironmentInt` (:89), `getSecretManager()→LxSecretStoreInt` (:333), `getVaultModule()→VaultModule` (:160), `getClientsModule()→ClientsModule` (:164), `getNetworkModule()→NetworkModule` (:157), `getCustomHttpClient()/getDefaultHttpClient()/getTrustEveryOneHttpClient()` (:397-417). `VaultModule.VAULT_USE` (:9), `NetworkModule.SSL_ENABLED/mTLS_ENABLED/KEY_STORE_TYPE/KEY_STORE_PATH/TRUST_STORE_TYPE/TRUST_STORE_PATH/SSL_CONTEXT_NAME` (:9-39) all exist with unchanged names. `LxEnvironmentInt.parseString/parseCharArray/parsePort/parseBoolean` signatures match all call sites.
7. **Diff scope — PASS.** Each of the five files' diff contains only the prescribed migration changes plus two necessary compile fixes: `JsonNode.asText()`→`asString()` in `AdditionalSecrets_Loader.requireText` (Jackson 3 `tools.jackson` API rename — required for compilation). No unrelated edits; `AdditionalVautlSecrets_EnvLoader` filename/class typo correctly preserved for rb-09a scope; `MongoDBConfgurations`/`clearDependentConfigurations` own-identifier names untouched per plan.
8. **`git diff --check`** → clean.

## Findings

None blocking.

## Non-blocking observations

- `secretManager.put(...)`/`remove(...)` return values (`ProcessingResult<Boolean>`) are invoked as statements without checking `.getSuccess()` in `MongoDBSecrets_EnvLoader`, `AdditionalVautlSecrets_EnvLoader`, `AdditionalSecrets_Loader`. This preserves the pre-migration behavior (old `SecretManager.put` returns were likewise ignored) and matches the implementer's logged deviation; a stricter checked-result rewrite can be considered at the rb-07 sweep or later, not required here.
- Import ordering inside the `// core` block of `MongoDBSecrets_EnvLoader`/`AdditionalVautlSecrets_EnvLoader` is not strictly alphabetical (`core.core.ModuleManager` after `core.tools.debugging.*`), but this mirrors the pre-existing file ordering convention; cosmetic only.
- `MongoDBConfigurations_EnvLoader` does not reference `LxSecretStoreInt`/`VaultModule` at all — its diff is just the `Environment`/`ModuleManager` package move, matching the rb-06 table row.

## Follow-up

No re-review required for rb-06. Remaining compile errors are owned by rb-07 (services/repositories/tools) and rb-09a/b (InfraPlanePerformanceConfigurations{,Builder}); rb-07's green gate will verify them.
