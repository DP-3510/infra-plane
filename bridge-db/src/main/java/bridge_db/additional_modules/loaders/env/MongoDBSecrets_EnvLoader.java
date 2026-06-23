package bridge_db.additional_modules.loaders.env;
// java
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.Parse_Tools;
import core.configs.Vault_Configurations;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.additional_modules.secrets.MongoDB_Secrets;

public class MongoDBSecrets_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<char[]> mongoDBAuthDataBaseResult = Parse_Tools.toCharArray("MONGO_DB_AUTH_DATA_BASE", System.getenv("MONGO_DB_AUTH_DATA_BASE"));
        
        ProcessingResult<char[]> mongoDBAuthUserResult = Parse_Tools.toCharArray("MONGO_DB_AUTH_USER", System.getenv("MONGO_DB_AUTH_USER"));
        ProcessingResult<char[]> mongoDBAuthPwdResult = Parse_Tools.toCharArray("MONGO_DB_AUTH_PWD", System.getenv("MONGO_DB_AUTH_PWD"));

        if (mongoDBAuthDataBaseResult.getSuccess())
            MongoDB_Secrets.setMONGO_DB_AUTH_DATA_BASE(mongoDBAuthDataBaseResult.getData());
        
        if (mongoDBAuthUserResult.getSuccess())
            MongoDB_Secrets.setMONGO_DB_AUTH_USER(mongoDBAuthUserResult.getData());
        if (mongoDBAuthPwdResult.getSuccess())
            MongoDB_Secrets.setMONGO_DB_AUTH_PWD(mongoDBAuthPwdResult.getData());        
    }

    private static void validate() {
        if (MongoDB_Secrets.getARE_SET()) {
            ProcessingResult.success(LogStatus.INFO, "Mongo-db secrets were set successfully.");
        }
        else ProcessingResult.error(LogStatus.ERROR, "Failed load mongo-db secrets.");
    }

    public static void processing() {
        try {
            if (!MongoDB_Confgurations.WERE_LOADED)
                return;
    
            if (Vault_Configurations.VAULT_USE != null && !Vault_Configurations.VAULT_USE && 
                MongoDB_Confgurations.MONGO_DB_AUTH != null && MongoDB_Confgurations.MONGO_DB_AUTH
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