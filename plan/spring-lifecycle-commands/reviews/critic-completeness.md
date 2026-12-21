# Critic verdict — completeness + verification realism

- Lens: completeness + verification realism
- Plan reviewed: `plan/spring-lifecycle-commands/PLAN.md` (STATUS: DRAFT,
  last updated 2026-12-19) + `sections/{architecture-lifecycle,commands,verification}.md`
  + `research/{target-repo,ecosystem}.md`
- Verdict: **CHANGES**

## Findings (ordered by severity)

### 1. BLOCKING — docs step misses the canonical command-registry page

`docs/reference/conventions/command-naming.md` is the page that "owns the
infra-plane command registry" (its own header, line 3-9) and hard-codes claims
that become false the moment `spring-start`/`spring-stop` land:

- I3 (line ~44): "Commands exist for every combination of the three verbs ×
  five entities (**15 commands**), plus the `$ help` override." — count and
  verb-family model both break; `spring-` is a fourth prefix family.
- I6 (line ~53): "all **16 registrations** are non-interactive" — count wrong.
- I2/I7 (lines ~33-39, ~56-61): prefix families enumerated as `ls-`/`rl-`/`pg-`
  only; the new-command checklist routes everything into
  `commands/entities/<verb>/` + `setEntities*Commands` — neither applies to
  `commands/lifecycle/` + `setSpringCommands`.
- The "Command registry" table (from line ~73 onward) has no rows for the two
  new commands.

Plan §6 "Changed files" and the `docs` step `touches`
(`docs/operations/terminal.md`, `docs/operations/known-issues.md` only) omit
this page entirely. `check-docs.sh` will NOT catch the staleness (the page
keeps a valid footer), but the pipeline's docs-sync invariant — docs must
describe the landed code — is violated, and the page will actively assert a
wrong registry.

Required correction: add `docs/reference/conventions/command-naming.md` to the
docs step `touches` and acceptance; the step must update I2/I3/I6/I7 (or add
a scoped note for the `spring-` lifecycle family), add registry rows for
`$ spring-stop`/`$ spring-start`, and refresh its `**Last verified:**` footer.

Recommended same-step additions (smaller staleness, same concern):
- `docs/operations/README.md` (line ~10): the terminal.md row describes only
  "`ls-`/`rl-`/`pg-` commands … plus all 28 core built-ins" — should mention
  the spring lifecycle commands.
- `docs/guides/getting-started.md` (lines ~153-154): enumerates the
  INFRA-PLANE help section as "`$ ls-*`, `$ rl-*`, `$ pg-*`" — now incomplete.
- `CHANGELOG.md`: repo keeps a Keep-a-Changelog file with an Unreleased
  `2.0.0-beta-01` section; two new operator commands plus the
  `initTerminal()` → `initTerminal(false)` behavioral change are notable.
  Fold a changelog entry into the docs commit (or declare it a non-goal
  explicitly).

### 2. BLOCKING — boot-failure contract for `launchInitial` is unspecified

Today `springBootStart` throwing propagates to `Main.main`'s catch →
`ShutdownControllerModule.shutdown(1)` (`Main.java:74-77`, verified). Under
the plan, `launchInitial` returns `ProcessingResult` and `SpringBootApplicationRunner.run`
has no `throws`. Neither `architecture-lifecycle.md` nor the `main-wiring`
step states what `Main` does when `launchInitial`/`runner.run` fails at boot.
As written, an implementer could plausibly log the error and continue to
`terminal.start()` — the service would boot "successfully" with Spring down,
a silent behavior regression versus today's fail-fast.

Required correction: specify in `architecture-lifecycle.md` and in the
`main-wiring` acceptance that a failed initial launch preserves fail-fast —
e.g. `launchInitial` converts runner exceptions into an error
`ProcessingResult`, `Main` checks `getSuccess()` and calls
`ShutdownControllerModule.shutdown(1)` on failure (same as the existing
L2-failure path at `Main.java:44-49`). Also state explicitly whether
`launchInitial` clears secrets on the failure path (today `clearSecrets()` is
skipped when `springBootStart` throws — preserve or deliberately change, but
record the choice).

### 3. MINOR — verification.md footer example is malformed

`sections/verification.md:117` shows `**Last verified:** 2026-12-19`, but
`tools/docs/check-freshness.py` rule 1 requires
`**Last verified:** <version> — <YYYY-MM-DD>` (existing pages use
`2.0.0-beta-01 — 2026-12-18`). The docs-step acceptance ("accurate footer")
probably saves this, but fix the example so the implementer doesn't copy it.

### 4. MINOR (optional) — no automated assertion on graceful-shutdown properties

`server.shutdown=graceful` + `spring.lifecycle.timeout-per-shutdown-phase`
are set inside `SpringBootApplicationRunner` via `setDefaultProperties`; the
only verification is compile + manual runbook. A cheap unit test is feasible
(e.g. expose the properties map as a package-private constant/method on the
runner, or assert via a fake `SpringApplication` is not possible — so at
minimum a constant the test can read). Not blocking since the manual runbook
(step 9) covers real drain behavior, which unit tests cannot; consider adding
the constant-extraction test to the `tests` step for regression safety.

## What checks out (verified against the repos)

- **Step decomposition**: 5 steps, correct `depends_on` chain
  (holder-module → {main-wiring, commands} → tests → docs). W2 touches are
  disjoint (`Main.java` vs `commands/lifecycle/` + `setters/` +
  `commands/main/L1HelpCommand.java`). Each step is fresh-context sized with
  concrete inputs/outputs/acceptance. `L1HelpCommand` update and
  `L1CommandSetter` group registration ARE included (PLAN §6, commands step).
  Docker/env-presets/`expl/environment` correctly declared non-goal — verified
  no new env var is introduced (timeout is a `setDefaultProperties` constant).
- **User-requirement coverage**: graceful stop (`server.shutdown=graceful` +
  phase timeout, architecture §runner seam), refuse-new via Tomcat graceful
  semantics, relaunch via `start()` with secret reseed, all commands alive
  while Spring down (terminal is core-owned, independent of the context),
  auto-start preserved (`launchInitial` on the boot path). "Commands still
  work while Spring stopped" IS explicitly verified — manual runbook step 4
  (`$ ls-*` works, JVM stays alive) plus unit-level command tests.
- **Verification realism**: commands are exact and correct for this repo —
  `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` matches
  `.github/workflows/ci.yml:68`; `bash tools/docs/check-docs.sh` matches
  `:102`. Required test cases are complete: state machine via fake
  `AnnotationConfigApplicationContext`, double-start/double-stop guards,
  concurrent start/stop serialization (lock + `SavedEntitiesCacheConcurrencyTest`
  precedent exists at `tools/saved_entities/`), secret re-seed ordering via
  recording fake `LxDataLoadControllerInt`, stale-module cleanup via
  `ModuleManager.removeModule` assertions, `clearSecrets` five-key coverage,
  command null-holder path. Untestable-in-unit-test items (real Tomcat drain,
  JVM keep-alive via `initTerminal(false)`, boot auto-start) are honestly
  deferred to the manual runbook — appropriate.
- **API claims verified**: `ModuleManager.initTerminal(boolean)` at core
  `ModuleManager.java:1130` (daemon default `:1126-1128`, doc comment
  `:1123-1125`); `addAdditionalModule`/`getAdditionalModules`/
  `removeAdditionalModule` at `:556-588`; `removeModule(Class)` at `:526`;
  `getModule(Class)` at `:522`; `resetForTests()` re-seeds a fresh
  SecretManagerModule (per `MongoDBSecrets_EnvLoaderTest.java:28-34` comment);
  `LxDataLoadControllerInt.loadEnvSecrets/loadRemoteSecrets` exist (core
  `interfaces/environment/LxDataLoadControllerInt.java:45,54`);
  `LxSecretStoreInt.remove/exist` exist; `EnvironmentModule.of(Map)` at
  `tools/EnvironmentModule.java:55`; `L2DataLoadController implements
  LxDataLoadControllerInt` (`loaders/L2DataLoadController.java:20`);
  repository self-registration via putIfAbsent confirmed at
  `repositories/implementations/*_RepositoryImpl.java:31-37`;
  `Main.java` line refs accurate (`initTerminal()` :42, `springBootStart`
  :71, `clearSecrets` :85). `terminal.md` "16 registrations" → 18 arithmetic
  is consistent (15 entity commands + `$ help` replacement + 2 new).
- **Publication plan**: clean split — implementation (3 focused commits),
  tests, docs — on `dev`, never `main`, push/PR only on explicit request.
  No scope creep; non-goals are explicit and justified.

## Open questions / unverified assumptions

- Whether `$ rl-*`/`$ pg-*` commands fail cleanly (module-missing error vs.
  dead-client routing) after `spring-stop` is flagged in the runbook as
  "verify behavior and document" — acceptable, but the implementer should
  know `Universal_RepositoryImpl`'s lazy `getModule` path may produce a
  different error surface than the removed typed modules; runbook covers it.
- Plan open questions (timeout=30s, naming, jcstress) are properly deferred
  to the user; none block implementation structure.

## Required before approval

1. Add `docs/reference/conventions/command-naming.md` (+ recommended
   `docs/operations/README.md`, `docs/guides/getting-started.md`,
   `CHANGELOG.md`) to the docs step touches/acceptance (finding 1).
2. Specify the boot-failure contract for `launchInitial` in
   `architecture-lifecycle.md` and `main-wiring` acceptance (finding 2).
3. Fix the `Last verified` footer example in `verification.md` (finding 3).

After planner revision, a focused re-check of findings 1-2 suffices; no full
second critique round needed unless the revision changes step boundaries.
