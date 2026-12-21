# Critic re-review — focused resolution check

- Lens: re-verification of round-1 findings only (ecosystem F1 + all
  completeness findings 1-9 + step-table consistency). No fresh review.
- Plan reviewed: `plan/runtime-resilience/PLAN.md`,
  `sections/{design-decisions,step-decomposition,verification}.md`,
  STATUS.md revision round 1 (2026-12-19), against
  `reviews/critic-ecosystem.md` and `reviews/critic-completeness.md`.
- Repo state: branch `dev`, working tree as of 2026-12-19.
- Verdict: **APPROVED**

## Finding-by-finding resolution

### 1. Ecosystem F1 (trailing `clearSecrets()`) — RESOLVED

- `sections/design-decisions.md` §5 step 2 (lines 245-260) now specifies
  `clearSecrets()` → `reseedSecrets()` → `clearSecrets()` again, with the
  required rationale: fill-if-absent defeat plus preservation of the
  boot/`start()` secrets-absent steady-state invariant
  (`Main.java:89-94`, `SpringRuntimeModule.start()` lines 71-79 —
  re-verified: `reseedSecrets()` at :71, `clearSecrets()` at :79).
- PLAN.md §8 (lines 194-198) and `rb-modules-app` acceptance
  (PLAN.md:326) state the same ordering; `tests-commands` acceptance
  (PLAN.md:364) explicitly asserts "the TRAILING clearSecrets too".
- The "secrets exist only transiently" invariant is preserved: verified
  no runtime secret consumer exists (critic-ecosystem evidence stands;
  `SslSetterModule`/`MongoDBSetter`/`CustomHttpClientBuilder` are all
  build-time consumers).

### 2. Completeness #1 (`L1HelpCommand` coverage) — RESOLVED

- `commands/main/L1HelpCommand.java` now appears in `touches`/`outputs`/
  acceptance of `spring-restart` (PLAN.md:290,292,296),
  `status-commands` (PLAN.md:306,308,312), and `rb-modules-app`
  (PLAN.md:322,324,331).
- PLAN.md §6 changed-files list (line 167) documents the file and the
  serialization rationale; `step-decomposition.md:5-7` chains it through
  the depends_on graph.
- `tests-commands` acceptance (PLAN.md:366) requires a help-text
  assertion via `L1HelpCommand.fetchCommandText()` covering all three new
  commands and the `$ rb-modules` overlay note — exceeds the reviewer's
  minimum.
- Verified `L1HelpCommand.java` exists with hard-coded
  `springCommands`/`listCommands`/etc. LinkedHashMap groups
  (lines 22-51), confirming the plan's claim that `$ help` text must be
  updated in code.

### 3. Completeness #2 (`rl-*` guard vs `MONGO_DB_USE=false`) — RESOLVED

- Guard now checks EFFECTIVE availability:
  `Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE) &&
  MongoDBModule.WERE_LOADED` (PLAN.md:279, design §3 lines 133-140).
  Verified against real code: `MongoDBModule.MONGO_DB_USE` is
  `public static Boolean` and `WERE_LOADED` is `public static boolean`
  (`modules/MongoDBModule.java:7,25`); `MongoDBModule_EnvLoader.validate()`
  indeed returns `true` early on `!MONGO_DB_USE`
  (`loaders/env/MongoDBModule_EnvLoader.java:98-101`), so the two-part
  check is correct and necessary.
- Residual declared: PLAN.md:279 and design §3 lines 141-148 + §9
  lines 378-380 state that USE=true-but-client-build-failed still passes
  the statics guard (factory bean unreachable until `getBean` lands in
  wave 3) as a documented limitation. Honest and correctly scoped.
- Test coverage added: `tests-runtime-hardening` acceptance (PLAN.md:348)
  requires the `MONGO_DB_USE=false`-with-`WERE_LOADED=true` rejection case.

### 4. Completeness #3 (docs touches enumeration) — RESOLVED

- `docs-registry` `touches` (PLAN.md:376) is now an explicit ~28-file list
  including root `README.md`, `CHANGELOG.md`, BOTH known-issues files
  (`docs/operations/known-issues.md`, `docs/2.0.0/known-issues.md`), all
  count pages (`terminal.md`, `command-naming.md`,
  `guarantees-registry.md`, `saved-entities.md`,
  `secrets-management.md`), and the internals pages
  (`mongo-collection-factory.md`, `universal-repository.md`,
  `performance-module.md`, `module-orientation.md`,
  `interfaces/{repositories,services}.md`).
- Acceptance (PLAN.md:380-391) names the resolved known-issues entries
  that must be deleted/rewritten in both files, the 21+1-overlay counting
  convention, the secrets-management narrative, the
  MONGO_DB_AUTH secrets-required pages, and the getting-started
  "cannot start without MongoClient" fixes — all reviewer-named items
  present.
- `docs-narrative` retains directory globs for the sweep floor, with
  "spot-verify, not assume clean" acceptance — appropriate.

### 5. Completeness #4 (dropped sweep items) — RESOLVED

Every sweep finding now has a recorded disposition in PLAN.md §3
(non-goals, lines 57-72) and §14:

- `Saved* update()` no-op on absent key → explicit deferred follow-up
  with rationale (behavioral contract change, separable concern).
- Repo-down vs permission-denied indistinguishability → deferred
  observability item, out of scope.
- `EndPointModule`/`Base_Controller` static-only status → declared
  cosmetic non-goal, superseded by `$ mongo-status`.
- `removeStaleRepositoryModules` fragile coupling → NOT deferred: coupling
  comment rides along in `spring-restart` (design §4 lines 199-203,
  step acceptance PLAN.md:296) at zero cost.

### 6. Completeness #5 (`$ mongo-status` UNKNOWN/SKIPPED) — RESOLVED

- PLAN.md §10 (lines 213-215): per-collection rows print `UNKNOWN`/`SKIPPED`
  when the client is down, never `MISSING`.
- `status-commands` acceptance (PLAN.md:310) and design §8 (lines 349-356)
  gate the probe on `isClientAvailable()`/`checkConnection()`.
- `tests-commands` acceptance (PLAN.md:365) requires the client-down case
  asserting UNKNOWN/SKIPPED.

### 7. Completeness #6 (self-heal test case) — RESOLVED

- `tests-runtime-hardening` acceptance (PLAN.md:346) names the self-heal
  scenario explicitly: mutate `MongoDBModule` statics (or swap via a
  non-final `MongoCollectionFactory` fake) between two calls and assert
  the second call resolves the new name — the headline user-confirmed
  property is now testable-pinned.

### 8. Completeness #7 (untestable items flagged) — RESOLVED

- Design §9 (lines 394-399) declares the four untestable-by-unit-test
  items (real `checkConnection()` probe, degraded-mode context launch,
  `VAULT_USE=true` rebuild path, real Tomcat drain) as
  documented-limitation/manual-verification.
- `verification.md:88-92` repeats the declaration; `docs-registry`
  acceptance (PLAN.md:382) requires `documented-limitation` guarantee
  rows in the registry.

### 9. Completeness #8/#9 (residual items) — RESOLVED

- Reseed-failure aftermath: design §5 (lines 266-270) + step acceptance
  (PLAN.md:328) state the partially-empty store honestly and require the
  error to advise recovery (re-run `$ rb-modules` or `$ spring-start`).
- Public-field removal API decision: design §1 (lines 59-61) + PLAN.md
  §14 item 6 record it as an explicit accepted API-compat decision.

## Spot-checks against real code (sampled)

- `modules/MongoDBModule.java:7-25` — statics are plain `public static`
  (non-volatile); `MONGO_DB_USE` is `Boolean`, `WERE_LOADED` is `boolean`.
  Plan's guard expressions and F3 non-volatile caveat (design §9) are
  accurate.
- `loaders/env/MongoDBModule_EnvLoader.java:98-101` — `validate()`
  early-returns `true` on `MONGO_DB_USE=false`; confirms both the
  `mongoClient()` guard fix and the rl-* two-part guard are necessary.
- `modules/SpringRuntimeModule.java:28,31,64-79,145,169,192,238` —
  `lifecycleLock`, `launchArgs` nulling on stop, `reseedSecrets`→`launch`
  →`clearSecrets` ordering, and arg re-store all match plan claims
  (restart arg-snapshot-before-stop ordering is required and specified).
- `commands/main/L1HelpCommand.java:22-51` — hard-coded command groups
  confirmed; new commands genuinely require code changes, not just docs.

## Step-table consistency

- Wave 1 (`repos-lazy-collections` ∥ `mongo-setter-hardening` ∥
  `saved-entities-guards`): disjoint touches — verified (repos+services /
  MongoDBSetter / executor+QuickEntitiesAccess).
- `spring-restart` (wave 2): touches SpringRuntimeModule, new command,
  L1HelpCommand, L1CommandSetter — no wave-1 overlap.
- `status-commands` (wave 3): depends on `mongo-setter-hardening`
  (needs `checkConnection`/`isClientAvailable`) and `spring-restart`
  (shared SpringRuntimeModule/L1CommandSetter/L1HelpCommand) — correct.
- `rb-modules-app` (wave 4): depends on `status-commands` (getBean) and
  `repos-lazy-collections`; its `Universal_RepositoryImpl`/`Saved*`
  touches do not collide with wave-1 repo/service files — the dependency
  is correctly labeled ordering hygiene.
- Tests (wave 5) and docs (wave 6) depend on all implementation steps;
  `docs-registry → docs-narrative` ordering is sound.
- `depends_on`/`touches` form a valid DAG; no cycles, no same-wave file
  conflicts.

## Open questions / unverified assumptions

- None blocking. The plan's own §14 open items (command naming vetoes,
  `pg-*` guard confirm, auto-restart follow-up, degraded-mode preference)
  are user-facing decisions correctly deferred to approval, not defects.
- STATUS.md contains a duplicated `## Reviews` heading (lines 52 and 73);
  cosmetic, pre-existing, noted for the orchestrator — not a plan defect.

## Verdict rationale

All 10 verification items pass: F1 is fixed with the invariant preserved
and test-pinned; every completeness finding 1-9 is resolved in plan text
with matching step acceptance and test coverage; spot-checked code claims
are accurate; the step DAG remains valid. No further critique round is
required for these lenses.
