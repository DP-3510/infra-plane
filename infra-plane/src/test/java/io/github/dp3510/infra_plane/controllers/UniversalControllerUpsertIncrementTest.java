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
import io.github.dp3510.infra_plane.models.universal.IncrementFieldRequest;
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-04 controller half of POST /universal/upsert-by-id and
// POST /universal/increment-field: both methods hash the Auth-Clear-Key
// header BEFORE delegating (a hash failure returns the error result
// without touching the service), bind the Document /
// IncrementFieldRequest bodies, and carry the contract endpoint paths.
// There is no mocking framework in this module, so the tests instantiate
// the controller directly over the REAL Universal_Service +
// Universal_RepositoryImpl + WriteTestFakes chain; the authorized
// Service_Model lives in the SavedServices RAM cache and its stored
// auth hash is the real SHA-256 of CLEAR_KEY produced by
// AuthHashSupport — no live MongoDB
public class UniversalControllerUpsertIncrementTest {

    private static final String SERVICE_ID = "svc-upsert-controller";
    private static final String CLEAR_KEY = "controller-test-clear-key";
    private static final String WRONG_CLEAR_KEY = "controller-wrong-clear-key";
    private static final String DATA_BASE = "counter-db";
    private static final String COLLECTION = "id_counters";
    private static final String ID = "counter-run-01";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private Universal_Controller controller;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) throws Exception {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));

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
    // SECURITY denial) proves the short-circuit, and the collection is
    // never touched
    @Test
    public void upsertByIdEmptyAuthClearKeyReturnsErrorBeforeTheService(
    ) {
        ProcessingResult<String> result = controller.upsertById(
            SERVICE_ID, "", DATA_BASE, COLLECTION, new Document("_id", ID));

        assertHashFailureShortCircuit(result);
    }

    @Test
    public void incrementFieldNullAuthClearKeyReturnsErrorBeforeTheService(
    ) {
        ProcessingResult<Long> result = controller.incrementField(
            SERVICE_ID, null, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 1L));

        assertHashFailureShortCircuit(result);
    }

    // TESTS — endpoint wiring: the atomic-write methods carry the
    // contract @PostMapping paths under the /infra-plane/universal root,
    // and the constants themselves are pinned to the wire contract
    @Test
    public void atomicWriteEndpointsAreMappedToTheContractPaths(
    ) throws Exception {
        assertEquals("/upsert-by-id", EndPointModule.UNIVERSAL_UPSERT_BY_ID_END_POINT);
        assertEquals("/increment-field", EndPointModule.UNIVERSAL_INCREMENT_FIELD_END_POINT);

        Method upsertMethod = Universal_Controller.class.getMethod("upsertById",
            String.class, String.class, String.class, String.class, Document.class);
        Method incrementMethod = Universal_Controller.class.getMethod("incrementField",
            String.class, String.class, String.class, String.class, IncrementFieldRequest.class);

        PostMapping upsertMapping = upsertMethod.getAnnotation(PostMapping.class);
        PostMapping incrementMapping = incrementMethod.getAnnotation(PostMapping.class);
        assertNotNull(upsertMapping, "upsertById must be a @PostMapping endpoint.");
        assertNotNull(incrementMapping, "incrementField must be a @PostMapping endpoint.");
        assertEquals(EndPointModule.UNIVERSAL_UPSERT_BY_ID_END_POINT, upsertMapping.value()[0]);
        assertEquals(EndPointModule.UNIVERSAL_INCREMENT_FIELD_END_POINT, incrementMapping.value()[0]);

        RequestMapping classMapping = Universal_Controller.class.getAnnotation(RequestMapping.class);
        assertNotNull(classMapping, "Universal_Controller must carry the class-level @RequestMapping.");
        assertEquals(EndPointModule.ROOT_END_POINT + EndPointModule.UNIVERSAL_ROOT_ENDPOINT,
            classMapping.value()[0]);
        assertEquals("/infra-plane/universal", classMapping.value()[0]);
    }

    // TESTS — the real chain end to end: clear key -> SHA-256 -> service
    // WRITE gate -> repository atomic write -> payload
    @Test
    public void upsertByIdReturnsThroughTheRealChain(
    ) {
        ProcessingResult<String> result = controller.upsertById(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION,
            new Document("_id", ID).append("counter", 1L));

        assertTrue(result.getSuccess(), "The wired endpoint must upsert: " + result.getMessage());
        assertEquals(ID, result.getData());
        assertNotNull(this.state.get(ID), "The document must be stored.");
    }

    @Test
    public void incrementFieldReturnsTheNewValueThroughTheRealChain(
    ) {
        ProcessingResult<Long> result = controller.incrementField(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 41L));

        assertTrue(result.getSuccess(), "The wired endpoint must increment: " + result.getMessage());
        assertEquals(Long.valueOf(41L), result.getData());
        assertEquals(41L, ((Number) this.state.get(ID).get("counter")).longValue());
    }

    // TESTS — a well-formed but wrong clear key hashes fine and reaches
    // the service, whose WRITE gate denies it as SECURITY "Access
    // denied." and the collection stays untouched
    @Test
    public void wrongClearKeyReachesTheServiceAndIsDeniedAsSecurity(
    ) {
        ProcessingResult<String> upsert = controller.upsertById(
            SERVICE_ID, WRONG_CLEAR_KEY, DATA_BASE, COLLECTION,
            new Document("_id", ID));
        assertSecurityDenial(upsert);

        ProcessingResult<Long> increment = controller.incrementField(
            SERVICE_ID, WRONG_CLEAR_KEY, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 1L));
        assertSecurityDenial(increment);

        assertEquals(0, this.state.countCalls("replaceOne"));
        assertEquals(0, this.state.countCalls("findOneAndUpdate"));
    }

    // TOOLS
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
        assertEquals(0, this.state.countCalls("replaceOne"));
        assertEquals(0, this.state.countCalls("findOneAndUpdate"));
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
