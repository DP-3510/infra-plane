package io.github.dp3510.infra_plane.loaders.env;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MongoDBModule_EnvLoaderTest {

    @BeforeEach
    public void setUp() {
        resetMongoDBModule();
    }

    @AfterEach
    public void tearDown() {
        resetMongoDBModule();
    }

    @Test
    public void missingMongoDbUseFails() {
        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(new HashMap<>()))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void invalidMongoDbUseFails() {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "yes");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void mongoDbUseFalseSkipsDependentVariables() {
        MongoDBModule.MONGO_DB_HOST = "stale-host";
        MongoDBModule.MONGO_DB_PORT = 27017;

        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "false");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.FALSE, MongoDBModule.MONGO_DB_USE);
        assertNull(MongoDBModule.MONGO_DB_HOST);
        assertNull(MongoDBModule.MONGO_DB_PORT);
        assertNull(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME);
        assertNull(MongoDBModule.SERVICES_COLLECTION_NAME);
        assertNull(MongoDBModule.CONFIGS_COLLECTION_NAME);
        assertNull(MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME);
        assertNull(MongoDBModule.TOKENS_COLLECTION_NAME);
        assertNull(MongoDBModule.MONGO_DB_AUTH);
        assertTrue(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void mongoDbUseTrueWithAllVariablesLoads() {
        Map<String, String> variables = fullMongoDBVariables();

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, MongoDBModule.MONGO_DB_USE);
        assertEquals("mongo-host", MongoDBModule.MONGO_DB_HOST);
        assertEquals(27018, MongoDBModule.MONGO_DB_PORT);
        assertEquals("infrastructure", MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME);
        assertEquals("services", MongoDBModule.SERVICES_COLLECTION_NAME);
        assertEquals("configs", MongoDBModule.CONFIGS_COLLECTION_NAME);
        assertEquals("service-reports", MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME);
        assertEquals("tokens", MongoDBModule.TOKENS_COLLECTION_NAME);
        assertEquals(Boolean.TRUE, MongoDBModule.MONGO_DB_AUTH);
        assertTrue(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void mongoDbUseTrueWithMissingVariableFailsAllOrNothing() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.remove("TOKENS_COLLECTION_NAME");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void mongoDbUseTrueWithInvalidPortFails() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.put("MONGO_DB_PORT", "70000");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.WERE_LOADED);
    }

    @Test
    public void mongoDbUseTrueWithNonNumericPortFails() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.put("MONGO_DB_PORT", "not-a-port");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.WERE_LOADED);
    }

    private static Map<String, String> fullMongoDBVariables() {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "true");
        variables.put("MONGO_DB_HOST", "mongo-host");
        variables.put("MONGO_DB_PORT", "27018");
        variables.put("INFRASTRUCTURE_DATA_BASE_NAME", "infrastructure");
        variables.put("SERVICES_COLLECTION_NAME", "services");
        variables.put("CONFIGS_COLLECTION_NAME", "configs");
        variables.put("SERVICES_REPORTS_COLLECTION_NAME", "service-reports");
        variables.put("TOKENS_COLLECTION_NAME", "tokens");
        variables.put("MONGO_DB_AUTH", "true");
        return variables;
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
