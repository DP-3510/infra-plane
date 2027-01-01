package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-04 service half of the universal time-range scan:
// Universal_Service.fetchIdsByTimeRange / fetchDocsByTimeRange must run the
// SAME READ-permission gate as fetchById/fetchManyById
// (SecurityController.hasPermittionForActionInCollection) BEFORE touching
// the repository — denials surface as SECURITY "Access denied." results and
// never reach the collection factory — while an authorized call delegates
// verbatim so repository validation errors propagate unchanged. The
// authorized Service_Model lives in the SavedServices RAM cache so
// QuickEntitiesAccess resolves it without any repository module; the repo
// is a real Universal_RepositoryImpl over the ip-06
// RepositoryTestFakes — no live MongoDB
public class UniversalServiceScanTest {

    private static final String SERVICE_ID = "svc-scan";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String DATA_BASE = "series-db";
    private static final String COLLECTION = "trades";
    private static final String OTHER_COLLECTION = "bookTicker";
    private static final String TIME_FIELD = "timestampUs";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        // st-16: the index-creation policy is read per call from
        // ModuleManager.getEnvironment(); "auto" preserves the
        // pre-st-16 behavior the index-ensure assertion below pins
        ModuleManager.setEnvironment(EnvironmentModule.of(
            Collections.singletonMap("INFRA_PLANE_SCAN_INDEX_POLICY", "auto")));
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(SERVICE_ID, authorizedService());
    }

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — READ gate denials: unregistered service, ungranted
    // collection, and hash mismatch all surface SECURITY "Access denied."
    // and the repository is never touched
    @Test
    public void idsScanDeniedForUnregisteredServiceReturnsSecurity(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = service.fetchIdsByTimeRange(
            "svc-unknown-never-seeded", AUTH_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertSecurityDenial(result);
        assertRepositoryUntouched();
    }

    @Test
    public void docsScanDeniedForUnregisteredServiceReturnsSecurity(
    ) {
        ProcessingResult<TimeRangeDocumentsPage> result = service.fetchDocsByTimeRange(
            "svc-unknown-never-seeded", AUTH_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertSecurityDenial(result);
        assertRepositoryUntouched();
    }

    @Test
    public void idsScanDeniedWhenTheCollectionIsNotGrantedReturnsSecurity(
    ) {
        // the seeded service holds READ only on OTHER_COLLECTION — the
        // requested COLLECTION is outside its grant list
        SavedServices.deleteAll();
        SavedServices.add(SERVICE_ID, serviceGrantedOn(OTHER_COLLECTION));

        ProcessingResult<TimeRangeIdsPage> result = service.fetchIdsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertSecurityDenial(result);
        assertRepositoryUntouched();
    }

    @Test
    public void idsScanDeniedOnAuthHashMismatchReturnsSecurity(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = service.fetchIdsByTimeRange(
            SERVICE_ID, OTHER_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertSecurityDenial(result);
        assertRepositoryUntouched();
    }

    // TESTS — authorized calls delegate to the repository verbatim: the
    // scripted find page comes back as the service result and the
    // collection factory recorded the scan traffic
    @Test
    public void idsScanSuccessReachesTheRepository(
    ) {
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L)
        ));

        ProcessingResult<TimeRangeIdsPage> result = service.fetchIdsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertTrue(result.getSuccess(), "Authorized scan must succeed: " + result.getMessage());
        assertEquals(Arrays.asList("id-a", "id-b"), result.getData().getIds());
        assertFalse(result.getData().getHasMore());
        assertFalse(this.factory.getFindCalls().isEmpty(),
            "The scan must have reached the repository's find pipeline.");
        assertEquals(1, this.factory.getIndexSpecs().size(),
            "The scan must have ensured its compound index exactly once.");
    }

    @Test
    public void docsScanSuccessReachesTheRepository(
    ) {
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L)
        ));

        ProcessingResult<TimeRangeDocumentsPage> result = service.fetchDocsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, scanRequest());

        assertTrue(result.getSuccess(), "Authorized scan must succeed: " + result.getMessage());
        assertEquals(2, result.getData().getDocuments().size());
        assertEquals("id-a", result.getData().getDocuments().get(0).getString("_id"));
        assertFalse(this.factory.getFindCalls().isEmpty());
    }

    // TESTS — the service is a pure gate: repository validation failures
    // propagate unchanged (ERROR, never re-wrapped as SECURITY)
    @Test
    public void repositoryValidationErrorPropagatesThroughTheService(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = service.fetchIdsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus(),
            "Repository validation errors must pass through the service gate unchanged.");
        assertTrue(result.getMessage() != null && result.getMessage().contains("request"),
            "Expected the repository's request validation message, got: " + result.getMessage());
    }

    // TOOLS
    private static TimeRangeScanRequest scanRequest(
    ) {
        return new TimeRangeScanRequest(TIME_FIELD, 0L, 9000L, null, null);
    }

    private static List<Document> documents(
        Document... documents
    ) {
        return new ArrayList<Document>(Arrays.asList(documents));
    }

    private static Document document(
        String id,
        long timeUs
    ) {
        return new Document("_id", id).append(TIME_FIELD, timeUs);
    }

    private static void assertSecurityDenial(
        ProcessingResult<?> result
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "Expected a SECURITY denial, got: " + result.getLogStatus());
        assertTrue(result.getMessage() != null && result.getMessage().contains("Access denied."),
            "Expected the standard access-denied message, got: " + result.getMessage());
    }

    private void assertRepositoryUntouched(
    ) {
        assertTrue(this.factory.getFindCalls().isEmpty(),
            "A denied scan must never reach the repository find pipeline.");
        assertTrue(this.factory.getIndexSpecs().isEmpty(),
            "A denied scan must never reach the index-ensure path.");
    }

    private static Service_Model authorizedService(
    ) {
        return serviceGrantedOn(COLLECTION);
    }

    private static Service_Model serviceGrantedOn(
        String collectionName
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> allPermissions = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        Collection_Model granted = new Collection_Model(collectionName, allPermissions);
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }
}
