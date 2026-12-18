package io.github.dp3510.infra_plane.loaders.env;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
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

public class MongoDBSecrets_EnvLoaderTest {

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
    public void secretsLoadingFailsWhenConfigurationsWereNotLoaded() {
        MongoDBModule.WERE_LOADED = false;
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(fullSecretsVariables()))
                .processing();

        assertFalse(result.getSuccess());
    }

    @Test
    public void secretsLoadingSkippedWhenMongoAuthIsDisabled() {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_AUTH = Boolean.FALSE;

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(new HashMap<>()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void secretsLoadingSkippedWhenVaultIsEnabled() {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(fullSecretsVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void secretsAreLoadedFromEnvironment() {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(fullSecretsVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertTrue(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
        assertTrue(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_USER"));
        assertTrue(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_PWD"));
        assertEquals("auth-db", fetchSecret("MONGO_DB_AUTH_DATA_BASE"));
        assertEquals("auth-user", fetchSecret("MONGO_DB_AUTH_USER"));
        assertEquals("auth-pwd", fetchSecret("MONGO_DB_AUTH_PWD"));
    }

    @Test
    public void missingSecretVariableFails() {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        Map<String, String> variables = fullSecretsVariables();
        variables.remove("MONGO_DB_AUTH_PWD");

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
    }

    @Test
    public void existingSecretsAreNotOverwrittenByEnvironment() {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
        secretManager.put("MONGO_DB_AUTH_DATA_BASE", "stored-db".toCharArray());
        secretManager.put("MONGO_DB_AUTH_USER", "stored-user".toCharArray());
        secretManager.put("MONGO_DB_AUTH_PWD", "stored-pwd".toCharArray());

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(new HashMap<>()))
                .processing();

        assertTrue(result.getSuccess());
        assertEquals("stored-db", fetchSecret("MONGO_DB_AUTH_DATA_BASE"));
        assertEquals("stored-user", fetchSecret("MONGO_DB_AUTH_USER"));
        assertEquals("stored-pwd", fetchSecret("MONGO_DB_AUTH_PWD"));
    }

    private static Map<String, String> fullSecretsVariables() {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_AUTH_DATA_BASE", "auth-db");
        variables.put("MONGO_DB_AUTH_USER", "auth-user");
        variables.put("MONGO_DB_AUTH_PWD", "auth-pwd");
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
