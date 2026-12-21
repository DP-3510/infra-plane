# spring-lifecycle-commands — STATUS

STATUS: COMPLETED — all 6 steps DONE+APPROVED; awaiting publication decision

Initiative: add `$ spring-start` / `$ spring-stop` terminal commands to the
infra-plane L2 layer for runtime control of the embedded Spring Boot web
layer, with graceful shutdown (finish in-flight requests, refuse new ones)
and full relaunch support while core + terminal stay alive.

Work type: `impr`. Purpose branch: `dev`.

Target root (write): `/home/main/Projects/Repositories/own/apps/infra-plane`.
Authorized read-only roots: `/home/main/Projects/Repositories/own/sdks/core`
(core lifecycle/shutdown modules), `/home/main/Projects/Repositories/own/apps/quant-research-engine`
(command/terminal conventions reference).

User-confirmed decisions (intake):
- Stop = close Spring context only; core + terminal + all commands stay alive.
- Relaunch must be fully supported (`$ spring-start` after `$ spring-stop`).
- Graceful stop: wait for in-flight HTTP requests to finish, refuse new ones.
- Spring keeps auto-starting at boot; commands are for runtime control.
- Command names: `$ spring-start` / `$ spring-stop`.

## Initiative state

- Slug: `spring-lifecycle-commands`
- STATUS: IN_PROGRESS (approved by user 2026-12-19, critics APPROVED round 2)
- Current stage: COMPLETE — awaiting publication (split commits on dev per PLAN §13) REVIEWED: APPROVED → wave 2 ready
- Last updated: 2026-12-19

## Current stage summary

REVISION ROUND 1 complete (2026-12-19): both critic verdicts
(CHANGES_REQUESTED ecosystem, CHANGES completeness) folded into PLAN.md +
sections. Key revisions: (1) `start()` now reseeds BOTH secret layers in boot
order — core `DataLoadControllerModule` (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/
Vault) then `L2DataLoadController` (`MONGO_DB_AUTH_*`); (2) stale typed-module
cleanup is unconditional+idempotent in `stop()` AND runs on every `launch`
failure path; (3) `launchInitial` boot-failure contract specified — Main checks
`ProcessingResult`, calls `ShutdownControllerModule.shutdown(1)` (fail-fast
preserved), `clearSecrets()` skipped on failure (same as today); (4) wording
corrected — Spring Boot 4.2.0 already defaults GRACEFUL+30s, explicit pin kept
as drift protection; (5) docs step split into `docs-registry` (command-naming,
terminal, guarantees-registry, saved-entities, 2.0.0 components, operations
README, CHANGELOG) and `docs-narrative` (boot-sequence mermaid/phases,
architecture pages, getting-started×2, configuration, known-issues, 4 docker
READMEs) per the gap inventory.

Step decomposition now: 7 steps in 5 waves (holder-module → {main-wiring,
commands} → tests → {docs-registry, docs-narrative}). Open questions in
PLAN.md §14 shrank: timeout value nearly resolved (Boot 4.2.0 default =
pinned 30s; only confirm bound), naming, optional jcstress.

Next: focused re-check of critic findings 1-2 per completeness critic
("no full second critique round needed unless step boundaries change" —
docs split changed boundaries, orchestrator decides), then user approval →
implementation wave 1 (`holder-module`).

## Steps

| id | stage | state | agent | review | notes |
|----|-------|-------|-------|--------|-------|
| holder-module | implementation | DONE | implementer | APPROVED | SpringRuntimeModule + runner seam; TWO LxDataLoadControllerInt (core DataLoadControllerModule + L2); unconditional idempotent module cleanup. Files: modules/SpringRuntimeModule.java, modules/SpringApplicationRunnerInt.java, modules/SpringBootApplicationRunner.java. `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, zero warnings. Deviations: none material — runner catches Exception→null (holder launch also catches throw + null, both run removeStaleRepositoryModules); stop() captures wasRunning before close so a real stop reports MESSAGE/true not WARNING. Review: `reviews/holder-module-review.md` (round 1, APPROVED). |
| main-wiring | implementation | DONE | implementer | APPROVED | Main.java: initTerminal(false), holder bootstrap via addAdditionalModule + launchInitial, fail-fast shutdown(1) on any springBootStart failure, holder-owned clearSecrets only on success. File: Main.java only. `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, zero warnings under -Xlint:all -Werror. Minor deviation (logged): springBootStart now returns ProcessingResult<Boolean> and main() applies the same shutdown(1)+return check as the other bootstrap steps; addAdditionalModule returns boolean (checked, not ProcessingResult). No secret reseed on boot path. Review: `reviews/main-wiring-review.md` (round 1, APPROVED). |
| commands | implementation | DONE | implementer | APPROVED | SpringStart/SpringStopCommand + L1CommandSetter group + L1HelpCommand group. Files: commands/lifecycle/SpringStopCommand.java, commands/lifecycle/SpringStartCommand.java, setters/L1CommandSetter.java, commands/main/L1HelpCommand.java. `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, zero warnings. Deviations: holder resolved via static `SpringRuntimeModule.get()` (the designed accessor per commands.md), not `getAdditionalModules` cast; commands also null-check `stop()`/`start()` result before `getSuccess()` (defensive, matches repo caller pattern). Review: `reviews/commands-review.md` (round 1, APPROVED). |
| tests | tests | DONE | implementer | APPROVED | Files: modules/SpringRuntimeModuleTest.java (13 tests), commands/lifecycle/SpringLifecycleCommandsTest.java (6 tests). Covers all verification.md cases: stop-on-empty WARNING + idempotent cleanup, stop closes context + removes 4 typed repo modules, stop-twice benign, start-when-running rejection (no reseed/relaunch), BOTH-layer reseed order core env→core remote→L2 env→L2 remote→runner:run via two recording LxDataLoadControllerInt fakes + recording runner, clearSecrets after start + 5-key removal/empty-store tolerance, each of 4 reseed-step failures aborts before run(), launchInitial no-reseed + null-args→empty-args, throwing/null runner → cleanup + retryable, DEFAULT_PROPERTIES pin, 6-thread start/stop race serialized (maxConcurrentRuns==1), command null-holder + happy/failure paths. Fakes: GenericApplicationContext (no web server), hand-rolled controllers/runner, reused execution/Fake*Repository for typed-module assertions, ModuleManager.resetForTests() isolation. `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS, Tests run: 147, Failures: 0, Errors: 0 (was ~128). |
| docs-registry | docs | DONE | implementer | APPROVED | Files: docs/operations/terminal.md (18 registrations, initTerminal(false) note, Spring lifecycle subsection w/ verbatim help descriptions, quick-ref, footer), docs/reference/conventions/command-naming.md (5 setter groups, I2 `spring-` carve-out recorded as deliberate exception, I3/I6/I7 counts → 17 placeCommand/18 registrations, registry Spring lifecycle table, footer), docs/service/saved-entities.md (15 entity commands + 2 spring clarified, footer), docs/testing/guarantees-registry.md (16→18 row + 2 new rows: covered state-machine/concurrency, documented-limitation real-Tomcat-drain/JVM-keep-alive; coverage-gap bullet updated, footer), docs/2.0.0/components/README.md (L29→18, Main row initTerminal(false)/launchInitial, Spring lifecycle table row; version-scoped, no footer), docs/operations/README.md (terminal.md description + footer), CHANGELOG.md (Added `$ spring-start`/`$ spring-stop`; Changed `initTerminal(false)` non-daemon terminal). Verification: markdownlint 0 issues (148 files), check-links OK, check-freshness OK on all 6 evergreen touched files. `bash tools/docs/check-docs.sh` exits 1 ONLY on `docs/architecture/boot-sequence.md:18` mermaid parse error — that file is owned by the parallel docs-narrative step (mid-edit, not in my touch domain); re-run the gate after docs-narrative lands. |
| docs-narrative | docs | DONE | implementer | APPROVED | boot-sequence mermaid+phases, architecture pages, getting-started×2, configuration carve-out, known-issues, 4 docker READMEs. Review: `reviews/docs-narrative-review.md` (round 1, APPROVED). |

Waves: W1 = holder-module; W2 = main-wiring ‖ commands (disjoint touches);
W3 = tests; W4 = docs-registry ‖ docs-narrative (disjoint touches).

## Reviews

- 2026-12-19 — reviewer (docs-registry, round 1): **APPROVED** —
  `reviews/docs-registry-review.md`. All counts verified against landed code
  (18 registrations = 1 replace + 15 entity place + 2 spring place; 17
  placeCommand; five setter groups; verbatim help text at
  `L1HelpCommand.java:44-45`); guarantees-registry rows use valid Status
  vocabulary (`covered`, `documental-limitation`→`documented-limitation`);
  all five evergreen footers `2.0.0-beta-01 — 2026-12-19`;
  `docs/2.0.0/components/README.md` correctly footer-exempt (version-scoped).
  Reviewer independently ran `bash tools/docs/check-docs.sh` → **exit 0**
  (markdownlint 0/148, links OK, mermaid OK 16 blocks, freshness OK) — the
  earlier boot-sequence mermaid failure is resolved now that docs-narrative
  has landed. Non-blocking notes only (terminal.md table drops trailing
  periods consistent with page style; stale `Main.clearSecrets` refs in
  out-of-scope docs pages flagged for possible follow-up sweep).
- 2026-12-19 — reviewer (holder-module impl, round 1): **APPROVED** —
  `reviews/holder-module-review.md`. All acceptance criteria verified against
  real core/infra-plane APIs (DataLoadControllerModule + L2DataLoadController
  FQCNs/ctors, repository interface types, ModuleManager.removeModule,
  secret keys). Reviewer independently ran
  `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0. Non-blocking
  notes only (close-exception early return, launchArgs reset on stop,
  double null-secret-manager log).
- 2026-12-19 — critic (completeness + verification realism): **CHANGES** —
  `reviews/critic-completeness.md`. Blocking: docs step omits
  `docs/reference/conventions/command-naming.md` (canonical command registry,
  stale counts/prefix rules); `launchInitial` boot-failure contract
  unspecified (fail-fast vs. silent no-Spring boot). Minor: malformed
  `Last verified` example in verification.md; optional graceful-shutdown
  properties unit test.
- 2026-12-19 — critic (ecosystem correctness): **CHANGES_REQUESTED** —
  `reviews/critic-ecosystem.md`. Blocking: secret reseed misses core-loaded
  `KEY_STORE_PWD`/`TRUST_STORE_PWD` (needs `DataLoadControllerModule` in
  addition to `L2DataLoadController`); medium: stale typed-module cleanup on
  failed `spring-start`, and unspecified `launchInitial` boot-failure →
  `shutdown(1)` semantics; minor: Boot 4.2.0 already defaults
  `server.shutdown=graceful`/`30s` (wording fix only).
- 2026-12-19 — reviewer (main-wiring impl, round 1): **APPROVED** —
  `reviews/main-wiring-review.md`. Verified against real core APIs
  (`ModuleManager.initTerminal(boolean)` :1130, `addAdditionalModule` returns
  `boolean` :564, `CoreBootstrapModule` `startTerminal(false)` skips init so
  Main:42 is the sole init), holder `launchInitial` no-reseed contract, and
  `SpringRuntimeModule.get()` key parity with `ADDITIONAL_MODULE_KEY` for the
  commands step. Reviewer independently ran
  `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0. Non-blocking
  notes only (holder stays registered on boot failure before shutdown(1);
  new success log line).
- 2026-12-19 — reviewer (commands impl, round 1): **APPROVED** —
  `reviews/commands-review.md`. All acceptance criteria verified against
  real core APIs (`LxNonInteractiveCommandInt` FQCN + `processing()`
  signature, `ProcessingResult` success/WARNING semantics,
  `ModuleManager.getAdditionalModules` null-safety, `SpringRuntimeModule.get()`
  accessor). Reviewer independently ran
  `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0. Commands carry
  no Spring imports — safe while Spring is stopped. Non-blocking note:
  already-running `start()` path double-logs WARNING+ERROR (holder's
  approved behavior + spec skeleton).
- 2026-12-19 — reviewer (tests, round 1): **APPROVED** —
  `reviews/tests-review.md`. All 12 required cases from verification.md
  mapped to real-behavior assertions (exact reseed call sequence, 4×
  `getModule()==null` repo-module checks, `isActive()` context lifecycle,
  per-phase reseed failure aborts, launch-failure cleanup + retry,
  DEFAULT_PROPERTIES pin, 6-thread serialization race, command null-holder
  paths, 5-key clearSecrets). Reviewer independently ran
  `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS,
  `Tests run: 147, Failures: 0, Errors: 0`. Isolation via
  `ModuleManager.resetForTests()` + context close in teardown; no Mockito;
  test-only footprint. Non-blocking notes only (close-count phrasing,
  log-line vs no-throw assertion, four phases in one test method).
- 2026-12-19 — critic (focused re-check, round 2): **APPROVED** —
  `reviews/critic-rereview.md`. All round-1 findings verified resolved
  against real code (core `DataLoadControllerModule` API, boot order,
  `removeModule` idempotency, Main fail-fast contract, Boot 4.2.0 defaults,
  docs split disjoint + complete). Non-blocking notes only.

## Deviation log

- 2026-12-19 — main-wiring: `springBootStart` signature changed from `void` to
  `ProcessingResult<Boolean>`; the fail-fast `ProcessingResult.error` +
  `ShutdownControllerModule.shutdown(1)` + `return` now lives in `main()` as a
  third bootstrap check identical to core/L2 (previously the void method let
  exceptions propagate to main's catch). Reason: `launchInitial` returns
  `ProcessingResult` (never throws), so the error must be checked explicitly;
  keeping shutdown(1) in main preserves the exact pre-change fail-fast ordering
  and keeps Main minimal. Also: `ModuleManager.addAdditionalModule` returns
  `boolean` (not `ProcessingResult`) — checked as a boolean precondition.
  `holder.clearSecrets()` failure is treated as fatal (same as today's
  throwing `clearSecrets()` → main catch → shutdown(1)). Approved-by-plan:
  architecture-lifecycle.md component map shows Main checking the launch
  result; no user sign-off needed for internal structure.

## Verification evidence log

- 2026-12-19 — holder-module: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, no output (quiet), zero warnings under `-Xlint:all -Werror`. Acceptance self-check: `SpringBootApplicationRunner.DEFAULT_PROPERTIES` = `Map.of("server.shutdown","graceful","spring.lifecycle.timeout-per-shutdown-phase","30s")` (public static final); `start()` order = core env → core remote → L2 env → L2 remote → `runner.run` → `clearSecrets()`; `stop()` = conditional `close()` → unconditional `removeStaleRepositoryModules()` ×4 (`Configs_/Services_/ServiceReports_/Tokens_RepositoryInt`) → null ref; `launchInitial` = no reseed, error `ProcessingResult` never throws, cleanup on failure; all transitions under `synchronized (lifecycleLock)`, context field `volatile`.

- 2026-12-19 — commands: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, no output (quiet), zero warnings under `-Xlint:all -Werror`. Acceptance self-check: both commands `implements LxNonInteractiveCommandInt` (`io.github.dp3510.core.interfaces.commands`), single `public void processing()` with try/catch → `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [XCommand].", e)`; null holder → ERROR "Cannot proceed, spring runtime module [spring-runtime] is not registered."; `!getSuccess()` → "Cannot proceed, failed to stop/start the spring application context."; WARNING success results pass through untouched per commands.md decision. `setSpringCommands(terminal)` registered after purge group in `processingWithResult()` placing `$ spring-stop` then `$ spring-start` via `terminal.placeCommand`; `L1HelpCommand` gains "Spring lifecycle" group with the two entries after "Purge entities".

- 2026-12-19 — main-wiring: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, no output (quiet), zero warnings under `-Xlint:all -Werror`. Acceptance self-check: `ModuleManager.initTerminal(false)` at Main.java:46; `new SpringRuntimeModule(environment)` → `ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, ...)` (boolean-checked) → `launchInitial(args)` (no reseed — comment present) → `holder.clearSecrets()` only after launch success; any `springBootStart` failure → `ProcessingResult.error` + `ShutdownControllerModule.shutdown(1)` + `return` in main(); private `clearSecrets()` and old `springBootStart` body removed (SpringApplication/Banner/LxSecretStoreInt imports dropped; runner seam owns SpringApplication construction). Boot-failure semantics preserved: secrets NOT cleared on failure (clearSecrets skipped), fail-fast exit code 1.

- 2026-12-19 — tests: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS, `Tests run: 147, Failures: 0, Errors: 0, Skipped: 0` (13 new in SpringRuntimeModuleTest + 6 new in SpringLifecycleCommandsTest on top of ~128 existing). `mvn -B -ntp -f ./infra-plane/pom.xml -q test-compile` → exit 0, zero warnings under `-Xlint:all -Werror` (testCompile suppresses only `-Xlint:-processing` per pom). Coverage evidence: reseed order asserted as exact call sequence `[core:envSecrets, core:remoteSecrets, l2:envSecrets, l2:remoteSecrets, runner:run]`; each reseed-step failure asserted to abort with runner.runCount==0 and correct prefix of calls; launch failure (throw + null-context) asserts all four `Configs_/Services_/ServiceReports_/Tokens_RepositoryInt` modules removed via `ModuleManager.getModule==null` and a post-failure `addModule` returns true (no putIfAbsent residue); concurrency test asserts `maxConcurrentRuns==1` across 6 threads × 3 ops; `DEFAULT_PROPERTIES` asserted `graceful`/`30s`. No deviations from verification.md; `SpringBootApplicationRunner.DEFAULT_PROPERTIES` is `public` (not package-private as verification.md guessed) — test sits in the same package regardless.

- 2026-12-19 — docs-narrative: `bash tools/docs/check-docs.sh` → exit 0
  (markdownlint 0 issues / 148 files, links OK, mermaid OK 16 blocks,
  freshness OK). `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` →
  BUILD SUCCESS, `Tests run: 147, Failures: 0, Errors: 0`. Files changed:
  `docs/architecture/boot-sequence.md` (mermaid: `initTerminal(false)`,
  `$ spring-stop`/`$ spring-start` in placeCommand line, new
  `SpringRuntimeModule`/`SpringBootApplicationRunner` participants,
  context captured in holder, runtime-lifecycle Notes; Phase 0/1/2/3
  rewritten; failure-semantics table gained 4 runtime rows + boot-failure
  row), `docs/architecture/README.md` (L2 description + page table +
  footer), `docs/architecture/module-orientation.md` (`modules/` and
  `commands/` package rows, `ModuleManager` table: `removeModule` +
  additional-modules row, `Main.clearSecrets`→`SpringRuntimeModule.clearSecrets`,
  footer), `docs/2.0.0/getting-started.md` (feature bullet, startup-order
  sentence, `$ help` enumeration, `Main.clearSecrets`→holder; frozen tree,
  no footer), `docs/guides/getting-started.md` (boot order, `$ help`
  enumeration + web-layer bounce note, footer), `docs/guides/configuration.md`
  (`Main.java` line ref, loading-order step 5, runtime-change carve-out:
  secrets-only reseed — Vault-fetched values CAN change via `$ spring-start`,
  env snapshot + `MongoDBModule` statics + core module settings cannot;
  post-boot wipe → holder), `docs/operations/known-issues.md` (new
  "Graceful-shutdown timeout is a code default" + "Spring restart reseeds
  secrets but not configuration" entries, secrets-lifecycle wipe reference,
  footer), `docker/README.md`, `docker/development/README.md`,
  `docker/production-balanced/README.md`,
  `docker/production-memory-bound/README.md` (one-line web-layer bounce
  notes). Deviations/notes: (1) mermaid `<br/>` inside a sequenceDiagram
  Note is rejected by check-mermaid — split into two Note lines instead;
  (2) OUT-OF-SCOPE stale refs found but NOT touched (outside both docs
  steps' touches): `Main.clearSecrets` still referenced in
  `docs/service/secrets-management.md`, `docs/2.0.0/arguments/secrets/*.md`,
  `docs/2.0.0/arguments/core/README.md`, `docs/2.0.0/known-issues.md`,
  `docs/reference/configuration/README.md` — orchestrator may want a
  follow-up sweep; guarantees-registry.md refs belong to docs-registry.

- 2026-12-19 — docs-narrative review: reviewer independently ran `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 0/148, links OK, mermaid OK 16 blocks, freshness OK) — resolves the boot-sequence mermaid error docs-registry flagged. All load-bearing claims traced to code: `initTerminal(false)` non-daemon (`ModuleManager.java:1123-1145`), `launchInitial` no-reseed (`SpringRuntimeModule.java:89-110`), `reseedSecrets` secrets-only both layers in boot order (:192-218 — never `loadEnvData`/`loadRemoteData`), unconditional stale-module cleanup in `stop()`/`launch` failure paths, `DEFAULT_PROPERTIES` graceful+30s (`SpringBootApplicationRunner.java:19-22`), immutable env snapshot (`EnvironmentModule` unmodifiable copy of `System.getenv()`). Footers `2.0.0-beta-01 — 2026-12-19` on all 6 evergreen pages; `docs/2.0.0/` tree has no footer convention. FINDING for orchestrator: stale `Main.clearSecrets` refs confirmed in `docs/service/secrets-management.md`, `docs/2.0.0/arguments/secrets/*.md` (5 files), `docs/2.0.0/arguments/core/README.md`, `docs/2.0.0/known-issues.md`, `docs/reference/configuration/README.md` — all outside both docs steps' touches, need a follow-up sweep; `docs/testing/guarantees-registry.md:67,111` also still refs `Main.clearSecrets` and belongs to docs-registry (pending its review).
- 2026-12-19 — docs-narrative FOLLOW-UP SWEEP (orchestrator-requested after the two reviewer confirmations above): every remaining stale `Main.clearSecrets` reference fixed to `SpringRuntimeModule.clearSecrets` (holder module; invoked by `Main` after `launchInitial` and by `$ spring-start` after its both-layer reseed). Files changed: `docs/service/secrets-management.md` (inventory table ×2, mermaid node, post-launch wipe paragraph, footer→2026-12-19), `docs/testing/guarantees-registry.md` (security-guarantee row + coverage-gap bullet — the five-key removal is pinned by `SpringRuntimeModuleTest`, stated accurately), `docs/2.0.0/arguments/secrets/{MONGO_DB_AUTH_DATA_BASE,MONGO_DB_AUTH_USER,MONGO_DB_AUTH_PWD}.md` ("Removed…" line + Used-by table row → `SpringRuntimeModule.clearSecrets()`), `docs/2.0.0/arguments/secrets/{ADDITIONAL_VAULT_SECRET_PATH,ADDITIONAL_VAULT_SECRET_TOKEN}.md` (self-removal sentence), `docs/2.0.0/arguments/core/README.md` (post-boot wipe bullet), `docs/2.0.0/known-issues.md` (secrets-lifecycle section), `docs/reference/configuration/README.md` (loading-order step 5 + post-launch cleanup bullet; stale `Main.java:85-94` refs removed). Post-sweep grep for `Main.clearSecrets`/`Main.java:85-94`/`Main.java:25-69` across `docs/` → zero hits. `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 0 issues/148 files, links OK, mermaid OK 16 blocks, freshness OK). Footers: evergreen pages at `2.0.0-beta-01 — 2026-12-19`; frozen `docs/2.0.0/` pages carry no footers (unchanged). No code touched, no commits.
- 2026-12-19 — tests review: reviewer independently ran `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS, `Tests run: 147, Failures: 0, Errors: 0, Skipped: 0`; surefire output confirms `Tests run: 13` (`SpringRuntimeModuleTest`) and `Tests run: 6` (`SpringLifecycleCommandsTest`). Coverage map verified line-by-line against `sections/verification.md` required cases — all covered, none missing.

- 2026-12-19 — commands review: reviewer independently ran `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0, no output. Verified: `LxNonInteractiveCommandInt` at `core/.../interfaces/commands/LxNonInteractiveCommandInt.java:17` extends `LxCommandInt` (`processing()` void at :29); `ProcessingResult.error(WARNING)` → success=false vs `success(WARNING)` → success=true (`ProcessingResult.java:148-217`); `ModuleManager.getAdditionalModules` null-safe (`ModuleManager.java:560-562`); `git status` shows only in-scope files touched.

- 2026-12-19 — docs-registry review: reviewer independently ran `cd /home/main/Projects/Repositories/own/apps/infra-plane && bash tools/docs/check-docs.sh` → exit 0 (markdownlint 0 issues / 148 files; check-links OK 148 files; check-mermaid OK 16 blocks; check-freshness OK 50 files / 28 exemptions / 0 violations). Code cross-checks: `L1CommandSetter.java` placeCommand/replaceCommand counts = 17 place + 1 replace across 5 setter groups incl. `setSpringCommands` (:195-214); `L1HelpCommand.java:44-45` verbatim spring descriptions, group `"Spring lifecycle"` :51; `SpringRuntimeModule.java` lifecycleLock/volatile/reseed-order/unconditional cleanup/WARNING paths (:60-160); `SpringBootApplicationRunner.java:19-22` DEFAULT_PROPERTIES graceful+30s; `Main.java:42` initTerminal(false). Footers verified on all 5 touched evergreen pages; components/README exempt per check-freshness.py versioned-docs rule.

- 2026-12-19 — docs-registry: docs claims verified against landed code before writing — `L1CommandSetter.java:195-214` (`setSpringCommands`, `$ spring-stop` then `$ spring-start` via `placeCommand`), `L1HelpCommand.java:43-51` (verbatim descriptions "gracefully stops the embedded spring application context." / "relaunches the embedded spring application context." under "Spring lifecycle"), `SpringRuntimeModule.java` (lifecycleLock, volatile context, both-layer reseed order core env→core remote→L2 env→L2 remote, unconditional `removeStaleRepositoryModules` ×4 on stop + launch-failure paths, WARNING on already-stopped/running), `SpringBootApplicationRunner.java:19-22` (`DEFAULT_PROPERTIES` graceful + 30s, code default no env var), `Main.java:42` (`initTerminal(false)`). Checks: markdownlint-cli2 → `Summary: 0 issues in 0 files` (148 files); `check-links.py` → OK (148 files, 0 violations); `check-freshness.py` on the 6 touched evergreen pages → OK; `bash tools/docs/check-docs.sh` → exit 1 solely at check-mermaid on `docs/architecture/boot-sequence.md:18` (parallel docs-narrative file, mid-edit — outside this step's touch domain). No deviations from the assigned touches.

## Publication record

(none yet)

## Follow-up sweep (post-review)

- 2026-12-19 — stale `Main.clearSecrets` doc references swept across 11 docs
  files (secrets-management, guarantees-registry, 2.0.0 arguments×7,
  known-issues, reference/configuration) → `SpringRuntimeModule.clearSecrets`.
  check-docs.sh exit 0 after sweep.

## Publication record

- 2026-12-19 — 4 split commits on `dev`, pushed, PR #15 merged to `main` (`24022ac`) after green CI:
  - `f603af8` Added spring lifecycle commands with graceful context restart. (impl)
  - `de5d40c` Added spring lifecycle module and command tests. (tests)
  - `4069ec9` Updated command registry docs for spring lifecycle commands. (docs-registry)
  - `d7fcbb9` Updated architecture and guide docs for spring lifecycle commands. (docs-narrative)
