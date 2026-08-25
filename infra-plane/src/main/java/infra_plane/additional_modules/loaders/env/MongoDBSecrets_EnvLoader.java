package infra_plane.additional_modules.loaders.env;
// java
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.Parse;
import core.main.ModuleManager;
import core.secrets.SecretManager;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;

public class MongoDBSecrets_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<char[]> mongoDBAuthDataBaseResult = Parse.toCharArray("MONGO_DB_AUTH_DATA_BASE", System.getenv("MONGO_DB_AUTH_DATA_BASE"));
        
        ProcessingResult<char[]> mongoDBAuthUserResult = Parse.toCharArray("MONGO_DB_AUTH_USER", System.getenv("MONGO_DB_AUTH_USER"));
        ProcessingResult<char[]> mongoDBAuthPwdResult = Parse.toCharArray("MONGO_DB_AUTH_PWD", System.getenv("MONGO_DB_AUTH_PWD"));

        SecretManager secretManager = ModuleManager.getSecretManager();
        
        if (mongoDBAuthDataBaseResult.getSuccess())
            secretManager.put("MONGO_DB_AUTH_DATA_BASE", mongoDBAuthDataBaseResult.getData());
        if (mongoDBAuthUserResult.getSuccess())
            secretManager.put("MONGO_DB_AUTH_USER", mongoDBAuthUserResult.getData());
        if (mongoDBAuthPwdResult.getSuccess())
            secretManager.put("MONGO_DB_AUTH_PWD", mongoDBAuthPwdResult.getData());
    }

    private static void validate() {
        SecretManager secretManager = ModuleManager.getSecretManager();
        
        if (secretManager.exist("MONGO_DB_AUTH_DATA_BASE") && secretManager.exist("MONGO_DB_AUTH_USER") && secretManager.exist("MONGO_DB_AUTH_PWD")) {
            ProcessingResult.success(LogStatus.INFO, "Mongo-db secrets were set successfully.");
        }
        else ProcessingResult.error(LogStatus.ERROR, "Failed load mongo-db secrets.");
    }

    public static void processing() {
        try {
            if (!MongoDBConfgurations.WERE_LOADED)
                return;
            
            if (!ModuleManager.getVaultConfigurations().VAULT_USE &&
                MongoDBConfgurations.MONGO_DB_AUTH != null && MongoDBConfgurations.MONGO_DB_AUTH
            ) {
                tryToLoad();
                validate();
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading mongo-db secrets", e);
        }
    }
}