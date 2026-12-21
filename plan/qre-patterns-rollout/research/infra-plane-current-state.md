# RESEARCH — infra-plane current state & QRE-pattern applicability map

**Mandate/scope.** Current-state analysis of `/home/main/Projects/Repositories/own/apps/infra-plane` (Maven module `infra-plane/`, Spring Boot service) for the `qre-patterns-rollout` initiative; determine which QRE pattern groups map to a Spring Boot service. Read-only; all authorized roots inspected.

**Critical headline finding:** the working tree is **already post-migration** — `io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT`, Boot 4.2.0, Jackson 3 BOM, `io.github.dp3510.*` packages, `CoreBootstrap`, typed `ModuleManager.addModule`, `TerminalProgressRunner`, `Output.printSection` — yet `plan/core-alignment/STATUS.md` lists every step PENDING. The prior research artifact (`plan/core-alignment/research/infra-plane-current-state.md`, written against the pre-migration tree) is now largely stale on code facts, though its structural analysis still holds. This must be reconciled before planning (see §4).

---

## 2. Confirmed facts (path:line)

### 2.1 Architecture / entry point / layers

- **Entry point** `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java`:
  - `@SpringBootApplication` + `@ComponentScan({"io.github.dp3510.infra_plane","io.github.dp3510.core"})` (Main.java:20-21).
  - Boot order: `ModuleManager.getEnvironment()` → `CoreBootstrap.builder().appVersion(APP_VERSION).environment(env).startTerminal(false).build().start()` (Main.java:28-35) — L0 via CoreBootstrap, **not** `CoreStarter().processing()` and **no L1AppStarter** (infra-plane does not depend on the SDK; it IS the server).
  - `ModuleManager.initTerminal()` (:43) → `L2AppStarterImpl(environment).processingWithResult()` (:45-46) → `springBootStart(args)` (:54) → `clearSecrets()` (:55, removes MONGO_DB_AUTH_*/KEY_STORE_PWD/TRUST_STORE_PWD from SecretManager :86-95) → `terminal.start()` (:64) **after** `app.run()` returns.
  - Failure path: `ProcessingResult.error` + `ShutdownController.shutdown(1)` (:37-41, :48-52, :58-62).
  - Spring logs suppressed: `logging.level.root=WARN`, banner off (Main.java:74-82).
- **L2 starter** `additional_modules/L2AppStarterImpl.java`: implements `LxAppStarterInt` (:17); uses core `TerminalProgressRunner` over `initTerminalProgressController()` (:37-43) with a **4-step `l2-bootstrap`** progress (:45): env data → env secrets → remote secrets → `L1CommandSetter` (:53-74); banners `"<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>"` (:51, :76). `Environment` is constructor-injected with null→default fallback (:21-29) — same idiom as QRE's builders.
- **Data load controller** `additional_modules/AdditionalDataLoadController_Impl.java` implements `LxDataLoadControllerInt` (:16); `loadRemoteDataWithResult` is a stub returning success "no remote data is configured" (:49-51).
- **Package layout**: `controllers/` (6 `@RestController`), `services/` (6 `@Service`), `repositories/{interfaces,implementations}` (5 `*Int` + 5 `@Repository` impls), `models/{config,service,service_report,token}`, `security/` (SecurityController, ValidateAction), `tools/` (QuickEntitiesAccess + `saved_entities/Saved{Services,Configs,ServiceReports,Tokens}`), `additional_modules/` (configs, loaders/env+remote, setters, command tree).
- **Terminal commands**: 16 commands registered in `additional_modules/setters/L1CommandSetter.java:26-58` — `replaceCommand("$ help")`, `$ list-*`/`$ saved-*` pairs, `$ reload-*` ×5, `$ purge-*` ×5. The old `$ saved-cofngis` typo is **already fixed** (:34). No `-stats` commands exist.
- **Help**: `command/main/L1HelpCommand.java:48` already composes `helpCommand.fetchCommandText() + Output.formatSection("INFRA-PLANE commands", commandGroups)` and emits via `LogOutput.printCommandOutput` (:58) — QRE shape already adopted.
- **Output tool usage**: `Output.printSection` used in `SavedEntitiesListCommandBase` (:50,:69) and all 10 reload/purge commands (`:24`/`:25` in each). No `OutputStatus` tokens anywhere (grep: 0 hits) — rows are raw values, not LOADED/MISSING/etc.

### 2.2 ProcessingResult / style conformance

- `ProcessingResult<T>` is pervasive and is also the **REST response envelope**: every controller method returns `ProcessingResult<...>` (e.g., Universal_Controller.java:34-149), and repositories/services return it throughout.
- Security pattern matches DP-3510 exactly: `if (SecurityController.hasPermittionForActionInCollection(...)) return repository.x(...); return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");` (Services_Service.java:38-41, same shape in all service methods).
- Style-drift inventory: **no streams, no `var`, no `Optional`, no Javadoc, no Lombok, no records**. Only 2 lambdas in the entire tree — forced by Mongo driver's `applyToClusterSettings`/`applyToSslSettings` builder API (MongoDBSetter.java:47,:49). Anonymous `SecretManager.SecretAction` classes used for callbacks (:76-95) — conformant.
- Confirmed latent bug still present: `Tokens_RepositoryImpl.java:222` — `return ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.");` (error status on success).
- Misspellings preserved as required: `MongoDBConfgurations`, `AdditionalVautlSecrets_EnvLoader`, `checkExistanceById`, `hasPermittionForActionInCollection`.

### 2.3 Data access / bounded ops

- Raw `mongodb-driver-sync` via `MongoClient` (`com.mongodb.client.*`); **zero Spring Data usage** despite `spring-boot-starter-data-mongodb` still being a pom dep (pom.xml:55-58).
- `MongoDBSetter` `@Configuration` builds `MongoClient` + `MongoCollectionFactory` beans honoring SSL/mTLS through `NetworkConfigurations`+`SecretManager` (:36-148). `getCollection` checks DB/collection existence via `listDatabaseNames`/`listCollectionNames` on every call (:158-178) — 2 extra round trips per operation; also note domain repos resolve `COLLECTION` once in ctor (Services_RepositoryImpl.java:31) while Universal_RepositoryImpl resolves per call (:47).
- **Unbounded reads**: every domain repo + universal repo exposes `fetchAll()` → `COLLECTION.find().into(new ArrayList<>())` (Services_RepositoryImpl.java:149; Tokens_:103; Configs_:87; ServiceReports_:86; Universal_:150). `fetchAll` is wired to REST `GET /fetch-all` (Universal_Controller.java:76-84). `fetchManyById`/`existManyById`/`placeMany`/`replaceManyById`/`removeManyById` accept **caller-sized `List` bodies with no chunking/batch cap** (Universal_RepositoryImpl.java:82,:134,:188,:243,:295) — this is the exact seam where QRE's `ChunkedFetchSupport` idea maps (server side, not client side).
- **N+1/cache**: `QuickEntitiesAccess` is cache-aside over `Saved*` static maps (`QuickEntitiesAccess.java:31-43` etc.) via `ModuleManager.requireModule(Int.class)` (:21) — already on the new typed-module API. `Saved*` classes are unbounded `HashMap`s with 10-minute idle eviction on access (`SavedServices.java:19-30`); `reloadAll` iterates and refetches keys (:100-110).
- Security checks multiply fetches: `SecurityController.isAuthorizedTokenUsage` calls `fetchService`/`fetchToken` multiple times (:171-191); `approveServiceReportOwnerShip` rebuilds an id list each call (:49-53).

### 2.4 Security model

- Static `SecurityController` + `ValidateAction`; ownership checks via `QuickEntitiesAccess` (cache-first). Denials log `ProcessingResult.error(LogStatus.SECURITY, ...)` inside boolean checkers and services return `"Access denied."` — conformant.
- Controllers hash `Auth-Clear-Key` header via `Parse.toSha256(...).getData()` **without checking the result's success** (Universal_Controller.java:41,:51,:63…, all controllers) — unchecked `getData()` on a possibly-failed result.
- `Universal_Controller` comment at :24 — `// TEMPORALLY NO SECURE LAYERS` (service does check permissions, but the comment suggests the controller layer deliberately passes through).

### 2.5 Configuration / env vars

- `MongoDBConfgurations` — public static fields + `WERE_LOADED` (:8-25), populated by `MongoDBConfigurations_EnvLoader` which uses **`Environment.parseString/parsePort/parseBoolean`** (new-style, :40-62) with combined `getSuccess()` check (:64-73) + post-load `validate()` (:94-139). `MONGO_DB_USE=false` skips dependents (:44-48).
- Env vars owned by infra-plane: `MONGO_DB_USE/HOST/PORT/AUTH`, `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES/CONFIGS/SERVICES_REPORTS/TOKENS_COLLECTION_NAME`, `MONGO_DB_AUTH_DATA_BASE/USER/PWD` (MongoDBSecrets_EnvLoader), `ADDITIONAL_VAULT_SECRET_PATH/TOKEN` (AdditionalVautlSecrets_EnvLoader.java:29-30). Plus core-inherited vars (`CORE_AUTO_START`, network/SSL/keystore, vault, file-logging) via `CoreBootstrap`.
- **No `@Value`, `@ConfigurationProperties`, `application.properties`, `application.yml`, `src/main/resources`, or Spring profiles anywhere** — env config is 100% through core `Environment` + `SecretManager`. `EndPointConfigurations` is static final path constants (:9-87), not runtime config.
- `System.getenv` is never called directly; all loaders take `Environment` (injected ctor pattern).

### 2.6 Async/threading

- **None.** No `@Async`, `@Scheduled`, `Executor`, `Thread`, `BlockingQueue`, `CompletableFuture` in the service code (grep: only the 2 Mongo-builder lambdas). The only concurrency surface is Tomcat's request pool and the terminal thread. Nothing resembling QRE's bounded-queue writer exists or is currently needed.

### 2.7 Test infrastructure

- **Zero.** No `src/test`, no test deps in pom (pom.xml:38-59 — only core, jackson-databind, starter-web, starter-data-mongodb), no surefire/failsafe/jacoco config, no `dev_tests/`, no embedded/fake Mongo. `STYLE_GUIDE.md` §9 already prescribes JUnit-style tests and `-Werror`+jacoco — and contains a **copy-paste bug**: verification command says `mvn -B -ntp -f core/pom.xml clean verify` (STYLE_GUIDE.md:218) and §5-6 text refers to core as "the project being built" (:135-139).
- Verify command (CI, .github/workflows/ci.yml:50): `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` on Temurin 21, `git diff --check`; main-branch triggers only. Prerequisite not in CI: local `mvn install` of `io.github.dp-3510:core` snapshot (local-only artifact — core-alignment PLAN.md:41,175).

### 2.8 Dependencies vs QRE

- infra-plane pom.xml:15-17 `io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT`; parent `spring-boot-starter-parent:4.2.0` (:8-13); `core:1.5.1-beta-01-SNAPSHOT` (:39-43) — **identical versions to QRE**; jackson-bom 3.3.0 (:26-36); Java 21 (:22). No SDK dep (correct — infra-plane is the server), no market-data/quant SDKs. Diffs vs QRE: keeps `spring-boot-starter-data-mongodb` (unused — candidate for `mongodb-driver-sync`-only per core-alignment decision); no test/jacoco/enforcer/`-Werror` plugins (spring-boot-maven-plugin only, :61-67).

### 2.9 Relationship to plan/core-alignment

- `plan/core-alignment/` (STATUS: IN_REVIEW, plan approved through r3 critique) covers: repo skeleton mirror (root files — DONE on disk: README/CHANGELOG/LICENSE/STYLE_GUIDE/.github/docker|docs|expl READMEs exist), pom+package migration (DONE), bootstrap rewrite to CoreBootstrap (DONE), typed module registration (DONE for 4 domain repos; Universal excluded — confirmed no addModule in Universal_RepositoryImpl), Output/stats commands (PARTIALLY — printSection adopted, no OutputStatus/-stats commands), tests (NOT done — s06 steps), docker/docs/expl content (only placeholder READMEs), `replaceById` INFO-bug sweep (NOT done — still present).
- Overlap with qre-patterns-rollout: core-alignment already claims `-stats` commands, progress wiring, test infra (`InMemoryRepositories` against `*_RepositoryInt`), `INFRA_PLANE_TERMINAL_DAEMON`, docs. A qre-patterns initiative must **sequence behind or merge with** core-alignment; re-planning these items would duplicate ~60% of s03-s06 scope. Remaining unique qre scope: bounded remote ops (chunked fetch server-side), perf-config module (`INFRA_PLANE_*` knobs — e.g., Saved* cache TTL, list caps), dev-test pattern choice, `*RepositoryInt` service-injection seam.

---

## QRE-pattern applicability map

| QRE pattern group | Verdict | Reason (evidence) |
|---|---|---|
| Core Output status-dump commands (`printSection`+`OutputStatus`+`buildRows`) | **APPLIES-ADAPT** | Terminal exists and `printSection` already used (SavedEntitiesListCommandBase:50), but no `OutputStatus` tokens and no `*-stats` commands; core-alignment s04-02 already plans 6 stats commands — adopt `buildRows`/`OutputStatus` shape there, keyed to `MongoDBConfgurations.WERE_LOADED`, `Saved*` cache sizes, `CoreRuntimeStatus.capture()`. |
| Help composition (`formatSection` + L1 help extension) | **APPLIES-DIRECT (done)** | `L1HelpCommand.java:48` already does `fetchCommandText() + Output.formatSection("INFRA-PLANE commands", …)`; rename L1→app-prefixed naming is a core-alignment concern, not new work. |
| `CommandOutputFormatter`/`StrictTableRenderer`/inspection formatters | **NOT-APPLICABLE** | Domain output fits `OutputStatus` vocabulary; no signed-money/table needs; REST is the primary surface. |
| `TerminalProgressSupport` (non-fatal wrapper) | **APPLIES-ADAPT** | infra-plane chose core `TerminalProgressRunner` directly (L2AppStarterImpl:43-45) — the *other* sanctioned semantic (catalog §4: pick one consciously). Keep Runner; adopt the same support only if reload/purge commands need progress bars that degrade silently. |
| `ChunkedFetchInt`/`ChunkedFetchSupport` (bounded remote ops) | **APPLIES-ADAPT** | Client-side class is N/A (infra-plane is the server), but the *pattern* maps: `fetchAll`/`fetchManyById`/`placeMany`/`existManyById` are unbounded (`find().into()`, caller-sized lists — Universal_RepositoryImpl:134,:150,:188). Server-side need = request-size caps/pagination params + internal batched `$in` loops, not a copy of the class. |
| `*PerformanceConfigurations` + env builder + `resolve()` + module registration | **APPLIES-ADAPT** | No perf knobs exist today; candidate knobs: `Saved*` TTL (hardcoded `60_000*10`, SavedServices:24), list/`fetchMany` batch caps, `tryToClear` cadence. Use `INFRA_PLANE_*` env prefix, `public final` UPPER_SNAKE + `ARE_SET`, `Environment` ctor injection (idiom already present in loaders). |
| `AsyncSimulationArtifactWriter` (bounded queue + daemon) | **NOT-APPLICABLE** | Zero async persistence; Tomcat synchronous request handling is the model. Revisit only if an audit/write-buffer need appears. |
| RAM/streaming write-through-then-evict + `SimulationHistoryInt` | **APPLIES-ADAPT (idea only)** | `Saved*` caches already do idle eviction; missing pieces: no size bound (only time), no negative caching, `QuickEntitiesAccess` returns raw nulls. Adopt bounded-cache + negative-cache ideas, not the engine machinery. |
| `*Int` module architecture / `InMemoryRepositories` | **APPLIES-DIRECT (partially done)** | 5 `*RepositoryInt` exist; impls self-register via typed `ModuleManager.addModule` (Services_RepositoryImpl:32). Gap: services inject **impls** not interfaces (`private final Services_RepositoryImpl`, Services_Service:19-29) — blocks in-memory fakes; core-alignment s06-02a already targets this. |
| `dev_tests/` + `RunAllDevTests` + `<NAME>_DEV_TEST_OK` | **APPLIES-ADAPT** | Zero test infra. STYLE_GUIDE §9 prescribes real JUnit — choose deliberately: JUnit5 + in-memory `*RepositoryInt` impls (QRE InMemoryRepositories shape) fits the `mongodb-driver-sync` seam since `MongoCollectionFactory` is injectable; embedded Mongo possible but heavyweight. |
| Starter/command wiring (`L2AppStarter`+`LxCommandSetter`+kebab commands) | **APPLIES-DIRECT (done)** | `L2AppStarterImpl`+`L1CommandSetter` already follow the shape incl. hidden aliases (L1CommandSetter:29-46). Leftover: L1/L2 naming confusion vs its conceptual role as the ecosystem's server. |
| Remote statics (`public static` + `WERE_LOADED` + reload commands) | **APPLIES-DIRECT (done)** | `MongoDBConfgurations` statics + `WERE_LOADED` + `$ reload-*`/`$ purge-*`/`$ saved-*` commands already implement exactly this pattern locally. |

---

## 4. Contradictions, risks, open questions

1. **Plan/tree desync (biggest risk):** core-alignment STATUS says all steps PENDING, but pom/packages/bootstrap/Output/typed-modules on disk are already migrated. Either execution happened untracked, or the tree was migrated before the plan tree. Planners must diff `sections/01–07` expectations vs reality and mark which s-steps are already satisfied before any qre-patterns work sequences against them.
2. **STYLE_GUIDE.md is core's file** — still says "core is the project being built" (:135-139) and verify `-f core/pom.xml` (:218). Needs repo-local correction.
3. **Unchecked `Parse.toSha256(...).getData()`** in every controller — silent NPE/incorrect-hash path; sweep candidate.
4. **`ProcessingResult` is the REST wire envelope** — any change to envelope shape or `error(LogStatus.INFO)` semantics affects all SDK clients (core-alignment already flagged wire-compat as hard requirement).
5. **`spring-boot-starter-data-mongodb` is dead weight** — zero Spring Data usage; core-alignment chose `mongodb-driver-sync`-only; still in pom:55-58.
6. **Open questions:** Is `Universal_Controller`'s `// TEMPORALLY NO SECURE LAYERS` (:24) a deliberate contract for SDK callers or debt? Does the REST surface need a bounded-fetch contract (page/limit params) or is bounding purely internal? Is `INFRA_PLANE_TERMINAL_DAEMON` still wanted given `CoreBootstrap.startTerminal(false)` + post-run `terminal.start()`? Does QRE's dev-tests-over-JUnit choice conflict with STYLE_GUIDE §9's JUnit prescription — pick one.
7. **Access gaps:** none — all authorized roots readable; did not inspect orch/ (none on path), no secrets read.

## 5. Sources inspected

Target repo: pom, Main, L2AppStarterImpl, AdditionalDataLoadController_Impl, L1CommandSetter, MongoDBSetter, MongoDBConfgurations, EndPointConfigurations, all 3 env loaders (AdditionalVautlSecrets read; others indexed), L1HelpCommand, Universal/Base controllers, Services_Service, Services/Universal/Tokens repository impls, all `*RepositoryInt`, SecurityController, QuickEntitiesAccess, SavedServices, STYLE_GUIDE, README, ci.yml, docs/expl/docker READMEs. Plan trees: `plan/qre-patterns-rollout/{PLAN,STATUS,research/qre-pattern-catalog.md}`, `plan/core-alignment/{PLAN,STATUS,research/infra-plane-current-state.md}`. Greps: Output/formatSection, getenv/@Value/Environment, find()/fetchAll, streams/lambdas/Optional/var/Javadoc/lombok, @Async/Executor/Thread/BlockingQueue, addModule/requireModule/daemon/FILE_LOGGING.
