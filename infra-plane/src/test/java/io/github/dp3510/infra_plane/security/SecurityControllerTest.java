package io.github.dp3510.infra_plane.security;
// java
import java.util.ArrayList;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers every branch of SecurityController.isServiceAuthorized against
// services seeded into the static SavedServices cache — the repository
// fallback is bypassed because QuickEntitiesAccess.fetchService resolves
// from SavedServices first; SavedServices.deleteAll() in tearDown keeps
// the static cache clean for the rest of the suite
public class SecurityControllerTest {

    private static final String STORED_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        ModuleManager.resetForTests();
    }

    // TESTS — request-side guard
    @Test
    public void isServiceAuthorizedRejectsNullRequestHash() {
        boolean result = SecurityController.isServiceAuthorized("svc-guard", null);

        assertFalse(result);
    }

    @Test
    public void isServiceAuthorizedRejectsUnknownService() {
        boolean result = SecurityController.isServiceAuthorized("svc-unknown-never-seeded", STORED_HASH);

        assertFalse(result);
    }

    // TESTS — service state guards
    @Test
    public void isServiceAuthorizedRejectsInactiveService() {
        SavedServices.add("svc-inactive", newService("svc-inactive", STORED_HASH, false));

        boolean result = SecurityController.isServiceAuthorized("svc-inactive", STORED_HASH);

        assertFalse(result);
    }

    @Test
    public void isServiceAuthorizedRejectsServiceWithNullStoredHash() {
        SavedServices.add("svc-null-stored", newService("svc-null-stored", null, true));

        boolean result = SecurityController.isServiceAuthorized("svc-null-stored", STORED_HASH);

        assertFalse(result);
    }

    @Test
    public void isServiceAuthorizedRejectsServiceWithEmptyStoredHash() {
        SavedServices.add("svc-empty-stored", newService("svc-empty-stored", "", true));

        boolean result = SecurityController.isServiceAuthorized("svc-empty-stored", STORED_HASH);

        assertFalse(result);
    }

    // TESTS — hash comparison
    @Test
    public void isServiceAuthorizedAcceptsMatchingHash() {
        SavedServices.add("svc-match", newService("svc-match", STORED_HASH, true));

        boolean result = SecurityController.isServiceAuthorized("svc-match", STORED_HASH);

        assertTrue(result);
    }

    @Test
    public void isServiceAuthorizedAcceptsHashProducedByHashAuthClearKey() {
        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey("service-secret");
        assertTrue(hashResult.getSuccess());
        assertNotNull(hashResult.getData());

        SavedServices.add("svc-real-hash", newService("svc-real-hash", hashResult.getData(), true));

        boolean result = SecurityController.isServiceAuthorized("svc-real-hash", hashResult.getData());

        assertTrue(result);
    }

    @Test
    public void isServiceAuthorizedRejectsNonMatchingHash() {
        SavedServices.add("svc-mismatch", newService("svc-mismatch", STORED_HASH, true));

        boolean result = SecurityController.isServiceAuthorized("svc-mismatch", OTHER_HASH);

        assertFalse(result);
    }

    @Test
    public void isServiceAuthorizedRejectsDifferentLengthRequestHash() {
        SavedServices.add("svc-length", newService("svc-length", STORED_HASH, true));

        boolean result = SecurityController.isServiceAuthorized("svc-length", "abc");

        assertFalse(result);
    }

    @Test
    public void isServiceAuthorizedRejectsEmptyRequestHash() {
        SavedServices.add("svc-empty-request", newService("svc-empty-request", STORED_HASH, true));

        boolean result = SecurityController.isServiceAuthorized("svc-empty-request", "");

        assertFalse(result);
    }

    // TOOLS
    private Service_Model newService(
        String id,
        String authHashKey,
        boolean isActive
    ) {
        return new Service_Model(
            id,
            authHashKey,
            isActive,
            new ArrayList<String>(),
            new ArrayList<Report_Model>(),
            new ArrayList<String>(),
            new ArrayList<DataBase_Model>()
        );
    }
}
