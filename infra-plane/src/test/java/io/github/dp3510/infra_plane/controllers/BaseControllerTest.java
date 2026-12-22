package io.github.dp3510.infra_plane.controllers;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.modules.NetworkModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// controller-level test for Base_Controller.status() (st-36): the only
// endpoint under /infra-plane delegates to Base_Service.status(), which
// composes the core MainModule identity + the NetworkModule port. The
// test-scoped registry reset seeds MainModule but NOT NetworkModule, so
// the test installs a default NetworkModule to mirror a booted runtime
public class BaseControllerTest {

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        ModuleManager.setNetworkModule(new NetworkModule());
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS
    @Test
    public void statusReturnsCoreIdentityAndPort(
    ) {
        String status = new Base_Controller().status();

        assertNotNull(status);
        assertFalse(status.isBlank());
        assertTrue(status.contains("is up"), "status must report the app is up: " + status);
        assertTrue(status.contains("port"), "status must report the app port: " + status);
    }

    @Test
    public void statusIsStableAcrossCalls(
    ) {
        Base_Controller controller = new Base_Controller();

        String first = controller.status();
        String second = controller.status();

        assertNotNull(first);
        assertNotNull(second);
        assertTrue(first.contains(second) || second.contains(first) || first.equals(second));
    }
}
