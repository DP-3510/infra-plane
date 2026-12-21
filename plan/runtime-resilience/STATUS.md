# runtime-resilience — STATUS

STATUS: APPROVED → IN_PROGRESS (user "yeah go on" 2026-12-19)

Initiative: harden infra-plane runtime resilience — fix silent-failure gaps
found in the post-spring-lifecycle gap sweep, add `$ spring-restart` (atomic
graceful stop+start), `$ mongo-status` + `$ iperf-stats` observability, and
`$ rb-modules` app-module coverage.

Work type: `impr`. Purpose branch: `dev`.

Target root (write): `/home/main/Projects/Repositories/own/apps/infra-plane`.
Authorized read-only roots: `/home/main/Projects/Repositories/own/sdks/core`,
/home/main/Projects/Repositories/own/apps/quant-research-engine.

User-confirmed decisions (intake 2026-12-19):
- Scope: "everything found" EXCEPT trivial cosmetic items (log-level tweaks,
  double-log) — orchestrator judgment on borderline items, recorded in plan.
- Collection resolution: LAZY PER-CALL — repositories store the factory and
  resolve per call (Universal_RepositoryImpl pattern), self-healing when
  collections appear; no restart needed.
- New commands: `$ spring-restart` (atomic graceful stop+start under lifecycle
  lock) and `$ mongo-status` (DB/collection observability).

Plan state: PLAN.md written 2026-12-19, STATUS: DRAFT — awaiting orchestrator
review/approval before implementation.

Revision round 1 (2026-12-19, planner): both critic verdicts applied —
ecosystem F1 (trailing `clearSecrets()` after `reseedSecrets()` in
`rebuildConfigurationModules`) and all completeness findings (L1HelpCommand
coverage, `MONGO_DB_USE=false` rl-* guard, docs inventories, sweep-item
dispositions, mongo-status UNKNOWN/SKIPPED, self-heal test, untestable-item
declarations, reseed-failure aftermath, public-field API decision).

## Steps

| id | stage | state | assigned agent | review state | notes |
|----|-------|-------|----------------|--------------|-------|
| repos-lazy-collections | implementation | IMPLEMENTED | implementer | APPROVED | 4 repos + 4 services; Universal_RepositoryImpl pattern; compile exit 0; review `reviews/repos-lazy-review.md` |
| mongo-setter-hardening | implementation | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | null-safe factory, auth/SSL loud failures, log levels, probes; verdict at reviews/mongo-setter-review.md |
| saved-entities-guards | implementation | IMPLEMENTED | implementer subagent | APPROVED (round 1) | reload() precondition on EFFECTIVE mongo availability (MONGO_DB_USE && WERE_LOADED) + SpringRuntimeModule running check; purge intentionally unguarded; QuickEntitiesAccess distinct module-missing WARNING; verdict at reviews/saved-entities-review.md |
| spring-restart | implementation | IMPLEMENTED | implementer (subagent) | APPROVED (review round 1) | restart() + command + registration + L1HelpCommand row + repo-module coupling comment; wave 2. `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` exit 0; reviewer re-ran compile exit 0; verdict `reviews/spring-restart-review.md` |
| status-commands | implementation | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | $ mongo-status (UNKNOWN/SKIPPED when client down) + $ iperf-stats + getBean + L1HelpCommand rows; wave 3; compile exit 0; verdict `reviews/status-commands-review.md` |
| rb-modules-app | implementation | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | $ rb-modules overlay + rebuildConfigurationModules + env-identity refresh + 5 perf-cache resets + L1HelpCommand note; wave 4; compile exit 0; verdict `reviews/rb-modules-review.md` |
| tests-runtime-hardening | tests | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | 50 tests green in domain (13 lazy-resolution + 2 perf-reset + 15 setter + 5 service-permission + 7 reload-guard + 8 engine); reviewer re-ran domain suite 50/50 green; verdict `reviews/tests-runtime-review.md` |
| tests-commands | tests | IMPLEMENTED | implementer subagent | APPROVED (review round 2) | round-1 gaps closed and verified: env-refresh positive+same-identity+swap case, rebuild ordering incl. trailing clearSecrets/reseed-failure/envData-abort/clear-abort, mixed-actor restart/start/stop/rebuild lock-serialization (maxConcurrentRuns==1); reviewer re-ran suite 217/0 green; test-only rework confirmed (no src/main file newer than round-1 verdict); verdicts `reviews/tests-commands-review.md` + `reviews/tests-commands-review-r2.md` |
| docs-registry | docs | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | ~30 doc files synced to landed code: terminal.md (22 registrations = 20 placeCommand + 2 replaceCommand incl. `$ rb-modules` overlay, `$ spring-restart`/`$ mongo-status`/`$ iperf-stats` sections, help groups), command-naming.md (registry counts + new families + I-rules), guarantees-registry.md (new covered/partial/documented-limitation rows for restart, mongo-status, iperf-stats, rb-modules overlay, lazy resolution, rl-* guard), both known-issues files, secrets-management, saved-entities (rl-* guard), security-model + data-models + request-flow + boot-sequence (per-call/lazy resolution, restart lifecycle), api components/interfaces (mongo-collection-factory probes, universal-repository, performance-module, quick-entities-access WARNING, repositories/services), module-orientation, module-security (rb-modules perf rebuild), configuration/args pages (MONGO_DB_* + secrets + collection names), getting-started ×2, guides/configuration, operations README, reference/configuration README, root README.md, CHANGELOG.md (Added entries). Footers bumped to 2026-12-19 on all touched evergreen pages; `docs/2.0.0/**` exempt. Verification: `bash tools/docs/check-docs.sh` → docs checks: OK (markdownlint 0/148, links OK, mermaid OK 16 blocks, freshness OK). No commits. |
| docs-narrative | docs | IMPLEMENTED | implementer subagent | APPROVED (review round 1) | narrative layer + stale-claim sweep done; reviewer re-ran `bash tools/docs/check-docs.sh` → docs checks: OK; all spot-checked claims verified against landed code (mongo-status gating, spring-restart degrade-to-start, rb-modules overlay + advisory, lazy per-call probe cost, non-volatile statics, rl-* residual, Vault-wins-on-reseed); verdict `reviews/docs-narrative-review.md`; no commits |

Wave plan: wave 1 = repos-lazy-collections ∥ mongo-setter-hardening ∥
saved-entities-guards; wave 2 = spring-restart; wave 3 = status-commands;
wave 4 = rb-modules-app; wave 5 = tests-*; wave 6 = docs-*.

## Reviews

- 2026-12-19 — step reviewer (tests-commands, round 2):
  **APPROVED** — `reviews/tests-commands-review-r2.md`. All three
  round-1 blockers verified closed against real contracts:
  env-refresh test pins identity-swap of both controllers
  (instanceof/NotSame/assertSame + env invocation counts);
  rebuild ordering test asserts the exact
  `l2:envData → 5×remove → core env/remote → l2 env(+marker put) →
  l2 remote → 5×remove` sequence via a shared ordered call log +
  `RecordingSecretStore`, with sound trailing-clear proof (marker key
  removed only by the second clear round); all four rebuild exit
  branches asserted (envData abort before any secret op, pre-clear
  abort, reseed-failure honest ERROR with "partially empty" +
  `$ rb-modules`/`$ spring-start` advice verbatim from
  SpringRuntimeModule.java:249, happy path); concurrency test runs
  8 threads mixing restart/start/stop/rebuild with
  `maxConcurrentRuns == 1` as the lock witness — not vacuous.
  Reviewer ran `mvn -B -ntp test -Dtest=SpringRuntimeModuleTest` →
  19/0 and full `mvn -B -ntp test` → **217 run / 0 fail / BUILD
  SUCCESS**. Test-only: no `src/main` file modified after the round-1
  verdict. No re-review required.

- 2026-12-19 — step reviewer (tests-commands, round 1):
  **CHANGES_REQUESTED** — `reviews/tests-commands-review.md`. Reviewer
  re-ran `cd infra-plane && mvn -B -ntp test` → 211 run / 0 fail / BUILD
  SUCCESS. Covered well: restart args/close/relaunch/stop-failure matrix,
  mongo-status full UNKNOWN/SKIPPED/EXISTS/MISSING matrix incl.
  client-down and `<redacted>` guards matching the renamed spaced row
  keys (verified against core `Output.isSensitiveName`), iperf-stats 3
  states, rb-modules delegation + perf-cache invalidation on success and
  envData-failure, registration + help rows, env-absent fake preservation.
  BLOCKING gaps vs acceptance: (1) env-refresh positive case (env
  replaced → controllers rebuilt) has no test; (2) rebuild ordering
  envData→clear→reseed→clear incl. TRAILING clearSecrets and the
  reseed-failure honest-error/recovery-advice branch untested; (3)
  restart not exercised under the lifecycle-lock concurrency test.
  Re-review required after fixes; no production files touched by this
  step (row-key rename was the approved status-commands fix cycle).

- 2026-12-19 — step reviewer (tests-runtime-hardening, round 1):
  **APPROVED** — `reviews/tests-runtime-review.md`. All 8 verification
  items pass: coverage matches plan (lazy resolution success/failure/
  self-heal/null-statics ×4 repos, setter degradation matrix, reload
  guard matrix proven before-registration by recording engine fake,
  purge bypass, perf resets, per-call statics permission checks);
  assertions target real contracts; Proxy-based fakes faithful (no
  Mockito); MongoDBModule statics + Saved* caches + SpringRuntimeModule
  holder snapshot/restored with no cross-test leakage;
  SavedEntitiesExecutorEngineTest modifications preserve original
  intent (launchInitial verifiably skips env-refresh/reseed so injected
  fakes survive the seeded system env); reviewer re-ran
  `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='LazyCollectionResolutionTest,PerformanceConfigResetTest,MongoDBSetterTest,ServicePermissionResolutionTest,SavedEntitiesReloadGuardTest,SavedEntitiesExecutorEngineTest'`
  → 50 run / 0 fail; test-only touches. Non-blocking: one slightly
  misleading test name re: deferred cache no-op; QuickEntitiesAccess
  WARNING log-only (indirect coverage). No re-review required.

- 2026-12-19 — step reviewer (rb-modules-app, round 1): **APPROVED** —
  `reviews/rb-modules-review.md`. All 9 verification items pass:
  ordering core-delegation → env-refresh → loadEnvData →
  clear→reseed→clear exact, envData failure aborts before clearing;
  VAULT_USE gating inherited via reused reseedSecrets/clearSecrets;
  env-identity refresh rebuilds only the 2 controllers (audit of other
  env captures clean — all consumers are per-call or boot-only);
  perf-cache invalidation runs on every rebuild incl. failure paths
  with correct class-monitor locks; `replaceCommand("$ rb-modules")`
  override verified against core TerminalModule ctor placement order;
  no secrets logged; honest partially-empty/stale-store error states;
  reviewer re-ran `mvn -B -ntp -f ./infra-plane/pom.xml -q compile`
  exit 0; diff scope = declared touches. Non-blocking: unsynchronized
  volatile write in Universal_RepositoryImpl.resetPerformanceConfig
  (benign narrow race); 3-arg-ctor fake replacement only if a real env
  is registered (tests use resetForTests). No re-review required.

- 2026-12-19 — step reviewer (status-commands, round 1): **APPROVED** —
  `reviews/status-commands-review.md`. All 8 verification items pass:
  no secrets printed; SKIPPED (mongo disabled/unloaded) / UNKNOWN
  (enabled but probe impossible) / EXISTS / MISSING gating exact —
  client-down never reads MISSING; every degraded path returns a value,
  nothing throws; `getBean` safe on null type, inactive context, and
  wrong-type beans; both commands are sibling-shaped thin adapters;
  `$ mongo-status`/`$ iperf-stats` registered via `setStatusCommands` and
  listed in a new "Status" help group; compile exit 0 reviewer-run under
  `-Werror`; diff scope = the 5 declared touches. Non-blocking:
  absent-factory collections report UNKNOWN where design §8 loosely said
  "skipped" (safe direction, acceptance permits either — docs should
  describe the actual mapping); narrow window where an existence-check
  exception after a passing `checkConnection` could print MISSING
  (boolean factory contract, out of scope). No re-review required.

- 2026-12-19 — critic-completeness (lens: completeness + verification
  realism + docs coverage): **CHANGES_REQUESTED** —
  `reviews/critic-completeness.md`. Blocking: `L1HelpCommand` untouched by
  any step; `rl-*` guard misses `MONGO_DB_USE=false` (`WERE_LOADED=true`
  with null statics); docs acceptance doesn't enumerate resolved
  known-issues / 18→21 counts / root README.md. High: 4 gap-sweep items
  dropped without scope decision; `$ mongo-status` MISSING-vs-client-down
  ambiguity. Medium: self-heal test case unnamed; untestable items not
  flagged. Planner revision required before approval.
  → ALL findings applied in revision round 1 (see Plan state note).

## Deviation log

- tests-commands (implementer, 2026-12-19): env-refresh fallout fix —
  `ModuleManager.resetForTests()` seeds a system `LxEnvironmentInt`
  (`EnvironmentModule.system()`), so `SpringRuntimeModule.
  refreshDataLoadControllersIfNeeded()` rebuilt the REAL data load
  controllers over the 3-arg-ctor injected fakes and 5 existing tests
  failed (4× SpringRuntimeModuleTest, 1× SpringLifecycleCommandsTest).
  Fixed test-side by `ModuleManager.removeModule(LxEnvironmentInt.class)`
  in setUp, keeping the documented "no env registered -> injected fakes
  preserved" path; NO production change. NOTE: the 3-arg test ctor's
  fake-preservation only holds while NO environment module is
  registered — with the always-seeded system env, injected fakes are
  replaced on the first start/restart/rebuild call. Side effect: inside
  InfraPlaneBuildModulesCommandTest the delegated core
  BuildModulesCommand runs with a null environment and prints FAILED
  module-build sections — noisy but harmless (the overlay does not gate
  on the core outcome by design).
- tests-commands (implementer, 2026-12-19): SUSPECTED PRODUCTION DEFECT
  (reported, not fixed — production changes out of scope):
  `MongoStatusCommand` prints the collection-status row under the key
  `TOKENS_COLLECTION`; core `Output.isSensitiveName` matches the
  "token" substring, so the row ALWAYS renders `<redacted>` and the
  EXISTS/MISSING/SKIPPED/UNKNOWN value is never visible. Tests pin the
  actual `<redacted>` behavior; orchestrator/user should decide whether
  to rename the row key or accept it.
- tests-runtime-hardening (implementer, 2026-12-19): no production code
  touched; test-only step. Notes/deviations:
  - `SavedEntitiesExecutorEngineTest` reload cases now satisfy the new
    guard via `prepareReloadPreconditions()` (running SpringRuntimeModule
    from the 3-arg ctor + `launchInitial`, `MONGO_DB_USE`/`WERE_LOADED`
    statics set); purge-only tests intentionally keep NO preconditions
    (they double as the purge-unaffected proof). New
    `SavedEntitiesReloadGuardTest` uses a recording fake
    `LxExecutionManagerInt` to assert rejection BEFORE workload
    registration for: no module / never-launched / stopped context /
    `MONGO_DB_USE=false`+`WERE_LOADED=true` / `WERE_LOADED=false`, plus
    null-store and purge-bypass cases.
  - `MongoDBSetterTest`: SSL paths use self-generated PKCS12 stores —
    the empty-anchor trust store turned out to BUILD the SSL context
    successfully (PKIX tmf.init tolerates it), so the SSL-success path
    IS covered (non-null client); missing-file/missing-password degrade
    to null. The mTLS `KEY_STORE_PWD` guard sits behind tmf.init and
    needs a cert-bearing trust store — unreachable in unit tests,
    consistent with the plan's documented-limitation list.
  - `ServiceReports_RepositoryImpl.checkExistanceById` returns an
    INFO-level ERROR result on a missing document (pre-existing oddity
    already noted in reviews) — tests supply a found `Document` for the
    success path. `place()` routes through `SavedConfigs.update()` which
    no-ops on absent keys (deferred sweep item) — the place test asserts
    the write+resolution, not the cache.
  - Services coverage: new `ServicePermissionResolutionTest` proves the
    four services read `MongoDBModule` statics per permission check
    (rename flips allowed→SECURITY; null statics fail closed).
  - `QuickEntitiesAccess`'s new distinct WARNING is log-only (no
    capturable channel in the repo's test setup) — covered indirectly
    by the existing SecurityControllerTest null-module path.
  - SpringRuntimeModule `restart()`/`rebuildConfigurationModules()`/
    `getBean` tests are tests-commands scope per the plan DAG
    (depends_on includes this step) — not duplicated here.
  - PRE-EXISTING suite state: baseline `mvn test` at step start = 147
    run / 11 fail (6 executor-guard, now fixed; 5
    SpringRuntimeModuleTest/SpringLifecycleCommandsTest env-refresh
    fallout). During this session a PARALLEL tests-commands implementer
    modified `modules/SpringRuntimeModuleTest.java` +
    `commands/lifecycle/SpringLifecycleCommandsTest.java` (git status
    shows them modified) — those failures are now gone. Remaining 5
    failures are ALL in `commands/` test files
    (`MongoStatusCommandTest` ×4 incl. a NoSuchMethodError from
    mid-edit skew, `InfraPlaneBuildModulesCommandTest` ×1) — outside
    this step's touches, owned by tests-commands.

- spring-restart (implementer, 2026-12-19): design §4 prescribed refactoring
  `stop()`/`start()` bodies into private `performStop()`/`performStart(args)`
  helpers — done exactly as specified. `restart()` snapshots `launchArgs`
  before `performStop()` (which nulls them), tolerates the WARNING
  not-running success (degrades to start), aborts on real stop failure,
  returns honest ERROR if relaunch fails (context stays stopped). No
  deviations from the approved plan.

- saved-entities-guards (implementer, 2026-12-19): step assignment said to
  skip the `removeStaleRepositoryModules` fragile-coupling comment because
  `modules/SpringRuntimeModule.java` is owned by the parallel
  spring-restart step — honored; the comment rides with spring-restart per
  design §4. The `SpringRuntimeModule.get()`/`isRunning()` guard WAS
  implemented (design §3 specifies it; reachable without circular dep —
  `modules` does not depend on `execution`). KNOWN TEST IMPACT:
  `SavedEntitiesExecutorEngineTest` reload cases run without a registered
  `SpringRuntimeModule`/mongo statics and will now get the guard ERROR —
  tests-runtime-hardening (wave 5) owns updating them per plan.

- status-commands fix cycle (implementer, 2026-12-19, orchestrator-approved):
  tests-commands reported `$ mongo-status` renders the `TOKENS_COLLECTION`
  row as `<redacted>` — core `Output.isSensitiveName` matches the "token"
  substring in compact row keys. Fix per orchestrator decision: all four
  collection row keys renamed to spaced labels ("SERVICES COLLECTION",
  "CONFIGS COLLECTION", "SERVICES REPORTS COLLECTION", "TOKENS COLLECTION")
  so the spaced-token equals-match path applies ("tokens" != "token");
  `resolveCollectionName` comparisons updated to the same labels.
  `MongoStatusCommandTest` redacted-pinning assertions flipped to real
  status values plus `assertFalse(output.contains("<redacted>"))` guards.
  Verified: `mvn -B -ntp -f ./infra-plane/pom.xml test
  -Dtest=MongoStatusCommandTest` → 8/8 green; `mvn -B -ntp -f
  ./infra-plane/pom.xml -q compile` → exit 0.

- tests-commands fix cycle (implementer, 2026-12-19, review round 1
  CHANGES_REQUESTED): all three gaps closed inside
  `modules/SpringRuntimeModuleTest.java` (test-only, no production
  edits). (1) env-refresh positive case:
  `envRefreshRebuildsDataLoadControllersOnEnvironmentSwap` registers a
  recording `LxEnvironmentInt` fake via `ModuleManager.setEnvironment`,
  asserts `refreshDataLoadControllersIfNeeded` swaps BOTH injected fakes
  for real `DataLoadControllerModule`/`L2DataLoadController` instances,
  asserts same-identity second rebuild keeps the instances, then swaps
  to a second env instance and asserts a second rebuild. The real
  controllers run against the fake env (all parses benign) — verified
  no network: Vault/SSL modules are absent after `resetForTests`, so
  `AdditionalSecrets_Loader`/`NetworkSecretsLoaderModule` skip, and
  `MongoDBModule_EnvLoader` takes the `MONGO_DB_USE=false` branch which
  NULLS the MongoDBModule statics (benign cleared state). (2) rebuild
  ordering: new `RecordingSecretStore` (full `LxSecretStoreInt` fake
  recording `secret:put/remove` into the shared call log) +
  `RecordingDataLoadController.failEnvData`/`secretKeyToPutOnEnvSecrets`
  hooks; tests pin the exact sequence
  `l2:envData → 5×secret:remove → core:envSecrets → core:remoteSecrets →
  l2:envSecrets → (marker put) → l2:remoteSecrets → 5×secret:remove`,
  the store-state proof that the TRAILING clearSecrets removed a secret
  put during the reseed (marker must be one of the 5 fixed keys —
  `clearSecrets` removes only those), the reseed-failure honest ERROR
  ("partially empty" + `$ rb-modules`/`$ spring-start` advice, no second
  remove round), the envData-failure abort before ANY secret op (store
  untouched), and a clear-failure abort before the reseed. (3)
  `concurrentRestartStartStopAndRebuildAreSerialized`: 8 threads × 3
  iterations mixing `restart()`/`start()`/`stop()`/
  `rebuildConfigurationModules()`; `runner.maxConcurrentRuns == 1`
  witnesses lifecycleLock serialization (runner.run is only invoked
  under the lock). Suite: `mvn -B -ntp -f ./infra-plane/pom.xml test` →
  **Tests run: 217, Failures: 0, Errors: 0 — BUILD SUCCESS**
  (2026-12-19). Re-review required.

## Verification evidence log

- docs-narrative: `cd /home/main/Projects/Repositories/own/apps/infra-plane && bash tools/docs/check-docs.sh` → **docs checks: OK** (markdownlint 0 issues / 148 files, check-links OK 0 violations, check-mermaid OK 16 blocks, check-freshness OK 0 warnings) — 2026-12-19, run twice (before and after final edits). Narrative layer: root `README.md` gained an "Operating the service" section (degraded mongo mode, `$ mongo-status` EXISTS/MISSING/UNKNOWN/SKIPPED workflow, `$ spring-restart` one-shot semantics, `$ rb-modules` overlay + documented limitations); `docs/architecture/README.md` index now names spring-restart/mongo-status/lazy resolution; `docs/guides/getting-started.md` help-groups paragraph updated (Status group, spring-restart) + new troubleshooting bullet with the exact mongo-status → act workflow; `docs/2.0.0/getting-started.md` feature bullet, `$ help` paragraph, clearSecrets line, and §9 troubleshooting bullet synced; `docs/2.0.0/README.md` terminal bullet + quick-start `$ mongo-status` pointer; `docs/2.0.0/migration.md` §4 notes the three new commands + rb-modules overlay. Stale-claim sweep fixes: `docs/2.0.0/platform-support.md` + `docs/operations/platform-support.md` (unreachable mongo no longer "fails startup"; per-call existence probe replaces "at startup"; `MONGO_DB_USE=false` "does not produce a runnable service" → degraded mode; footers bumped on touched evergreen pages); `docs/2.0.0/components/README.md` (L1CommandSetter 18→22 registrations, lifecycle table + Status/Modules rows); `docs/2.0.0/arguments/collections/*` ×5 + `arguments/secrets/MONGO_DB_AUTH_*` ×3 (constructor-time resolution → per-call lazy; clearSecrets coverage incl. spring-restart/rb-modules); `docs/development/onboarding.md` prerequisites row; `docs/guides/integration/docker.md` namespace-provisioning bullet; `docker/production-memory-bound/{README.md,app-env/collections.env}` existence-at-startup → per-call probe; `docker/{README.md,development/README.md,production-balanced/README.md,production-memory-bound/README.md}` lifecycle mentions gained `$ spring-restart` + `$ mongo-status`; stale "MONGO_DB_USE=false → MongoClient bean fails at startup" claims corrected to degraded mode in `expl/environment/file-logging.env.example`, `docker/development/app-env/{mongodb.env,mongodb.md}`, `docker/java-21/infra-plane-env/{mongodb.env.example,mongodb.filled.env.example}`; `expl/vault/vault-expectations.md` `Main.clearSecrets()` → `SpringRuntimeModule.clearSecrets()`; `expl/docker/java-21-template-expectations.md` command list. Registry/reference docs owned by docs-registry were not reworked — only minimal stale-row fixes inside `docs/2.0.0/**` argument/component pages where they contradicted landed code. No code/test/plan files touched except this STATUS.md; no commits.

- docs-registry: `cd /home/main/Projects/Repositories/own/apps/infra-plane && bash tools/docs/check-docs.sh` → **docs checks: OK** (markdownlint 0 issues / 148 files, check-links OK, check-mermaid OK 16 blocks, check-freshness OK 0 warnings) — 2026-12-19. ~30 markdown files touched; every touched evergreen page carries `**Last verified:** 2.0.0-beta-01 — 2026-12-19`; `docs/2.0.0/**` pages are footer-exempt per convention. Broken-anchor fix during sweep: `terminal.md` `$ rb-modules` heading renamed to "Infra-plane modules rebuild (`$ rb-modules` overlay)" and the 3 inbound `#…` links in `operations/known-issues.md`, `2.0.0/known-issues.md`, `api/components/performance-module.md` repointed. Stale-claim corrections this session: `service/data-models.md` + `architecture/request-flow.md` now describe per-call `collection()` resolution (was "binds at construction"); `service/security-model.md` permission matrix intro now says `MongoDBModule` statics are read per permission check; `architecture/saved-entities.md` rl-* row documents the spring-running + `MONGO_DB_USE && WERE_LOADED` guard incl. the USE=true/client-failed residual; `architecture/boot-sequence.md` gained the `$ spring-restart` atomic-transition paragraph + failure-table row; `api/components/quick-entities-access.md` cache-miss bullet now records the distinct module-missing WARNING. `docs-narrative` remains PENDING (owns narrative polish + remaining sweep items).

- tests-commands fix cycle (round 1 rework): `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml test` → **Tests run: 217, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS** (2026-12-19). `SpringRuntimeModuleTest` grew 14 → 19 tests (env-refresh positive/same-identity/swap, rebuild ordering + trailing clear + reseed-failure + envData-abort + clear-abort, mixed-actor restart/start/stop/rebuild lock serialization); new fakes `RecordingSecretStore` + `RecordingEnvironment` + `RecordingDataLoadController` hooks. Test-only; no production files touched.

- tests-commands review (round 2): reviewer ran `cd /home/main/Projects/Repositories/own/apps/infra-plane/infra-plane && mvn -B -ntp test -Dtest=SpringRuntimeModuleTest` → Tests run: 19, Failures: 0, Errors: 0 — BUILD SUCCESS; and full `mvn -B -ntp test` → Tests run: 217, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS (2026-12-19). Production-touch check: `find infra-plane/src/main -name '*.java' -newer plan/runtime-resilience/reviews/tests-commands-review.md` → empty (test-only rework).

- tests-commands review (round 1): reviewer ran `cd /home/main/Projects/Repositories/own/apps/infra-plane/infra-plane && mvn -B -ntp test` → Tests run: 211, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS (2026-12-19). Coverage-gap findings verified by grep across `infra-plane/src/test`: no test registers an `LxEnvironmentInt` for the env-refresh positive path; `rebuildConfigurationModules` ordering/trailing-clear/reseed-failure branches have no assertions (`RecordingDataLoadController` records calls but only `envData` count is asserted); `concurrentStartAndStopTransitionsAreSerialized` does not exercise `restart()`.

- tests-commands: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml test` → **Tests run: 211, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS** (2026-12-19, joint run with the parallel tests-runtime-hardening suite; earlier mid-flight run showed 5 failures all in this step's new/edited files, all fixed). Files added (all under src/test): `commands/lifecycle/SpringRestartCommandTest.java` (5 tests: null-holder no-throw, running restart closes old context + relaunches with snapshotted args, stopped-holder degrade-to-start, relaunch-failure honest stopped state, stop-failure keeps context and aborts via JDK-proxy ConfigurableApplicationContext whose close() throws); `commands/status/MongoStatusCommandTest.java` (8 tests: disabled→all SKIPPED, null statics, no-context→UNKNOWN, running-no-bean→UNKNOWN, clientless factory→UNKNOWN, failing client→CLIENT_AVAILABLE=true/CONNECTION=FAILED/collections UNKNOWN never MISSING, healthy client→EXISTS/EXISTS/MISSING + redacted token row, no-secret-material on out+err; MongoClient/MongoDatabase/ListCollectionNamesIterable faked via java.lang.reflect.Proxy — repo has no Mockito); `commands/status/InfraPlanePerformanceStatsCommandTest.java` (3 tests: NOT_REGISTERED, REGISTERED with knobs, default module ARE_SET=false); `commands/modules/InfraPlaneBuildModulesCommandTest.java` (3 tests: null-holder no-throw, rebuild delegation via recording L2 envData call + SavedConfigs cache invalidation proven behaviorally through a maxSize 1→10 module swap, envData-failure still invalidates caches and leaves seeded secret untouched); `commands/L1CommandRegistrationTest.java` (3 tests: null-terminal WARNING skip, all new commands placed + `$ rb-modules` resolves to the infra-plane overlay, L1HelpCommand lists all new rows + overlay note). Files modified: `modules/SpringRuntimeModuleTest.java`, `commands/lifecycle/SpringLifecycleCommandsTest.java` (setUp env-module removal — the 5 env-refresh fallout failures are green). Scope note: module-internal restart()/rebuildConfigurationModules() ordering, reseed order and lock-serialization tests stay with tests-runtime-hardening per the plan DAG; this step covers the command-facing contract only.
- tests-runtime-hardening: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml test` → Tests run: 211, Failures: 3, Errors: 2 — every failure is in `commands/` test classes owned by the parallel tests-commands step (`MongoStatusCommandTest`, `InfraPlaneBuildModulesCommandTest`); ZERO failures in this step's domain. Domain-scoped run `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=LazyCollectionResolutionTest,PerformanceConfigResetTest,MongoDBSetterTest,ServicePermissionResolutionTest,SavedEntitiesReloadGuardTest,SavedEntitiesExecutorEngineTest` → Tests run: 50, Failures: 0, Errors: 0 (2026-12-19). Files (all under src/test): NEW `repositories/RepositoryTestFakes.java` (proxy MongoCollection/FindIterable + recording MongoCollectionFactory subclass + MongoDBModule statics snapshot/restore), `repositories/LazyCollectionResolutionTest.java` (13 tests: unloaded-statics error-not-throw ×4 repos, null-client propagation, null factory, per-call/self-heal resolution ×4, scripted factory failure, fetchById mapping, place write path), `repositories/PerformanceConfigResetTest.java` (2 tests: Universal_RepositoryImpl + 4 Saved* holders drop-and-reresolve), `setters/MongoDBSetterTest.java` (15 tests: all mongoClient() degradation paths incl. USE=false-with-WERE_LOADED=true, auth-secrets-missing SECURITY, SSL file/password/empty-anchor paths, factory null/throwing/live-client probes with 500 ms server-selection timeout), `tools/ServicePermissionResolutionTest.java` (5 tests: per-call statics on all 4 services + fail-closed null statics), `execution/SavedEntitiesReloadGuardTest.java` (7 tests: guard matrix + purge bypass, recording fake engine proves no registration); MODIFIED `execution/ExecutionTestFakes.java` (+FakeDataLoadController, +FakeSpringApplicationRunner), `execution/SavedEntitiesExecutorEngineTest.java` (reload preconditions + statics restore + perf-config cleanup). No production files touched. `-Werror` clean (test-compile exit 0).
- tests-runtime-hardening review (2026-12-19): reviewer independently re-ran `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='LazyCollectionResolutionTest,PerformanceConfigResetTest,MongoDBSetterTest,ServicePermissionResolutionTest,SavedEntitiesReloadGuardTest,SavedEntitiesExecutorEngineTest'` → Tests run: 50, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS (reviewer-produced evidence).

- rb-modules-app: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19). Files: new `commands/modules/InfraPlaneBuildModulesCommand.java` (delegates core `BuildModulesCommand.processing()` verbatim, then `SpringRuntimeModule.rebuildConfigurationModules()`, then always-on perf-cache invalidation, summary `Output.printSection("Infra-plane modules rebuild")`, `$ spring-restart` INFO advisory when `isRunning()`); `modules/SpringRuntimeModule.java` gained `rebuildConfigurationModules()` (under `lifecycleLock`: env refresh → `l2DataLoadController.loadEnvData()` → `clearSecrets()` → both-layer `reseedSecrets()` → `clearSecrets()`; envData failure aborts before clearing, reseed/trailing-clear failures carry honest partially-empty/stale-store recovery advice naming `$ rb-modules`/`$ spring-start`), non-final data-load controllers + `controllersEnvironment` identity capture + `refreshDataLoadControllersIfNeeded()` invoked at the top of `start()`, `restart()` and `rebuildConfigurationModules()` (3-arg test ctor leaves identity null → no refresh while no env module registered, injected fakes preserved); `repositories/implementations/Universal_RepositoryImpl.java` gained `public void resetPerformanceConfig()`; `tools/saved_entities/Saved{Configs,Services,ServiceReports,Tokens}.java` each gained `public static synchronized void resetPerformanceConfig()`; `setters/L1CommandSetter.java` gained `setModulesCommands` group (`terminal.replaceCommand("$ rb-modules", ...)` — core places the command in the TerminalModule ctor before L2 setters run); `commands/main/L1HelpCommand.java` gained a "Configuration" group with the `$ rb-modules` overlay note (Status group preserved). VAULT_USE gating inherited unchanged via the existing `reseedSecrets()`/`clearSecrets()` paths — no duplication. Env-identity audit: the only long-lived env captures are the two data-load controllers (MongoDBModule statics are fully overwritten by `MongoDBModule_EnvLoader` inside `loadEnvData()`; `InfraPlanePerformanceModule` is rebuilt+upserted by the same call and its consumers are the invalidated caches) — no other refresh hooks needed.

- spring-restart: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19, reviewer re-verified independently → exit 0).
- status-commands fix cycle: `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest=MongoStatusCommandTest` → Tests run: 8, Failures: 0, Errors: 0 (2026-12-19); `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0. Only `commands/status/MongoStatusCommand.java` and its test touched.
- status-commands: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19). Files: new `commands/status/MongoStatusCommand.java` + `commands/status/InfraPlanePerformanceStatsCommand.java`; `modules/SpringRuntimeModule.java` gained `public <T> ProcessingResult<T> getBean(Class<T>)` (null beanType/context-not-running → error results, `context.getBean` in try/catch); `setters/L1CommandSetter.java` gained `setStatusCommands` group (`$ mongo-status`, `$ iperf-stats`); `commands/main/L1HelpCommand.java` gained a "Status" group with both rows. mongo-status prints all MongoDBModule statics (flags/names only, no secrets), CLIENT_AVAILABLE + CONNECTION gated rows, and per-collection EXISTS/MISSING only when mongo enabled+loaded AND client available AND checkConnection passes — otherwise UNKNOWN (client down/no factory/exception) or SKIPPED (mongo disabled/not loaded), never MISSING on a down client. iperf-stats prints REGISTRATION (REGISTERED/NOT_REGISTERED via `ModuleManager.getModule`), ARE_SET, and the three knobs. Note: design §8's "error/null" getBean phrasing implemented as `ProcessingResult<T>` per repo discipline — rb-modules-app consumes via getSuccess()/getData().
- status-commands review (2026-12-19): reviewer re-ran `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (clean under `-Xlint:all -Werror`); full diff of the 5 touched files inspected; no secrets printed (flags/names/knobs only); UNKNOWN/SKIPPED/EXISTS/MISSING gating verified — client-down never reads MISSING; all degraded paths return degraded values, never throw; `getBean` null/wrong-type/inactive-context safe; registration + "Status" help group correct; diff scope clean. Verdict: APPROVED — `reviews/status-commands-review.md`. Non-blocking: design §8 said absent-factory collections "skipped" but UNKNOWN is used (safe direction, acceptance permits either); narrow MISSING-on-existence-check-exception window noted for docs.
- saved-entities-guards: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19). Reviewer re-ran the same command → exit 0.
- saved-entities-guards review (2026-12-19): guard verified before workload registration/run (no cache-emptying path on guard failure); conditions match design §3 incl. documented USE=true/client-build-failed residual; one-way `execution → modules` dependency confirmed (no cycle); QuickEntitiesAccess return-null contract and all callers unchanged; `purge()` byte-identical/RAM-only; diff scope clean. Verdict: APPROVED — `reviews/saved-entities-review.md`.
- mongo-setter-hardening: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19). Only `setters/MongoDBSetter.java` touched. Implemented: `mongoClient()` guards on `!WERE_LOADED || !MONGO_DB_USE`, null host/port, SSL-context failure (eager build, null → ERROR + null), `MONGO_DB_AUTH=true` missing any of 3 secrets → `LogStatus.SECURITY` error + null (never unauthenticated fallback), null credential → error + null, whole body try/catch → EXCEPTION + null; `mongoCollectionFactory(ObjectProvider<MongoClient>)` uses `getIfAvailable()` (null-safe against null bean); `MongoCollectionFactory` gained `isClientAvailable()` and `checkConnection()` (listDatabaseNames probe), null-client guards in `collectionExistenceCheck`/`getCollection`, missing collection INFO→WARNING, success branch → `successWithoutOutput`, all methods try/catch → ProcessingResult.
- mongo-setter-hardening review (2026-12-19): reviewer re-ran `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0; full diff vs HEAD inspected; all degradation paths verified null-returning with loud logs (incl. SECURITY for auth-secrets-missing, no unauth fallback); SSL password-missing guards before `KeyStore.load` with `Arrays.fill` wipes preserved; `ObjectProvider.getIfAvailable()` null-bean semantics confirmed; factory probes (`isClientAvailable`/`checkConnection`/`collectionExistenceCheck`/`getCollection`) null-safe with WARNING missing-collection + `successWithoutOutput` quiet success; normal-path `MongoClient` settings identical to HEAD. Verdict: APPROVED — `reviews/mongo-setter-review.md`. Non-blocking: pre-existing `} catch` same-line style, pre-existing double-log on existence-check exception, driver-forced String copies of user/db.
- repos-lazy-collections: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19, reviewer re-ran independently → exit 0). Only the 8 named files touched. Repositories `Configs_/Services_/ServiceReports_/Tokens_RepositoryImpl`: eager `COLLECTION` field replaced by `private final MongoDBSetter.MongoCollectionFactory FACTORY`; new private `collection()` helper null-guards `MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` + `<X>_COLLECTION_NAME` statics ("MongoDB configurations are not loaded.") then returns `FACTORY.getCollection(...)` directly; every public op resolves per call and propagates `ProcessingResult.error(collectionResult.getLog())` on failure — Universal_RepositoryImpl idiom; `ModuleManager.addModule` self-registration + `@SuppressWarnings("this-escape")` kept; Tokens `private static` COLLECTION dropped entirely. Services `Configs_/Services_/ServiceReports_/Tokens_Service`: `public final String dataBaseName/collectionName` captured-at-construction fields removed; `SecurityController.hasPermittionForActionInCollection` calls now read `MongoDBModule` statics inline per call (fail-closed via `ValidateAction.serviceToCollection` null guards, `security/ValidateAction.java:33-41`); grep verified no external consumers of the removed fields. Notes: no tests run (tests-runtime-hardening owns coverage); no commits made.

## Reviews

- 2026-12-19 — step reviewer (repos-lazy-collections, round 1):
  **APPROVED** — `reviews/repos-lazy-review.md`. All 8 acceptance points
  verified against the actual diff: 20/20 repo ops resolve via per-call
  `collection()` helper with `getSuccess()` guard and honest
  `ProcessingResult.error(collectionResult.getLog())` propagation;
  Tokens `static COLLECTION` dropped; 4 services read `MongoDBModule`
  statics inline per permission check (fail-closed via
  `ValidateAction.serviceToCollection` null guards); no external
  consumers of removed public fields; queries/validation/messages
  unchanged; self-heal property holds; compile exit 0 (reviewer-produced).
  Non-blocking: two pre-existing `LogStatus.INFO`-on-error oddities
  unchanged; per-call existence-probe cost documented for docs step.
  No re-review required.

- 2026-12-19 — critic-ecosystem (ecosystem/design correctness): CHANGES —
  verdict at `reviews/critic-ecosystem.md`. One required fix: append
  `clearSecrets()` after `reseedSecrets()` in `rebuildConfigurationModules()`
  (F1: secrets left populated breaks steady-state invariant + fill-if-absent
  staleness on later `$ spring-start`); three non-blocking observations.
  → F1 applied in revision round 1 (design §5, step acceptance, tests);
  F2/F3 documented as accepted cost/caveat; F4 kept as documented.

- 2026-12-19 — critic-rereview (focused re-check of round-1 findings):
  **APPROVED** — `reviews/critic-rereview.md`. All 10 verification items
  pass: F1 trailing `clearSecrets()` specified + test-pinned; L1HelpCommand
  in all three command steps' touches/outputs/acceptance; rl-* guard uses
  `MONGO_DB_USE && WERE_LOADED` with USE=true-client-failed residual
  declared; docs-registry touches enumerate ~28 files incl. root README.md
  and both known-issues; all 4 dropped sweep items have recorded
  dispositions; `$ mongo-status` UNKNOWN/SKIPPED specified + tested;
  self-heal test case named; untestable items declared
  documented-limitation; step DAG valid. Spot-checks against real code
  (MongoDBModule statics, EnvLoader validate, SpringRuntimeModule lock/
  secret ordering, L1HelpCommand groups) all accurate. No further
  critique round required.

- 2026-12-19 — reviewer (step spring-restart, round 1): **APPROVED** —
  `reviews/spring-restart-review.md`. All 7 verification items pass:
  restart() atomic under lifecycleLock with launchArgs snapshot before
  performStop nulls them; performStart/performStop are verbatim moves
  preserving start/stop semantics; WARNING-not-running degrades to
  start; stop/relaunch failures leave honest consistent states; command
  is an exact sibling-shaped thin adapter; `$ spring-restart`
  registered + help row present; compile exit 0 (reviewer-run);
  diff scope = the 4 declared files. Non-blocking: triple log line on
  successful restart; "restarted" message on degraded start.

- 2026-12-19 — reviewer (step docs-registry, round 1): **APPROVED** —
  `reviews/docs-registry-review.md`. Reviewer independently re-ran
  `bash tools/docs/check-docs.sh` → docs checks: OK (markdownlint 0/148,
  links OK, mermaid OK 16 blocks, freshness OK). Spot-verified claims
  against actual code: 22 registration calls (20 placeCommand + 2
  replaceCommand incl. `$ rb-modules` overlay) match `L1CommandSetter`;
  `$ mongo-status` spaced row labels + EXISTS/MISSING/UNKNOWN/SKIPPED
  gating match `MongoStatusCommand`; `$ iperf-stats` knobs and
  `$ spring-restart`/`$ rb-modules` semantics match the landed
  implementations (`SpringRuntimeModule.restart`/`rebuildConfigurationModules`,
  `InfraPlaneBuildModulesCommand`, `InfraPlanePerformanceStatsCommand`);
  lazy per-call `collection()` resolution, MongoDBSetter degraded mode,
  `SavedEntitiesExecutor.reload()` guard, QuickEntitiesAccess WARNING,
  non-`volatile` statics, and `WERE_LOADED=true`-on-`USE=false` all
  confirmed in source; every test class named in
  guarantees-registry.md exists; footers bumped on all touched evergreen
  pages (`docs/2.0.0/**` exempt); no secret leaks; diff scope docs-only.
  Non-blocking: two cosmetic line-ref/phrasing nits in
  mongo-collection-factory.md and command-naming.md. No re-review
  required.

## Publication record

- 2026-12-19 — initiative COMPLETE. All 10 steps APPROVED (docs-narrative
  round 1, `reviews/docs-narrative-review.md`). Split commits on `dev`:
  `960179a` code (23 files), `16f5cfc` tests (15 files, 217 tests green),
  `8a1b7f6` docs (58 files), `2b381c5` whitespace fix (CI "Check patch
  whitespace" failure on first push — one trailing-whitespace line in
  Tokens_Service.java). Pushed `dev`, CI run 50521540369 green
  (verify + docs + vuln scan). PR #16 merged to `main` as `fbee696`.
