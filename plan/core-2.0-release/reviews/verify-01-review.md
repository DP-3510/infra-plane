# Review — verify-01 (round 1)

- Step: verify-01 — tests — "Add unit tests for env loaders and AuthHashSupport"
- Review round: 1
- Date: 2026-12-16
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected (produced by this reviewer)

1. `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` — run independently from repo root.
   Result: **BUILD SUCCESS**, `Tests run: 53, Failures: 0, Errors: 0, Skipped: 0`, jacoco report
   generated, jar repackaged. Per-class surefire lines confirm the 4 new classes:
   `MongoDBModule_EnvLoaderTest` 7, `MongoDBSecrets_EnvLoaderTest` 6,
   `AdditionalVaultSecrets_EnvLoaderTest` 5, `AuthHashSupportTest` 9 (= 27 new; 26 prior + 27 = 53).
2. Read all 4 new test files in full and the 4 production sources they cover:
   `loaders/env/MongoDBModule_EnvLoader.java`, `loaders/env/MongoDBSecrets_EnvLoader.java`,
   `loaders/env/AdditionalVaultSecrets_EnvLoader.java`, `tools/AuthHashSupport.java`.
3. Verified core APIs against `/tmp/core-2.0-build` (core @035aeac sources):
   `EnvironmentModule.of(Map<String,String>)` exists (`tools/EnvironmentModule.java:43`);
   `SecretManagerModule implements LxSecretStoreInt` (`secrets/SecretManagerModule.java:13`);
   `VaultModule()` and `VaultModule(boolean,String,String,int)` ctors exist
   (`modules/VaultModule.java:18,33`); `ModuleManager.addModule(Class,T)`/`removeModule(Class)`/
   `getSecretManager()`/`getVaultModule()` exist (`core/ModuleManager.java:255,267,333,160`).
4. `git diff --check` + `git diff --cached --check` → clean. `git status --porcelain` attribution:
   verify-01 adds exactly 4 untracked test files (the whole `loaders/` test dir is new, containing
   only the 3 env-loader tests, plus `tools/AuthHashSupportTest.java`). The modified
   `tools/saved_entities/SavedEntitiesBoundsTest.java` diff is rb-09b's typed-module migration
   (`core.main.ModuleManager`→`core.core.ModuleManager`, `InfraPlanePerformanceConfigurations`→
   `InfraPlanePerformanceModule`, `addAdditionalModule`→typed `addModule`) — correctly attributed
   to rb-09b, not this step.
5. `grep mockito/junit infra-plane/pom.xml` → only `org.junit.jupiter:junit-jupiter`; no mockito.

## Findings

### Blocking

None.

### Acceptance criteria check

- `mvn clean verify` green with new tests counted in surefire output — PASS (own run, 53 tests).
- `git diff --check` clean — PASS.
- New tests ONLY, in `infra-plane/src/test/java/**` — PASS (4 new files, no production changes in
  this step's footprint; other uncommitted changes belong to earlier approved steps).

### Assertion quality (independent read)

- `MongoDBModule_EnvLoaderTest` — meaningful, not tautological: asserts `WERE_LOADED` flag,
  `MONGO_DB_USE=false` skip path clears all 8 dependent statics (stale-value pre-seeding proves the
  clear), full-load asserts every populated field incl. port `27018` and `MONGO_DB_AUTH=true`,
  all-or-nothing missing-var failure, invalid port `70000` and non-numeric port failures,
  missing/invalid `MONGO_DB_USE`. Matches production semantics in `tryToLoad`/`validate`/`processing`
  exactly.
- `MongoDBSecrets_EnvLoaderTest` — covers all four production gates in correct order:
  `WERE_LOADED=false` → error; vault enabled (`VAULT_USE=true`) → skip success; auth disabled →
  skip success; full env load asserts `exist()` + fetched `char[]` values for all 3 secrets;
  missing-var failure; existing-secrets-not-overwritten (proves the `!secretManager.exist(...)`
  guards). Assertions check real secret-store state, not just return codes.
- `AdditionalVaultSecrets_EnvLoaderTest` — covers vault-module-absent, vault-disabled
  (`new VaultModule()` no-arg → `VAULT_USE=false`), mongo-auth-disabled skips, env load with value
  assertions, missing-var failure. Matches `processing()` gate order (vault first, then auth).
- `AuthHashSupportTest` — known SHA-256 vector `"abc"`→`ba7816bf…015ad` (correct NIST vector),
  determinism, distinctness, null/empty rejection for both public methods, and
  `hashHeaderValue`↔`hashAuthClearKey` equivalence. Meaningful.

### Isolation

- `EnvironmentModule.of(Map)` injection via the `LxEnvironmentInt` ctor param is used everywhere —
  hermetic, no `ModuleManager.getEnvironment()` fallback to system env.
- `MongoDBModule` static fields (incl. `WERE_LOADED`) reset in both `@BeforeEach` and `@AfterEach`
  in all 3 loader tests — no cross-test pollution within or across classes.
- Secret tests swap `LxSecretStoreInt` via `removeModule`+`addModule(LxSecretStoreInt.class,
  new SecretManagerModule())` and remove `VaultModule` in BOTH setUp and tearDown — verified these
  are the real core typed-registry APIs; fresh `SecretManagerModule` per test means no secret
  leakage between tests. Single-JVM `mvn verify` run green confirms no cross-class interference
  with `SavedEntitiesBoundsTest`/`InfraPlanePerformanceModuleTest`.
- No mockito (absent from pom) — real `SecretManagerModule`/`VaultModule` used, consistent with
  ecosystem style.

### Style

JUnit 5 (`org.junit.jupiter.api`), DP-3510 import-section comments (`// java // mvn // core // own`),
one-per-line params where wrapped, `ProcessingResult` assertions via `getSuccess()`/`getData()`,
English messages — conforms. Test helpers keep assertion-inside-helper pattern already used by
existing tests; acceptable.

## Non-blocking observations

- `tearDown` in the two secrets test classes re-registers a fresh `SecretManagerModule` rather
  than restoring a prior instance; harmless because no other test class depends on pre-existing
  secret state, and setUp already guarantees a clean store.
- `MongoDBModule_EnvLoaderTest` does not touch `VaultModule` — correct, that loader never reads it.
- `AdditionalVaultSecrets_EnvLoaderTest` correctly does not test a `WERE_LOADED` gate — the
  production loader has none.

## Re-review required?

No. Step is approved as implemented.
