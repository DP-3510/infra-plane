package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.security.LxSecurityPolicyInt;
import io.github.dp3510.core.security.OpenSecurityPolicyModule;
// sdk
// own
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InfraPlanePerformanceModuleTest {

    @BeforeEach
    public void setUp() {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
    }

    @AfterEach
    public void tearDown() {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
    }

    @Test
    public void noArgConstructorProducesDefaults() {
        InfraPlanePerformanceModule configurations = new InfraPlanePerformanceModule();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertEquals(536870912L, configurations.getBinaryMaxBytes());
        assertEquals(300000L, configurations.getCollectionCacheTtlMs());
        assertEquals(4096, configurations.getCollectionCacheMaxSize());
        assertEquals(1000L, configurations.getSavedEntitiesSweepIntervalMs());
        assertEquals(10000, configurations.getUniversalMaxIdsPerRequest());
        assertEquals(1000, configurations.getUniversalMaxDocumentsPerRequest());
        assertEquals(64, configurations.getCreateCollectionMaxIndexes());
        assertEquals(1024, configurations.getScanIndexCacheMaxSize());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void fullConstructorProducesAreSetInstance() {
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1234L, -1, 50);

        assertEquals(1234L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(-1, configurations.getSavedEntitiesMaxSize());
        assertEquals(50, configurations.getUniversalBatchSize());
        assertEquals(536870912L, configurations.getBinaryMaxBytes());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void resolveWithoutRegisteredModuleReturnsDefaults() {
        InfraPlanePerformanceModule configurations = InfraPlanePerformanceModule.resolve();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertEquals(536870912L, configurations.getBinaryMaxBytes());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void binaryMaxBytesDefaultsTo512MiBInEveryOverload() {
        // the ctor matrix: every overload that does not take an explicit
        // binary max-bytes falls back to the built-in 512 MiB default
        assertEquals(536870912L, new InfraPlanePerformanceModule().getBinaryMaxBytes());
        assertEquals(536870912L, new InfraPlanePerformanceModule(1L, 2, 3).getBinaryMaxBytes());
        assertEquals(536870912L, new InfraPlanePerformanceModule(1L, 2, 3, 4).getBinaryMaxBytes());
        assertEquals(536870912L, new InfraPlanePerformanceModule(1L, 2, 3, (LxSecurityPolicyInt) null).getBinaryMaxBytes());
        assertEquals(536870912L, new InfraPlanePerformanceModule(1L, 2, 3, 4, (LxSecurityPolicyInt) null).getBinaryMaxBytes());
    }

    @Test
    public void explicitBinaryMaxBytesIsStoredWithAreSet() {
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1L, 2, 3, 4, 4096L, null);

        assertEquals(4096L, configurations.getBinaryMaxBytes());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void universalScanPageSizeDefaultsTo1000InEveryOverload() {
        // the full ctor matrix: every overload that does not take an
        // explicit scan page size falls back to the built-in default 1000
        assertEquals(1000, new InfraPlanePerformanceModule().getUniversalScanPageSize());
        assertEquals(1000, new InfraPlanePerformanceModule(1L, 2, 3).getUniversalScanPageSize());
        assertEquals(1000, new InfraPlanePerformanceModule(1L, 2, 3, (LxSecurityPolicyInt) null).getUniversalScanPageSize());
        assertEquals(1000, new InfraPlanePerformanceModule(1L, 2, 3, new OpenSecurityPolicyModule()).getUniversalScanPageSize());
    }

    @Test
    public void explicitUniversalScanPageSizeIsStoredWithAreSet() {
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1L, 2, 3, 42);

        assertEquals(42, configurations.getUniversalScanPageSize());
        assertEquals(1L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(2, configurations.getSavedEntitiesMaxSize());
        assertEquals(3, configurations.getUniversalBatchSize());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void policyInjectionOverloadKeepsTheScanDefaultAndInjectsThePolicy() {
        LxSecurityPolicyInt policy = new OpenSecurityPolicyModule();

        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1L, 2, 3, policy);

        assertEquals(1000, configurations.getUniversalScanPageSize());
        assertSame(policy, configurations.getSecurityPolicy());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void fullConstructorWithPolicyStoresTheScanPageSizeAndThePolicy() {
        LxSecurityPolicyInt policy = new OpenSecurityPolicyModule();

        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1L, 2, 3, 42, policy);

        assertEquals(42, configurations.getUniversalScanPageSize());
        assertSame(policy, configurations.getSecurityPolicy());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void resolveWithoutRegisteredModuleReturnsTheScanDefault() {
        InfraPlanePerformanceModule configurations = InfraPlanePerformanceModule.resolve();

        assertEquals(1000, configurations.getUniversalScanPageSize());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void legacyFullConstructorFallsBackToAuditKnobDefaults() {
        // the pre-st-07 six-arg ctor keeps compiling: the audit-hardening
        // knobs take their built-in defaults while the explicit knobs are
        // stored as given
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1L, 2, 3, 4, 4096L, null);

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
    public void extendedFullConstructorStoresEveryAuditKnob() {
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(
                1L, 2, 3, 4, 4096L,
                60000L, 128, 250L, 500, 50, 8, 256,
                null);

        assertEquals(60000L, configurations.getCollectionCacheTtlMs());
        assertEquals(128, configurations.getCollectionCacheMaxSize());
        assertEquals(250L, configurations.getSavedEntitiesSweepIntervalMs());
        assertEquals(500, configurations.getUniversalMaxIdsPerRequest());
        assertEquals(50, configurations.getUniversalMaxDocumentsPerRequest());
        assertEquals(8, configurations.getCreateCollectionMaxIndexes());
        assertEquals(256, configurations.getScanIndexCacheMaxSize());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void resolveWithRegisteredModuleReturnsRegisteredInstance() {
        InfraPlanePerformanceModule registered =
            new InfraPlanePerformanceModule(42L, 7, 9);
        ModuleManager.addModule(InfraPlanePerformanceModule.class, registered);

        InfraPlanePerformanceModule configurations = InfraPlanePerformanceModule.resolve();

        assertSame(registered, configurations);
    }
}
