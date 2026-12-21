package io.github.dp3510.infra_plane.controllers;
// java
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
// core
import io.github.dp3510.core.core.ModuleManager;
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
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-05 controller half of the universal time-range scan:
// Universal_Controller.fetchIdsByTimeRange / fetchDocsByTimeRange hash the
// Auth-Clear-Key header BEFORE delegating (a hash failure returns the
// error result without touching the service), bind the
// TimeRangeScanRequest body, and carry the contract endpoint paths. There
// is no mocking framework in this module, so the tests instantiate the
// controller directly over the REAL Universal_Service +
// Universal_RepositoryImpl + ip-06 RepositoryTestFakes chain — the
// approved plan's fallback for a concrete service that cannot be faked.
// The authorized Service_Model lives in the SavedServices RAM cache so
// QuickEntitiesAccess resolves it without any repository module; its
// stored auth hash is the real SHA-256 of CLEAR_KEY produced by
// AuthHashSupport, proving the header->hash->service gate end to end
public class UniversalControllerScanTest {

    private static final String SERVICE_ID = "svc-scan-controller";
    private static final String CLEAR_KEY = "controller-test-clear-key";
    private static final String WRONG_CLEAR_KEY = "controller-wrong-clear-key";
    private static final String DATA_BASE = "series-db";
    private static final String COLLECTION = "trades";
    private static final String TIME_FIELD = "timestampUs";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Controller controller;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) throws Exception {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L)
        ));

        Universal_Service service = new Universal_Service(new Universal_RepositoryImpl(this.factory));
        this.controller = new Universal_Controller(service);

        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(CLEAR_KEY);
        assertTrue(hashResult.getSuccess(), "The test clear key must hash: " + hashResult.getMessage());

        SavedServices.add(SERVICE_ID, authorizedService(hashResult.getData()));
    }

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — auth-hash failure short-circuit: an empty Auth-Clear-Key
    // fails hashing inside the controller and returns the ERROR result
    // BEFORE the service runs — the ERROR status (not the service's
    // SECURITY denial) proves the short-circuit, and the factory stays
    // untouched
    @Test
    public void idsEndpointEmptyAuthClearKeyReturnsErrorBeforeTheService(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = controller.fetchIdsByTimeRange(
            SERVICE_ID, "", DATA_BASE, COLLECTION, scanRequest());

        assertHashFailureShortCircuit(result);
    }

    @Test
    public void docsEndpointEmptyAuthClearKeyReturnsErrorBeforeTheService(
    ) {
        ProcessingResult<TimeRangeDocumentsPage> result = controller.fetchDocsByTimeRange(
            SERVICE_ID, "", DATA_BASE, COLLECTION, scanRequest());

        assertHashFailureShortCircuit(result);
    }

    @Test
    public void idsEndpointNullAuthClearKeyReturnsErrorBeforeTheService(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = controller.fetchIdsByTimeRange(
            SERVICE_ID, null, DATA_BASE, COLLECTION, scanRequest());

        assertHashFailureShortCircuit(result);
    }

    // TESTS — endpoint wiring: the scan methods carry the contract
    // @PostMapping paths under the /infra-plane/universal root, and the
    // constants themselves are pinned to the wire contract
    @Test
    public void scanEndpointsAreMappedToTheContractPaths(
    ) throws Exception {
        assertEquals("/fetch-ids-by-time-range", EndPointModule.UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT);
        assertEquals("/fetch-docs-by-time-range", EndPointModule.UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT);

        Method idsMethod = Universal_Controller.class.getMethod("fetchIdsByTimeRange",
            String.class, String.class, String.class, String.class, TimeRangeScanRequest.class);
        Method docsMethod = Universal_Controller.class.getMethod("fetchDocsByTimeRange",
            String.class, String.class, String.class, String.class, TimeRangeScanRequest.class);

        PostMapping idsMapping = idsMethod.getAnnotation(PostMapping.class);
        PostMapping docsMapping = docsMethod.getAnnotation(PostMapping.class);
        assertNotNull(idsMapping, "fetchIdsByTimeRange must be a @PostMapping endpoint.");
        assertNotNull(docsMapping, "fetchDocsByTimeRange must be a @PostMapping endpoint.");
        assertEquals(EndPointModule.UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT, idsMapping.value()[0]);
        assertEquals(EndPointModule.UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT, docsMapping.value()[0]);

        RequestMapping classMapping = Universal_Controller.class.getAnnotation(RequestMapping.class);
        assertNotNull(classMapping, "Universal_Controller must carry the class-level @RequestMapping.");
        assertEquals(EndPointModule.ROOT_END_POINT + EndPointModule.UNIVERSAL_ROOT_ENDPOINT,
            classMapping.value()[0]);
        assertEquals("/infra-plane/universal", classMapping.value()[0]);
    }

    // TESTS — the real chain end to end: clear key -> SHA-256 -> service
    // READ gate -> repository scan -> page payload
    @Test
    public void idsEndpointReturnsTheScannedPageThroughTheRealChain(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = controller.fetchIdsByTimeRange(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, scanRequest());

        assertTrue(result.getSuccess(), "The wired endpoint must return the page: " + result.getMessage());
        assertEquals(Arrays.asList("id-a", "id-b"), result.getData().getIds());
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
        assertFalse(this.factory.getFindCalls().isEmpty(),
            "The endpoint must reach the repository scan pipeline.");
    }

    @Test
    public void docsEndpointReturnsTheScannedPageThroughTheRealChain(
    ) {
        ProcessingResult<TimeRangeDocumentsPage> result = controller.fetchDocsByTimeRange(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, scanRequest());

        assertTrue(result.getSuccess(), "The wired endpoint must return the page: " + result.getMessage());
        assertEquals(2, result.getData().getDocuments().size());
        assertEquals("id-a", result.getData().getDocuments().get(0).getString("_id"));
        assertEquals("id-b", result.getData().getDocuments().get(1).getString("_id"));
        assertFalse(this.factory.getFindCalls().isEmpty());
    }

    // TESTS — a well-formed but wrong clear key hashes fine and reaches
    // the service, whose READ gate denies it as SECURITY "Access denied."
    @Test
    public void wrongClearKeyReachesTheServiceAndIsDeniedAsSecurity(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = controller.fetchIdsByTimeRange(
            SERVICE_ID, WRONG_CLEAR_KEY, DATA_BASE, COLLECTION, scanRequest());

        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "A hash mismatch must surface the service's SECURITY denial: " + result.getLogStatus());
        assertTrue(this.factory.getFindCalls().isEmpty(),
            "The denied call must never reach the repository.");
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

    private void assertHashFailureShortCircuit(
        ProcessingResult<?> result
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        // the controller re-wraps the hash failure via
        // ProcessingResult.error(getLog()) -> ERROR; had the call reached
        // the service the outcome would be SECURITY or SUCCESS instead
        assertEquals(LogStatus.ERROR, result.getLogStatus(),
            "An unhashable clear key must fail before the service: " + result.getLogStatus());
        assertTrue(this.factory.getFindCalls().isEmpty(),
            "The hash failure must short-circuit before the repository.");
        assertTrue(this.factory.getIndexSpecs().isEmpty());
    }

    private static Service_Model authorizedService(
        String storedAuthHash
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(storedAuthHash);
        service.setIsActive(true);

        List<Permissions_Model> allPermissions = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        Collection_Model granted = new Collection_Model(COLLECTION, allPermissions);
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }
}
