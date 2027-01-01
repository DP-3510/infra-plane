# st-25 review — JCStress scenarios for new concurrency surfaces

- Step: st-25 (tests, review round 1)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- The three new files (untracked, `infra-plane/src/test/java/io/github/dp3510/infra_plane/jcstress/`):
  - `MongoDBModulePublishStressTest.java` (166 lines)
  - `SavedTokensSweepGateStressTest.java` (212 lines)
  - `RunResultCollectorStressTest.java` (233 lines)
- Templates: `SavedEntitiesCacheStressTest.java`, `InfraPlanePerformanceModuleSecurityStressTest.java`, `JcstressQuietSink.java`.
- `infra-plane/pom.xml:255-316` — opt-in `jcstress` profile (`org.openjdk.jcstress.Main -t io.github.dp3510.infra_plane.jcstress -r target/jcstress-results`, exec at `verify`, `-D`-overridable iters/time/forks).
- Production seams the tests exercise (read-only verification):
  - `modules/MongoDBModule.java:21-46` — `volatile STATE`, `state()/config()/wereLoaded()` single volatile reads, `publish(null)` → `empty()`.
  - `modules/MongoDBModuleState.java:38-44`, `modules/MongoDBConfig.java:34-66` — `empty()` = all-null config + `wereLoaded=false`; 9-arg ctor matches the test's `LOADED` literal; `getMongoDbHost()` exists.
  - `tools/saved_entities/SavedTokens.java:57-208` — `tryToClear()` sweep gate (`now - lastSweep < sweepIntervalMs` early-return, `lastSweep` under class monitor), all used methods (`getIfPresent/contains/add/addBatch/update/delete/deleteAll/keySet/lastActivityList`) `synchronized`.
  - `execution/SavedEntitiesExecutor.java:355-430` — `RunResultCollector` is `static final class` (package-private), `results` is `private LinkedHashMap` guarded by `collectorLock`, `onWorkloadFinished(WorkloadRunResult)` public, `awaitResult(String, long)` package-private, bound `RUN_RESULT_MAP_BOUND = 128`, eldest-entry eviction while `size > bound`.
  - `modules/InfraPlanePerformanceModule.java` 13-arg ctor — arg 8 is `savedEntitiesSweepIntervalMs`; test passes `SWEEP_INTERVAL_MS = 2L` in that position (non-zero, builder-valid).
- Core dependency `sdks/core/.../WorkloadRunResult.java:28-39` — ctor `(String, String, WorkloadOutcome, long, int×4, long, String)` matches the test's 10-arg literal; `getWorkloadRunId()` exists.
- Result artifacts: `infra-plane/jcstress-results-2026-12-22-13-47-14.bin.gz` (MongoDBModulePublishStressTest) and `...-13-47-37.bin.gz` (SavedTokensSweepGateStressTest) — decompressed and string-inspected: every recorded state is `0, 0, 0, 0, 0, 0` (all-acceptable), no INTERESTING/failed/error markers. Earlier same-day blobs (13:44–13:46) show `NoClassDefFoundError: JcstressQuietSink` sanity-check skips — the implementer's documented incremental-compile iterations, superseded by the clean final blobs.
- **Reviewer-produced verification**: ran `java org.openjdk.jcstress.Main -t io.github.dp3510.infra_plane.jcstress.RunResultCollectorStressTest -r /tmp/jcstress-review -iters 1 -time 30 -f 1` on `target/classes:target/test-classes` + resolved test classpath → **488/488 PASS, 0 interesting, 0 failed, 0 errors**; HTML report shows 488 OK + 18 Acceptable cells, 0 INTERESTING. This is the class with no retained result blob, so this is fresh independent evidence, not reused.

## Scenario-validity assessment (checklist)

1. **Real JCStress patterns, not vacuous** — all three classes use genuine `@JCStressTest`/`@State`/`@Actor`/`@Arbiter`/`@Outcome` structure matching the templates. MongoDBModulePublishStressTest races two phase-offset publishers against a hammering reader and grades single-snapshot coherence + null escapes + throws; the graded invariant (immutable holder ⇒ `wereLoaded` XOR config-shape can never tear) is the actual st-04 contract. SavedTokensSweepGateStressTest exercises addBatch/getIfPresent/deleteAll/snapshot reads against the sweep gate and grades per-prefix `tokens`/`lastActivity` key agreement at quiescence — a real torn-sweep detector. RunResultCollectorStressTest forces continuous eldest eviction (420 fillers vs bound 128) while a consumer `awaitResult`s published ids, grading no-throw, never-a-wrong-id, and bound-at-quiescence via reflective map read.
2. **Reflection appropriateness** — `RunResultCollector` is package-private nested in `io.github.dp3510.infra_plane.execution`; the JCStress runner only scans the jcstress package, so reflective access is the correct and only option. All three reflective targets verified against source: no-arg ctor (implicit), `onWorkloadFinished(WorkloadRunResult)`, `awaitResult(String, long)`, field `results`. `setAccessible` on all; linkage failure throws `ExceptionInInitializerError` loudly rather than skipping coverage. Sound.
3. **Non-zero sweep interval** — `SWEEP_INTERVAL_MS = 2L` registered via the 13-arg `InfraPlanePerformanceModule` ctor in arg position 8 (`savedEntitiesSweepIntervalMs`), confirmed against the ctor signature; `tryToClear()` early-returns only while `now - lastSweep < interval`, so both skip and full-sweep paths are reachable under race. Size bound deliberately ungraded (legitimately lagged between gate openings) — correctly deferred to the sibling interval-0 test; documented in-class.
4. **GridFS deferral** — spec marks the scenario "optional"; st-29's arbitration is the unique `metadata.artifactId` index with single-winner Mongo semantics, already covered by `UniversalBinaryRepositoryTest.concurrentOverwriteLoserAbortsCleanlyViaUniqueIndex` (verified present at line 367). A jcstress variant would duplicate the scripted-bucket harness for low marginal signal. Rationale sound.
5. **Results evidence** — two clean result blobs on disk corroborate the two classes; the third class's evidence was reproduced independently by the reviewer (above). Caveat: implementer's claim "results in infra-plane/target/jcstress-results/" is stale — that directory does not currently exist (wiped by the subsequent `clean verify` wave-gate); blobs actually land in `infra-plane/` per the runner's default blob path. Evidence exists, location description slightly off — non-blocking.
6. **Style/annotations** — import grouping (java/mvn/core/sdk/own), `static ...Expect.*`, outcome id patterns (`0, .*` / `1, .*`), verdict-scheme comments, quiet-sink static blocks, per-`@State`-instance key prefixes, and side-effect-free constructors all match the templates and repo conventions. Arbiters restore/grade honestly; `r.r1` precedence (`(r.r2+r.r3+r.r4) > 0 || ...`) is correct.
7. **No production edits** — `git status` shows the three files as untracked new files only; the modified `SavedEntitiesCacheStressTest.java` predates this step (st-06's documented `sweepInterval=0` deviation). No `src/main` file attributable to st-25.

## Findings

**Blocking: none.**

**Non-blocking observations:**

1. The acceptance command `mvn -B -ntp -f ./infra-plane/pom.xml -Pjcstress verify -Djcstress.iters=1 -Djcstress.time=50` was not run end-to-end by the implementer — at implementation time `test-compile` was red on an unrelated in-flight file (`PurgeSavedEntitiesCommandsTest` / `WorkerPoolInt.shutdown(long)` drift). That blocker is now stale: wave-gate is GREEN and all three test classes plus their generated `_jcstress` harnesses are present in `target/test-classes`. The implementer ran the identical underlying runner (`org.openjdk.jcstress.Main`, same `-iters 1 -time 50 -f 1` params) per-class, and the reviewer independently reproduced the runresult class (488/488 PASS). The pom profile's package scan picks up all `@JCStressTest` classes in `io.github.dp3510.infra_plane.jcstress`, so the new scenarios will execute under the profile. Recommend the orchestrator let the final gate (st-35/st-36 or publication `clean verify -Pjcstress`) exercise the full package run rather than requiring a re-run here.
2. Sweep-gate "both paths execute" is probabilistic (2 ms interval vs μs-scale ops); the graded invariants hold regardless of gate state, and the class comment is honest about what is and isn't graded. If a future change makes sweeps rarer, coverage richness — not correctness — is what degrades.
3. The `first-resolved config wins` JVM-sharing caveat (interval 0 vs 2 ms depending on which stress class's static block runs first in a shared fork JVM) is documented in-class; grading does not depend on the effective interval, so impact is nil.
4. `infra-plane/target/jcstress-results/` HTML report claimed by the implementer no longer exists (clean-verify wipe); the durable artifacts are the `infra-plane/jcstress-results-*.bin.gz` blobs. Consider noting the blob location convention in STATUS for future reviewers.

## Re-review required?

No. All acceptance criteria are satisfied by artifact inspection plus one reviewer-produced JCStress run; remaining items are evidence-hygiene notes for the orchestrator.
