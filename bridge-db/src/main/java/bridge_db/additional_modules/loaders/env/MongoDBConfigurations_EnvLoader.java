package bridge_db.additional_modules.loaders.env;
// java
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;

public class MongoDBConfigurations_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<Boolean> mongoDBUseResult = Parse_Tools.toBoolean("MONGO_DB_USE", System.getenv("MONGO_DB_USE"));
        if (mongoDBUseResult.getSuccess()) {
            MongoDB_Confgurations.MONGO_DB_USE = mongoDBUseResult.getData();
            // network
            ProcessingResult<String> mongoDBHostResult = Parse_Tools.toString("MONGO_DB_HOST", System.getenv("MONGO_DB_HOST"));
            if (mongoDBHostResult.getSuccess())
                MongoDB_Confgurations.MONGO_DB_HOST = mongoDBHostResult.getData();
            
            ProcessingResult<Integer> mongoDBPortResult = Parse_Tools.toPort("MONGO_DB_PORT", System.getenv("MONGO_DB_PORT"));
            if (mongoDBPortResult.getSuccess())
                MongoDB_Confgurations.MONGO_DB_PORT = mongoDBPortResult.getData();

            // infr
            ProcessingResult<String> infrastructureDBNameResult = Parse_Tools.toString("INFRASTRUCTURE_DATA_BASE_NAME", System.getenv("INFRASTRUCTURE_DATA_BASE_NAME"));
            if (infrastructureDBNameResult.getSuccess())
                MongoDB_Confgurations.INFRASTRUCTURE_DATA_BASE_NAME = infrastructureDBNameResult.getData();

            ProcessingResult<String> serviceCollectionNameResult = Parse_Tools.toString("SERVICES_COLLECTION_NAME", System.getenv("SERVICES_COLLECTION_NAME"));
            if (serviceCollectionNameResult.getSuccess())
                MongoDB_Confgurations.SERVICES_COLLECTION_NAME = serviceCollectionNameResult.getData();

            ProcessingResult<String> configsCollectionNameResult = Parse_Tools.toString("CONFIGS_COLLECTION_NAME", System.getenv("CONFIGS_COLLECTION_NAME"));
            if (configsCollectionNameResult.getSuccess())
                MongoDB_Confgurations.CONFIGS_COLLECTION_NAME = configsCollectionNameResult.getData();

            ProcessingResult<String> servicesReportsCollectionNameResult = 
            Parse_Tools.toString("SERVICES_REPORTS_COLLECTION_NAME", System.getenv("SERVICES_REPORTS_COLLECTION_NAME"));
            if (servicesReportsCollectionNameResult.getSuccess())
                MongoDB_Confgurations.SERVICES_REPORTS_COLLECTION_NAME = servicesReportsCollectionNameResult.getData();

            ProcessingResult<String> tokensCollectionNameResult = Parse_Tools.toString("TOKENS_COLLECTION_NAME", System.getenv("TOKENS_COLLECTION_NAME"));
            if (tokensCollectionNameResult.getSuccess())
                MongoDB_Confgurations.TOKENS_COLLECTION_NAME = tokensCollectionNameResult.getData();
            
            // sec
            ProcessingResult<Boolean> mongoDBAuthResult = Parse_Tools.toBoolean("MONGO_DB_AUTH", System.getenv("MONGO_DB_AUTH"));
            if (mongoDBAuthResult.getSuccess())
                MongoDB_Confgurations.MONGO_DB_AUTH = mongoDBAuthResult.getData();
        }
    }

    private static void validate() {
        boolean result = true;

        if (MongoDB_Confgurations.MONGO_DB_USE == null) {
            result = false;
        }
        else if (MongoDB_Confgurations.MONGO_DB_USE) {
            // network
            if (MongoDB_Confgurations.MONGO_DB_HOST == null) {
                result = false;
            }
            if (MongoDB_Confgurations.MONGO_DB_PORT == null) {
                result = false;
            }
            // infr
            if (MongoDB_Confgurations.INFRASTRUCTURE_DATA_BASE_NAME == null) {
                result = false;
            }
            
            if (MongoDB_Confgurations.SERVICES_COLLECTION_NAME == null) {
                result = false;
            }
            
            if (MongoDB_Confgurations.CONFIGS_COLLECTION_NAME == null) {
                result = false;
            }
            if (MongoDB_Confgurations.SERVICES_REPORTS_COLLECTION_NAME == null) {
                result = false;
            }
            
            if (MongoDB_Confgurations.TOKENS_COLLECTION_NAME == null) {
                result = false;
            }
            // sec
            if (MongoDB_Confgurations.MONGO_DB_AUTH == null) {
                result = false;
            }
        }
        MongoDB_Confgurations.WERE_LOADED = result;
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