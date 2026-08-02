package infra_plane.additional_modules.loaders.env;
// java
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.Parse;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;

public class MongoDBConfigurations_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<Boolean> mongoDBUseResult = Parse.toBoolean("MONGO_DB_USE", System.getenv("MONGO_DB_USE"));
        if (mongoDBUseResult.getSuccess()) {
            MongoDBConfgurations.MONGO_DB_USE = mongoDBUseResult.getData();
            // network
            ProcessingResult<String> mongoDBHostResult = Parse.toString("MONGO_DB_HOST", System.getenv("MONGO_DB_HOST"));
            if (mongoDBHostResult.getSuccess())
                MongoDBConfgurations.MONGO_DB_HOST = mongoDBHostResult.getData();
            
            ProcessingResult<Integer> mongoDBPortResult = Parse.toPort("MONGO_DB_PORT", System.getenv("MONGO_DB_PORT"));
            if (mongoDBPortResult.getSuccess())
                MongoDBConfgurations.MONGO_DB_PORT = mongoDBPortResult.getData();

            // infr
            ProcessingResult<String> infrastructureDBNameResult = Parse.toString("INFRASTRUCTURE_DATA_BASE_NAME", System.getenv("INFRASTRUCTURE_DATA_BASE_NAME"));
            if (infrastructureDBNameResult.getSuccess())
                MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME = infrastructureDBNameResult.getData();

            ProcessingResult<String> serviceCollectionNameResult = Parse.toString("SERVICES_COLLECTION_NAME", System.getenv("SERVICES_COLLECTION_NAME"));
            if (serviceCollectionNameResult.getSuccess())
                MongoDBConfgurations.SERVICES_COLLECTION_NAME = serviceCollectionNameResult.getData();

            ProcessingResult<String> configsCollectionNameResult = Parse.toString("CONFIGS_COLLECTION_NAME", System.getenv("CONFIGS_COLLECTION_NAME"));
            if (configsCollectionNameResult.getSuccess())
                MongoDBConfgurations.CONFIGS_COLLECTION_NAME = configsCollectionNameResult.getData();

            ProcessingResult<String> servicesReportsCollectionNameResult = 
            Parse.toString("SERVICES_REPORTS_COLLECTION_NAME", System.getenv("SERVICES_REPORTS_COLLECTION_NAME"));
            if (servicesReportsCollectionNameResult.getSuccess())
                MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME = servicesReportsCollectionNameResult.getData();

            ProcessingResult<String> tokensCollectionNameResult = Parse.toString("TOKENS_COLLECTION_NAME", System.getenv("TOKENS_COLLECTION_NAME"));
            if (tokensCollectionNameResult.getSuccess())
                MongoDBConfgurations.TOKENS_COLLECTION_NAME = tokensCollectionNameResult.getData();
            
            // sec
            ProcessingResult<Boolean> mongoDBAuthResult = Parse.toBoolean("MONGO_DB_AUTH", System.getenv("MONGO_DB_AUTH"));
            if (mongoDBAuthResult.getSuccess())
                MongoDBConfgurations.MONGO_DB_AUTH = mongoDBAuthResult.getData();
        }
    }

    private static void validate() {
        boolean result = true;

        if (MongoDBConfgurations.MONGO_DB_USE == null) {
            result = false;
        }
        else if (MongoDBConfgurations.MONGO_DB_USE) {
            // network
            if (MongoDBConfgurations.MONGO_DB_HOST == null) {
                result = false;
            }
            if (MongoDBConfgurations.MONGO_DB_PORT == null) {
                result = false;
            }
            // infr
            if (MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME == null) {
                result = false;
            }
            
            if (MongoDBConfgurations.SERVICES_COLLECTION_NAME == null) {
                result = false;
            }
            
            if (MongoDBConfgurations.CONFIGS_COLLECTION_NAME == null) {
                result = false;
            }
            if (MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME == null) {
                result = false;
            }
            
            if (MongoDBConfgurations.TOKENS_COLLECTION_NAME == null) {
                result = false;
            }
            // sec
            if (MongoDBConfgurations.MONGO_DB_AUTH == null) {
                result = false;
            }
        }
        MongoDBConfgurations.WERE_LOADED = result;
    }

    public static void processing() {
        try {
            tryToLoad();
            validate();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading mongo-db configurations", e);
        }
    }
}