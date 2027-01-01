# st-04 review — MongoDBModule config holder migration (C2 phase 2)

- Step: st-04 — "Migrate all `MongoDBModule.*` readers + remove fields (C2 phase 2)"
- Stage: implementation, review round 1
- Date: 2026-12-22
- Reviewer verdict: **APPROVED**

## Evidence inspected

Commands/artifacts produced by this reviewer (not reused from implementer):

1. `git status` / `git diff` on `modules/MongoDBModule.java` — confirmed the 10 public static fields (`MONGO_DB_USE`, `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH`, `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_COLLECTION_NAME`, `CONFIGS_COLLECTION_NAME`, `SERVICES_REPORTS_COLLECTION_NAME`, `TOKENS_COLLECTION_NAME`, `WERE_LOADED`) are gone; replaced by `private static volatile MongoDBModuleState STATE = MongoDBModuleState.empty()` plus `state()`/`config()`/`wereLoaded()`/`publish()`.
2. Acceptance grep run by reviewer: `grep -rn "MongoDBModule\.[A-Z]" infra-plane/src/main infra-plane/src/test --include=*.java | grep -v "MongoDBModule.java|MongoDBModuleState|MongoDBConfig"` → **empty** (exit 1, no matches). A second grep for every legacy field name qualified by `MongoDBModule.` across `infra-plane/src` → **no matches**.
3. Full read of `loaders/env/MongoDBModule_EnvLoader.java` (current) vs `git show HEAD:` version — assemble-then-publish verified line-by-line.
4. Full read of `modules/MongoDBConfig.java` and `modules/MongoDBModuleState.java` — immutable (all fields final, no setters), `empty()` non-null contract, defensive null-config in state ctor.
5. Reader audit: grepped every `MongoDBModule.` call site in `src/main` — exactly the 14 audit-listed reader files plus the loader itself; `services/Universal_Service.java` also uses `config()` but that usage belongs to a later step (st-21 family) and is consistent with the holder API.
6. Per-file inspection of all 14 readers (details below).
7. Test-fake inspection: `repositories/RepositoryTestFakes.java:721-758` (`captureMongoDBModuleState`/`restoreMongoDBModuleState`/`publishMongoDBModuleState`) vs `git show HEAD:` version (`captureMongoDBStatics`/`restoreMongoDBStatics`/`MongoStaticsSnapshot`); spot-checked 12 coupled test files for correct publish/restore pairing.
8. External-consumer check: `grep -rln "MongoDBModule\." ~/Projects/Repositories/own --include=*.java` outside `apps/infra-plane` → **no matches**; no external repo consumes the removed statics (D11 safe).
9. **Ran focused tests myself**: `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=<all 12 coupled suites>` — fresh surefire reports (13:58) show **104 tests, 0 failures, 0 errors**: MongoDBModule_EnvLoaderTest 7, MongoDBModuleStateTest 5, MongoDBSetterTest 22, MongoStatusCommandTest 8, SavedEntitiesExecutorEngineTest 11, SavedEntitiesReloadGuardTest 7, AdditionalVaultSecrets_EnvLoaderTest 7, MongoDBSecrets_EnvLoaderTest 6, AdditionalSecrets_LoaderTest 8, LazyCollectionResolutionTest 13, PerformanceConfigResetTest 2, ServicePermissionResolutionTest 5. Wave-gate `mvn clean verify` green is orchestrator-reported.

## Checklist results

1. **Torn-read elimination — PASS.** No remaining reads of legacy statics anywhere in `src/main` or `src/test` (reviewer-run greps, both the acceptance pattern and per-field names). `MongoDBModule.java` itself contains zero public mutable fields.
2. **Publish atomicity — PASS.** `MongoDBModule_EnvLoader.processing()` (`:148-175`) has exactly three publish sites, all single volatile writes of a fully-constructed `MongoDBModuleState`: (a) load failure → `publish(empty())` (`:152`); (b) success/validation-failure → `publish(new MongoDBModuleState(candidate, wereLoaded))` (`:164`); (c) exception → `publish(empty())` (`:172`). `MongoDBModule.publish()` (`MongoDBModule.java:42-46`) is the only mutation point and even null-resets to `empty()`. No path can leave a half-written or stale-torn config: the candidate is built entirely in locals before any publish.
3. **wereLoaded semantics — PASS.** Validation failure publishes `candidate` with `wereLoaded=false` (`:157-164`), mirroring the old "fields written but WERE_LOADED=false" observable state — and strictly better, since flag and config are now atomic (old code wrote ~10 fields then `WERE_LOADED` last, so a concurrent reader could see new config + old flag). `MONGO_DB_USE=false` path publishes candidate(use=false, rest null) with `wereLoaded=true`, identical to old `clearDependentModules()` + early-true `validate()`. Load/exception failures publish `empty()` (wereLoaded=false) — the deliberate fail-closed deviation from old leave-stale behavior, documented in code comments (`:28-35`, `:159-163`) and STATUS; it matches the approved spec ("failure paths publish empty()").
4. **All 14 readers migrated correctly — PASS.** Verified each call site captures the snapshot once per call and never re-reads the module within the same logical operation:
   - 4 services (`Configs/ServiceReports/Services/Tokens_Service`): one `MongoDBModule.config()` per method; the two getters (`getInfrastructureDataBaseName()` + collection name) read the same immutable `MongoDBConfig` — intra-call consistent.
   - 4 repo `collection()` resolvers (`*_RepositoryImpl.java`): one `config()` per call, null-check then `FACTORY.getCollection(db, collection)` from the same snapshot — the (db, collection) pair can no longer tear (the exact F2 consequence).
   - `SavedEntitiesExecutor.java:109`, `MongoDBSetter.java:57`, `MongoStatusCommand.java:44`: one `state()` read; `wereLoaded` + config fields provably from the same publication. Guards preserve old semantics (`!TRUE.equals(use) || !wereLoaded` ≡ old `!TRUE.equals(USE) || !WERE_LOADED`, verified against `git show HEAD:` of both files).
   - `MongoStatusCommand` passes the snapshot `MongoDBConfig` into `resolveCollectionStatus`/`resolveCollectionName` helpers (`:71,117,127-128,142-156`) — no re-reads.
   - 3 secret/vault loaders: `AdditionalVaultSecrets_EnvLoader.java:63` and `AdditionalSecrets_Loader.java:101` read `config().getMongoDbAuth()` once; `MongoDBSecrets_EnvLoader.java:89` reads `state()` once and uses both flag and auth from it.
   - Per-call (not per-method or hoisted) snapshot is sufficient per spec: no migrated method makes two separate `MongoDBModule.*` calls, so no cross-call tear is possible within a reader.
5. **Test fake migration — PASS.** `captureMongoDBModuleState()` returns the immutable published state (strictly higher fidelity than the old 10-separate-field-read snapshot, which itself could tear); `restoreMongoDBModuleState()` republishes it atomically; `publishMongoDBModuleState(10-arg)` builds `new MongoDBModuleState(new MongoDBConfig(...9 fields...), wereLoaded)` — the exact test-side equivalent of the loader's assemble-then-publish, with no partial writes possible. All 12 coupled test files use the helpers or direct `publish(new MongoDBModuleState(...))`/`publish(empty())` correctly, each paired with restore/clear in teardown paths.
6. **BC — PASS.** D11 removal was plan-approved. Repo is app-internal; reviewer grep across `~/Projects/Repositories/own` found zero `MongoDBModule.` references outside `apps/infra-plane`. No interface/signature changes outside the removed fields.
7. **validate(candidate) pre-publish ordering — PASS.** `MongoDBModule_EnvLoader.java:156-164`: `candidate = loadResult.getData()` → `wereLoaded = validate(candidate)` → single `publish(...)`. `validate()` (`:99-146`) inspects only the candidate holder's getters; a rejected candidate never reaches `MongoDBModule` unflagged (it is published only with `wereLoaded=false` to preserve observable semantics).
8. **Tests adequate — PASS.** `MongoDBModuleStateTest` (5 tests, st-03) still valid post-removal; `MongoDBModule_EnvLoaderTest` (7 tests) covers disabled-skip replacing a stale published state atomically, all-or-nothing parse failure, invalid port, non-numeric port — reviewer ran all 12 coupled suites: 104 tests green.

## Findings

No blocking findings.

## Non-blocking observations

1. **Intentional behavior change on load failure (documented, spec-sanctioned):** old code left previously-written static fields visible with `WERE_LOADED=false` on parse/exception failure; new code publishes `empty()` (all-null config). This is the deliberate fail-closed design in the approved spec and is clearly commented in the loader (`:28-35`) and STATUS. Downstream effect: after a failed `$ rb-modules` reload, `collection()` resolvers now report "not loaded" instead of resolving against the stale config — arguably safer, and consistent with the fail-fast intent.
2. `validate()`'s per-field null checks are largely unreachable in practice (a candidate is only constructed when every parse succeeded, and successful parses yield non-null data); they are kept as defensive parity with the old field-based validator. Harmless.
3. `MongoDBModule.config()` performs `STATE.getConfig()` — a single volatile read of `STATE` then a plain getter on the immutable instance; correct. `publish(null)` defensively resets to `empty()` rather than NPEing — acceptable test-seam behavior.
4. `services/Universal_Service.java` reads `MongoDBModule.config()` (`:682,704`) but is outside st-04's 14-file reader list — it belongs to a later step's domain and uses the holder API correctly; noted only for completeness.

## Another review pass required?

No — all acceptance criteria verified with reviewer-produced evidence.
