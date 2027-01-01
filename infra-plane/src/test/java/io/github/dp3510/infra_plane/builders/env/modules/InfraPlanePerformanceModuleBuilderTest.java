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
        assertEquals(300000L, configurations.getCollectionCacheTtlMs());
        assertEquals(4096, configurations.getCollectionCacheMaxSize());
        assertEquals(1000L, configurations.getSavedEntitiesSweepIntervalMs());
        assertEquals(10000, configurations.getUniversalMaxIdsPerRequest());
        assertEquals(1000, configurations.getUniversalMaxDocumentsPerRequest());
        assertEquals(64, configurations.getCreateCollectionMaxIndexes());
        assertEquals(1024, configurations.getScanIndexCacheMaxSize());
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
        variables.put("INFRA_PLANE_COLLECTION_CACHE_TTL_MS", "60000");
        variables.put("INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE", "128");
        variables.put("INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS", "250");
        variables.put("INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST", "500");
        variables.put("INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST", "50");
        variables.put("INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES", "8");
        variables.put("INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE", "256");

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
        assertEquals(60000L, configurations.getCollectionCacheTtlMs());
        assertEquals(128, configurations.getCollectionCacheMaxSize());
        assertEquals(250L, configurations.getSavedEntitiesSweepIntervalMs());
        assertEquals(500, configurations.getUniversalMaxIdsPerRequest());
        assertEquals(50, configurations.getUniversalMaxDocumentsPerRequest());
        assertEquals(8, configurations.getCreateCollectionMaxIndexes());
        assertEquals(256, configurations.getScanIndexCacheMaxSize());
    }

    @Test
    public void unlimitedEscapeHatchAcceptedOnMaxSizeKnobs() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE", "-1");
        variables.put("INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE", "-1");

        ProcessingResult<InfraPlanePerformanceModule> result =
            new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                .build();

        assertTrue(result.getSuccess());
        assertEquals(-1, result.getData().getCollectionCacheMaxSize());
        assertEquals(-1, result.getData().getScanIndexCacheMaxSize());
    }

    @Test
    public void nonPositiveAuditKnobsFailWholeBuild() {
        String[] zeroValuedKeys = {
            "INFRA_PLANE_COLLECTION_CACHE_TTL_MS",
            "INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS",
            "INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST",
            "INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST",
            "INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES"
        };

        for (int i = 0; i < zeroValuedKeys.length; i++) {
            Map<String, String> variables = new HashMap<>();
            variables.put(zeroValuedKeys[i], "0");

            ProcessingResult<InfraPlanePerformanceModule> result =
                new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                    .build();

            assertFalse(result.getSuccess(), zeroValuedKeys[i] + " = 0 must fail the build");
            assertNull(result.getData());
        }
    }

    @Test
    public void invalidMaxSizeEscapeValuesFailWholeBuild() {
        // -1 is the only negative value the *_MAX_SIZE knobs accept;
        // 0 and any value below -1 fail the whole build
        String[] maxSizeKeys = {
            "INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE",
            "INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE"
        };
        String[] badValues = { "0", "-2", "-100" };

        for (int i = 0; i < maxSizeKeys.length; i++) {
            for (int j = 0; j < badValues.length; j++) {
                Map<String, String> variables = new HashMap<>();
                variables.put(maxSizeKeys[i], badValues[j]);

                ProcessingResult<InfraPlanePerformanceModule> result =
                    new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                        .build();

                assertFalse(result.getSuccess(), maxSizeKeys[i] + " = " + badValues[j] + " must fail the build");
                assertNull(result.getData());
            }
        }
    }

    @Test
    public void nonNumericAuditKnobFailsWholeBuild() {
        String[] auditKeys = {
            "INFRA_PLANE_COLLECTION_CACHE_TTL_MS",
            "INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE",
            "INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS",
            "INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST",
            "INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST",
            "INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES",
            "INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE"
        };

        for (int i = 0; i < auditKeys.length; i++) {
            Map<String, String> variables = new HashMap<>();
            variables.put(auditKeys[i], "not-a-number");

            ProcessingResult<InfraPlanePerformanceModule> result =
                new InfraPlanePerformanceModuleBuilder(EnvironmentModule.of(variables))
                    .build();

            assertFalse(result.getSuccess(), auditKeys[i] + " non-numeric must fail the build");
            assertNull(result.getData());
        }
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
