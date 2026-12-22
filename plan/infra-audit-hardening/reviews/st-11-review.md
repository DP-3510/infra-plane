# st-11 review — `char[]` secret hygiene (C6/F12)

- Step: st-11 — char[] secret hygiene (C6)
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

Diffs (working tree, `git diff`):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/remote/AdditionalSecrets_Loader.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/env/AdditionalVaultSecrets_EnvLoader.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/MongoDBSetter.java` (credential-wipe hunk only; the namespace-cache hunk belongs to another step)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/loaders/remote/AdditionalSecrets_LoaderTest.java`
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/loaders/env/AdditionalVaultSecrets_EnvLoaderTest.java`
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/setters/MongoDBSetterTest.java` (wipe test + `CredentialSpySecretStore`)

Plan inputs: `sections/step-decomposition.md` `### Step st-11`,
`sections/remediation-design.md` §C6, `research/concurrency-audit.md` F12,
STATUS.md implementer note. `MongoDBSecrets_EnvLoader.java`'s diff is a
st-04 state-snapshot change, not st-11 — out of scope.

Core contract verified read-only in `sdks/core`
(`core/src/main/java/io/github/dp3510/core/secrets/SecretManagerModule.java`):

- `put` stores `Arrays.copyOf(secret, secret.length)` (:103) — defensive copy,
  so wiping the caller array after `put` never corrupts the store.
- `use` hands `action.execute` a private `Arrays.copyOf` and zeroes it in
  `finally` after execute (:259-287) — callback arrays are caller-owned.
- `get` returns a defensive copy (:145-172).
- `EnvironmentModule.parseCharArray` → `Parse.toCharArray` returns a fresh
  `varValue.toCharArray()` (`core/.../tools/Parse.java:50`) — caller-owned.

Commands run by reviewer:

- `grep -n "new String"` on the three main files → only the two documented
  driver-forced conversions remain (`MongoDBSetter.java:137-138`); zero in
  both loaders. Acceptance grep satisfied.
- `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=...` → **fails at
  testCompile on UNRELATED files** (`execution/Fake*Repository.java` missing
  `fetchByIds` from repository interfaces added by another step). Not caused
  by st-11; see finding N3.
- Worked around with targeted `javac` of the 3 test classes (+
  `RepositoryTestFakes`) against `target/classes` + dependency classpath —
  clean compile — then JUnit Platform launcher 6.1.3:
  **37/37 tests PASS** (15 loader tests + 22 `MongoDBSetterTest`), matching
  the implementer's claim. Reviewer-produced evidence.

## Findings

No blocking findings. Detailed trace:

1. `AdditionalSecrets_Loader.putSecrets` — all three `char[]` intermediates
   are wiped in `finally` after `secretManager.put` (defensive-copy store,
   verified). Covers: missing-secret partial arrays (null-checked fills),
   exception mid-`put` (catch + finally), and `this.dataNode = null` drops
   the loader's reference to the parsed Vault payload that still holds the
   immutable `JsonNode.asString()` secret Strings. The transient
   `secretValue` String in `requireSecretChars` is a documented
   library-boundary exception (Jackson `asString()` is immutable); the
   char[] is the only owned copy and it is wiped. Log messages carry key
   names only — no secret material.
2. `AdditionalVaultSecrets_EnvLoader.tryToLoad` — both `parseCharArray`
   results are caller-owned fresh arrays; wiped in `finally`, including the
   partial-failure path where only one parse succeeded (previously the
   successful sibling's array leaked). Correct.
3. `MongoDBSetter.buildMongoCredential` — the two `new String(...)` calls are
   genuinely driver-forced (`MongoCredential.createCredential(String
   userName, String source, char[] password)`); the in-code comment
   documents this and states the driver clones the `char[]` password
   (implementer reports javap verification against mongodb-driver-core
   5.13.0; consistent with driver behavior). The wipe of all three callback
   arrays sits in the innermost `SecretAction` `finally` — AFTER
   `createCredential` (last use) and BEFORE the arrays go out of scope;
   `use`'s own `finally` re-zeroes harmlessly. If `createCredential` throws,
   the wipe still runs; if an outer `use` callback throws, `use`'s finally
   still zeroes its copy. No escape path found. The Strings persisting inside
   the `MongoCredential` for the client lifetime are the documented,
   unavoidable residual.
4. Test fidelity — spies genuinely prove the wipe: `RecordingSecretStore`
   records the exact `char[]` references handed to `put` (which stores a
   copy and does not zero the input — verified in core), so all-NUL post-run
   can only come from the loader's `finally`. `CredentialSpySecretStore`
   deliberately does NOT zero arrays passed to `execute`, so all-NUL proves
   the production wipe, not the spy's. The Proxy-based
   `trackingParseCharArray` proves the partial-failure sibling wipe where
   `put` is never reached. `dataNode == null` is asserted via reflection.
   Stored secrets are re-fetched and asserted intact in every wipe test.
   Assertions are honest; no tautologies found.

## Non-blocking observations

- N1. **`MongoDBSecrets_EnvLoader` residual gap — disposition: schedule a
  follow-up step.** `loaders/env/MongoDBSecrets_EnvLoader.java:34-55` parses
  `MONGO_DB_AUTH_DATA_BASE`/`MONGO_DB_AUTH_USER`/`MONGO_DB_AUTH_PWD` via
  `environment.parseCharArray` and hands the arrays straight to
  `secretManager.put` with NO wipe — the exact pattern st-11 eliminated in
  `AdditionalVaultSecrets_EnvLoader`, and it carries the most sensitive
  secrets in the app (the real MongoDB credentials). It was not in st-11's
  declared touches, so this is not a defect of this step, but the C6/F12
  hygiene goal is not fully closed until it is fixed. Recommend the
  orchestrator add a small follow-up step (wipe the three per-secret
  `parseCharArray` results in `tryToLoad`, mirroring the
  `AdditionalVaultSecrets_EnvLoader` finally pattern, plus a put-spy test).
  The same un-wiped pattern also exists in core
  (`core/.../loaders/env/secrets/VaultSecretsEnvLoaderModule.java:35-42`,
  `NetworkSecretsEnvLoaderModule.java:48-62`) — outside this repo; flag for
  a core-side hygiene pass.
- N2. `secretManager.put` return values are unchecked in both loaders
  (pre-existing semantics; failures surface via `exist()`/`validate()`).
  Non-blocking; a rejected `put` still leaves wiped intermediates.
- N3. Full `mvn test`/`clean verify` is currently red at testCompile due to
  `execution/Fake{Configs,ServiceReports,Services,Tokens}Repository.java`
  not implementing `fetchByIds` added to the `*_RepositoryInt` interfaces by
  another in-flight step. This is cross-step tree state, not st-11 code;
  the owning step must land its fake updates before the wave-gate. st-11's
  own classes compile and pass (evidence above).
- N4. `MongoDBSetter.java` mixes st-11's credential hunk with another
  step's namespace-cache hunk in the same file — reviewed only the
  credential hunk per assignment; no overlap conflict observed.
- N5. Style conforms: `// java`/`// mvn`/`// core`/`// own` import grouping
  preserved, `Arrays.fill(x, '\0')` idiom matches core, comments document
  the security rationale per DP-3510 conventions.

## Verification evidence produced by this reviewer

- Targeted `javac` + JUnit launcher run: 37/37 tests PASS across the three
  test classes (independent reproduction of the implementer's focused-test
  claim).
- Core `SecretManagerModule`/`Parse` source inspection confirming the
  defensive-copy/wipe contract the implementation relies on.
- Acceptance greps re-run by reviewer: clean.

## Another review pass required?

No — unless the N1 follow-up step lands changes to these files, in which
case that step gets its own review.
