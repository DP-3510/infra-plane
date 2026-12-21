package io.github.dp3510.infra_plane.builders.env.modules;
// java
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InfraPlanePerformanceModuleBuilderTest {

    @Test
    public void emptyEnvironmentBuildsDefaults() {
        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(new HashMap<>()))
                .build();

        assertTrue(result.getSuccess());
        InfraPlanePerformanceModule configurations = result.getData();
        assertNotNull(configurations);
        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertEquals(1000, configurations.getUniversalScanPageSize());
        assertEquals(536870912L, configurations.getBinaryMaxBytes());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void environmentVariablesAreParsedIntoConfiguration() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "123456");
        variables.put("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", "-1");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "250");
        variables.put("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", "42");
        variables.put("INFRA_PLANE_BINARY_MAX_BYTES", "1048576");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertTrue(result.getSuccess());
        InfraPlanePerformanceModule configurations = result.getData();
        assertEquals(123456L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(-1, configurations.getSavedEntitiesMaxSize());
        assertEquals(250, configurations.getUniversalBatchSize());
        assertEquals(42, configurations.getUniversalScanPageSize());
        assertEquals(1048576L, configurations.getBinaryMaxBytes());
    }

    @Test
    public void nonPositiveBinaryMaxBytesFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_BINARY_MAX_BYTES", "0");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());

        variables.put("INFRA_PLANE_BINARY_MAX_BYTES", "not-a-number");

        result = new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
            .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void negativeMaxSizeEscapeHatchIsAccepted() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", "-1");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertTrue(result.getSuccess());
        assertEquals(-1, result.getData().getSavedEntitiesMaxSize());
    }

    @Test
    public void invalidIntegerVariableFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "not-a-number");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "250");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void outOfRangeBatchSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "0");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void negativeBatchSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "-3");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void zeroScanPageSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", "0");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "250");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void negativeScanPageSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", "-3");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void nonNumericScanPageSizeFailsWholeBuild() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", "not-a-number");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void buildIsAllOrNothingOnMixedValidity() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", "999999");
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "abc");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void staticProcessingWithEnvironmentDelegatesToBuilder() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", "77");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertTrue(result.getSuccess());
        assertEquals(77, result.getData().getUniversalBatchSize());
    }
}
