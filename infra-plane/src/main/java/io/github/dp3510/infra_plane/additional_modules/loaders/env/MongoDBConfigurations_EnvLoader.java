package io.github.dp3510.infra_plane.additional_modules.loaders.env;
// java
// mvn
// core
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;

public class MongoDBConfigurations_EnvLoader {

    private final Environment environment;

    public MongoDBConfigurations_EnvLoader() {
        this(ModuleManager.getEnvironment());
    }

    public MongoDBConfigurations_EnvLoader(
        Environment environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    private void clearDependentConfigurations() {
        MongoDBConfgurations.MONGO_DB_HOST = null;
        MongoDBConfgurations.MONGO_DB_PORT = null;

        MongoDBConfgurations.MONGO_DB_AUTH = null;

        MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBConfgurations.SERVICES_COLLECTION_NAME = null;
        MongoDBConfgurations.CONFIGS_COLLECTION_NAME = null;
        MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBConfgurations.TOKENS_COLLECTION_NAME = null;
    }

    private ProcessingResult<Boolean> tryToLoad() {
        ProcessingResult<Boolean> mongoDBUseResult = environment.parseBoolean("MONGO_DB_USE");
        if (!mongoDBUseResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR, "Failed to load MONGO_DB_USE configuration.");

        if (!mongoDBUseResult.getData()) {
            MongoDBConfgurations.MONGO_DB_USE = false;
            clearDependentConfigurations();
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
            MongoDBConfgurations.MONGO_DB_USE = true;

            MongoDBConfgurations.MONGO_DB_HOST = mongoDBHostResult.getData();
            MongoDBConfgurations.MONGO_DB_PORT = mongoDBPortResult.getData();

            MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME = infrastructureDBNameResult.getData();
            MongoDBConfgurations.SERVICES_COLLECTION_NAME = serviceCollectionNameResult.getData();
            MongoDBConfgurations.CONFIGS_COLLECTION_NAME = configsCollectionNameResult.getData();
            MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME = servicesReportsCollectionNameResult.getData();
            MongoDBConfgurations.TOKENS_COLLECTION_NAME = tokensCollectionNameResult.getData();

            MongoDBConfgurations.MONGO_DB_AUTH = mongoDBAuthResult.getData();

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were loaded successfully.", true);
        }

        return ProcessingResult.error(LogStatus.ERROR, "Failed to load one or more MongoDB configurations.");
    }

    private boolean validate() {
        if (MongoDBConfgurations.MONGO_DB_USE == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_USE] is null.");
            return false;
        }

        if (!MongoDBConfgurations.MONGO_DB_USE)
            return true;

        if (MongoDBConfgurations.MONGO_DB_HOST == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_HOST] is null.");
            return false;
        }
        if (MongoDBConfgurations.MONGO_DB_PORT == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_PORT] is null.");
            return false;
        }

        if (MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [INFRASTRUCTURE_DATA_BASE_NAME] is null.");
            return false;
        }
        if (MongoDBConfgurations.SERVICES_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBConfgurations.CONFIGS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [CONFIGS_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_REPORTS_COLLECTION_NAME] is null.");
            return false;
        }
        if (MongoDBConfgurations.TOKENS_COLLECTION_NAME == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [TOKENS_COLLECTION_NAME] is null.");
            return false;
        }

        if (MongoDBConfgurations.MONGO_DB_AUTH == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_AUTH] is null.");
            return false;
        }

        return true;
    }

    public ProcessingResult<Boolean> processing() {
        try {
            ProcessingResult<Boolean> loadResult = tryToLoad();
            if (!loadResult.getSuccess()) {
                MongoDBConfgurations.WERE_LOADED = false;
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load MongoDB configurations.");
            }

            MongoDBConfgurations.WERE_LOADED = validate();
            if (!MongoDBConfgurations.WERE_LOADED)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, MongoDB configurations validation failed.");

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were processed successfully.", true);
        }
        catch (Exception e) {
            MongoDBConfgurations.WERE_LOADED = false;
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading MongoDB configurations.", e);
        }
    }
}
