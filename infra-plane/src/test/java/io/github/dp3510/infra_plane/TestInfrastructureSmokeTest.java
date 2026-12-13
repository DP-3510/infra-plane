package io.github.dp3510.infra_plane;
// java
// mvn
// core
// sdk
// own
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class TestInfrastructureSmokeTest {

    @Test
    public void junitAssertionsWork() {
        assertEquals(2, 1 + 1);
    }

    @Test
    public void productionClassesAreOnTestClasspath() {
        assertNotNull(Main.class);
        assertEquals("io.github.dp3510.infra_plane.Main", Main.class.getName());
    }
}
