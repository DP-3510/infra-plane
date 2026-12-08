package infra_plane.additional_modules.loaders.env;
// java
// mvn
// core
import core.tools.Environment;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.main.ModuleManager;
import core.secrets.SecretManager;
import core.configs.VaultConfigurations;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;

public class AdditionalVautlSecrets_EnvLoader {

    private final Environment environment;

    public AdditionalVautlSecrets_EnvLoader() {
        this(ModuleManager.getEnvironment());
    }

    public AdditionalVautlSecrets_EnvLoader(
        Environment environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    private ProcessingResult<Boolean> tryToLoad() {
        ProcessingResult<char[]> additionalVaultSecretPathResult = environment.parseCharArray("ADDITIONAL_VAULT_SECRET_PATH");
        ProcessingResult<char[]> additionalVaultSecretTokenResult = environment.parseCharArray("ADDITIONAL_VAULT_SECRET_TOKEN");

        if (!additionalVaultSecretPathResult.getSuccess() || !additionalVaultSecretTokenResult.getSuccess())
            return ProcessingResult.error(LogStatus.ERROR, "Failed to load additional Vault secrets from environment.");

        SecretManager secretManager = ModuleManager.getSecretManager();
        secretManager.put("ADDITIONAL_VAULT_SECRET_PATH", additionalVaultSecretPathResult.getData());
        secretManager.put("ADDITIONAL_VAULT_SECRET_TOKEN", additionalVaultSecretTokenResult.getData());

        return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets were loaded from environment.", true);
    }

    public ProcessingResult<Boolean> processing() {
        try {
            VaultConfigurations vaultConfigurations = ModuleManager.getVaultConfigurations();
            if (vaultConfigurations == null || !vaultConfigurations.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets loading was skipped because Vault is disabled.", true);

            if (MongoDBConfgurations.MONGO_DB_AUTH == null || !MongoDBConfgurations.MONGO_DB_AUTH)
                return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets loading was skipped because MongoDB authentication is disabled.", true);

            return tryToLoad();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading additional Vault secrets.", e);
        }
    }
}
