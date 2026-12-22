package io.github.dp3510.infra_plane.loaders.env;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;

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

    // ASSEMBLE-THEN-PUBLISH (concurrency-audit F2 / C2 phase 2): every
    // parse lands in LOCALS and the result is a candidate MongoDBConfig —
    // nothing is published until validate(candidate) has checked the
    // candidate itself, and the whole outcome becomes visible through
    // ONE volatile MongoDBModule.publish() write. A failed load or a
    // thrown exception publishes the empty state so readers can never
    // observe a half-written or stale configuration: the canonical
    // "not loaded" snapshot replaces whatever was published before
    private ProcessingResult<MongoDBConfig> tryToLoad() {
        ProcessingResult<Boolean> mongoDBUseResult = environment.parseBoolean("MONGO_DB_USE");
        if (!mongoDBUseResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR, "Failed to load MONGO_DB_USE configuration.");

        if (!mongoDBUseResult.getData()) {
            // usage disabled: the dependent variables are irrelevant —
            // the candidate carries MONGO_DB_USE=false with every other
            // field null, exactly like the old clearDependentModules()
            // null-writes did
            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations loading was skipped because MongoDB usage is disabled.",
                new MongoDBConfig(false, null, null, null, null, null, null, null, null));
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
            MongoDBConfig candidate = new MongoDBConfig(
                true,
                mongoDBHostResult.getData(),
                mongoDBPortResult.getData(),
                mongoDBAuthResult.getData(),
                infrastructureDBNameResult.getData(),
                serviceCollectionNameResult.getData(),
                configsCollectionNameResult.getData(),
                servicesReportsCollectionNameResult.getData(),
                tokensCollectionNameResult.getData()
            );

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were loaded successfully.", candidate);
        }

        return ProcessingResult.error(LogStatus.ERROR, "Failed to load one or more MongoDB configurations.");
    }

    // validates the CANDIDATE holder BEFORE it is published — the old
    // code validated the already-written static fields, so a validation
    // failure still left the torn values visible; now a rejected
    // candidate never reaches MongoDBModule at all (it is published
    // with wereLoaded=false only to preserve the observable
    // "loaded-but-invalid" flag semantics)
    private boolean validate(
        MongoDBConfig candidate
    ) {
        if (candidate == null || candidate.getMongoDbUse() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_USE] is null.");
            return false;
        }

        if (!candidate.getMongoDbUse())
            return true;

        if (candidate.getMongoDbHost() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_HOST] is null.");
            return false;
        }
        if (candidate.getMongoDbPort() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_PORT] is null.");
            return false;
        }

        if (candidate.getInfrastructureDataBaseName() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [INFRASTRUCTURE_DATA_BASE_NAME] is null.");
            return false;
        }
        if (candidate.getServicesCollectionName() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_COLLECTION_NAME] is null.");
            return false;
        }
        if (candidate.getConfigsCollectionName() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [CONFIGS_COLLECTION_NAME] is null.");
            return false;
        }
        if (candidate.getServicesReportsCollectionName() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [SERVICES_REPORTS_COLLECTION_NAME] is null.");
            return false;
        }
        if (candidate.getTokensCollectionName() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [TOKENS_COLLECTION_NAME] is null.");
            return false;
        }

        if (candidate.getMongoDbAuth() == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [MONGO_DB_AUTH] is null.");
            return false;
        }

        return true;
    }

    public ProcessingResult<Boolean> processing() {
        try {
            ProcessingResult<MongoDBConfig> loadResult = tryToLoad();
            if (!loadResult.getSuccess()) {
                MongoDBModule.publish(MongoDBModuleState.empty());
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load MongoDB configurations.");
            }

            MongoDBConfig candidate = loadResult.getData();
            boolean wereLoaded = validate(candidate);

            // single atomic publication: the candidate config and the
            // wereLoaded flag become visible to every reader at once —
            // a validation failure publishes the candidate with
            // wereLoaded=false, mirroring the old "fields written but
            // WERE_LOADED=false" observable state
            MongoDBModule.publish(new MongoDBModuleState(candidate, wereLoaded));

            if (!wereLoaded)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, MongoDB configurations validation failed.");

            return ProcessingResult.success(LogStatus.INFO, "MongoDB configurations were processed successfully.", true);
        }
        catch (Exception e) {
            MongoDBModule.publish(MongoDBModuleState.empty());
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading MongoDB configurations.", e);
        }
    }
}
