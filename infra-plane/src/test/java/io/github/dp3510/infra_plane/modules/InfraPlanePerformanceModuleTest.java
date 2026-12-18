package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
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
        assertFalse(configurations.getAreSet());
    }

    @Test
    public void fullConstructorProducesAreSetInstance() {
        InfraPlanePerformanceModule configurations =
            new InfraPlanePerformanceModule(1234L, -1, 50);

        assertEquals(1234L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(-1, configurations.getSavedEntitiesMaxSize());
        assertEquals(50, configurations.getUniversalBatchSize());
        assertTrue(configurations.getAreSet());
    }

    @Test
    public void resolveWithoutRegisteredModuleReturnsDefaults() {
        InfraPlanePerformanceModule configurations = InfraPlanePerformanceModule.resolve();

        assertEquals(600000L, configurations.getSavedEntitiesIdleTtlMs());
        assertEquals(10000, configurations.getSavedEntitiesMaxSize());
        assertEquals(1000, configurations.getUniversalBatchSize());
        assertFalse(configurations.getAreSet());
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
