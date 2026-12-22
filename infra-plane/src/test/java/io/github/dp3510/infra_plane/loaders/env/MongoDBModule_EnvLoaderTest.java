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
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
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
        assertFalse(MongoDBModule.wereLoaded());
    }

    @Test
    public void invalidMongoDbUseFails() {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "yes");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.wereLoaded());
    }

    @Test
    public void mongoDbUseFalseSkipsDependentVariables() {
        // a previously published state with dependent values must be
        // replaced atomically — the disabled-load candidate carries
        // MONGO_DB_USE=false and nulls everywhere else
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(true, "stale-host", 27017, true,
                "stale-db", "stale-services", "stale-configs",
                "stale-reports", "stale-tokens"), true));

        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "false");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.FALSE, MongoDBModule.config().getMongoDbUse());
        assertNull(MongoDBModule.config().getMongoDbHost());
        assertNull(MongoDBModule.config().getMongoDbPort());
        assertNull(MongoDBModule.config().getInfrastructureDataBaseName());
        assertNull(MongoDBModule.config().getServicesCollectionName());
        assertNull(MongoDBModule.config().getConfigsCollectionName());
        assertNull(MongoDBModule.config().getServicesReportsCollectionName());
        assertNull(MongoDBModule.config().getTokensCollectionName());
        assertNull(MongoDBModule.config().getMongoDbAuth());
        assertTrue(MongoDBModule.wereLoaded());
    }

    @Test
    public void mongoDbUseTrueWithAllVariablesLoads() {
        Map<String, String> variables = fullMongoDBVariables();

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, MongoDBModule.config().getMongoDbUse());
        assertEquals("mongo-host", MongoDBModule.config().getMongoDbHost());
        assertEquals(27018, MongoDBModule.config().getMongoDbPort());
        assertEquals("infrastructure", MongoDBModule.config().getInfrastructureDataBaseName());
        assertEquals("services", MongoDBModule.config().getServicesCollectionName());
        assertEquals("configs", MongoDBModule.config().getConfigsCollectionName());
        assertEquals("service-reports", MongoDBModule.config().getServicesReportsCollectionName());
        assertEquals("tokens", MongoDBModule.config().getTokensCollectionName());
        assertEquals(Boolean.TRUE, MongoDBModule.config().getMongoDbAuth());
        assertTrue(MongoDBModule.wereLoaded());
    }

    @Test
    public void mongoDbUseTrueWithMissingVariableFailsAllOrNothing() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.remove("TOKENS_COLLECTION_NAME");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.wereLoaded());
    }

    @Test
    public void mongoDbUseTrueWithInvalidPortFails() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.put("MONGO_DB_PORT", "70000");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.wereLoaded());
    }

    @Test
    public void mongoDbUseTrueWithNonNumericPortFails() {
        Map<String, String> variables = fullMongoDBVariables();
        variables.put("MONGO_DB_PORT", "not-a-port");

        ProcessingResult<Boolean> result =
            new MongoDBModule_EnvLoader(EnvironmentModule.of(variables))
                .processing();

        assertFalse(result.getSuccess());
        assertFalse(MongoDBModule.wereLoaded());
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
        MongoDBModule.publish(MongoDBModuleState.empty());
    }
}
