# Critic verdict — completeness + verification realism + docs coverage

- Lens: completeness + verification realism + docs coverage
- Plan reviewed: `plan/runtime-resilience/PLAN.md` (STATUS: DRAFT,
  last updated 2026-12-19) + `sections/{design-decisions,step-decomposition,verification}.md`
  + `research/{gap-sweep,config-module-pattern}.md`
- Verdict: **CHANGES_REQUESTED**

All file:line evidence verified against the working tree on branch `dev`
(2026-12-19). Verification commands in `sections/verification.md` were
checked against `.github/workflows/ci.yml:65-68,102` and are accurate.

## Findings (ordered by severity)

### 1. BLOCKING — `L1HelpCommand` is touched by no step; `$ help` output goes stale

`commands/main/L1HelpCommand.java:22-51` hard-codes the INFRA-PLANE command
groups in its constructor (`listCommands`/`reloadCommands`/`purgeCommands`/
`springCommands` LinkedHashMaps → `Output.formatSection`). The plan adds three
new infra-plane commands plus changes `$ rb-modules` semantics, but NO step
lists `commands/main/L1HelpCommand.java` in `touches`/`outputs`:

- `spring-restart` step must add `[$ spring-restart]` to the `springCommands`
  group.
- `status-commands` step must add a group (or rows) for `$ mongo-status` and
  `$ iperf-stats`.
- `rb-modules-app` should decide whether the L1 help section notes that
  `$ rb-modules` now also rebuilds infra-plane config modules (core's own
  `HelpCommand` text at core `HelpCommand.java:55` still says "rebuilds core
  modules" — core is read-only, so the overlay command or L1 help is the only
  place to correct the operator-facing description).

`docs/testing/guarantees-registry.md:78` explicitly cites
`commands/main/L1HelpCommand.java` as registry evidence, so the docs steps
will also be verifying a page whose described behavior the code no longer
matches. Required correction: add `commands/main/L1HelpCommand.java` to the
`touches`/`outputs`/`acceptance` of `spring-restart`, `status-commands`, and
`rb-modules-app` (or a dedicated small step), and add a test assertion that
the help text contains the new command names (extend
`SpringLifecycleCommandsTest`-style coverage or a new help-command test).

### 2. BLOCKING — `rl-*` reload guard is insufficient for `MONGO_DB_USE=false`

Design §3 and the `saved-entities-guards` acceptance guard `reload()` on
`!MongoDBModule.WERE_LOADED` only. But `MongoDBModule_EnvLoader.validate()`
returns `true` early when `MONGO_DB_USE=false`
(`loaders/env/MongoDBModule_EnvLoader.java:100-101`), so `WERE_LOADED == true`
with all db/collection statics null — the exact case the plan itself
hardens in `mongoClient()` (design §2 adds a `MONGO_DB_USE` check for this
reason). Under the planned guard, `$ rl-*` with `MONGO_DB_USE=false` and
Spring running still passes the precondition → `SavedEntitiesReloadTask`
wipes the cache → every refetch fails through the new lazy-resolution path →
cache ends EMPTY — the silent-wrong-data defect this step exists to eliminate.

Required correction: the guard must check effective mongo availability, not
just `WERE_LOADED` — e.g. `Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE)
&& MongoDBModule.WERE_LOADED`, or better, probe the
`MongoCollectionFactory.isClientAvailable()` via
`SpringRuntimeModule.getBean(...)` when the context is running (falling back
to the statics check when it is not). Update design §3, the step acceptance,
and the `tests-runtime-hardening` case list (add: reload rejected when
`MONGO_DB_USE=false` even though `WERE_LOADED=true`).

### 3. BLOCKING — docs acceptance does not enumerate the resolved-issues and count changes; ~35 doc files carry claims that become false

Applying the prior initiative's docs-gap inventory thoroughness, the sweep
found these concrete stale-after-landing claims. The docs steps' `touches`
directory globs probably cover most files, but the acceptance criteria
("counts consistent", "no claim about unlanded behavior") never name the
resolved entries — a fresh-context docs agent can easily miss them:

**Resolved known-issues that MUST be removed/re-written (both files):**
- `docs/operations/known-issues.md:42-48` and `docs/2.0.0/known-issues.md:29-34`:
  "`$ rb-modules` does not cover the infra-plane performance module" —
  RESOLVED by `rb-modules-app`.
- `docs/operations/known-issues.md` ("`MONGO_DB_USE=false` is not a run
  mode") and `docs/2.0.0/known-issues.md`: `mongoClient()` no longer builds a
  client from cleared host/port — degraded mode instead.
- `docs/operations/known-issues.md` "Static MongoDB configuration holder"
  and "Spring restart reseeds secrets but not configuration" +
  `docs/2.0.0/known-issues.md` equivalents: §6 env-refresh makes "the env
  snapshot is immutable, env-sourced secrets are identical" FALSE —
  `$ env-edit` + `$ spring-start`/`$ rb-modules` now honor edited env.
  Runtime mongo config changes become possible via `$ rb-modules` +
  `$ spring-restart` (with the running-client caveat).

**Hard-coded counts that change (18→21 infra-plane registrations + 1 overlay):**
- `docs/operations/terminal.md:34` "Infra-plane commands (18 registrations)"
  → 21 (add `$ spring-restart`, `$ mongo-status`, `$ iperf-stats`;
  `$ rb-modules` is a `replaceCommand` overlay on a core command — the docs
  must state the counting convention: 21 infra-plane registrations + 1
  overlay replace). Also the "`$ rb-modules` limitation" section
  (terminal.md:220-231) and the quick-reference block (:240-250).
- `docs/testing/guarantees-registry.md:78` "exactly 18 infra-plane
  registrations ($ help replace + 5 ls-* + 5 rl-* + 5 pg-* + 2 spring-*)" →
  rewrite; add guarantee rows for lazy resolution, reload precondition,
  degraded mongo, restart atomicity, rebuild ordering.
- `docs/reference/conventions/command-naming.md:53` "17 `placeCommand`
  registrations total" → 20 placeCommand + 2 replaceCommand (`$ help`,
  `$ rb-modules`); prefix-family rules (:9, :34-47, :65-69, :123-134) need
  `mongo-status`/`iperf-stats` placement decided (new `mongo-`/`iperf-`
  families vs `-stats`/`-status` suffix convention — plan §14 leaves
  `mongo-status` naming open, so docs must follow the final decision).
- `docs/service/saved-entities.md:95` "17 `placeCommand`" count + rl-*
  precondition documentation.
- `docs/service/secrets-management.md:46,51,107,123-127` — document the new
  `$ rb-modules` clear-then-reseed path (different order than the
  post-launch wipe it describes).

**Internals/API docs describing changed code:**
- `docs/api/components/mongo-collection-factory.md` — new
  `checkConnection`/`isClientAvailable`, null-client semantics, WARNING/INFO
  log-level changes.
- `docs/api/components/universal-repository.md`,
  `docs/api/interfaces/{repositories,services}.md` — lazy per-call
  resolution; removal of the four services' `public final dataBaseName/
  collectionName` fields.
- `docs/api/components/performance-module.md:53` — "core's `$ rb-modules`
  iterates only its own fixed module-key lists" claim now false (overlay).
- `docs/architecture/module-orientation.md:122` — "not reachable via core's
  `$ rb-modules`" → now reachable via the infra-plane overlay.
- `docs/2.0.0/arguments/mongodb/MONGO_DB_USE.md:33-35`,
  `docs/guides/getting-started.md:56-61,169-177`,
  `docs/2.0.0/getting-started.md` — "cannot start without a MongoClient" /
  "not a supported run mode" claims become false.
- `docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_{DATA_BASE,USER,PWD}.md` —
  with `MONGO_DB_AUTH=true` the three secrets are now REQUIRED (missing →
  no client); check whether these pages say "optional".
- `docs/operations/README.md:10` ("the `spring-stop`/`spring-start`
  lifecycle pair"), `docs/guides/configuration.md:109`,
  `docs/reference/configuration/README.md:47`, `docs/README.md`,
  `CHANGELOG.md` (Keep-a-Changelog Unreleased section exists — new commands
  + behavior changes belong there).
- `docs/architecture/{boot-sequence,request-flow,saved-entities}.md`,
  `docs/service/{data-models,module-security,security-model}.md`,
  `docs/development/onboarding.md`, `docs/reference/conventions/
  result-statuses.md`, `docs/2.0.0/{components,arguments,migration,usage,
  platform-support}/**`, `docs/guides/{examples,integration}/**` — covered
  by the directory globs but should be spot-verified, not assumed clean.
- `docker/**/app-env/mongodb.{md,env}` (development, production-balanced,
  production-memory-bound, java-21 examples) and `expl/environment/
  *.env.example` — conditional on stale failure-mode comments; the plan
  already hedges this correctly.

**File-level gap:** root `README.md:38-41` enumerates the command surface
("`$ ls-*` … `$ rl-*` … `$ pg-*`, alongside the full core command surface")
and does not mention spring lifecycle or the new commands — it appears in
`sections/verification.md`'s candidate list but in NEITHER docs step's
`touches`. Add it explicitly.

Required correction: extend both docs steps' `acceptance` to (a) enumerate
the resolved known-issues entries that must be deleted or rewritten in BOTH
known-issues files, (b) state the registration-count convention
(21 + 1 overlay) and list every page carrying a hard-coded count, (c) add
`README.md` to `touches`, and (d) require the secrets-management and
mongo-status/degraded-mode narrative updates by name, not by glob.

### 4. HIGH — gap-sweep items silently dropped without a scope/non-goal decision

`research/gap-sweep.md` findings with no plan coverage and no non-goal
declaration:

- **`Saved* update()` no-op on absent key** (sweep §4; verified
  `tools/saved_entities/SavedTokens.java:124` `if (!tokens.containsKey(id))
  return;` and siblings): a newly placed entity is not cached until the
  next reload — silent eventual-consistency gap of the same family the
  initiative fixes. Either add to scope or declare a non-goal with
  rationale.
- **`removeStaleRepositoryModules` fragile coupling** (sweep §6: "new repo
  types must be added to the list — fragile coupling, needs
  comment/test"): plan keeps the method unchanged with no comment and no
  new test pinning the four-type list. Add a design note/test or declare
  deferred.
- **Repo-down vs permission-denied indistinguishable** in
  `SecurityController` (sweep §5/§7): observability item, undeclared.
- **`EndPointModule` commented-out `*_STATUS_ENDPOINT` constants and
  `Base_Controller` `/infra-plane/status` static-only payload** (sweep §7):
  arguably superseded by `$ mongo-status`, but should be declared cosmetic
  non-goal explicitly (the non-goals list names only three cosmetic items).
- `SavedEntitiesExecutor` static `REGISTERED_WORKLOADS` identity-check and
  `Universal_RepositoryImpl` non-registration were verified OK — correctly
  absent from scope.

Required correction: every sweep finding gets an explicit in-scope /
non-goal / deferred decision recorded in PLAN.md §3 or §14.

### 5. MEDIUM — `$ mongo-status` can report all collections MISSING while mongo is down

Design §2 makes `collectionExistenceCheck` return `false` on a null client,
and §8 has `$ mongo-status` print per-collection EXISTS/MISSING via that
method plus `CLIENT_AVAILABLE`/`CONNECTION` rows. With degraded mongo the
factory bean EXISTS (null client after the `ObjectProvider` change), so the
command would print `CLIENT_AVAILABLE=false` AND all four collections
`MISSING` — indistinguishable from "collections truly absent" and misleading
for the operator. Required correction: `$ mongo-status` must gate the
per-collection probe on `isClientAvailable()`/`checkConnection()` and print
`UNKNOWN`/`SKIPPED` (not `MISSING`) when the client is unavailable; update
design §8 and the `status-commands`/`tests-commands` acceptance.

### 6. MEDIUM — headline self-heal property lacks an explicit test case

The initiative's core user-confirmed decision is lazy per-call resolution
"self-healing when collections appear; no restart needed" (STATUS.md).
`tests-runtime-hardening` acceptance covers null-client/unavailable-factory
error paths but never names the self-heal scenario: mutate `MongoDBModule`
statics (or swap the resolved collection) between two calls and assert the
second call resolves the new name. Feasible without Mongo via a
`MongoCollectionFactory` subclass fake (class is non-final,
`MongoDBSetter.java:152-181`; ctor accepts a null `MongoClient`). Required
correction: add the self-heal case explicitly to acceptance.

### 7. MEDIUM — untestable items not honestly flagged

Unit tests cannot cover: a real `checkConnection()` probe against live
Mongo, the degraded-mode real context launch (beans wiring with null
`MongoClient`), the Vault-fetched rebuild path (`VAULT_USE=true` remote
secret fetch ordering), and `spring-restart` against a real Tomcat drain.
The plan should declare these as manual-verification /
`documented-limitation` guarantee rows (the guarantees-registry vocabulary
already supports this) rather than implying `clean verify` covers them.

### 8. LOW — `$ rb-modules` reseed-failure aftermath undocumented

`rebuildConfigurationModules` runs `clearSecrets()` BEFORE `reseedSecrets()`
(required to defeat fill-if-absent). If the reseed then fails (e.g. Vault
unreachable), the secret store is left partially empty until the next
reseed — a worse transient state than today. Design §5 should state this
honestly and the command's error should advise recovery (re-run `$ rb-modules`
or `$ spring-start`, which reseeds). Acceptable design trade-off; just
record it.

### 9. LOW — public-field removal on the four services is a signature change; record the decision

`services/{Configs,Services,ServiceReports,Tokens}_Service.java` `public
final String dataBaseName/collectionName` are removed (verified: no
in-repo consumers — controllers take names as `@RequestParam`;
`Universal_Service` is a separate bean; no repo tests reference them;
siblings consume REST only). Plan §1 asserts safety but the API-compat
gate wants this recorded as an explicit accepted decision. The repo has no
japicmp/baseline (checked `infra-plane/pom.xml`), so review is the only
gate — add a line to design §1 or PLAN §14 noting the public-field removal
is approved scope.

## What checks out (justification for the parts that are sound)

- **Step decomposition**: 10 steps are fresh-context sized; `depends_on`
  correctly serializes the shared files (`SpringRuntimeModule`,
  `L1CommandSetter`) — `status-commands → {mongo-setter-hardening,
  spring-restart}`, `rb-modules-app → {status-commands (getBean),
  repos-lazy-collections}`. Wave-1 `touches` are disjoint
  (`MongoDBSetter` / `SavedEntitiesExecutor`+`QuickEntitiesAccess` / 4 repos
  + 4 services). One grouped step for all 4 repos is acceptable — identical
  mechanical pattern; it is the largest step (8 files) but within one
  session. `tests-commands → tests-runtime-hardening` is conservative
  (disjoint test dirs) but harmless.
- **Ecosystem claims verified**: core `BuildModulesCommand.processing()`
  returns `void` (delegation approach correct); `BuilderRegistry` HTTP-client
  builders exclusion rationale verified
  (`ModuleBuilderControllerModule.java:536-545` per research, spot-checked
  pattern); `ModuleManager.setEnvironmentVariable` replaces the
  `LxEnvironmentInt` module (core `ModuleManager.java:290-307`) — the §6
  env-refresh is necessary and correctly designed; `stop()` nulls
  `launchArgs` (`SpringRuntimeModule.java:145`) so the restart arg-snapshot
  is required — design has it.
- **Uniform config-module treatment**: only two config modules exist
  (verified `modules/` listing); `MongoDBModule` → `$ mongo-status`,
  `InfraPlanePerformanceModule` → `$ iperf-stats` + both rebuildable via the
  overlay. `EndPointModule`/`SpringRuntimeModule` correctly excluded
  (constants/lifecycle holder, not env-config modules).
- **`$ rb-modules` VAULT_USE-honoring secret fetch**: clear-then-reseed +
  fill-if-absent defeat + `AdditionalSecrets_Loader.putSecrets` overwrite —
  verified against `L2DataLoadController.java:78-99` and
  `MongoDBSecrets_EnvLoader` gating; ordering envData→clear→secrets with
  abort-before-clear on envData failure is sound.
- **Verification commands**: `mvn -B -ntp -f ./infra-plane/pom.xml clean
  verify` and `bash tools/docs/check-docs.sh` match `ci.yml:65-68,102`
  exactly; core-install prerequisite noted; test conventions (JUnit5,
  hand-rolled fakes, `resetForTests`) match existing templates.
- **Scope/non-goals**: core-repo exclusion, no new env vars/collections/REST
  changes, `pg-*`/`ls-*` unguarded (RAM-only, reasoned), no auto-restart
  after rebuild (warn-only, open question §14) — all reasonable and declared.

## Required corrections summary

1. Add `L1HelpCommand` updates to the command steps (finding 1).
2. Fix the `rl-*` guard to cover `MONGO_DB_USE=false` (finding 2).
3. Enumerate resolved known-issues, hard-coded counts (21 + 1 overlay), and
   add root `README.md` to docs `touches`; name the must-update pages in
   acceptance (finding 3).
4. Record explicit scope/non-goal decisions for the four dropped sweep
   items (finding 4).
5. Make `$ mongo-status` distinguish client-down from collection-missing
   (finding 5).
6. Add the self-heal test case + honest untestable-items declaration
   (findings 6-7).

## Open questions / unverified assumptions

- `$ mongo-status` vs `$ mongo-stats` and `$ iperf-stats` naming remain open
  (PLAN §14) — docs-registry cannot finalize command-naming.md until these
  are decided; the plan correctly sequences docs after implementation.
- Whether `check-docs.sh` freshness lint requires `**Last verified:**`
  footer dates equal to the landing date — assumed per prior initiative
  convention; the docs steps already require footer updates.
