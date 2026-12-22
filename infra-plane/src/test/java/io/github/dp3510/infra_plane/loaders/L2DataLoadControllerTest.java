package io.github.dp3510.infra_plane.loaders;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.publishMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// orchestration tests for L2DataLoadController (st-36): the four
// LxDataLoadControllerInt entry points over an injected
// LxEnvironmentInt (EnvironmentModule.of — the same fake the env
// loader tests use). Covers: loadEnvData propagates the mongo env
// loader result AND registers the infra-plane performance module
// (non-fatal on bad perf knobs — defaults are published), loadRemoteData
// is the documented no-op success, loadEnvSecrets delegates to the
// mongo secrets loader (fails when auth secrets are absent), and
// loadRemoteSecrets takes the documented Vault-disabled skip path
public class L2DataLoadControllerTest {

    private MongoDBModuleState mongoState;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
    }

    // LOAD ENV DATA
    @Test
    public void loadEnvDataPropagatesMongoLoaderFailure(
    ) {
        // MONGO_DB_USE absent -> the env loader fails all-or-nothing
        L2DataLoadController controller = new L2DataLoadController(
            EnvironmentModule.of(new HashMap<>()));

        ProcessingResult<Boolean> result = controller.loadEnvData();

        assertFalse(result.getSuccess(), "a missing MONGO_DB_USE must fail env loading");
        assertFalse(MongoDBModule.wereLoaded());
    }

    @Test
    public void loadEnvDataWithMongoDisabledStillRegistersPerformanceModule(
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "false");

        L2DataLoadController controller = new L2DataLoadController(
            EnvironmentModule.of(variables));

        ProcessingResult<Boolean> result = controller.loadEnvData();

        assertTrue(result.getSuccess(), "MONGO_DB_USE=false is a valid env load: " + result.getMessage());
        // the performance module is published even on the disabled-mongo
        // path — defaults when the env builder finds no knobs
        InfraPlanePerformanceModule performanceModule =
            ModuleManager.getModule(InfraPlanePerformanceModule.class);
        assertNotNull(performanceModule, "the infra-plane performance module must be registered");
    }

    @Test
    public void loadEnvDataWithFullMongoVariablesLoads(
    ) {
        Map<String, String> variables = fullMongoDBVariables();

        L2DataLoadController controller = new L2DataLoadController(
            EnvironmentModule.of(variables));

        ProcessingResult<Boolean> result = controller.loadEnvData();

        assertTrue(result.getSuccess(), "full mongo env must load: " + result.getMessage());
        assertTrue(MongoDBModule.wereLoaded());
        assertEquals("infrastructure", MongoDBModule.config().getInfrastructureDataBaseName());
    }

    // LOAD REMOTE DATA — documented no-op
    @Test
    public void loadRemoteDataIsSkippedSuccess(
    ) {
        ProcessingResult<Boolean> result = new L2DataLoadController(
            EnvironmentModule.of(new HashMap<>())).loadRemoteData();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());
    }

    // LOAD ENV SECRETS — delegates to MongoDBSecrets_EnvLoader; with an
    // auth-enabled loaded mongo state and no secret env vars the load
    // must fail, never throw
    @Test
    public void loadEnvSecretsWithoutAuthEnvVarsFails(
    ) {
        publishMongoDBModuleState(
            true, "mongo-host", 27017, true,
            "infrastructure", "services", "configs",
            "service-reports", "tokens",
            true);

        ProcessingResult<Boolean> result = new L2DataLoadController(
            EnvironmentModule.of(new HashMap<>())).loadEnvSecrets();

        assertFalse(result.getSuccess(), "missing MONGO_DB_AUTH_* env vars must fail the secrets load");
    }

    // LOAD ENV SECRETS — configs not loaded yet is also a hard failure
    @Test
    public void loadEnvSecretsBeforeEnvDataFails(
    ) {
        publishMongoDBModuleState(
            null, null, null, null,
            null, null, null, null, null,
            false);

        ProcessingResult<Boolean> result = new L2DataLoadController(
            EnvironmentModule.of(new HashMap<>())).loadEnvSecrets();

        assertFalse(result.getSuccess());
    }

    // LOAD REMOTE SECRETS — with no VaultModule registered (the
    // test-scoped seed state) both vault loaders take their documented
    // skip path and the composite returns success
    @Test
    public void loadRemoteSecretsWithoutVaultSkipsSuccessfully(
    ) {
        ProcessingResult<Boolean> result = new L2DataLoadController(
            EnvironmentModule.of(new HashMap<>())).loadRemoteSecrets();

        assertTrue(result.getSuccess(), "vault-disabled remote secrets load must skip cleanly: " + result.getMessage());
        assertEquals(Boolean.TRUE, result.getData());
    }

    // HELPERS
    private static Map<String, String> fullMongoDBVariables(
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put("MONGO_DB_USE", "true");
        variables.put("MONGO_DB_HOST", "mongo-host");
        variables.put("MONGO_DB_PORT", "27017");
        variables.put("MONGO_DB_AUTH", "false");
        variables.put("INFRASTRUCTURE_DATA_BASE_NAME", "infrastructure");
        variables.put("SERVICES_COLLECTION_NAME", "services");
        variables.put("CONFIGS_COLLECTION_NAME", "configs");
        variables.put("SERVICES_REPORTS_COLLECTION_NAME", "service-reports");
        variables.put("TOKENS_COLLECTION_NAME", "tokens");
        return variables;
    }
}
