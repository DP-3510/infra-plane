package io.github.dp3510.infra_plane.loaders.env;
// java
import java.util.Arrays;
// mvn
// core
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.modules.VaultModule;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;

public class AdditionalVaultSecrets_EnvLoader {

    private final LxEnvironmentInt environment;

    public AdditionalVaultSecrets_EnvLoader() {
        this(ModuleManager.getEnvironment());
    }

    public AdditionalVaultSecrets_EnvLoader(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    private ProcessingResult<Boolean> tryToLoad() {
        ProcessingResult<char[]> additionalVaultSecretPathResult = environment.parseCharArray("ADDITIONAL_VAULT_SECRET_PATH");
        ProcessingResult<char[]> additionalVaultSecretTokenResult = environment.parseCharArray("ADDITIONAL_VAULT_SECRET_TOKEN");

        // parseCharArray hands back a caller-owned char[]; secretManager.put
        // stores a defensive copy, so both arrays are zeroed in finally —
        // including the partial-failure path where only one parse succeeded
        char[] secretPath = additionalVaultSecretPathResult.getSuccess() ? additionalVaultSecretPathResult.getData() : null;
        char[] secretToken = additionalVaultSecretTokenResult.getSuccess() ? additionalVaultSecretTokenResult.getData() : null;

        try {
            if (secretPath == null || secretToken == null)
                return ProcessingResult.error(LogStatus.ERROR, "Failed to load additional Vault secrets from environment.");

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
            secretManager.put("ADDITIONAL_VAULT_SECRET_PATH", secretPath);
            secretManager.put("ADDITIONAL_VAULT_SECRET_TOKEN", secretToken);

            return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets were loaded from environment.", true);
        }
        finally {
            if (secretPath != null)
                Arrays.fill(secretPath, '\0');
            if (secretToken != null)
                Arrays.fill(secretToken, '\0');
        }
    }

    public ProcessingResult<Boolean> processing() {
        try {
            VaultModule vaultModule = ModuleManager.getVaultModule();
            if (vaultModule == null || !vaultModule.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets loading was skipped because Vault is disabled.", true);

            Boolean mongoDbAuth = MongoDBModule.config().getMongoDbAuth();
            if (mongoDbAuth == null || !mongoDbAuth)
                return ProcessingResult.success(LogStatus.INFO, "Additional Vault secrets loading was skipped because MongoDB authentication is disabled.", true);

            return tryToLoad();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading additional Vault secrets.", e);
        }
    }
}
