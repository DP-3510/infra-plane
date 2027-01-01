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
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers ServiceReports_Service.fetchOwnedListPage (audit A3 / st-23):
// windowed pagination over the ownedServiceReports id list with the
// ownership/isActive filter applied inside each window — pages may be
// short; cursor reuses the UniversalScanCursor codec carrying
// (owned-id index, id)
public class ServiceReportsServiceOwnedListPageTest {

    private static final String SERVICE_ID = "svc-reports-page";
    private static final String OTHER_SERVICE_ID = "svc-other";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";

    private ServiceReports_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();

        this.service = new ServiceReports_Service(
            new ServiceReports_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));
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
        owner.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model("rep-0", new ArrayList<>()),
            new Report_Model("rep-1", new ArrayList<>()),
            new Report_Model("rep-2", new ArrayList<>()),
            new Report_Model("rep-3", new ArrayList<>()),
            new Report_Model("rep-4", new ArrayList<>()))));
        SavedServices.add(SERVICE_ID, owner);
        for (int i = 0; i < 5; i++)
            SavedServiceReports.add("rep-" + i, newServiceReport("rep-" + i, true, List.of(SERVICE_ID)));

        ProcessingResult<ServiceReports_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, null);
        assertTrue(page1.getSuccess(), "Page 1 must succeed, got: " + page1.getLogStatus());
        assertEquals(2, page1.getData().getItems().size());
        assertEquals("rep-0", page1.getData().getItems().get(0).getId());
        assertEquals("rep-1", page1.getData().getItems().get(1).getId());
        assertTrue(page1.getData().getHasMore());
        assertNotNull(page1.getData().getNextCursor());

        ProcessingResult<ServiceReports_Service.OwnedListPage> page2 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, page1.getData().getNextCursor());
        assertTrue(page2.getSuccess(), "Page 2 must succeed, got: " + page2.getLogStatus());
        assertEquals(2, page2.getData().getItems().size());
        assertEquals("rep-2", page2.getData().getItems().get(0).getId());
        assertEquals("rep-3", page2.getData().getItems().get(1).getId());
        assertTrue(page2.getData().getHasMore());
        assertNotNull(page2.getData().getNextCursor());

        ProcessingResult<ServiceReports_Service.OwnedListPage> page3 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 2, page2.getData().getNextCursor());
        assertTrue(page3.getSuccess(), "Page 3 must succeed, got: " + page3.getLogStatus());
        assertEquals(1, page3.getData().getItems().size());
        assertEquals("rep-4", page3.getData().getItems().get(0).getId());
        assertFalse(page3.getData().getHasMore());
        assertNull(page3.getData().getNextCursor());
    }

    // short pages: the window consumes owned-id entries that the
    // ownership/isActive filter then drops
    @Test
    public void fetchOwnedListPageReturnsShortPagesWhenFilterDropsWindowEntries(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model("rep-ok1", new ArrayList<>()),
            new Report_Model("rep-inactive", new ArrayList<>()),
            new Report_Model("rep-unowned", new ArrayList<>()),
            new Report_Model("rep-missing", new ArrayList<>()),
            new Report_Model("rep-ok2", new ArrayList<>()))));
        SavedServices.add(SERVICE_ID, owner);

        SavedServiceReports.add("rep-ok1", newServiceReport("rep-ok1", true, List.of(SERVICE_ID)));
        SavedServiceReports.add("rep-inactive", newServiceReport("rep-inactive", false, List.of(SERVICE_ID)));
        SavedServiceReports.add("rep-unowned", newServiceReport("rep-unowned", true, List.of(OTHER_SERVICE_ID)));
        // rep-missing is deliberately never seeded
        SavedServiceReports.add("rep-ok2", newServiceReport("rep-ok2", true, List.of(SERVICE_ID)));

        ProcessingResult<ServiceReports_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 3, null);
        assertTrue(page1.getSuccess());
        assertEquals(1, page1.getData().getItems().size(), "Only rep-ok1 survives the first window of 3 owned ids");
        assertEquals("rep-ok1", page1.getData().getItems().get(0).getId());
        assertTrue(page1.getData().getHasMore());
        assertNotNull(page1.getData().getNextCursor());

        ProcessingResult<ServiceReports_Service.OwnedListPage> page2 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 3, page1.getData().getNextCursor());
        assertTrue(page2.getSuccess());
        assertEquals(1, page2.getData().getItems().size());
        assertEquals("rep-ok2", page2.getData().getItems().get(0).getId());
        assertFalse(page2.getData().getHasMore());
        assertNull(page2.getData().getNextCursor());
    }

    // limit absent -> window runs to the end; cursor without limit ->
    // everything after the cursor
    @Test
    public void fetchOwnedListPageWithoutLimitReturnsAllRemainingItems(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model("rep-a", new ArrayList<>()),
            new Report_Model("rep-b", new ArrayList<>()),
            new Report_Model("rep-c", new ArrayList<>()))));
        SavedServices.add(SERVICE_ID, owner);
        for (String id : List.of("rep-a", "rep-b", "rep-c"))
            SavedServiceReports.add(id, newServiceReport(id, true, List.of(SERVICE_ID)));

        ProcessingResult<ServiceReports_Service.OwnedListPage> page1 = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 1, null);
        assertTrue(page1.getSuccess());
        assertEquals(1, page1.getData().getItems().size());
        assertEquals("rep-a", page1.getData().getItems().get(0).getId());
        assertTrue(page1.getData().getHasMore());

        ProcessingResult<ServiceReports_Service.OwnedListPage> rest = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, null, page1.getData().getNextCursor());
        assertTrue(rest.getSuccess());
        assertEquals(2, rest.getData().getItems().size());
        assertEquals("rep-b", rest.getData().getItems().get(0).getId());
        assertEquals("rep-c", rest.getData().getItems().get(1).getId());
        assertFalse(rest.getData().getHasMore());
        assertNull(rest.getData().getNextCursor());
    }

    // a null ownedServiceReports list is tolerated as an empty owned-id
    // list, never an NPE -> EXCEPTION
    @Test
    public void fetchOwnedListPageToleratesNullOwnedServiceReports(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(null);
        SavedServices.add(SERVICE_ID, owner);

        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 5, null);

        assertTrue(result.getSuccess(), "A null owned-reports list must not produce an EXCEPTION, got: " + result.getLogStatus());
        assertNotNull(result.getData());
        assertTrue(result.getData().getItems().isEmpty());
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
    }

    // TESTS — denial and validation paths
    @Test
    public void fetchOwnedListPageDeniesMismatchedAuthHashWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, OTHER_HASH, 5, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageDeniesUnknownServiceWithSecurityStatus(
    ) {
        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage("svc-never-seeded", AUTH_HASH, 5, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageRejectsNonPositiveLimitWithWarning(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, -1, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageRejectsMalformedCursorWithoutException(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 5, "!!!not-a-cursor!!!");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    @Test
    public void fetchOwnedListPageRejectsStaleCursorWithWarning(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model("rep-a", new ArrayList<>()),
            new Report_Model("rep-b", new ArrayList<>()))));
        SavedServices.add(SERVICE_ID, owner);
        SavedServiceReports.add("rep-a", newServiceReport("rep-a", true, List.of(SERVICE_ID)));
        SavedServiceReports.add("rep-b", newServiceReport("rep-b", true, List.of(SERVICE_ID)));

        ProcessingResult<String> staleCursor = UniversalScanCursor.encode(42, "ghost-id");
        assertTrue(staleCursor.getSuccess());

        ProcessingResult<ServiceReports_Service.OwnedListPage> result = service.fetchOwnedListPage(SERVICE_ID, AUTH_HASH, 5, staleCursor.getData());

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

    private static ServiceReport_Model newServiceReport(
        String id,
        boolean isActive,
        List<String> owners
    ) {
        return new ServiceReport_Model(id, isActive, owners, new HashMap<>());
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
