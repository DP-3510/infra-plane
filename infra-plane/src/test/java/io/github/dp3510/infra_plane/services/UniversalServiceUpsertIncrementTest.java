package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-04 service half of POST /universal/upsert-by-id and
// POST /universal/increment-field: both must run the SAME
// SecurityController.hasPermittionForActionInCollection WRITE gate as
// place/replace BEFORE touching the repository — denials surface as
// SECURITY "Access denied." and never reach the collection — while an
// authorized call delegates verbatim into Universal_RepositoryImpl over
// the WriteTestFakes in-memory collection. The authorized Service_Model
// lives in the SavedServices RAM cache so QuickEntitiesAccess resolves
// it without any repository module — no live MongoDB
public class UniversalServiceUpsertIncrementTest {

    private static final String SERVICE_ID = "svc-upsert-increment";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "counter-db";
    private static final String COLLECTION = "id_counters";
    private static final String ID = "counter-run-01";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(SERVICE_ID, serviceGrantedOn(COLLECTION,
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));
    }

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — permission denials: an unregistered caller, a hash
    // mismatch, and a service whose grant list lacks WRITE all surface
    // SECURITY "Access denied." and the collection is never touched
    @Test
    public void upsertByIdDeniedForUnregisteredServiceReturnsSecurity(
    ) {
        ProcessingResult<String> result = service.upsertById(
            "svc-unknown-never-seeded", AUTH_HASH, DATA_BASE, COLLECTION,
            new Document("_id", ID));

        assertSecurityDenial(result);
        assertCollectionUntouched();
    }

    @Test
    public void incrementFieldDeniedOnAuthHashMismatchReturnsSecurity(
    ) {
        ProcessingResult<Long> result = service.incrementField(
            SERVICE_ID, "wrong-hash", DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 1L));

        assertSecurityDenial(result);
        assertCollectionUntouched();
    }

    @Test
    public void upsertByIdDeniedWithoutWritePermissionReturnsSecurity(
    ) {
        SavedServices.deleteAll();
        SavedServices.add(SERVICE_ID, serviceGrantedOn(
            COLLECTION, Permissions_Model.READ));

        ProcessingResult<String> result = service.upsertById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new Document("_id", ID));

        assertSecurityDenial(result);
        assertCollectionUntouched();
    }

    @Test
    public void incrementFieldDeniedWithoutWritePermissionReturnsSecurity(
    ) {
        SavedServices.deleteAll();
        SavedServices.add(SERVICE_ID, serviceGrantedOn(
            COLLECTION, Permissions_Model.READ, Permissions_Model.DELETE));

        ProcessingResult<Long> result = service.incrementField(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 1L));

        assertSecurityDenial(result);
        assertCollectionUntouched();
    }

    // TESTS — authorized calls delegate verbatim: upsert then increment
    // land in the in-memory collection through the real repository
    @Test
    public void authorizedUpsertThenIncrementRoundTrip(
    ) {
        ProcessingResult<String> upsert = service.upsertById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new Document("_id", ID).append("counter", 40L).append("tag", "seed"));
        assertTrue(upsert.getSuccess(), "Authorized upsert must succeed: " + upsert.getMessage());
        assertEquals(ID, upsert.getData());

        ProcessingResult<Long> increment = service.incrementField(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 2L));
        assertTrue(increment.getSuccess(), "Authorized increment must succeed: " + increment.getMessage());
        assertEquals(Long.valueOf(42L), increment.getData());

        Document stored = this.state.get(ID);
        assertNotNull(stored);
        assertEquals(42L, ((Number) stored.get("counter")).longValue());
        assertEquals("seed", stored.get("tag"),
            "$inc must update the field in place — sibling fields survive.");
    }

    // TESTS — cold increment through the service creates the counter
    // document atomically (upsert semantics of findOneAndUpdate)
    @Test
    public void authorizedColdIncrementCreatesTheCounter(
    ) {
        ProcessingResult<Long> result = service.incrementField(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "seq", 7L));

        assertTrue(result.getSuccess(), result.getMessage());
        assertEquals(Long.valueOf(7L), result.getData());
        assertNotNull(this.state.get(ID));
    }

    // TESTS — the service is a pure gate: a null request body fails as
    // ERROR before the permission check matters, and repository
    // validation failures propagate unchanged (never re-wrapped as
    // SECURITY)
    @Test
    public void nullRequestAndRepositoryErrorsPropagateThroughTheService(
    ) {
        ProcessingResult<Long> nullRequest = service.incrementField(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);
        assertFalse(nullRequest.getSuccess());
        assertEquals(LogStatus.ERROR, nullRequest.getLogStatus());

        ProcessingResult<String> badUpsert = service.upsertById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, new Document("value", 1));
        assertFalse(badUpsert.getSuccess());
        assertEquals(LogStatus.ERROR, badUpsert.getLogStatus(),
            "Repository validation errors must pass through the service gate unchanged.");

        ProcessingResult<Long> badIncrement = service.incrementField(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            new IncrementFieldRequest(ID, "counter", 1.5));
        assertFalse(badIncrement.getSuccess());
        assertEquals(LogStatus.ERROR, badIncrement.getLogStatus());
    }

    // TOOLS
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

    private void assertCollectionUntouched(
    ) {
        assertEquals(0, this.state.countCalls("replaceOne"),
            "A denied upsert must never reach the collection.");
        assertEquals(0, this.state.countCalls("findOneAndUpdate"),
            "A denied increment must never reach the collection.");
        assertTrue(this.factory.getCalls().isEmpty(),
            "A denied call must never resolve the collection through the factory.");
    }

    private static Service_Model serviceGrantedOn(
        String collectionName,
        Permissions_Model... permissions
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> grantedPermissions = new ArrayList<>(Arrays.asList(permissions));

        Collection_Model granted = new Collection_Model(collectionName, grantedPermissions);
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }
}
