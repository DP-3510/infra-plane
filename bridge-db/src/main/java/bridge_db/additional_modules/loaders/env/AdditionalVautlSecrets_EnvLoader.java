package bridge_db.additional_modules.loaders.env;
// java
// spring
// core
import core.tools.Parse_Tools;
import core.tools.debugging.ProcessingResult;
import core.configs.Vault_Configurations;
// own
import bridge_db.additional_modules.secrets.AdditionalVault_Secrets;

public class AdditionalVautlSecrets_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<char[]> additionalVaultSecretPathResult = 
        Parse_Tools.toCharArray("ADDITIONAL_VAULT_SECRET_PATH", System.getenv("ADDITIONAL_VAULT_SECRET_PATH"));
        
        ProcessingResult<char[]> additionalVaultSecretTokenResult = 
        Parse_Tools.toCharArray("ADDITIONAL_VAULT_SECRET_TOKEN", System.getenv("ADDITIONAL_VAULT_SECRET_TOKEN"));
        
        if (additionalVaultSecretPathResult.getSuccess())
            AdditionalVault_Secrets.setADDITIONAL_VAULT_SECRET_PATH(additionalVaultSecretPathResult.getData());
        if (additionalVaultSecretTokenResult.getSuccess())
            AdditionalVault_Secrets.setADDITIONAL_VAULT_SECRET_TOKEN(additionalVaultSecretTokenResult.getData());
    }

    public static void processing() {
        if (Vault_Configurations.WERE_LOADED && Vault_Configurations.VAULT_USE != null && Vault_Configurations.VAULT_USE)
            tryToLoad();
    }
}
