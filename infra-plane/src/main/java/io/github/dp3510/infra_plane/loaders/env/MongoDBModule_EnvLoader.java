package io.github.dp3510.infra_plane.loaders.env;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;

public class MongoDBModule_EnvLoader {

    private final LxEnvironmentInt environment;

    public MongoDBModule_EnvLoader() {
        this(ModuleManager.getEnvironment());
    }

    public MongoDBModule_EnvLoader(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    private void clearDependentModules() {
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;

        MongoDBModule.MONGO_DB_AUTH = null;

        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
    }

    private ProcessingResult<Boolean> tryToLoad() {
        ProcessingResult<Boolean> mongoDBUseResult = environment.parseBoolean("MONGO_DB_USE");
        if (!mongoDBUseResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR, "Failed to load MONGO_DB_USE configuration.");

        if (!mongoDBUseResult.getData()) {
            MongoDBModule.MONGO_DB_USE = false;
            clearDependentModules();
            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations loading was skipped because MongoDB usage is disabled.", true);
        }

        // network
        ProcessingResult<String> mongoDBHostResult = environment.parseString("MONGO_DB_HOST");
        ProcessingResult<Integer> mongoDBPortResult = environment.parsePort("MONGO_DB_PORT");

        // infrastructure
        ProcessingResult<String> infrastructureDBNameResult = environment.parseString("INFRASTRUCTURE_DATA_BASE_NAME");
        ProcessingResult<String> serviceCollectionNameResult = environment.parseString("SERVICES_COLLECTION_NAME");
        ProcessingResult<String> configsCollectionNameResult = environment.parseString("CONFIGS_COLLECTION_NAME");
        ProcessingResult<String> servicesReportsCollectionNameResult = environment.parseString("SERVICES_REPORTS_COLLECTION_NAME");
        ProcessingResult<String> tokensCollectionNameResult = environment.parseString("TOKENS_COLLECTION_NAME");

        // security
        ProcessingResult<Boolean> mongoDBAuthResult = environment.parseBoolean("MONGO_DB_AUTH");

        if (mongoDBHostResult.getSuccess() &&
            mongoDBPortResult.getSuccess() &&

            infrastructureDBNameResult.getSuccess() &&
            serviceCollectionNameResult.getSuccess() &&
            configsCollectionNameResult.getSuccess() &&
            servicesReportsCollectionNameResult.getSuccess() &&
            tokensCollectionNameResult.getSuccess() &&

            mongoDBAuthResult.getSuccess()
        ) {
            MongoDBModule.MONGO_DB_USE = true;

            MongoDBModule.MONGO_DB_HOST = mongoDBHostResult.getData();
            MongoDBModule.MONGO_DB_PORT = mongoDBPortResult.getData();

            MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = infrastructureDBNameResult.getData();
            MongoDBModule.SERVICES_COLLECTION_NAME = serviceCollectionNameResult.getData();
            MongoDBModule.CONFIGS_COLLECTION_NAME = configsCollectionNameResult.getData();
            MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = servicesReportsCollectionNameResult.getData();
            MongoDBModule.TOKENS_COLLECTION_NAME = tokensCollectionNameResult.getData();

            MongoDBModule.MONGO_DB_AUTH = mongoDBAuthResult.getData();

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were loaded successfully.", true);
        }

        return ProcessingResult.error(LogStatus.ERROR, "Failed to load one or more MongoDB configurations.");
    }

    private boolean validate() {
        if (MongoDBModule.MONGO_DB_USE == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_USE] is null.");
            return false;
        }

        if (!MongoDBModule.MONGO_DB_USE)
            return true;

        if (MongoDBModule.MONGO_DB_HOST == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_HOST] is null.");
            return false;
        }
        if (MongoDBModule.MONGO_DB_PORT == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_PORT] is null.");
            return false;
        }

        if (MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [INFRASTRUCTURE_DATA_BASE_NAME] is null.");
            return false;
        }
        if (MongoDBModule.SERVICES_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBModule.CONFIGS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [CONFIGS_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_REPORTS_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBModule.TOKENS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [TOKENS_COLLECTION_NAME] is null.");
            return false;
        }

        if (MongoDBModule.MONGO_DB_AUTH == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_AUTH] is null.");
            return false;
        }

        return true;
    }

    public ProcessingResult<Boolean> processing() {
        try {
            ProcessingResult<Boolean> loadResult = tryToLoad();
            if (!loadResult.getSuccess()) {
                MongoDBModule.WERE_LOADED = false;
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load MongoDB configurations.");
            }

            MongoDBModule.WERE_LOADED = validate();
            if (!MongoDBModule.WERE_LOADED)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, MongoDB configurations validation failed.");

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were processed successfully.", true);
        }
        catch (Exception e) {
            MongoDBModule.WERE_LOADED = false;
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading MongoDB configurations.", e);
        }
    }
}
