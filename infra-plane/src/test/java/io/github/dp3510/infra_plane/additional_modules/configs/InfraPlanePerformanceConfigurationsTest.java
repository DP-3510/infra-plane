package io.github.dp3510.infra_plane.additional_modules.configs;
// java
// mvn
// core
import io.github.dp3510.core.main.ModuleManager;
// sdk
// own
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InfraPlanePerformanceConfigurationsTest {

    private static final String MODULE_KEY = "infra-plane-performance-config";

    @BeforeEach
    public void setUp() {
        ModuleManager.removeAdditionalModule(MODULE_KEY);
    }

    @AfterEach
    public void tearDown() {
        ModuleManager.removeAdditionalModule(MODULE_KEY);
    }

    @Test
    public void noArgConstructorProducesDefaults() {
        InfraPlanePerformanceConfigurations configurations = new InfraPlanePerformanceConfigurations();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void fullConstructorProducesAreSetInstance() {
        InfraPlanePerformanceConfigurations configurations =
            new InfraPlanePerformanceConfigurations(1234L, -1, 50);

        assertEquals(1234L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(-1, configurations.getSavedEntitiesMaxSize());
        assertEquals(50, configurations.getUniversalBatchSize());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void resolveWithoutRegisteredModuleReturnsDefaults() {
        InfraPlanePerformanceConfigurations configurations = InfraPlanePerformanceConfigurations.resolve();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void resolveWithWrongTypeModuleReturnsDefaults() {
        ModuleManager.addAdditionalModule(MODULE_KEY, "not-a-configuration");

        InfraPlanePerformanceConfigurations configurations = InfraPlanePerformanceConfigurations.resolve();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void resolveWithRegisteredModuleReturnsRegisteredInstance() {
        InfraPlanePerformanceConfigurations registered =
            new InfraPlanePerformanceConfigurations(42L, 7, 9);
        ModuleManager.addAdditionalModule(MODULE_KEY, registered);

        InfraPlanePerformanceConfigurations configurations = InfraPlanePerformanceConfigurations.resolve();

        assertSame(registered, configurations);
    }
}
