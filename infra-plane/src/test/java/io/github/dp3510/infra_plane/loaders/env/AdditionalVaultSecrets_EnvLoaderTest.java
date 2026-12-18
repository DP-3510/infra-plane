package io.github.dp3510.infra_plane.loaders.env;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.modules.VaultModule;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AdditionalVaultSecrets_EnvLoaderTest {

    @BeforeEach
    public void setUp() {
        resetMongoDBModule();
        // re-seeds a fresh SecretManagerModule and drops VaultModule —
        // the same clean state the manual remove/add pair produced
        ModuleManager.resetForTests();
    }

    @AfterEach
    public void tearDown() {
        resetMongoDBModule();
        ModuleManager.resetForTests();
    }

    @Test
    public void loadingSkippedWhenVaultModuleIsNotRegistered() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void loadingSkippedWhenVaultIsDisabled() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
        ModuleManager.addModule(VaultModule.class, new VaultModule());

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void loadingSkippedWhenMongoAuthIsDisabled() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        MongoDBModule.MONGO_DB_AUTH = Boolean.FALSE;

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void secretsAreLoadedFromEnvironment() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertTrue(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
        assertTrue(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_TOKEN"));
        assertEquals("secret/path.json", fetchSecret("ADDITIONAL_VAULT_SECRET_PATH"));
        assertEquals("secret-token", fetchSecret("ADDITIONAL_VAULT_SECRET_TOKEN"));
    }

    @Test
    public void missingSecretVariableFails() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        Map<String, String> variables = fullVaultVariables();
        variables.remove("ADDITIONAL_VAULT_SECRET_TOKEN");

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
    }

    private static Map<String, String> fullVaultVariables() {
        Map<String, String> variables = new HashMap<>();
        variables.put("ADDITIONAL_VAULT_SECRET_PATH", "secret/path.json");
        variables.put("ADDITIONAL_VAULT_SECRET_TOKEN", "secret-token");
        return variables;
    }

    private static String fetchSecret(
        String key
    ) {
        ProcessingResult<char[]> result = ModuleManager.getSecretManager().get(key);
        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        return new String(result.getData());
    }

    private static void resetMongoDBModule() {
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
        MongoDBModule.WERE_LOADED = false;
    }
}
