# Review — mongo-setter-hardening (runtime-resilience)

- Step: `mongo-setter-hardening` (implementation, wave 1)
- Review round: 1 — date: 2026-12-19
- Verdict: **APPROVED**
- File under review (only file this step touches):
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/MongoDBSetter.java`
  (271 lines; rewritten vs HEAD, diff inspected in full)

## Evidence inspected

- Actual `git diff` of `MongoDBSetter.java` vs HEAD — full diff read, not just
  the implementer report.
- `plan/runtime-resilience/PLAN.md` §11 step entry (acceptance bullets).
- `plan/runtime-resilience/sections/design-decisions.md` §2 (authoritative
  spec) and §8 (consumer contract for the factory).
- `plan/runtime-resilience/research/gap-sweep.md` mongo findings (lines 18,
  30-34, 63, 70-74).
- Core API verification: `javap` on
  `~/.m2/repository/io/github/dp-3510/core/1.5.1-beta-01-SNAPSHOT/core-1.5.1-beta-01-SNAPSHOT.jar`
  confirms `ProcessingResult.successWithoutOutput(LogStatus, String, T)`
  exists and `LogStatus.WARNING`/`SECURITY`/`EXCEPTION` are valid enum
  constants.
- Compile (reviewer-produced, not reused):
  `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile`
  → **exit 0**. `MongoDBSetter*.class` present under
  `infra-plane/target/classes/.../setters/`.
- Consumer grep: only `MongoCollectionFactory` is injected elsewhere (4
  repositories + Universal_RepositoryImpl, all via constructor). No code
  injects `MongoClient` directly, so the null `mongoClient()` bean has no
  other consumer that could fail.

## Acceptance verification (all pass)

1. **`mongoClient()` never throws, returns null on every degradation**
   (lines 36-99):
   - `!WERE_LOADED || !MONGO_DB_USE` → ERROR + null (line 41-44). Covers the
     `MONGO_DB_USE=false`/`WERE_LOADED=true` null-statics trap from
     `MongoDBModule_EnvLoader.validate()` early-return.
   - null host or port → ERROR + null (46-49) — prevents
     `new ServerAddress(null, null)` context-launch blowup.
   - SSL enabled + `buildMongoSSLContext()` null → ERROR + null (55-60).
   - `MONGO_DB_AUTH=true` + `secretManager == null` or any of the 3 secrets
     missing → **`LogStatus.SECURITY`** error + null (78-83). No unauthenticated
     fallback — fixes the silent-wrong-auth gap (design §2).
   - `buildMongoCredential` null → ERROR + null (85-89).
   - Whole body wrapped in try/catch → EXCEPTION + null (95-98).
   - Each degradation logs loudly; no silent path remains.

2. **SSL context built eagerly before settings; password-missing guard**:
   `buildMongoSSLContext` now checks `trustStorePwdResult`/`keyStorePwdResult`
   for null/!success/null-data BEFORE `KeyStore.load` and returns null with an
   ERROR log (143-146, 163-166) — replaces the old `load(fis, null)` silent
   path. `Arrays.fill(..., '\0')` wipes preserved in both `finally` blocks
   (150-153, 174-177), executed after `kmf.init`/`load` consume the arrays.

3. **`mongoCollectionFactory(ObjectProvider<MongoClient>)`** (191-202):
   `getIfAvailable()` is null-safe; catch returns `new MongoCollectionFactory(null)`
   so the factory bean itself always exists. Spring semantics verified:
   a `@Bean` method returning null registers a `NullBean`; Spring's dependency
   resolution treats `NullBean` as null, so `ObjectProvider.getIfAvailable()`
   returns `null` rather than failing — the context survives a degraded
   mongo. This is the documented Spring behavior the design §2 prescribed.

4. **`MongoCollectionFactory` probes/guards** (204-270):
   - `isClientAvailable()` → `client != null` (212-214).
   - `checkConnection()` → null-client ERROR result; otherwise probes
     `listDatabaseNames().into(...)` inside try/catch → success Boolean or
     EXCEPTION error (216-227). Matches design §2/§8 signature
     `ProcessingResult<Boolean>`.
   - `collectionExistenceCheck` → null client or null names → `false`;
     exception → EXCEPTION log + `false` (229-246). `false`-on-null-client is
     per design; `$ mongo-status` (status-commands step) is responsible for
     gating display on `isClientAvailable()` so client-down never reads as
     collection-missing.
   - `getCollection` → null client → ERROR "Mongo client is not available.";
     null names → ERROR; missing collection → **WARNING** (was INFO);
     success → `successWithoutOutput` (no per-request INFO noise). All
     wrapped in try/catch → EXCEPTION.

5. **Style / ProcessingResult discipline**: all operational methods return
   `ProcessingResult<T>`; validators n/a here; messages are English
   sentences; imports follow the `// java // mvn // core // own` section
   order; parameters one-per-line with `) {` on its own line; 4-space
   indent, LF; `else`/`catch` placement consistent with surrounding file
   (see non-blocking note on line 185). Compile under `-Werror`-equivalent
   Maven build passes.

6. **No regression on the normal path**: when all config is present and
   `MONGO_DB_AUTH`/SSL resolve, the produced `MongoClientSettings` are
   identical — same host/port `ServerAddress`, same `enabled(sslEnabled)` +
   `context(...)` application, same credential attachment, same
   `MongoClients.create(builder.build())`. The only ordering change is the
   SSL context is built before the settings builder instead of inside the
   `applyToSslSettings` lambda — no effect on the resulting client. Diff of
   `buildMongoCredential`'s nested `secretManager.use` chain is unchanged
   except the added try/catch → null-on-exception.

## Findings

Blocking: **none**.

Non-blocking observations (do not hold the step):

- `MongoDBSetter.java:185` uses `} catch (Exception e) {` on one line while
  the style guide prefers `catch` on a new line — this is **pre-existing**
  (identical in HEAD) and was not introduced by this step; also present in
  the unchanged `buildMongoCredential` style elsewhere. Noted for the docs/
  style pass only.
- `getCollection` emits WARNING "doesn't exist" even when
  `collectionExistenceCheck` failed via exception (which already logged
  EXCEPTION) — double-logging is pre-existing semantics, unchanged.
- `MongoCredential.createCredential(new String(user), new String(db), pwd)`
  materializes String copies of user/db — forced by the driver API
  (credentials require String principals); pre-existing, unchanged; password
  stays `char[]`. The `secretManager.use` wipe contract is core-side and
  unchanged.
- Pre-existing message typos kept verbatim ("Can`t", "was build
  successfully", "data base") — consistent with the keep-existing-
  identifiers convention; language-rule cleanup is a docs/cosmetic decision,
  not this step's scope.

## Re-review requirement

None — approved as-is; no fixes requested.
