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
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers ServiceReports_Service.fetchOwnedList / fetchOwnedById denial
// semantics against services and reports seeded into the static
// SavedServices / SavedServiceReports caches — QuickEntitiesAccess
// resolves both from the caches so no repository or MongoDBModule
// statics are needed; the repository bean is a real impl over a
// recording factory that is never reached on these paths
public class ServiceReportsServiceOwnedListTest {

    private static final String SERVICE_ID = "svc-owned-list";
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

    // TESTS — fetchOwnedList authorized path
    @Test
    public void fetchOwnedListReturnsExactlyTheOwnedActiveBidirectionalReports(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model("rep-ok", new ArrayList<>()),
            new Report_Model("rep-inactive", new ArrayList<>()),
            new Report_Model("rep-unowned", new ArrayList<>()),
            new Report_Model("rep-missing", new ArrayList<>()))));
        SavedServices.add(SERVICE_ID, owner);

        SavedServiceReports.add("rep-ok", newServiceReport("rep-ok", true, List.of(SERVICE_ID)));
        SavedServiceReports.add("rep-inactive", newServiceReport("rep-inactive", false, List.of(SERVICE_ID)));
        SavedServiceReports.add("rep-unowned", newServiceReport("rep-unowned", true, List.of(OTHER_SERVICE_ID)));

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, AUTH_HASH);

        assertTrue(result.getSuccess(), "The authorized owned-list fetch must succeed, got: " + result.getLogStatus());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertNotNull(result.getData());
        assertEquals(1, result.getData().size());
        assertEquals("rep-ok", result.getData().get(0).getId());
    }

    @Test
    public void fetchOwnedListReturnsEmptyListWhenTheServiceOwnsNoReports(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, AUTH_HASH);

        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        assertTrue(result.getData().isEmpty());
    }

    // the null ownedServiceReports guard must not fall through to an
    // NPE -> EXCEPTION; an authorized service with a malformed (null)
    // ownership list owns nothing, so the honest result is an empty list
    @Test
    public void fetchOwnedListToleratesNullOwnedServiceReports(
    ) {
        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedServiceReports(null);
        SavedServices.add(SERVICE_ID, owner);

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, AUTH_HASH);

        assertTrue(result.getSuccess(), "A null owned-reports list must not produce an EXCEPTION, got: " + result.getLogStatus());
        assertNotNull(result.getData());
        assertTrue(result.getData().isEmpty());
    }

    // TESTS — fetchOwnedList denial paths
    @Test
    public void fetchOwnedListDeniesUnknownServiceWithSecurityStatus(
    ) {
        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList("svc-never-seeded", AUTH_HASH);

        assertSecurityDenial(result);
    }

    @Test
    public void fetchOwnedListDeniesMismatchedAuthHashWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, OTHER_HASH);

        assertSecurityDenial(result);
    }

    @Test
    public void fetchOwnedListDeniesNullAuthHashWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, null);

        assertSecurityDenial(result);
    }

    @Test
    public void fetchOwnedListDeniesInactiveServiceWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, false));

        ProcessingResult<List<ServiceReport_Model>> result = service.fetchOwnedList(SERVICE_ID, AUTH_HASH);

        assertSecurityDenial(result);
    }

    // TESTS — fetchOwnedById denial level consistency
    @Test
    public void fetchOwnedByIdDeniesUnownedReportWithSecurityStatus(
    ) {
        SavedServices.add(SERVICE_ID, newService(SERVICE_ID, AUTH_HASH, true));
        SavedServiceReports.add("rep-foreign", newServiceReport("rep-foreign", true, List.of(OTHER_SERVICE_ID)));

        ProcessingResult<ServiceReport_Model> result = service.fetchOwnedById(SERVICE_ID, AUTH_HASH, "rep-foreign");

        assertSecurityDenial(result);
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

    private static void assertSecurityDenial(
        ProcessingResult<?> result
    ) {
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "Expected a SECURITY denial, got: " + result.getLogStatus());
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
