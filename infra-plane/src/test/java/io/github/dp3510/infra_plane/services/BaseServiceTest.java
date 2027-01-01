package io.github.dp3510.infra_plane.services;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.modules.MainModule;
import io.github.dp3510.core.modules.NetworkModule;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers Base_Service.status() (st-35): the boot status line composes
// the core version, app name and port from the ModuleManager-held
// MainModule/NetworkModule singletons — the test publishes explicit
// module instances so the rendered message is deterministic
public class BaseServiceTest {

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        ModuleManager.setMainModule(new MainModule(true, true, "infra-plane-test", false));
        ModuleManager.setNetworkModule(new NetworkModule());
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    @Test
    public void statusRendersCoreVersionAppNameAndPort(
    ) {
        String status = Base_Service.status();

        assertNotNull(status);
        assertTrue(status.contains("infra-plane-test"),
            "The status line must carry the app name: " + status);
        assertTrue(status.contains("is up"),
            "The status line must report the app is up: " + status);
        assertTrue(status.contains("port"),
            "The status line must carry the port: " + status);
        assertTrue(status.contains("Core version"),
            "The status line must carry the core version label: " + status);
    }
}
