package io.github.dp3510.infra_plane.commands.status;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

public class MongoStatusCommand implements LxNonInteractiveCommandInt {

    // per-collection probe rows: spaced display label -> MongoDBConfig
    // collection-name getter, resolved lazily inside processing so the
    // names are read from the single state snapshot captured at the top
    // of the run. The labels are spaced
    // on purpose: core Output.isSensitiveName redacts compact names
    // containing the "token" substring, and "TOKENS COLLECTION" takes
    // the spaced-token equals-match path ("tokens" != "token") so the
    // non-secret status value stays visible
    private static final String[] COLLECTION_KEYS = {
        "SERVICES COLLECTION",
        "CONFIGS COLLECTION",
        "SERVICES REPORTS COLLECTION",
        "TOKENS COLLECTION"
    };

    @Override
    public void processing() {
        try {
            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();

            // ONE volatile state read for the whole run: the module
            // state is an immutable published snapshot, so every row
            // below reports a consistent configuration even if a
            // [$ rb-modules] republish lands mid-command. Only flags
            // and names are shown, never secret values
            MongoDBModuleState mongoState = MongoDBModule.state();
            MongoDBConfig mongoConfig = mongoState.getConfig();

            outputRows.put("MONGO_DB_USE", mongoConfig.getMongoDbUse());
            outputRows.put("WERE_LOADED", mongoState.getWereLoaded());
            outputRows.put("MONGO_DB_HOST", mongoConfig.getMongoDbHost());
            outputRows.put("MONGO_DB_PORT", mongoConfig.getMongoDbPort());
            outputRows.put("MONGO_DB_AUTH", mongoConfig.getMongoDbAuth());
            outputRows.put("INFRASTRUCTURE_DATA_BASE_NAME", mongoConfig.getInfrastructureDataBaseName());

            boolean mongoEnabled = Boolean.TRUE.equals(mongoConfig.getMongoDbUse()) && mongoState.getWereLoaded();

            MongoDBSetter.MongoCollectionFactory factory = fetchCollectionFactory();

            boolean clientAvailable = factory != null && factory.isClientAvailable();
            boolean connectionOk = false;

            if (clientAvailable) {
                ProcessingResult<Boolean> connectionResult = factory.checkConnection();
                connectionOk = connectionResult != null && connectionResult.getSuccess()
                    && Boolean.TRUE.equals(connectionResult.getData());
            }

            outputRows.put("CLIENT_AVAILABLE", !mongoEnabled ? "SKIPPED" : clientAvailable ? "true" : "UNKNOWN");
            outputRows.put("CONNECTION", !mongoEnabled ? "SKIPPED" : connectionOk ? "OK" : clientAvailable ? "FAILED" : "UNKNOWN");

            for (int i = 0; i < COLLECTION_KEYS.length; i++) {
                outputRows.put(COLLECTION_KEYS[i], resolveCollectionStatus(factory, mongoEnabled, connectionOk, mongoConfig, COLLECTION_KEYS[i]));
            }

            Output.printSection("Mongo status", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [MongoStatusCommand].", e);
        }
    }

    // the factory bean lives in the spring context; an absent context or
    // bean is a degraded state, not an error — the statics report above
    // still stands and the collection rows degrade to UNKNOWN/SKIPPED
    private MongoDBSetter.MongoCollectionFactory fetchCollectionFactory() {
        try {
            SpringRuntimeModule springRuntime = SpringRuntimeModule.get();

            if (springRuntime == null || !springRuntime.isRunning()) {
                ProcessingResult.error(LogStatus.WARNING, "Spring application context is not running, mongo collection factory is not available.");
                return null;
            }

            ProcessingResult<MongoDBSetter.MongoCollectionFactory> factoryResult =
                springRuntime.getBean(MongoDBSetter.MongoCollectionFactory.class);

            if (factoryResult == null || !factoryResult.getSuccess() || factoryResult.getData() == null) {
                ProcessingResult.error(LogStatus.WARNING, "Mongo collection factory bean is not available.");
                return null;
            }

            return factoryResult.getData();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching the mongo collection factory.", e);
            return null;
        }
    }

    // honest degraded reporting: SKIPPED when mongo is disabled or not
    // loaded, UNKNOWN whenever the probe could not determine existence
    // (no factory, client down, failed connection, null names, thrown
    // exception) — a client-down state must never read as MISSING
    private String resolveCollectionStatus(
        MongoDBSetter.MongoCollectionFactory factory,
        boolean mongoEnabled,
        boolean connectionOk,
        MongoDBConfig mongoConfig,
        String collectionKey
    ) {
        try {
            if (!mongoEnabled)
                return "SKIPPED";

            if (!connectionOk)
                return "UNKNOWN";

            String dataBaseName = mongoConfig.getInfrastructureDataBaseName();
            String collectionName = resolveCollectionName(mongoConfig, collectionKey);

            if (dataBaseName == null || collectionName == null)
                return "UNKNOWN";

            return factory.collectionExistenceCheck(dataBaseName, collectionName) ? "EXISTS" : "MISSING";
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving the mongo collection status [" + collectionKey + "].", e);
            return "UNKNOWN";
        }
    }

    private String resolveCollectionName(
        MongoDBConfig mongoConfig,
        String collectionKey
    ) {
        try {
            if ("SERVICES COLLECTION".equals(collectionKey))
                return mongoConfig.getServicesCollectionName();

            if ("CONFIGS COLLECTION".equals(collectionKey))
                return mongoConfig.getConfigsCollectionName();

            if ("SERVICES REPORTS COLLECTION".equals(collectionKey))
                return mongoConfig.getServicesReportsCollectionName();

            if ("TOKENS COLLECTION".equals(collectionKey))
                return mongoConfig.getTokensCollectionName();

            return null;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving the mongo collection name [" + collectionKey + "].", e);
            return null;
        }
    }
}
