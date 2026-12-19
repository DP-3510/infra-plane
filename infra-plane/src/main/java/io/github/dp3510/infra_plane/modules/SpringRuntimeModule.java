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
    private final LxDataLoadControllerInt coreDataLoadController;
    private final LxDataLoadControllerInt l2DataLoadController;
    private final SpringApplicationRunnerInt runner;
    private final Object lifecycleLock = new Object();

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

    // START
    public ProcessingResult<Boolean> start() {
        try {
            synchronized (this.lifecycleLock) {
                if (this.applicationContext != null && this.applicationContext.isActive())
                    return ProcessingResult.error(LogStatus.WARNING, "Spring application context is already running.");

                // secret reseed in boot order: core layer first
                // (KEY_STORE_PWD, TRUST_STORE_PWD, Vault coordinates),
                // then the L2 layer (MONGO_DB_AUTH_*)
                ProcessingResult<Boolean> reseedSecretsResult = reseedSecrets();
                if (!reseedSecretsResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload spring runtime secrets.");

                ProcessingResult<Boolean> launchResult = launch(this.launchArgs);
                if (!launchResult.getSuccess())
                    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to relaunch the spring application context.");

                clearSecrets();

                return ProcessingResult.success(LogStatus.MESSAGE, "Spring application context was relaunched.", true);
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting the spring application context.", e);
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

    private ProcessingResult<Boolean> removeStaleRepositoryModules() {
        try {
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
