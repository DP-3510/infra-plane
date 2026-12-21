# Research — infra-plane target repo (agent e97d386e)

Full report delivered by subagent; key evidence condensed. All paths relative to
/home/main/Projects/Repositories/own/apps/infra-plane.

## Startup & threading
- Main.java: main() → CoreBootstrapModule.start() → ModuleManager.initTerminal()
  (default daemonThread=true, ModuleManager.java:1126-1143) → L2AppStarterImpl
  → springBootStart(args) → clearSecrets() → terminal.start() → main exits.
- SpringApplication.run() does NOT block: returns ConfigurableApplicationContext
  after refresh; embedded Tomcat keeps running on its own non-daemon threads.
  Main.java:82 discards the returned context today.
- CRITICAL: all core threads are daemon (terminal-thread, execution workers,
  perf engines, watchdogs). Only Tomcat threads are non-daemon. Closing the
  context with no other non-daemon thread → JVM exits, terminal dies.
  Fix candidate: ModuleManager.initTerminal(false) (documented intent,
  ModuleManager.java:1123-1125).

## Command registration
- No additional_modules/ package; commands live in
  infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/
  (main/, entities/list/, entities/reload/, entities/purge/).
- Registration: setters/L1CommandSetter.java invoked from
  L2AppStarterImpl.java:74; per-group setXxxCommands(terminal) →
  terminal.placeCommand("$ name", new XCommand()). New group method needed.
- L1HelpCommand constructor holds commandGroups list (lines 22-46) — add entries.
- Contract: implements LxCommandInt, single public void processing() wrapped in
  try/catch → ProcessingResult.error(LogStatus.EXCEPTION, ...). Commands run on
  dedicated terminal-command-* threads — blocking close()/run() inside
  processing() blocks only that command thread.
- LxNonInteractiveCommandInt exists for long-running non-interactive commands.

## Spring context lifecycle
- No @PreDestroy/@PostConstruct/DisposableBean anywhere. Beans: 5 @RestController,
  6 @Service, 5 @Repository impls, MongoDBSetter @Configuration (@Bean MongoClient,
  @Bean MongoCollectionFactory, setters/MongoDBSetter.java:32-150) built from
  static MongoDBModule fields + WERE_LOADED flag.
- STALE TYPED-MODULE BUG: Configs_/Services_/ServiceReports_/Tokens_
  RepositoryImpl constructors call ModuleManager.addModule(X_RepositoryInt.class,
  this) — addModule is putIfAbsent (ModuleManagerModule.java:294-313). Second
  app.run() silently keeps OLD repository bound to closed MongoClient.
  Universal_RepositoryImpl does NOT self-register (lazy getModule path ~:386).
  Fix: ModuleManager.removeModule for the 4 types on spring-stop (or
  remove+add). QuickEntitiesAccess/SecurityController/SavedX.reloadAll heal once
  registrations are corrected.
- SECRETS WIPED: Main.clearSecrets() removes MONGO_DB_AUTH_DATA_BASE/_USER/_PWD,
  KEY_STORE_PWD, TRUST_STORE_PWD after first run (Main.java:85-94). Second run
  needs re-seed via L2DataLoadController.loadEnvSecrets()/loadRemoteSecrets()
  BEFORE app.run(), then clearSecrets() again after run() returns.
  MongoDBSetter builds credential only if secrets exist (lines 61-66);
  SslSetterModule reads KEY_STORE_PWD/TRUST_STORE_PWD via secretManager.use()
  (core SslSetterModule.java:39-51) — missing keys → broken SSL silently.
- SavedTokens/Services/Configs/ServiceReports static HashMap RAM caches are
  context-independent, survive restart (DB is truth). SavedTokens.performanceConfig
  volatile via ModuleManager — unaffected.
- Spring shutdown hook per context removed on close() — re-runs safe.
  context.close() → SmartLifecycle reverse order → bean destruction
  (MongoClient.close()).

## Config
- src/main/resources has ONLY infra-plane-version.properties. No application.*,
  no server.shutdown=graceful, no spring.lifecycle.timeout-per-shutdown-phase.
  Default shutdown is immediate → must set server.shutdown=graceful +
  spring.lifecycle.timeout-per-shutdown-phase via
  SpringApplication.setDefaultProperties(Map) inside springBootStart.
  Port/SSL applied programmatically by SslSetterModule (factory.setPort,
  core SslSetterModule.java:65).

## Tests / CI
- JUnit 5 (pom.xml:108-111), surefire 3.7.0 useModulePath=false (:206-213),
  -Xlint:all -Werror (:179-182). Tests under infra-plane/src/test/java/...
  incl. fakes (execution/ExecutionTestFakes.java), jcstress opt-in -Pjcstress.
  No Spring context tests exist; commands testable via plain JUnit + fakes.
- CI .github/workflows/ci.yml: verify job installs core snapshot then
  mvn -B -ntp -f ./infra-plane/pom.xml clean verify (:68); docs job runs
  bash tools/docs/check-docs.sh (:102); docs pages need Last verified footer.

## Env var conventions
- Values reach Spring via loaders/env/*EnvLoader + builders/env/modules/*
  into static module fields + LxSecretStoreInt; orchestrated by
  loaders/L2DataLoadController (loadEnvData/loadEnvSecrets/loadRemoteSecrets).
- New env var would need builder + L2DataLoadController wiring + docs page +
  every docker/env-presets/*/infra-plane.env entry. Simpler: hardcoded default
  or SpringApplication default property — plan decision.

## Restart hazards summary
1. JVM exit (daemon threads) — biggest risk.
2. Stale repository typed modules → dead MongoClient routing.
3. Secrets wiped → silent auth/SSL loss on second run.
4. SavedX caches + MongoDBModule statics + InfraPlanePerformanceModule persist OK.
5. SecurityController static-only; controllers/services rebuild cleanly.
