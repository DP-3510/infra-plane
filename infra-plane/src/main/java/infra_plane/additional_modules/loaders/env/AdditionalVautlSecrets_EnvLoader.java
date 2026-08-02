package infra_plane.additional_modules.loaders.env;
// java
// mvn
// core
import core.tools.Parse;
import core.tools.debugging.ProcessingResult;
import core.main.ModuleManager;
import core.secrets.SecretManager;
// own

public class AdditionalVautlSecrets_EnvLoader {
    private static void tryToLoad() {
        ProcessingResult<char[]> additionalVaultSecretPathResult = 
        Parse.toCharArray("ADDITIONAL_VAULT_SECRET_PATH", System.getenv("ADDITIONAL_VAULT_SECRET_PATH"));
        
        ProcessingResult<char[]> additionalVaultSecretTokenResult = 
        Parse.toCharArray("ADDITIONAL_VAULT_SECRET_TOKEN", System.getenv("ADDITIONAL_VAULT_SECRET_TOKEN"));
        
        SecretManager secretManager = ModuleManager.getSecreManager();
        
        if (additionalVaultSecretPathResult.getSuccess())
            secretManager.put("ADDITIONAL_VAULT_SECRET_PATH", additionalVaultSecretPathResult.getData());
        if (additionalVaultSecretTokenResult.getSuccess())
            secretManager.put("ADDITIONAL_VAULT_SECRET_TOKEN", additionalVaultSecretTokenResult.getData());
    }

    public static void processing() {
        if (ModuleManager.getVaultConfigurations().VAULT_USE)
            tryToLoad();
    }
}
