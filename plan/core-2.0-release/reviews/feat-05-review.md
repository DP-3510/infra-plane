# feat-05 review r1 — JCStress profile + scenarios

- Step: feat-05 (N2), stage IMPLEMENTED → review r1
- Date: 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/pom.xml` diff (jcstress properties, test-scoped `jcstress-core`, opt-in `jcstress` profile, `default-testCompile` `-Xlint:-processing` override).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/jcstress/{JcstressQuietSink,SavedEntitiesCacheStressTest,InfraPlanePerformanceModuleSecurityStressTest}.java` — read in full.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/saved_entities/Saved{Tokens,Services,Configs,ServiceReports}.java` — race claim verified against source.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` — ctor signatures, `resolve()`, security transitions.
- `infra-plane/target/jcstress-results/{index.html,*.html}` — actual JCStress HTML report artifacts (post-`mvn clean` they were regenerated? No — see note; artifacts inspected are the implementer's run output under `target/`).
- `.gitignore` diff — `jcstress-results-*.bin.gz` present; result blob `infra-plane/jcstress-results-2026-12-18-08-57-11.bin.gz` exists and matches the pattern.
- Core precedent: `core/core/pom.xml` jcstress property block and `core/src/test/java/.../jcstress/` suite shape.
- Maven Central: `org.openjdk.jcstress:jcstress-core:0.16` published 2023-02-27 — latest RELEASED version, far older than 7 days; same pin as core.
- Reviewer-run command: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS, Tests run: 109, Failures: 0, Errors: 0** (reproduced independently). No exec-maven-plugin/jcstress execution in the default lifecycle — the profile is not bound outside `-Pjcstress`.
- `git diff HEAD` on `tools/saved_entities/` — only the feat-03 config-class rename (`InfraPlanePerformanceConfigurations` → `InfraPlanePerformanceModule`); maps/snapshots/bound logic untouched → race is pre-existing (introduced by b95f8ec "Bounded saved-entities caches", predates feat-02b).
- `git diff --check` clean.

## Findings

### Blocking

None.

### Verified claims

1. **POM correctness.** `jcstress` profile binds `exec-maven-plugin:3.8.0` `exec` goal to `verify` ONLY when the profile is active; default `clean verify` reproduced byte-identical behavior (109 tests, no jcstress run). `jcstress-core` is `test`-scoped so it never ships. `-Xlint:-processing` is scoped to the `default-testCompile` execution only — main sources keep `-Xlint:all -Werror`. Properties (`jcstress.iters/time/forks`) are `-D`-overridable; smoke flags from the tightened spec (`-Djcstress.iters=1 -Djcstress.time=50`) work.
2. **Scenario validity.** `SavedEntitiesCacheStressTest` actors genuinely exercise the claimed races: writer (`add` ×64 + shared key), reader (`contains`/`get`/`delete`/`update`), wiper (`deleteAll` ×8 interleaved with adds) against the real static `SavedTokens` maps. Per-`@State` `AtomicInteger` key prefixes correctly scope orphan grading to each sample's own keys on the shared static maps; the constructor is side-effect free (the earlier hard-error cause is plausibly explained and the fix is sound). `InfraPlanePerformanceModule(600000L, 8, 1000)` matches the 3-arg ctor; `ModuleManager.addModule(Class, T)` exists in core (`ModuleManager.java:365`); `resolve()` (`InfraPlanePerformanceModule.java:241`) returns the registered module so `SAVED_ENTITIES_MAX_SIZE=8` is what `enforceSizeBound` sees.
3. **Race claim confirmed in source.** All four `Saved*` classes hold `private static HashMap` entity + `lastActivity` maps with zero synchronization; `tryToClear` (`SavedTokens.java:32`), `enforceSizeBound` (`:52`), and `deleteAll` (`:133`) all snapshot via `new ArrayList<>(map.keySet())` — HashMap `keysToArray` is not thread-safe → AIOOBE/ClassCastException inside cache methods that have no try/catch. `enforceSizeBound`'s `oldestKey == null → break` (`:65`) fires whenever `lastActivity` desyncs from `tokens`, permanently disabling the size bound — matches the reported ~5k-vs-8 growth. **This is a REAL pre-existing production race** (request-path `contains`/`get`/`add` can throw; the bound can silently turn off), correctly escalated as a separate remediation — the orchestrator has already added `fix-01` for it.
4. **INTERESTING claim is real, not a grading artifact.** Inspected `target/jcstress-results/index.html`: `SavedEntitiesCacheStressTest` = INTERESTING, `InfraPlanePerformanceModuleSecurityStressTest` = clean; 0 FAILED / 0 ERROR tests. The per-test HTML shows ~10,200 observed-state cells graded `Interesting` vs 6 `Acceptable` — the violation is pervasive, consistent with a permanently-disabled size bound after early desync, not a borderline flake. Grading scheme (`r1` violation flag driven by actor-threw OR orphans OR `finalSize > MAX_SIZE`) maps cleanly onto the `@Outcome` accept/interesting split; actors finish before the arbiter reads, so arbiter reads are race-free.
5. **Non-adoptions justified.** `AuthHashSupport`/`BatchingSupport` verified stateless static facades (only static methods, no mutable fields). `SavedEntitiesExecutor`'s lock/collector is already covered by feat-02b's real-engine concurrency E2E; deferring a jcstress scenario for it is reasonable.
6. **Acceptance criteria (incl. r1 tightening).** Profile compiles; the Saved-entities race scenario executed (HTML + `.bin.gz` blob present, blob name matches `.gitignore` `jcstress-results-*.bin.gz`); INTERESTING verdicts are reported not gated, matching core convention.

## Non-blocking observations

- `r6 = finalSize` is the GLOBAL `tokens` map size, not prefix-scoped like the orphan counts. Once the bound breaks early in a fork JVM, leftover entries inflate `finalSize` for all subsequent samples → INTERESTING correlation across samples. This overstates per-sample race frequency slightly but correctly reports the persistent bound failure; a prefix-scoped size check would be tighter. Not worth a re-spin.
- `getProtectionState()` can never return null (its catch path returns `UNPROTECTED`), so the security test's `r5` null check is vacuous — harmless belt-and-suspenders.
- Implementer's noted caveat stands: touching ONLY the jcstress test file may reproduce a stale-processor ECJ artifact; full `mvn clean` builds are fine (reviewer's clean verify reproduced green).

## Follow-up required

None for this step. The REAL race finding is already tracked as `fix-01` (orchestrator-added): synchronize the four `Saved*` caches' static state (or equivalent), keep `lastActivityList()`'s live-map contract safe for its callers, and re-run the jcstress scenario until OK/Acceptable.

Another review pass is NOT required for feat-05.
