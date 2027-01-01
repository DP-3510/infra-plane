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
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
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
        setMongoModuleState(Boolean.TRUE, false);

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(fullSecretsVariables()))
                .processing();

        assertFalse(result.getSuccess());
    }

    @Test
    public void secretsLoadingSkippedWhenMongoAuthIsDisabled() {
        setMongoModuleState(Boolean.FALSE, true);

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(new HashMap<>()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void secretsLoadingSkippedWhenVaultIsEnabled() {
        setMongoModuleState(Boolean.TRUE, true);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(fullSecretsVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void secretsAreLoadedFromEnvironment() {
        setMongoModuleState(Boolean.TRUE, true);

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
        setMongoModuleState(Boolean.TRUE, true);

        Map<String, String> variables = fullSecretsVariables();
        variables.remove("MONGO_DB_AUTH_PWD");

        ProcessingResult<Boolean> result =
            new MongoDBSecrets_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
    }

    @Test
    public void existingSecretsAreNotOverwrittenByEnvironment() {
        setMongoModuleState(Boolean.TRUE, true);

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

    // publishes a minimal state carrying only the two fields the
    // loader's guard reads — wereLoaded and mongoDbAuth
    private static void setMongoModuleState(
        Boolean mongoDbAuth,
        boolean wereLoaded
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, mongoDbAuth,
                null, null, null, null, null),
            wereLoaded));
    }

    private static void resetMongoDBModule() {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }
}
