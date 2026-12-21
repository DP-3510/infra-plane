# Verification plan

Discovered from `.github/workflows/ci.yml`, repo `AGENTS.md`, and
`tools/docs/check-docs.sh`.

## Build + unit tests (CI `verify` job, ci.yml:65-68)

```bash
# core snapshot dependency must be installed first (ci.yml:65)
mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install -DskipTests

# infra-plane build + surefire tests + jcstress
mvn -B -ntp -f ./infra-plane/pom.xml clean verify
```

Run from repo root `/home/main/Projects/Repositories/own/apps/infra-plane`.
Note: `infra-plane/target/` and stray `jcstress-results-*.bin.gz` files
exist in the working tree — do not commit them.

## Documentation gate (CI `docs` job, ci.yml:102)

```bash
bash tools/docs/check-docs.sh
```

Every touched docs page must keep a `**Last verified:** 2.0.0-beta-01 —
<YYYY-MM-DD>` footer (per `docs/DOCUMENTATION_STANDARDS.md` and prior
initiative convention).

## Test conventions (existing, must be followed)

- JUnit 5, hand-rolled fakes only — NO Mockito
  (`commands/lifecycle/SpringLifecycleCommandsTest.java`,
  `modules/SpringRuntimeModuleTest.java` are the templates).
- `ModuleManager.resetForTests()` in `@BeforeEach`/`@AfterEach`; close
  every `GenericApplicationContext` the fake runner created.
- Command tests assert "no exception escapes `processing()`" plus state
  transitions; module tests assert `ProcessingResult` payloads,
  `LogStatus`, call ordering via recording fakes.
- jcstress scenarios exist under `src/test/java/.../jcstress/` — only
  needed if locks/shared state change semantics; the lifecycle lock is
  already covered by `concurrentStartAndStopTransitionsAreSerialized`.

## Docs sweep scope (mandatory full scan)

Touched behavior: 3 new commands (`$ spring-restart`, `$ mongo-status`,
`$ iperf-stats`), `$ rb-modules` overlay semantics (incl. the
clear→reseed→clear secret ordering), degraded mongo mode, rl-* reload
precondition (incl. `MONGO_DB_USE=false`), lazy collection resolution,
`L1HelpCommand` updates. Candidate stale claims — the docs steps'
acceptance enumerates the MUST-fix pages; this list is the sweep floor:

- `docs/operations/terminal.md` — registration count 18→21 + 1 overlay;
  `$ rb-modules` limitation section + quick-reference block.
- `docs/reference/conventions/command-naming.md` — 17→20 placeCommand +
  2 replaceCommand; `mongo-`/`iperf-` family placement.
- `docs/testing/guarantees-registry.md` — rewrite 18-registration row;
  new guarantee rows; `documented-limitation` rows for untestable items
  (real-Mongo probe, degraded launch, Vault path, Tomcat drain).
- `docs/operations/known-issues.md` + `docs/2.0.0/known-issues.md` —
  resolved entries: "$ rb-modules does not cover the infra-plane
  performance module", "MONGO_DB_USE=false is not a run mode", "Static
  MongoDB configuration holder", "Spring restart reseeds secrets but not
  configuration" (env-snapshot-immutable claim falsified by env-refresh).
- `docs/service/{saved-entities,secrets-management,module-security,
  data-models,security-model}.md`, `docs/service/README.md`.
- `docs/architecture/{README,module-orientation,boot-sequence,
  request-flow,saved-entities}.md` — boot sequence gains the rb-modules
  overlay + restart semantics.
- `docs/operations/{README,known-issues,platform-support}.md`,
  `docs/operations/examples/README.md`.
- `docs/guides/{getting-started,configuration}.md`,
  `docs/guides/{examples,integration}/`, `docs/guides/README.md`.
- `docs/2.0.0/**` (components, getting-started, known-issues,
  migration, usage, arguments — incl. `arguments/mongodb/MONGO_DB_USE.md`
  and `arguments/secrets/MONGO_DB_AUTH_{DATA_BASE,USER,PWD}.md`,
  platform-support).
- `docs/api/**` (mongo-collection-factory, performance-module,
  universal-repository, interfaces/{repositories,services}.md),
  `docs/development/**`, `docs/reference/**`.
- `docs/README.md`, `README.md` (root command-surface enumeration),
  `CHANGELOG.md` (Unreleased section).
- `docker/**/README.md` + `docker/**/app-env/*.env` comments if they
  describe mongo failure behavior.
- `expl/environment/*.env.example` — only if failure-mode comments are
  stale (no new env vars are introduced).

Untestable-by-unit-test items (must be declared documented-limitation /
manual verification, NOT implied covered by `clean verify`): real
`checkConnection()` probe against live Mongo, degraded-mode real context
launch with null `MongoClient`, `VAULT_USE=true` remote-secret rebuild
ordering, `$ spring-restart` against a real Tomcat drain.
