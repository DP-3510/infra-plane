# Review — rb-16b (semantic audit + green gate)

- Step: rb-16b, stage N1, review round 1, 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected (produced independently by this reviewer)

1. **Zero src changes** — `find infra-plane/src -newer plan/core-2.0-release/reviews/rb-16a-review.md -type f` → 0 files. No `infra-plane/src/**` file was modified after the rb-16a review landed; the large `git status` delta is cumulative uncommitted work from earlier steps, unchanged since rb-16a. Implementer's "zero changes, audit-only" claim holds.

2. **Terminal posture** — `Main.java`: `CoreBootstrapModule.builder()...startTerminal(false).build().start()` → `ModuleManager.initTerminal()` → `terminal.start()`. Core `ModuleManager.java:966-968`: `initTerminal()` delegates to `initTerminal(true)` — daemon by default, with the comment "the interactive input loop must not pin JVM exit on its own; hosts that need the terminal to keep the JVM alive call initTerminal(false) explicitly". `infra-plane/pom.xml:84` has `spring-boot-starter-web` → embedded Tomcat non-daemon threads own JVM lifetime after `app.run()` returns. `ShutdownControllerModule.java` contains no Terminal references — the shutdown sequence does not stop the terminal, so a non-daemon terminal thread blocked on stdin would pin JVM exit. Keeping the daemon default is correct; `initTerminal(false)` is NOT needed. Reasoning verified.

3. **SecretManager defensive-copy audit** — core `SecretManagerModule.java`:
   - `put` (lines ~53-95): rejects null/empty key, stores `Arrays.copyOf` — all infra-plane `put` keys are non-empty string literals (`MONGO_DB_AUTH_*`, `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `ADDITIONAL_VAULT_*`), so empty-key rejection is unreachable.
   - `get` (~lines 122-148): returns `Arrays.copyOf` under `SECRET_LOCK` — defensive copy confirmed.
   - `use` (~lines 240-267): copies under `SECRET_LOCK`, releases the lock, then `action.execute(secretCopy)` and `Arrays.fill(secretCopy,'\0')` — action runs OUTSIDE the lock, so the nested `use()` calls in `MongoDBSetter.buildMongoCredential` (MongoDBSetter.java:76-94) are deadlock-safe.
   - `MongoDBSetter.buildMongoSSLContext` (lines ~104-135): `get()` copies are only read by `KeyStore.load` then `Arrays.fill`-wiped — wiping a private copy, correct.
   - `MongoCredential.createCredential` clone claim independently verified: `javap -c` on `mongodb-driver-core-5.13.0.jar` shows the package-private ctor invokes `[C.clone` (bytecode offset 264) and `getPassword()` also clones — core's post-`use()` zeroing cannot corrupt the credential.

4. **LogStatus.CORE** — enum member exists at `ProcessingResult.java:75` ("CORE"). Core usage is confined to L0 lifecycle paths: `CoreStarterModule.java:146,166,282-283`, `CoreBootstrapModule.java:43`, `ShutdownControllerModule.java:212`, `ModuleManager.java:341`, `RegistryManagerModule.java:202`, `RuntimeDegradedModeModule.java:74` (+ tests). Non-adoption for L2 `MESSAGE` banners is consistent with core's own scoping; feat-04 owns the wider evaluation. Decision verified.

5. **LxBuildableInt conformance** — `InfraPlanePerformanceModuleBuilder implements LxBuildableInt<InfraPlanePerformanceModule>`; `public ProcessingResult<InfraPlanePerformanceModule> build()` at line 70 matches `interfaces/modules/LxBuildableInt.java` contract (`ProcessingResult<T> build()`).

6. **Green gate (own evidence)** — `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, Total time 10.719s, `Tests run: 53, Failures: 0, Errors: 0, Skipped: 0`; jacoco analyzed 71 classes; spring-boot repackage produced `infra-plane-2.0.0-beta-01-SNAPSHOT.jar`.

## Findings

None blocking. All five implementer claims independently verified against core@646502d source and actual bytecode.

## Non-blocking observations

- Source `char[]` arrays returned by `environment.parseCharArray` and passed to `secretManager.put` are never wiped by the caller after `put` (pre-existing hygiene characteristic carried over from core 1.x semantics — `put` itself stores a copy; flagged by implementer as optional hardening, correctly not fixed under "fix only real breaks"). No action required for this step.

## Re-review required?

No.
