# Review — docs-10a (guides + operations)

- **Step:** docs-10a — guides + operations (split of docs-10)
- **Stage:** N4 docs parity
- **Review round:** r1
- **Date:** 2026-12-18
- **Verdict:** APPROVED

## Scope reviewed

7 new evergreen pages + index updates:

- `docs/guides/getting-started.md`
- `docs/guides/configuration.md`
- `docs/guides/integration/sdk-consumer.md`
- `docs/guides/integration/docker.md`
- `docs/operations/terminal.md`
- `docs/operations/known-issues.md`
- `docs/operations/platform-support.md`
- Index updates: `docs/guides/README.md`, `docs/guides/integration/README.md`,
  `docs/operations/README.md`, `docs/README.md` (IA rows + reading order),
  examples READMEs de-attributed.

## Evidence inspected (all produced by this reviewer)

### Commands run

- `bash tools/docs/check-docs.sh` → **EXIT 0** (82 files; markdownlint 0
  issues; check-links OK, 3 pre-existing KNOWN-VIOLATIONs for planned
  docs/2.0.0 pages; mermaid 15 blocks OK; freshness 45 scanned / 25
  exemptions / 0 warnings). NOTE: an earlier run during this review reported
  a transient `docs/service/security-model.md:234 → module-security.md`
  broken link; re-run passed — `docs/service/module-security.md` was being
  written concurrently by the in-flight docs-08b step (file mtime 08:25).
  Not a docs-10a defect.
- Full reads of all 7 new pages and the 4 updated index READMEs.
- Source verification in `infra-plane/src/main/java` and, read-only, core at
  `/home/main/Projects/Repositories/own/sdks/core/core/src/main/java` and the
  SDK repo at `/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`.

### Spot-checked claims (≥8 required; 14 verified)

1. **Infra-plane command count = 16** — `setters/L1CommandSetter.java`:
   1 `replaceCommand("$ help", L1HelpCommand)` (:63) + 15 `placeCommand`
   (`$ ls-`×5 :80-104, `$ rl-`×5 :120-140, `$ pg-`×5 :156-176). Matches
   terminal.md "16 registrations".
2. **Core built-ins = 28** — core `setters/CommandSetterModule.java`
   `setMainCommands` 7 (:82-89) + `setStatusCommands` 14 (:93-122) +
   `setModulesAndSecretsManagementCommands` 7 (:127-133); 28 `placeCommand`
   calls total incl. `$ help` (shadowed by infra-plane's replacement).
   terminal.md's 7/14/7 grouping and command names match verbatim.
3. **`/infra-plane/status` NPE claim — VERIFIED, doc is CORRECT (the key
   finding).** Chain verified end-to-end:
   - `services/Base_Service.java:13` dereferences
     `ModuleManager.getNetworkModule().APP_PORT` with no null check;
     `controllers/Base_Controller.java:19` returns `Base_Service.status()`.
   - core `MainModuleBuilder.java:28` parses `MAIN_MODULE_CORE_AUTO_START`
     with default `false`.
   - core `CoreStarterModule.java:~157-166`: when `mainModule.CORE_AUTO_START`
     is false the bootstrap returns early ("Core basic bootstrap completed.
     Full bootstrap is disabled.") BEFORE `buildAdditionalModules`.
   - `ModuleBuilderControllerModule.java:63-66`: `NETWORK_MODULE_KEY` is in
     `ADDITIONAL_MODULE_KEYS` (with vault/clients) — never built in Phase-1.
   - `ModuleManager.getNetworkModule()` (:255) → `getModule` returns null.
   - Therefore `Base_Service.status()` throws NPE → Spring maps to HTTP 500.
     Doc's documented finding is accurate, not a doc bug.
4. **Port claim — VERIFIED and subtle-correct.** core
   `setters/SslSetterModule.java:21-23` early-returns when
   `getNetworkModule() == null` and only calls `factory.setPort(APP_PORT)`
   (:65) when the module exists; `@ComponentScan` in `Main.java:21` picks it
   up. So without Phase 2 the API binds Spring `server.port` (8080); with
   `MAIN_MODULE_CORE_AUTO_START=true` it binds `MAIN_MODULE_APP_PORT`
   (default 8080, `NetworkModuleBuilder.java:26,63`). Matches
   getting-started/configuration/sdk-consumer/docker/platform-support.
5. **`MONGO_DB_USE=false` cannot boot — VERIFIED.**
   `MongoDBModule_EnvLoader.tryToLoad` (:39-92) accepts `false`, clears the
   9 dependent vars, returns success; `validate()` returns `true` early when
   `!MONGO_DB_USE` → `WERE_LOADED=true` (:149). `MongoDBSetter.mongoClient()`
   (:38-50) then builds `new ServerAddress(MONGO_DB_HOST=null,
   MONGO_DB_PORT=null)` → context cannot initialize. Doc's "not a run mode"
   claim is accurate.
6. **Mongo env group = 9 vars, all-or-nothing** — loader parses HOST, PORT,
   INFRASTRUCTURE_DATA_BASE_NAME, SERVICES_/CONFIGS_/
   SERVICES_REPORTS_/TOKENS_COLLECTION_NAME, MONGO_DB_AUTH (:51-62) and
   requires all `getSuccess()` in one `if` (:66-77). Matches
   getting-started's minimal env block and troubleshooting messages
   ("Failed to load MONGO_DB_USE configuration." :42, "Failed to load one or
   more MongoDB configurations." :91).
7. **Build/run commands — VERIFIED.** `infra-plane/pom.xml`: parent
   `spring-boot-starter-parent` 4.2.0 (:8-13), project version
   `2.0.0-beta-01-SNAPSHOT` (:17), `spring-boot-maven-plugin` repackage in
   lifecycle (:110), maven.compiler `[21,22)` (:126). No root aggregator —
   `mvn -f infra-plane/pom.xml` is correct. `Main.java:25-69` boot order
   matches doc exactly (CoreBootstrapModule `startTerminal(false)` →
   `initTerminal()` :42 → `L2AppStarterImpl` :44-45 → `springBootStart` :53 →
   `clearSecrets` :54/:85-94 wiping the 5 named keys → `terminal.start()` :63).
8. **Command descriptions verbatim** — `L1HelpCommand.java:22-46` strings
   match terminal.md tables exactly ("outputs saved services stored in
   RAM.", "reloads saved services from the database into RAM.", "purges
   saved services from RAM.", etc.).
9. **Execution-engine contract — VERIFIED.** `execution/SavedEntitiesExecutor.java`:
   `ENGINE_LOCK` static monitor (:49,63,104), success only on
   `WorkloadOutcome.COMPLETED` (:234), honest WARNING on drain-budget expiry
   pointing at `$ exe-status` (:232). Commands print `WORKLOAD_RUN_ID` +
   `TOTAL_ELEMENTS` (reload, e.g. `ReloadSavedServicesCommand.java:31-32`) or
   `PURGED_ELEMENTS` + `WORKLOAD_RUN_ID` (purge, e.g.
   `PurgeSavedServicesCommand.java:34-35`). `$ rl-entities`/`$ pg-entities`
   fan-out claim consistent with `ReloadSavedEntitiesCommand` /
   `PurgeSavedEntitiesCommand` structure.
10. **SDK pointer claims — VERIFIED against the real SDK repo**
    (`/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk`):
    `docs/guides/{getting-started,configuration}.md`,
    `docs/guides/integration/{access-policy,remote-config,remote-report,
    secrets-and-vault}.md`, `docs/2.0.0/usage/http-integration.md`,
    `docs/api/components/{InfraPlaneAdapter,RequestBuilders}.md`, README.md
    — all exist. Env family names (`INFRASTRUCTURE_SERVER_*`, `HAS_REMOTE_*`)
    confirmed in SDK `docs/guides/configuration.md`.
11. **Platform-support CI claims — VERIFIED.** `.github/workflows/ci.yml`:
    `verify` job `runs-on: ubuntu-latest`, temurin `java-version: '21'`,
    `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` (:51-56); `docs` job
    runs `bash tools/docs/check-docs.sh` (:90).
12. **`Universal_Controller` stale comment — VERIFIED.**
    `controllers/Universal_Controller.java:23` carries
    `// TEMPORALY NO SECURE LAYERS` (sic — source misspells "TEMPORARILY").
    known-issues.md documents it as stale with service-layer enforcement —
    accurate.
13. **Collection-existence claim — VERIFIED.** `MongoDBSetter` inner
    `MongoCollectionFactory.collectionExistenceCheck` (:160-169) +
    `getCollection` (:172-181) check `listDatabaseNames`/
    `listCollectionNames` and never create; matches docker.md and
    platform-support.md "provision beforehand" claims.
14. **Footers** — all 7 new pages end
    `**Last verified:** 2.0.0-beta-01 — 2026-12-18`; freshness gate passes.

### Scope / hygiene checks

- `git status` shows no ` M` modifications under `docs/2.0.0/` attributable
  to this step (its changes are `??` untracked / `RM` renames from earlier
  docs steps); the 7 pages and index READMEs are the only docs-10a outputs.
- Duplication handled sanely: evergreen `known-issues.md` /
  `platform-support.md` are adaptations that explicitly link back to the
  version-scoped `docs/2.0.0/` records rather than copying them;
  `configuration.md` defers tables to `reference/configuration/` (docs-11)
  instead of duplicating; `sdk-consumer.md` defers consumer detail to the
  SDK repo's own docs.
- All relative links in the 7 pages resolve (check-links green); anchors
  (`getting-started.md#phase-2-core-modules-...`,
  `reference/configuration/README.md#core-owned-variable-families-pointer-table`,
  `#secrets-handling`) verified present.

## Findings

**Blocking:** none.

**Non-blocking observations:**

1. `docs/operations/known-issues.md:74` quotes the source comment as
   `TEMPORARILY` while `Universal_Controller.java:23` actually reads
   `TEMPORALY` (source typo). Same misquote class already noted as
   non-blocking in the docs-07 review; harmless.
2. `docs/README.md` `service/` row still describes only docs-08a state
   ("security/secrets/saved-entities pages land in docs-08b/c") although
   docs-08b's three pages have since landed. docs-08b's own STATUS note
   flags this sweep as belonging to a later docs step (docs-10b
   reconciliation); not a docs-10a defect.
3. The `$ help` row inside the "Core built-in commands (28)" table lists a
   command infra-plane replaces — the doc itself explains the shadowing
   clearly, so this is presentation, not error.

## Acceptance criteria check (sections/04-docs-parity.md docs-10a block)

- getting-started, configuration, integration (SDK consumer + docker),
  terminal/`$`-commands page incl. core built-ins, known-issues,
  platform-support — all present. ✅
- New core built-ins (`$ env*`, `$ rb-*`, `$ exe-*`, `$ log-*`,
  `$ sec-stats`, `$ prf-stats`) enumerated in terminal.md. ✅
- Every page carries the `Last verified` footer; ≥5 factual claims per page
  re-verified (14 claims total, listed above). ✅
- `bash tools/docs/check-docs.sh` green — reproduced by reviewer, EXIT 0. ✅

## Recommendation

**APPROVED.** No further review pass required for docs-10a. Suggested
follow-ups for the orchestrator (not blocking): docs-10b should sweep the
`docs/README.md` service/ row and resolve the 3 KNOWN-VIOLATION planned-dir
links per its reconciliation scope.
