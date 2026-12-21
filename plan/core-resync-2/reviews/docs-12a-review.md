# Review — docs-12a (full evergreen docs gap scan)

- **Step:** docs-12a (N2, docs stage of `core-resync-2`)
- **Review round:** 1
- **Date:** 2026-12-18
- **Reviewer:** independent subagent
- **Verdict: APPROVED**

## Evidence inspected

Implementer report: `plan/core-resync-2/STATUS.md` agent note "docs-12a implementer".
Working-tree diff of the 9 claimed docs files (all inside evergreen `docs/` +
`plan/`; no `src/`, `docs/2.0.0/`, `expl/`, `docker/` edits by this step).

### Implementer fixes — independently re-verified against source

1. **`docs/api/components/auth-hash-support.md:10`** — `Parse.java:285` cite is
   correct: `public static ProcessingResult<String> toSha256(String input)` is
   at `core/core/src/main/java/io/github/dp3510/core/tools/Parse.java:285` @
   core `9a6d653` (verified `git rev-parse HEAD` = 9a6d653; line 306 is the
   `char[]` overload).
2. **`docs/api/components/performance-module.md:71`** —
   `Universal_RepositoryImpl.java:383-386` is the `// OTHER` marker + the
   3-line "resolves the infra-plane performance module once and caches it /
   resolve() is never called per request" comment block directly above
   `private InfraPlanePerformanceModule performanceConfig(` at :387. Accurate.
3. **`docs/guides/getting-started.md:40,162`** — "eight dependent variables"
   verified against `MongoDBModule_EnvLoader.java:51-73`: the all-or-nothing
   set is `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH`,
   `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_COLLECTION_NAME`,
   `CONFIGS_COLLECTION_NAME`, `SERVICES_REPORTS_COLLECTION_NAME`,
   `TOKENS_COLLECTION_NAME` = 8 (MONGO_DB_USE itself is the gate, not counted).
4. **`docs/reference/conventions/result-statuses.md:29-32`** — I re-ran the
   grep myself: `grep -rn "LogStatus\.<X>" infra-plane/src/main` yields
   ERROR 155, EXCEPTION 129, INFO 88, WARNING 51, SECURITY 49, MESSAGE 4,
   CORE 0 — exactly the documented counts.
5. **`docs/guides/integration/docker.md`** — full rewrite verified line-by-line
   against `docker/java-21/`: `eclipse-temurin:21-jre`, `user:
   "${UID:-1000}:${GID:-1000}"`, `tty`/`stdin_open`, 9 `env_file` entries all
   `required: false`, app+logs volume mounts, `${APP_NET_PORT:-8080}:
   ${CONTAINER_PORT:-8080}` port mapping, commented external-network
   ipv4 block, entrypoint `java ${JAVA_OPTS:-} -jar
   ${APP_DATA_PATH:-/app/data}/${JAR_NAME:-infra-plane-2.0.0-beta-01-SNAPSHOT.jar}`,
   `.env.example` present, and exactly 9 `infra-plane-env/*.env.example`
   groups (collections, execution, file-logging, infra-plane, main, mongodb,
   perf, secrets, vault). "17 infra-plane-owned variables" independently
   counted = 17 unique env names parsed by infra-plane loaders/builders
   (9 mongo/collection + 3 MONGO_DB_AUTH_* secrets + 3 INFRA_PLANE_* +
   2 ADDITIONAL_VAULT_*). `expl/environment/` lists the same 6 scenario files
   the page names.
6. **jcstress "in flight"→landed** — `src/test/java/.../jcstress/` contains
   `SavedEntitiesCacheStressTest.java`, `InfraPlanePerformanceModuleSecurityStressTest.java`,
   `JcstressQuietSink.java`; `docs/testing/guarantees-registry.md:65,88` and
   `docs/development/onboarding.md:85` now say "landed". feat-05 is APPROVED
   in `plan/core-2.0-release/STATUS.md`.
7. **`docs/guides/configuration.md:61`** — now reads
   `` `PERFORMANCE_MODULE_*` (2 vars), `PERF_*` (35 vars) `` matching
   `docs/reference/configuration/README.md:158-159` rows; Phase-1 total 93
   arithmetic unchanged and consistent.
8. **`docs/guides/integration/README.md:13`** — docker.md row now says
   "template landed (docker-02)". Correct (docker-02 DONE+APPROVED).

### Independent gap hunt on 4 pages (read fully, claims re-verified vs src)

- **`docs/api/interfaces/endpoints.md`** — endpoint census re-done: Base 1 +
  Services 5 + Configs 7 + ServiceReports 8 + Tokens 6 + Universal 10 = **37
  endpoints / 6 controllers** exactly as documented. `EndPointModule.ROOT_END_POINT
  = "/infra-plane"` verified. `Universal_Controller.java:23` class comment
  `// TEMPORALLY NO SECURE LAYERS` verified verbatim. Tokens
  `approve-access-to-end-point` headers `Token-Owner`/`Id` + query `endPoint`
  with `AuthHashSupport.hashHeaderValue(id,"id")` verified
  (`Tokens_Controller.java:100-116`). `ServiceReports_Service.fetchOwnedList`
  fallthrough verified (`:135-155`, always `error(SECURITY,"Access denied.")`;
  denial-by-`WARNING` at `:128` also verified).
- **`docs/service/security-model.md`** — all 8 `public static boolean`
  `SecurityController` guards enumerated and match source
  (`security/SecurityController.java:20-164`); `ValidateAction` has exactly 2
  helpers; `serviceToCollection` logs SECURITY on walk-miss while
  `serviceToServiceReport` returns `false` silently on absent id (verified
  `ValidateAction.java:80-102`); `hasAccessForServiceReport` chain order and
  `isAuthorizedTokenUsage` chain (tokenOwner never auth-checked) verified;
  `String.equals` non-constant-time compare at `SecurityController.java:101`
  verified; "innactive" log typo verified in source.
- **`docs/architecture/boot-sequence.md`** — `Main.main` flow verified
  (`Main.java:25-71`): `CoreBootstrapModule.builder().appVersion(
  InfraPlaneVersion.get()).environment(env).startTerminal(false)`,
  `initTerminal()` after core, `L2AppStarterImpl.processingWithResult()`,
  `springBootStart` (banner off, logStartupInfo off, root WARN), `clearSecrets()`
  removes exactly MONGO_DB_AUTH_{DATA_BASE,USER,PWD}+KEY_STORE_PWD+
  TRUST_STORE_PWD, terminal-null → shutdown(1). `L2AppStarterImpl` runs
  `TerminalProgressRunnerModule("l2-bootstrap", 4, ...)` with both MESSAGE
  milestones at :52/:77/:78. `loadRemoteData()` exists
  (`L2DataLoadController.java:73-75`) as a successful no-op and is never
  invoked — claim accurate. `L1CommandSetter.processing()` result discarded
  by starter (non-fatal) verified. `MongoDBSetter.mongoClient()` @Bean
  returns null + ERROR when `!MongoDBModule.WERE_LOADED` verified (:36-41).
- **`docs/reference/conventions/result-statuses.md`** — spot-checked ~15 line
  cites, all exact: `MongoDBModule_EnvLoader.java:42,47,88,91,146,153`;
  `L2AppStarterImpl.java:52,77,78`; `AdditionalSecrets_Loader.java:84` SECURITY
  + `:109` MESSAGE; `QuickEntitiesAccess.java:38` WARNING;
  `SavedServices.java:79`; `SavedEntitiesReloadTask.java:110,129,169`;
  `SavedEntitiesPurgeTask.java:99`; `SavedEntitiesExecutor.java:232`;
  `Universal_RepositoryImpl.java:206`; `Tokens_RepositoryImpl.java:70`;
  `L1CommandSetter.java:26,32,66`; `Main.java:66`;
  `L2DataLoadController.java:68`; `InfraPlanePerformanceModuleBuilder.java:56`
  (WARNING out-of-range); core `ProcessingResult.java:61-76` enum LogStatus.

### Stale-content sweep (independent grep, evergreen docs only)

- `in flight` / `planned` / `pending` / `feat-0` / `docs-0` / `unsynchronized`
  / `646502d` / `nine required` / `Configurations` / `additional_modules`:
  remaining hits are all legitimate — `docs/operations/examples/README.md` and
  `docs/guides/examples/README.md` "planned" rows correctly describe
  skeleton-only dirs; `docs/development/maintenance.md:155` describes the
  annotation convention itself; `docs/service/saved-entities.md:230` "feat-02c
  design note" refers to the landed Universal_RepositoryImpl design note
  (feat-02c APPROVED); `docs/development/versioning.md:28` "docs-06 through
  docs-11" is accurate adoption history (docs-12a/12b belong to
  core-resync-2, not the original population); `docs/operations/terminal.md:107`
  "in flight" is workload-concurrency prose; `docs/testing/guarantees-registry.md`
  feat-05/fix-01 tags are historical provenance, all landed.
- No `127`/`122`/`6ad3f52`/`9a6d653` stale counts in evergreen docs (only the
  two intentional `9a6d653` provenance cites).
- Implementer's deferred nit checked and **confirmed non-issue**:
  `docs/api/interfaces/repositories.md:96` Tokens `checkExistanceById` "same
  true/false-on-INFO shape" is literally accurate —
  `Tokens_RepositoryImpl.java:50-53` returns `success(INFO, false)` for
  not-found, identical to Services/Configs; only ServiceReports/Universal use
  the `error(INFO,false)` quirk their own rows document.

### Other spot checks

- `docs/operations/terminal.md` — "16 registrations" verified: exactly 16
  `placeCommand`/`replaceCommand` calls in `L1CommandSetter.java` (1 `$ help`
  replace + 5 ls + 5 rl + 5 pg); command class files all exist.
- `docs/guides/getting-started.md:70-72` — Phase-1 enumeration lists all 9
  `BASIC_MODULE_KEYS` (debugging, file-logging, main, performance,
  performance-tuning, execution, root-protection, security, progress —
  `ModuleBuilderControllerModule.java:55-65` @core 9a6d653); Phase-2 =
  network/vault/clients gated on `MAIN_MODULE_CORE_AUTO_START` (default false,
  `MainModuleBuilder.java:28`) — all accurate.
- `docs/README.md` IA table — every listed file/dir exists (checked all ~40
  linked paths incl. `api/components/*`, `reference/conventions/*`,
  `guides/integration/sdk-consumer.md`, `templates/subsystem-page.md`,
  `MIGRATION_MAP.md`, `DOCUMENTATION_STANDARDS.md`, `docs/2.0.0/README.md`,
  `docs/2.0.0/migration.md`, `docs/2.0.0/arguments/README.md`). Statuses
  ("partially populated … examples/ still planned") accurate.

### Verification command (run by reviewer)

- `bash tools/docs/check-docs.sh` → **EXIT 0** (markdownlint 0 issues / 93
  files, check-links OK, mermaid 16 blocks OK, freshness 50 scanned / 28
  exemptions / 0 warnings).

## Findings

None blocking. No missed gaps found in the sampled pages or the stale-content
sweep; the implementer's audit claims hold up under independent re-verification.

## Non-blocking observations

- `docs/guides/integration/docker.md` describes the compose entrypoint as
  `java ${JAVA_OPTS:-} -jar ...` while the compose file wraps it in
  `["sh","-c","java ..."]` — semantically identical, cosmetic only.
- Evergreen tree file count is 48 `.md` under the 9 purpose dirs + 3 root docs;
  implementer said "50 files" — consistent with the freshness lint's 50-file
  scan scope (2.0.0 pages are footer-exempt). No discrepancy that matters.

## Disposition

**APPROVED.** No further review pass required for docs-12a.
