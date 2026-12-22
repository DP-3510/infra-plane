package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers Configs_Service.fetchOwnedListPage (audit A3 / st-23): windowed
// pagination over the owned-id list with the ownership/isActive filter
// applied inside each window — pages may be short; the cursor is the
// reused UniversalScanCursor codec carrying (owned-id index, id)
public class ConfigsServiceOwnedListPageTest {

    private static final String SERVICE_ID = "svc-configs-page";
    private static final String OTHER_SERVICE_ID = "svc-other";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";

    private Configs_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();

        this.service = new Configs_Service(
            new Configs_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — page1 / page2 / exhaustion
    @Test
    public void fetchOwnedListPageWalksDisjointPagesCoveringAllOwnedItems(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedConfigs(new ArrayList<>(List.of("cfg-0", "cfg-1", "cfg-2", "cfg-3", "cfg-4")));
        SavedServices.add(SERVICE_ID, owner);
        for (int i = 0; i < 5; i++)
            seedConfig("cfg-" + i, true, List.of(SERVICE_ID));

        ProcessingResult<Configs_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, null);
        assertTrue(page1.getSuccess(), "Page 1 must succeed, got: " + page1.getLogStatus());
        assertEquals(2, page1.getData().getItems().size());
        assertEquals("cfg-0", page1.getData().getItems().get(0).getId());
        assertEquals("cfg-1", page1.getData().getItems().get(1).getId());
        assertTrue(page1.getData().getHasMore());
        assertNotNull(page1.getData().getNextCursor());

        ProcessingResult<Configs_Service.OwnedListPage> page2 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, page1.getData().getNextCursor());
        assertTrue(page2.getSuccess(), "Page 2 must succeed, got: " + page2.getLogStatus());
        assertEquals(2, page2.getData().getItems().size());
        assertEquals("cfg-2", page2.getData().getItems().get(0).getId());
        assertEquals("cfg-3", page2.getData().getItems().get(1).getId());
        assertTrue(page2.getData().getHasMore());
        assertNotNull(page2.getData().getNextCursor());

        ProcessingResult<Configs_Service.OwnedListPage> page3 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, page2.getData().getNextCursor());
        assertTrue(page3.getSuccess(), "Page 3 must succeed, got: " + page3.getLogStatus());
        assertEquals(1, page3.getData().getItems().size());
        assertEquals("cfg-4", page3.getData().getItems().get(0).getId());
        assertFalse(page3.getData().getHasMore());
        assertNull(page3.getData().getNextCursor());
    }

    // the filter runs inside the owned-id window, so a page can return
    // fewer items than limit while hasMore is still true — documented
    // short-page semantics
    @Test
    public void fetchOwnedListPageReturnsShortPagesWhenFilterDropsWindowEntries(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedConfigs(new ArrayList<>(List.of("cfg-ok1", "cfg-inactive", "cfg-unowned", "cfg-missing", "cfg-ok2")));
        SavedServices.add(SERVICE_ID, owner);

        seedConfig("cfg-ok1", true, List.of(SERVICE_ID));
        seedConfig("cfg-inactive", false, List.of(SERVICE_ID));
        seedConfig("cfg-unowned", true, List.of(OTHER_SERVICE_ID));
        // cfg-missing is deliberately never seeded
        seedConfig("cfg-ok2", true, List.of(SERVICE_ID));

        ProcessingResult<Configs_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 3, null);
        assertTrue(page1.getSuccess());
        assertEquals(1, page1.getData().getItems().size(), "Only cfg-ok1 survives the first window of 3 owned ids");
        assertEquals("cfg-ok1", page1.getData().getItems().get(0).getId());
        assertTrue(page1.getData().getHasMore(), "Two owned ids remain unconsumed after the first window");
        assertNotNull(page1.getData().getNextCursor());

        ProcessingResult<Configs_Service.OwnedListPage> page2 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 3, page1.getData().getNextCursor());
        assertTrue(page2.getSuccess());
        assertEquals(1, page2.getData().getItems().size());
        assertEquals("cfg-ok2", page2.getData().getItems().get(0).getId());
        assertFalse(page2.getData().getHasMore());
        assertNull(page2.getData().getNextCursor());
    }

    // limit absent -> the window runs to the end of the owned-id list and
    // the page always reports exhaustion
    @Test
    public void fetchOwnedListPageWithoutLimitReturnsAllRemainingItems(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedConfigs(new ArrayList<>(List.of("cfg-a", "cfg-b", "cfg-c")));
        SavedServices.add(SERVICE_ID, owner);
        for (String id : List.of("cfg-a", "cfg-b", "cfg-c"))
            seedConfig(id, true, List.of(SERVICE_ID));

        ProcessingResult<Configs_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 1, null);
        assertTrue(page1.getSuccess());
        assertEquals(1, page1.getData().getItems().size());
        assertEquals("cfg-a", page1.getData().getItems().get(0).getId());
        assertTrue(page1.getData().getHasMore());

        // cursor without limit -> everything after the cursor, no next page
        ProcessingResult<Configs_Service.OwnedListPage> rest = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, null, page1.getData().getNextCursor());
        assertTrue(rest.getSuccess());
        assertEquals(2, rest.getData().getItems().size());
        assertEquals("cfg-b", rest.getData().getItems().get(0).getId());
        assertEquals("cfg-c", rest.getData().getItems().get(1).getId());
        assertFalse(rest.getData().getHasMore());
        assertNull(rest.getData().getNextCursor());
    }

    // TESTS — denial and validation paths
    @Test
    public void fetchOwnedListPageDeniesMismatchedAuthHashWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<Configs_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, OTHER_HASH, 5, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageDeniesUnknownServiceWithSecurityStatus(
    ) {
        ProcessingResult<Configs_Service.OwnedListPage> result = service.fetchOwnedListPage("svc-never-seeded", AUTH_HASH, 5, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageRejectsNonPositiveLimitWithWarning(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<Configs_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 0, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageRejectsMalformedCursorWithoutException(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<Configs_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 5, "!!!not-a-cursor!!!");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    // a syntactically valid cursor whose anchor is gone from the owned
    // list must fail honestly instead of restarting or looping
    @Test
    public void fetchOwnedListPageRejectsStaleCursorWithWarning(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedConfigs(new ArrayList<>(List.of("cfg-a", "cfg-b")));
        SavedServices.add(SERVICE_ID, owner);
        seedConfig("cfg-a", true, List.of(SERVICE_ID));
        seedConfig("cfg-b", true, List.of(SERVICE_ID));

        ProcessingResult<String> staleCursor = UniversalScanCursor.encode(42, "ghost-id");
        assertTrue(staleCursor.getSuccess());

        ProcessingResult<Configs_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 5, staleCursor.getData());

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    // TOOLS
    private static Service_Model newService(
        String id,
        String authHashKey,
        boolean isActive
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setAuthHashKey(authHashKey);
        service.setIsActive(isActive);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());
        return service;
    }

    private static void seedConfig(
        String id,
        boolean isActive,
        List<String> owners
    ) {
        SavedConfigs.add(id, new Config_Model(id, isActive, owners, new HashMap<>()));
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
    }
}
