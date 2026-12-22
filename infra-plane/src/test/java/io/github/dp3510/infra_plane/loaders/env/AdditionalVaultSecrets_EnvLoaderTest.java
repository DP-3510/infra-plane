package io.github.dp3510.infra_plane.loaders.env;
// java
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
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
        setMongoDbAuth(Boolean.TRUE);

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void loadingSkippedWhenVaultIsDisabled() {
        setMongoDbAuth(Boolean.TRUE);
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
        setMongoDbAuth(Boolean.FALSE);

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void secretsAreLoadedFromEnvironment() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        setMongoDbAuth(Boolean.TRUE);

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
    public void storedSecretArraysAreWipedAfterPut() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        setMongoDbAuth(Boolean.TRUE);

        LxSecretStoreInt realStore = ModuleManager.getSecretManager();
        RecordingSecretStore recordingStore = new RecordingSecretStore(realStore);
        ModuleManager.removeModule(LxSecretStoreInt.class);
        ModuleManager.addModule(LxSecretStoreInt.class, recordingStore);

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(fullVaultVariables()))
                .processing();

        assertTrue(result.getSuccess());

        // the char[] intermediates handed to put() are caller-owned and
        // must be fully wiped; put() stored defensive copies, so the
        // recorded references being all-NUL proves only the intermediates
        // were zeroed while the store kept the real secrets
        assertEquals(2, recordingStore.getRecordedSecrets().size());
        for (char[] recorded : recordingStore.getRecordedSecrets()) {
            assertNotNull(recorded);
            for (char c : recorded)
                assertEquals('\0', c);
        }

        assertEquals("secret/path.json", fetchSecret("ADDITIONAL_VAULT_SECRET_PATH"));
        assertEquals("secret-token", fetchSecret("ADDITIONAL_VAULT_SECRET_TOKEN"));
    }

    @Test
    public void parsedSecretArrayIsWipedWhenSiblingSecretIsMissing() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        setMongoDbAuth(Boolean.TRUE);

        // tracks the exact char[] parseCharArray hands the loader so the
        // partial-failure wipe is observable even though put() is never
        // reached for the successful sibling
        List<char[]> trackedArrays = new ArrayList<>();
        Map<String, String> variables = fullVaultVariables();
        variables.remove("ADDITIONAL_VAULT_SECRET_TOKEN");
        LxEnvironmentInt trackingEnvironment =
            trackingParseCharArray(EnvironmentModule.of(variables), trackedArrays);

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(trackingEnvironment)
                .processing();

        assertFalse(result.getSuccess());
        assertEquals(1, trackedArrays.size());
        for (char c : trackedArrays.get(0))
            assertEquals('\0', c);
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
    }

    @Test
    public void missingSecretVariableFails() {
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        setMongoDbAuth(Boolean.TRUE);

        Map<String, String> variables = fullVaultVariables();
        variables.remove("ADDITIONAL_VAULT_SECRET_TOKEN");

        ProcessingResult<Boolean> result =
            new AdditionalVaultSecrets_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
    }

    // LxSecretStoreInt decorator recording every char[] reference handed
    // to put() for the additional-Vault secret keys; every other call
    // delegates to the real store
    private static class RecordingSecretStore implements LxSecretStoreInt {

        private final LxSecretStoreInt delegate;
        private final List<char[]> recordedSecrets = new ArrayList<>();

        public RecordingSecretStore(
            LxSecretStoreInt delegate
        ) {
            this.delegate = delegate;
        }

        public List<char[]> getRecordedSecrets() {
            return this.recordedSecrets;
        }

        @Override
        public ProcessingResult<Boolean> put(
            String key,
            char[] secret
        ) {
            if (key != null && key.startsWith("ADDITIONAL_VAULT_SECRET_"))
                this.recordedSecrets.add(secret);
            return this.delegate.put(key, secret);
        }

        @Override
        public boolean exist(String key) { return this.delegate.exist(key); }

        @Override
        public ProcessingResult<char[]> get(String key) { return this.delegate.get(key); }

        @Override
        public ProcessingResult<Boolean> remove(String key) { return this.delegate.remove(key); }

        @Override
        public Set<String> keySet() { return this.delegate.keySet(); }

        @Override
        public void clear() { this.delegate.clear(); }

        @Override
        public void use(String key, SecretAction action) { this.delegate.use(key, action); }

        @Override
        public void useAndClear(String key, SecretAction action) { this.delegate.useAndClear(key, action); }
    }

    // wraps an LxEnvironmentInt and records the exact char[] instances
    // successful parseCharArray calls return, so tests can prove the
    // loader wipes its caller-owned intermediates even on failure paths
    // where put() is never reached
    private static LxEnvironmentInt trackingParseCharArray(
        LxEnvironmentInt delegate,
        List<char[]> trackedArrays
    ) {
        return (LxEnvironmentInt) Proxy.newProxyInstance(
            AdditionalVaultSecrets_EnvLoaderTest.class.getClassLoader(),
            new Class<?>[] { LxEnvironmentInt.class },
            (proxy, method, args) -> {
                try {
                    Object result = method.invoke(delegate, args);
                    if ("parseCharArray".equals(method.getName()) && result instanceof ProcessingResult) {
                        ProcessingResult<?> parseResult = (ProcessingResult<?>) result;
                        if (parseResult.getSuccess() && parseResult.getData() instanceof char[])
                            trackedArrays.add((char[]) parseResult.getData());
                    }
                    return result;
                }
                catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        );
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

    // publishes a minimal state carrying only the mongoDbAuth flag the
    // loader's guard reads
    private static void setMongoDbAuth(
        Boolean mongoDbAuth
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, mongoDbAuth,
                null, null, null, null, null),
            false));
    }

    private static void resetMongoDBModule() {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }
}
