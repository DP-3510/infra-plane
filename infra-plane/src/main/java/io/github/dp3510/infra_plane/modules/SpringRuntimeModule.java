package io.github.dp3510.infra_plane.modules;
// java
// mvn
import org.springframework.context.ConfigurableApplicationContext;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.loaders.DataLoadControllerModule;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.loaders.L2DataLoadController;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;

public class SpringRuntimeModule {

    public static final String ADDITIONAL_MODULE_KEY = "spring-runtime";

    // VARIABLES
    private LxDataLoadControllerInt coreDataLoadController;
    private LxDataLoadControllerInt l2DataLoadController;
    private final SpringApplicationRunnerInt runner;
    private final Object lifecycleLock = new Object();

    // the LxEnvironmentInt instance the two data load controllers were
    // built against; ModuleManager.setEnvironmentVariable replaces the
    // registered module, so a stale capture is detected by identity and
    // refreshed under the lifecycle lock
    private LxEnvironmentInt controllersEnvironment;

    private volatile ConfigurableApplicationContext applicationContext;
    private volatile String[] launchArgs;

    // CONSTRUCTORS
    public SpringRuntimeModule(
        LxEnvironmentInt environment
    ) {
        this(
            new DataLoadControllerModule(environment),
            new L2DataLoadController(environment),
            new SpringBootApplicationRunner()
        );

        this.controllersEnvironment = environment;
    }

    public SpringRuntimeModule(
        LxDataLoadControllerInt coreDataLoadController,
        LxDataLoadControllerInt l2DataLoadController,
        SpringApplicationRunnerInt runner
    ) {
        this.coreDataLoadController = coreDataLoadController;
        this.l2DataLoadController = l2DataLoadController;
        this.runner = runner;
    }

    // GETTERS & SETTERS
    public boolean isRunning() {
        ConfigurableApplicationContext context = this.applicationContext;

        return context != null && context.isActive();
    }

    // null-safe bean accessor for the running context; the mongo-status
    // command resolves the MongoCollectionFactory through it and the
    // rb-modules rebuild resets repository beans through it
    public <T> ProcessingResult<T> getBean(
        Class<T> beanType
    ) {
        try {
            if (beanType == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [bean type] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot get the spring bean because variable [bean type] is null.");
            }

            ConfigurableApplicationContext context = this.applicationContext;

            if (context == null || !context.isActive()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot get the spring bean [" + beanType.getName() + "] because the spring application context is not running.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot get the spring bean [" + beanType.getName() + "] because the spring application context is not running.");
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Spring bean [" + beanType.getName() + "] was retrieved.", context.getBean(beanType));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while getting the spring bean [" + beanType.getName() + "].", e);
        }
    }

    // START
    public ProcessingResult<Boolean> start() {
        try {
            synchronized (this.lifecycleLock) {
                ProcessingResult<Boolean> refreshResult = refreshDataLoadControllersIfNeeded();
                if (!refreshResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to refresh the data load controllers.");

                if (this.applicationContext != null && this.applicationContext.isActive())
                    return ProcessingResult.error(LogStatus.WARNING, "Spring application context is already running.");

                return performStart(this.launchArgs);
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting the spring application context.", e);
        }
    }

    // RESTART
    public ProcessingResult<Boolean> restart() {
        try {
            synchronized (this.lifecycleLock) {
                // env-edit freshness before any state change: a failed
                // refresh aborts the restart without touching the
                // running context
                ProcessingResult<Boolean> refreshResult = refreshDataLoadControllersIfNeeded();
                if (!refreshResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to refresh the data load controllers.");

                // snapshot before performStop nulls launchArgs; a null
                // snapshot means the holder was never launched, which
                // launch() treats as empty args
                String[] args = this.launchArgs;

                // a WARNING success payload means the context was not
                // running, so restart on a stopped holder degrades to a
                // start; only a real stop failure aborts the sequence
                ProcessingResult<Boolean> stopResult = performStop();
                if (stopResult == null || !stopResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to stop the spring application context before the restart.");

                ProcessingResult<Boolean> startResult = performStart(args);
                if (startResult == null || !startResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to relaunch the spring application context after the stop.");

                return ProcessingResult.success(LogStatus.MESSAGE, "Spring application context was restarted.", true);
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while restarting the spring application context.", e);
        }
    }

    public ProcessingResult<Boolean> launchInitial(
        String[] args
    ) {
        try {
            synchronized (this.lifecycleLock) {
                if (this.applicationContext != null && this.applicationContext.isActive())
                    return ProcessingResult.error(LogStatus.WARNING, "Spring application context is already running.");

                // the boot path performs no secret reseed: secrets were
                // loaded once by the core and L2 bootstrap and have not
                // been cleared yet
                ProcessingResult<Boolean> launchResult = launch(args);
                if (!launchResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to launch the spring application context.");

                return ProcessingResult.success(LogStatus.MESSAGE, "Spring application context was launched.", true);
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while launching the initial spring application context.", e);
        }
    }

    // STOP
    public ProcessingResult<Boolean> stop() {
        try {
            synchronized (this.lifecycleLock) {
                return performStop();
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while stopping the spring application context.", e);
        }
    }

    // OTHER
    public static SpringRuntimeModule get() {
        try {
            return (SpringRuntimeModule) ModuleManager.getAdditionalModules(ADDITIONAL_MODULE_KEY);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while getting the spring runtime module.", e);
            return null;
        }
    }

    public ProcessingResult<Boolean> clearSecrets() {
        try {
            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();

            if (secretManager == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, secret manager is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, secret manager is not available.");
            }

            secretManager.remove("MONGO_DB_AUTH_DATA_BASE");
            secretManager.remove("MONGO_DB_AUTH_USER");
            secretManager.remove("MONGO_DB_AUTH_PWD");

            secretManager.remove("KEY_STORE_PWD");
            secretManager.remove("TRUST_STORE_PWD");

            return ProcessingResult.success(LogStatus.INFO, "Spring runtime secrets were cleared.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while clearing the spring runtime secrets.", e);
        }
    }

    // CONFIGURATION REBUILD
    // invoked by the [$ rb-modules] overlay after the core module
    // rebuild; runs under the lifecycle lock so it serializes against the
    // secret operations of start/stop/restart
    public ProcessingResult<Boolean> rebuildConfigurationModules() {
        try {
            synchronized (this.lifecycleLock) {
                ProcessingResult<Boolean> refreshResult = refreshDataLoadControllersIfNeeded();
                if (!refreshResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to refresh the data load controllers.");

                // env data first: MongoDBModule statics are fully
                // overwritten and InfraPlanePerformanceModule is rebuilt
                // and upserted; a failure aborts before any secret is
                // cleared, leaving the store untouched
                ProcessingResult<Boolean> envDataResult = this.l2DataLoadController.loadEnvData();
                if (envDataResult == null || !envDataResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to rebuild the L2 environment data; the secret store was left untouched.");

                // clear -> reseed -> clear: the env secret loaders are
                // fill-if-absent, so clearing first lets env-edited
                // values overwrite; the trailing clear preserves the boot
                // invariant that the five spring secrets are absent at
                // steady state, otherwise a later [$ env-edit] +
                // [$ spring-start] would reuse the stale pre-edit values
                ProcessingResult<Boolean> clearBeforeReseedResult = clearSecrets();
                if (clearBeforeReseedResult == null || !clearBeforeReseedResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to clear the spring runtime secrets before the reseed.");

                ProcessingResult<Boolean> reseedResult = reseedSecrets();
                if (reseedResult == null || !reseedResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reseed the spring runtime secrets; the secret store may be partially empty, re-run [$ rb-modules] or [$ spring-start] to recover.");

                ProcessingResult<Boolean> clearAfterReseedResult = clearSecrets();
                if (clearAfterReseedResult == null || !clearAfterReseedResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to clear the spring runtime secrets after the reseed; the secret store may hold stale secret values, re-run [$ rb-modules] or [$ spring-start].");

                return ProcessingResult.success(LogStatus.MESSAGE, "Infra-plane configuration modules were rebuilt.", true);
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while rebuilding the infra-plane configuration modules.", e);
        }
    }

    // env-identity refresh: ModuleManager.setEnvironmentVariable replaces
    // the registered LxEnvironmentInt instance, so controllers built at
    // construction time would keep reading the stale environment; both
    // controllers are rebuilt only when the registered instance actually
    // changed. The 3-arg test constructor leaves controllersEnvironment
    // null and the refresh is skipped entirely while no environment
    // module is registered, so injected fakes keep working
    private ProcessingResult<Boolean> refreshDataLoadControllersIfNeeded() {
        try {
            LxEnvironmentInt currentEnvironment = ModuleManager.getEnvironment();

            if (currentEnvironment == null || currentEnvironment == this.controllersEnvironment)
                return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Data load controllers are up to date.", true);

            this.coreDataLoadController = new DataLoadControllerModule(currentEnvironment);
            this.l2DataLoadController = new L2DataLoadController(currentEnvironment);
            this.controllersEnvironment = currentEnvironment;

            return ProcessingResult.success(LogStatus.INFO, "Data load controllers were refreshed with the current environment.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while refreshing the data load controllers.", e);
        }
    }

    // LIFECYCLE HELPERS
    // both helpers run only under lifecycleLock (public start/stop and
    // restart hold it); they return honest state-aware results so callers
    // can compose them without re-locking
    private ProcessingResult<Boolean> performStart(
        String[] args
    ) {
        try {
            // secret reseed in boot order: core layer first
            // (KEY_STORE_PWD, TRUST_STORE_PWD, Vault coordinates),
            // then the L2 layer (MONGO_DB_AUTH_*)
            ProcessingResult<Boolean> reseedSecretsResult = reseedSecrets();
            if (!reseedSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload spring runtime secrets.");

            ProcessingResult<Boolean> launchResult = launch(args);
            if (!launchResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to relaunch the spring application context.");

            clearSecrets();

            return ProcessingResult.success(LogStatus.MESSAGE, "Spring application context was relaunched.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting the spring application context.", e);
        }
    }

    private ProcessingResult<Boolean> performStop() {
        try {
            ConfigurableApplicationContext context = this.applicationContext;
            boolean wasRunning = context != null && context.isActive();

            if (wasRunning) {
                try {
                    // graceful close: server.shutdown=graceful and
                    // spring.lifecycle.timeout-per-shutdown-phase are
                    // pinned default properties, so in-flight requests
                    // drain before the context finishes closing
                    context.close();
                }
                catch (Exception e) {
                    // the context field is kept so a retry can inspect
                    // or close it again; stale module cleanup is
                    // deferred to that retry because the context may
                    // still be alive
                    return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while closing the spring application context.", e);
                }
            }

            // unconditional and idempotent: also heals residue left by
            // a failed launch, where repository beans may have been
            // putIfAbsent-registered against an already closed
            // MongoClient
            ProcessingResult<Boolean> removeStaleResult = removeStaleRepositoryModules();
            if (!removeStaleResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to remove stale spring repository modules.");

            this.applicationContext = null;
            this.launchArgs = null;

            if (!wasRunning)
                return ProcessingResult.success(LogStatus.WARNING, "Spring application context is not running.", false);

            return ProcessingResult.success(LogStatus.MESSAGE, "Spring application context was stopped.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while stopping the spring application context.", e);
        }
    }

    private ProcessingResult<Boolean> reseedSecrets() {
        try {
            // core layer first: KEY_STORE_PWD, TRUST_STORE_PWD and Vault
            // coordinates are loaded only by core loaders
            ProcessingResult<Boolean> coreEnvSecretsResult = this.coreDataLoadController.loadEnvSecrets();
            if (!coreEnvSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload core environment secrets.");

            ProcessingResult<Boolean> coreRemoteSecretsResult = this.coreDataLoadController.loadRemoteSecrets();
            if (!coreRemoteSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload core remote secrets.");

            // L2 layer second: MONGO_DB_AUTH_* credentials
            ProcessingResult<Boolean> l2EnvSecretsResult = this.l2DataLoadController.loadEnvSecrets();
            if (!l2EnvSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload L2 environment secrets.");

            ProcessingResult<Boolean> l2RemoteSecretsResult = this.l2DataLoadController.loadRemoteSecrets();
            if (!l2RemoteSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload L2 remote secrets.");

            return ProcessingResult.success(LogStatus.INFO, "Spring runtime secrets were reloaded.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reloading the spring runtime secrets.", e);
        }
    }

    private ProcessingResult<Boolean> launch(
        String[] args
    ) {
        try {
            String[] effectiveArgs = args == null ? new String[0] : args;

            ConfigurableApplicationContext newContext = this.runner.run(effectiveArgs);

            if (newContext == null) {
                // same cleanup as the exception path: a failed launch can
                // leave repository beans registered against a closed
                // MongoClient
                removeStaleRepositoryModules();

                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, the spring application runner returned no application context.");
            }

            this.applicationContext = newContext;
            this.launchArgs = effectiveArgs;

            reportTransportTlsState();

            return ProcessingResult.success(LogStatus.INFO, "Spring application context was created.", true);
        }
        catch (Exception e) {
            // a late bean failure can leave the four repository beans
            // registered against a MongoClient that Spring Boot already
            // closed; clean the stale registrations so a retry is not
            // silently routed to the dead client
            removeStaleRepositoryModules();

            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while launching the spring application context.", e);
        }
    }

    // TRANSPORT TLS REPORT
    // runs on every successful launch (boot via launchInitial, plus
    // spring-start/restart): the core SslSetterModule customizes the
    // embedded Tomcat connector directly from NetworkModule.SSL_ENABLED,
    // so that flag IS the effective transport TLS state — no parallel
    // detector is invented here. The state is re-read per launch because
    // [$ rb-modules] can rebuild the network module with new env values
    private void reportTransportTlsState() {
        try {
            NetworkModule networkModule = ModuleManager.getNetworkModule();

            if (networkModule == null) {
                ProcessingResult.success(LogStatus.WARNING, "Transport TLS state cannot be determined because the core [NetworkModule] is not registered; the HTTP transport may be running without TLS.");
                return;
            }

            // MESSAGE, not INFO: the core DebuggingModule gates INFO
            // console output off by default, so an INFO line would be
            // invisible at boot; MESSAGE is the always-on informational
            // channel this codebase uses for lifecycle notices
            if (networkModule.SSL_ENABLED) {
                ProcessingResult.success(LogStatus.MESSAGE, "Transport TLS is enabled (SSL_ENABLED=true).");
            }
            else {
                ProcessingResult.success(LogStatus.WARNING, "Transport TLS is disabled (SSL_ENABLED=false); the HTTP transport is serving plaintext and credentials such as Auth-Clear-Key travel unencrypted.");
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reporting the transport TLS state.", e);
        }
    }

    private ProcessingResult<Boolean> removeStaleRepositoryModules() {
        try {
            // fragile coupling: this explicit list must name every
            // *_RepositoryInt bean type registered by the spring context;
            // a new repository type added later must be appended here or
            // its beans survive a context close and keep routing calls to
            // a dead MongoClient
            boolean anyRemoved = false;

            if (ModuleManager.removeModule(Configs_RepositoryInt.class))
                anyRemoved = true;

            if (ModuleManager.removeModule(Services_RepositoryInt.class))
                anyRemoved = true;

            if (ModuleManager.removeModule(ServiceReports_RepositoryInt.class))
                anyRemoved = true;

            if (ModuleManager.removeModule(Tokens_RepositoryInt.class))
                anyRemoved = true;

            return ProcessingResult.success(LogStatus.INFO, "Stale spring repository modules were removed.", anyRemoved);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing stale spring repository modules.", e);
        }
    }
}
