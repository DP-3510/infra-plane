package io.github.dp3510.infra_plane.loaders.env;
// java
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
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;

public class MongoDBSecrets_EnvLoader {

    private final LxEnvironmentInt environment;

    public MongoDBSecrets_EnvLoader() {
        this(ModuleManager.getEnvironment());
    }

    public MongoDBSecrets_EnvLoader(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    private ProcessingResult<Boolean> tryToLoad() {
        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
        boolean allSecretsWereLoaded = true;

        if (!secretManager.exist("MONGO_DB_AUTH_DATA_BASE")) {
            ProcessingResult<char[]> mongoDBAuthDataBaseResult = environment.parseCharArray("MONGO_DB_AUTH_DATA_BASE");

            if (mongoDBAuthDataBaseResult.getSuccess())
                secretManager.put("MONGO_DB_AUTH_DATA_BASE", mongoDBAuthDataBaseResult.getData());
            else
                allSecretsWereLoaded = false;
        }

        if (!secretManager.exist("MONGO_DB_AUTH_USER")) {
            ProcessingResult<char[]> mongoDBAuthUserResult = environment.parseCharArray("MONGO_DB_AUTH_USER");

            if (mongoDBAuthUserResult.getSuccess())
                secretManager.put("MONGO_DB_AUTH_USER", mongoDBAuthUserResult.getData());
            else
                allSecretsWereLoaded = false;
        }

        if (!secretManager.exist("MONGO_DB_AUTH_PWD")) {
            ProcessingResult<char[]> mongoDBAuthPwdResult = environment.parseCharArray("MONGO_DB_AUTH_PWD");

            if (mongoDBAuthPwdResult.getSuccess())
                secretManager.put("MONGO_DB_AUTH_PWD", mongoDBAuthPwdResult.getData());
            else
                allSecretsWereLoaded = false;
        }

        if (!allSecretsWereLoaded)
            return ProcessingResult.error(LogStatus.ERROR, "Failed to load one or more MongoDB secrets.");

        return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets were loaded from environment.", true);
    }

    private boolean validate() {
        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();

        if (!secretManager.exist("MONGO_DB_AUTH_DATA_BASE")) {
            ProcessingResult.error(LogStatus.ERROR, "Secret [MONGO_DB_AUTH_DATA_BASE] is missing.");
            return false;
        }
        if (!secretManager.exist("MONGO_DB_AUTH_USER")) {
            ProcessingResult.error(LogStatus.ERROR, "Secret [MONGO_DB_AUTH_USER] is missing.");
            return false;
        }
        if (!secretManager.exist("MONGO_DB_AUTH_PWD")) {
            ProcessingResult.error(LogStatus.ERROR, "Secret [MONGO_DB_AUTH_PWD] is missing.");
            return false;
        }

        return true;
    }

    public ProcessingResult<Boolean> processing() {
        try {
            // one volatile state read: wereLoaded and mongoDbAuth come
            // from the same published snapshot
            MongoDBModuleState mongoState = MongoDBModule.state();

            if (!mongoState.getWereLoaded())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot load MongoDB secrets because MongoDB configurations were not loaded.");

            VaultModule vaultModule = ModuleManager.getVaultModule();
            if (vaultModule != null && vaultModule.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets environment loading was skipped because Vault is enabled.", true);

            if (mongoState.getConfig().getMongoDbAuth() == null || !mongoState.getConfig().getMongoDbAuth())
                return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets environment loading was skipped because MongoDB authentication is disabled.", true);

            ProcessingResult<Boolean> loadResult = tryToLoad();
            if (!loadResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load MongoDB secrets from environment.");

            if (!validate())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, MongoDB secrets validation failed.");

            return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets were processed successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading MongoDB secrets.", e);
        }
    }
}
