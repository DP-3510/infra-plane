package io.github.dp3510.infra_plane.additional_modules.configs.builders.env;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import io.github.dp3510.infra_plane.additional_modules.configs.InfraPlanePerformanceConfigurations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InfraPlanePerformanceConfigurationsBuilderTest {

    @Test
    public void emptyEnvironmentBuildsDefaults() {
        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(new HashMap<>()))
                .processingWithResult();

        assertTrue(result.getSuccess());
        InfraPlanePerformanceConfigurations configurations = result.getData();
        assertNotNull(configurations);
        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void environmentVariablesAreParsedIntoConfiguration() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "123456");
        variables.put("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", "-1");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "250");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertTrue(result.getSuccess());
        InfraPlanePerformanceConfigurations configurations = result.getData();
        assertEquals(123456L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(-1, configurations.getSavedEntitiesMaxSize());
        assertEquals(250, configurations.getUniversalBatchSize());
    }

    @Test
    public void negativeMaxSizeEscapeHatchIsAccepted() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", "-1");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertTrue(result.getSuccess());
        assertEquals(-1, result.getData().getSavedEntitiesMaxSize());
    }

    @Test
    public void invalidIntegerVariableFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "not-a-number");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "250");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void outOfRangeBatchSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "0");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void negativeBatchSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "-3");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void buildIsAllOrNothingOnMixedValidity() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "999999");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "abc");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            new InfraPlanePerformanceConfigurationsBuilder(Environment.of(variables))
                .processingWithResult();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void staticProcessingWithEnvironmentDelegatesToBuilder() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "77");

        ProcessingResult<InfraPlanePerformanceConfigurations> result =
            InfraPlanePerformanceConfigurationsBuilder.processing(Environment.of(variables));

        assertTrue(result.getSuccess());
        assertEquals(77, result.getData().getUniversalBatchSize());
    }
}
