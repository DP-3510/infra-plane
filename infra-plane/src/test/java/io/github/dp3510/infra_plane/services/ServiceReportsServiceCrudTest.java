package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers ServiceReports_Service deny+happy semantics per public method
// (st-35): checkExistanceById/fetchById are READ-gated on the reports
// collection, place/replaceById/removeById go through
// hasPermittionForManagementWrite (st-17 INFRA_PLANE_MANAGEMENT_WRITERS
// allowlist), fetchOwnedById goes through hasAccessForServiceReport,
// and replaceContentOfOwnedById adds the WRITE-permission leg plus the
// repository-fetch-then-mutate-fresh-copy contract (st-02 — the happy
// and failure paths of that method are pinned by
// ServiceReportReplaceContentTest; here the SECURITY denial and the
// absent-report WARNING are covered). fetchOwnedList/fetchOwnedListPage
// are covered by ServiceReportsServiceOwnedListTest /
// ServiceReportsServiceOwnedListPageTest. The repository runs on a
// WriteTestFakes in-memory collection
public class ServiceReportsServiceCrudTest {

    private static final String CALLER_ID = "svc-reports-caller";
    private static final String OTHER_ID = "svc-reports-other";
    private static final String REPORT_ID = "rep-service-test";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory reportsFactory;
    private WriteTestFakes.InMemoryCollection reportsStore;
    private ServiceReports_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            INFRA_DB, SERVICES_COLLECTION, CONFIGS_COLLECTION,
            REPORTS_COLLECTION, TOKENS_COLLECTION,
            true);
        ModuleManager.setEnvironment(EnvironmentModule.of(java.util.Map.of(
            SecurityController.MANAGEMENT_WRITERS_ENV_KEY, CALLER_ID)));
        clearAllSavedStores();

        SavedServices.add(CALLER_ID, grantedService(CALLER_ID));
        SavedServices.add(OTHER_ID, grantedService(OTHER_ID));

        this.reportsStore = WriteTestFakes.inMemoryCollection();
        this.reportsFactory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.reportsFactory.setScriptedResult(WriteTestFakes.collectionResult(this.reportsStore));

        this.service = new ServiceReports_Service(new ServiceReports_RepositoryImpl(this.reportsFactory));
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReportsPresenceAndAbsence(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newReportModel(REPORT_ID)).getSuccess());

        ProcessingResult<Boolean> present = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, REPORT_ID);
        assertTrue(present.getSuccess());
        assertEquals(Boolean.TRUE, present.getData());

        // landed asymmetry: the reports repository answers an absent id
        // with error(INFO, ..., false) — a failed result carrying false —
        // unlike the other entity repositories' success(..., false)
        ProcessingResult<Boolean> absent = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, "rep-absent");
        assertFalse(absent.getSuccess());
        assertEquals(Boolean.FALSE, absent.getData());
    }

    @Test
    public void checkExistanceByIdDeniesWrongAuthHashWithoutTouchingRepository(
    ) {
        ProcessingResult<Boolean> result = this.service.checkExistanceById(CALLER_ID, OTHER_HASH, REPORT_ID);

        assertSecurityDenial(result);
        assertTrue(this.reportsFactory.getCalls().isEmpty());
    }

    // TESTS — fetchById
    @Test
    public void fetchByIdReturnsTheStoredReport(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newReportModel(REPORT_ID)).getSuccess());

        ProcessingResult<ServiceReport_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, REPORT_ID);

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(REPORT_ID, result.getData().getId());
    }

    @Test
    public void fetchByIdSurfacesRepositoryWarningOnMissingId(
    ) {
        ProcessingResult<ServiceReport_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, "rep-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdDeniesUnauthorizedCallerWithSecurityStatus(
    ) {
        ProcessingResult<ServiceReport_Model> result = this.service.fetchById(CALLER_ID, OTHER_HASH, REPORT_ID);

        assertSecurityDenial(result);
    }

    // TESTS — management writes
    @Test
    public void placeHappyPathStoresTheDocumentForAnAllowlistedWriter(
    ) {
        ProcessingResult<String> result = this.service.place(CALLER_ID, AUTH_HASH, newReportModel("rep-new"));

        assertTrue(result.getSuccess(), "place must succeed: " + result.getMessage());
        assertNotNull(this.reportsStore.get("rep-new"));
    }

    @Test
    public void placeDeniesAGrantedButNotAllowlistedService(
    ) {
        ProcessingResult<String> result = this.service.place(OTHER_ID, AUTH_HASH, newReportModel("rep-denied"));

        assertSecurityDenial(result);
        assertNull(this.reportsStore.get("rep-denied"));
        assertTrue(this.reportsFactory.getCalls().isEmpty());
    }

    @Test
    public void replaceByIdReplacesAnExistingReport(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newReportModel(REPORT_ID)).getSuccess());

        ServiceReport_Model replacement = newReportModel(REPORT_ID);
        replacement.setIsActive(false);
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, replacement);

        assertTrue(result.getSuccess(), "replaceById must succeed: " + result.getMessage());
        assertNotNull(this.reportsStore.get(REPORT_ID));
    }

    @Test
    public void replaceByIdSurfacesWarningOnMissingReport(
    ) {
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, newReportModel("rep-ghost"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void removeByIdDeletesAnExistingReport(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newReportModel(REPORT_ID)).getSuccess());

        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, REPORT_ID);

        assertTrue(result.getSuccess(), "removeById must succeed: " + result.getMessage());
        assertNull(this.reportsStore.get(REPORT_ID));
    }

    @Test
    public void removeByIdSurfacesWarningOnMissingReport(
    ) {
        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, "rep-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void managementWritesDenyAServiceWithWrongAuthHash(
    ) {
        ProcessingResult<String> place = this.service.place(CALLER_ID, OTHER_HASH, newReportModel("rep-x"));
        ProcessingResult<String> replace = this.service.replaceById(CALLER_ID, OTHER_HASH, newReportModel(REPORT_ID));
        ProcessingResult<String> remove = this.service.removeById(CALLER_ID, OTHER_HASH, REPORT_ID);

        assertSecurityDenial(place);
        assertSecurityDenial(replace);
        assertSecurityDenial(remove);
        assertEquals(0, this.reportsStore.size());
    }

    // TESTS — owned paths
    @Test
    public void fetchOwnedByIdReturnsTheReportForTheOwningService(
    ) {
        seedOwnedReport();

        ProcessingResult<ServiceReport_Model> result = this.service.fetchOwnedById(CALLER_ID, AUTH_HASH, REPORT_ID);

        assertTrue(result.getSuccess(), "fetchOwnedById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(REPORT_ID, result.getData().getId());
    }

    @Test
    public void fetchOwnedByIdDeniesAnUnownedReportWithSecurityStatus(
    ) {
        // the report exists and is active but is owned by OTHER_ID —
        // approveServiceReportOwnerShip fails on the bidirectional check
        SavedServiceReports.add(REPORT_ID, newReportModelWithOwners(REPORT_ID, true, List.of(OTHER_ID)));
        SavedServices.getIfPresent(CALLER_ID)
            .setOwnedServiceReports(new ArrayList<>(List.of(new Report_Model(REPORT_ID, new ArrayList<>()))));

        ProcessingResult<ServiceReport_Model> result = this.service.fetchOwnedById(CALLER_ID, AUTH_HASH, REPORT_ID);

        assertSecurityDenial(result);
    }

    // TESTS — replaceContentOfOwnedById denial legs (st-02 happy/failure
    // paths live in ServiceReportReplaceContentTest)
    @Test
    public void replaceContentOfOwnedByIdDeniesAnUnauthorizedCaller(
    ) {
        ProcessingResult<String> result = this.service.replaceContentOfOwnedById(
            CALLER_ID, OTHER_HASH, REPORT_ID, new HashMap<>());

        assertSecurityDenial(result);
        assertTrue(this.reportsFactory.getCalls().isEmpty(),
            "A denied content replace must not reach the repository.");
    }

    @Test
    public void replaceContentOfOwnedByIdSurfacesWarningWhenTheReportIsAbsent(
    ) {
        // authorized ownership shape but the repository has no document:
        // fetchById misses -> honest WARNING, never an exception
        SavedServices.getIfPresent(CALLER_ID)
            .setOwnedServiceReports(new ArrayList<>(List.of(
                new Report_Model(REPORT_ID, new ArrayList<>(List.of(Permissions_Model.WRITE))))));
        SavedServiceReports.add(REPORT_ID, newReportModelWithOwners(REPORT_ID, true, List.of(CALLER_ID)));

        ProcessingResult<String> result = this.service.replaceContentOfOwnedById(
            CALLER_ID, AUTH_HASH, REPORT_ID, new HashMap<>());

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    // TOOLS
    // seeds the ownership fixture for fetchOwnedById/replaceContent:
    // the caller owns REPORT_ID (Report_Model grant + report owners
    // back-reference + isActive) and the document exists in the store
    private void seedOwnedReport(
    ) {
        SavedServices.getIfPresent(CALLER_ID)
            .setOwnedServiceReports(new ArrayList<>(List.of(
                new Report_Model(REPORT_ID, new ArrayList<>(List.of(
                    Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE))))));
        SavedServiceReports.add(REPORT_ID, newReportModelWithOwners(REPORT_ID, true, List.of(CALLER_ID)));
        // the placed model MUST carry the owner back-reference: place()
        // write-then-caches via SavedServiceReports.update, replacing the
        // seeded cache entry — an owners-empty placed model would strip
        // the ownership approveServiceReportOwnerShip checks
        ServiceReport_Model placed = newReportModel(REPORT_ID);
        placed.setOwners(new ArrayList<>(List.of(CALLER_ID)));
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, placed).getSuccess());
    }

    private static ServiceReport_Model newReportModelWithOwners(
        String id,
        boolean isActive,
        List<String> owners
    ) {
        return new ServiceReport_Model(id, isActive, owners, new HashMap<>());
    }

    private static ServiceReport_Model newReportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        // content must be a Document: fetchById decodes it via
        // Document.get("content", Document.class)
        model.setContent(new Document("marker", "value"));
        return model;
    }

    private static Service_Model grantedService(
        String id
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());

        List<Permissions_Model> all = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        service.setDataBases(new ArrayList<>(List.of(
            new DataBase_Model(INFRA_DB, new ArrayList<>(List.of(
                new Collection_Model(SERVICES_COLLECTION, all),
                new Collection_Model(CONFIGS_COLLECTION, all),
                new Collection_Model(REPORTS_COLLECTION, all),
                new Collection_Model(TOKENS_COLLECTION, all)))))));

        return service;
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
        SavedServices.deleteAll();
        SavedServiceReports.resetPerformanceConfig();
        SavedServiceReports.deleteAll();
    }
}
