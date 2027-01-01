package io.github.dp3510.infra_plane.services;
// java
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
import io.github.dp3510.infra_plane.repositories.BinaryTestFakes;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-02 service half of the universal GridFS binary
// endpoints: every binary method must run the SAME
// SecurityController.hasPermittionForActionInCollection gate as the
// document endpoints BEFORE touching the repository — WRITE for
// place-binary, READ for fetch/metadata/exist, DELETE for remove —
// while an authorized call delegates verbatim into the repository over
// the BinaryTestFakes in-memory bucket. Denials surface as SECURITY
// "Access denied." results and never reach the GridFS bucket; the
// authorized Service_Model lives in the SavedServices RAM cache so
// QuickEntitiesAccess resolves it without any repository module — no
// live MongoDB
public class UniversalServiceBinaryTest {

    private static final String SERVICE_ID = "svc-binary";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "artifact-db";
    private static final String COLLECTION = "model_artifact_payloads";
    private static final String ARTIFACT_ID = "ma-model-0001";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.factory.setGridFSBucket(BinaryTestFakes.inMemoryBucket());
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
    // mismatch, and a service whose grant list lacks the required
    // action all surface SECURITY "Access denied." and the GridFS
    // bucket is never resolved
    @Test
    public void placeBinaryDeniedForUnregisteredServiceReturnsSecurity(
    ) {
        ProcessingResult<String> result = service.placeBinaryArtifact(
            "svc-unknown-never-seeded", AUTH_HASH, DATA_BASE, COLLECTION,
            ARTIFACT_ID, null, null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1}));

        assertSecurityDenial(result);
        assertBucketUntouched();
    }

    @Test
    public void fetchBinaryDeniedOnAuthHashMismatchReturnsSecurity(
    ) {
        ProcessingResult<BinaryArtifactDownload> result = service.fetchBinaryArtifact(
            SERVICE_ID, "wrong-hash", DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertSecurityDenial(result);
        assertBucketUntouched();
    }

    @Test
    public void removeBinaryDeniedWithoutDeletePermissionReturnsSecurity(
    ) {
        // the seeded service holds READ+WRITE only — DELETE is outside
        // its grant list so remove-binary must be denied
        SavedServices.deleteAll();
        SavedServices.add(SERVICE_ID, serviceGrantedOn(
            COLLECTION, Permissions_Model.READ, Permissions_Model.WRITE));

        ProcessingResult<String> result = service.removeBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertSecurityDenial(result);
        assertBucketUntouched();
    }

    @Test
    public void placeBinaryDeniedWithoutWritePermissionReturnsSecurity(
    ) {
        SavedServices.deleteAll();
        SavedServices.add(SERVICE_ID, serviceGrantedOn(
            COLLECTION, Permissions_Model.READ));

        ProcessingResult<String> result = service.placeBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            ARTIFACT_ID, null, null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1}));

        assertSecurityDenial(result);
        assertBucketUntouched();
    }

    // TESTS — authorized calls delegate verbatim: a full
    // place→exist→fetch→remove round trip through the service lands in
    // the in-memory bucket and the streamed bytes round-trip intact
    @Test
    public void authorizedBinaryRoundTripReachesTheBucket(
    ) {
        byte[] payload = "binary-payload-through-service".getBytes();

        ProcessingResult<String> place = service.placeBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            ARTIFACT_ID, "application/octet-stream", null, null, false,
            (long) payload.length, new ByteArrayInputStream(payload));
        assertTrue(place.getSuccess(), "Authorized place must succeed: " + place.getMessage());
        assertEquals(ARTIFACT_ID, place.getData());
        assertTrue(this.factory.getCalls().stream().anyMatch(call -> call.startsWith("gridfs:")),
            "The authorized place must resolve the GridFS bucket.");

        ProcessingResult<Boolean> exist = service.checkBinaryArtifactExistence(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(exist.getSuccess());
        assertEquals(Boolean.TRUE, exist.getData());

        ProcessingResult<BinaryArtifactDownload> fetch = service.fetchBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(fetch.getSuccess(), "Authorized fetch must succeed: " + fetch.getMessage());
        assertArrayEquals(payload, readAll(fetch.getData().getContent()));
        closeQuietly(fetch.getData().getContent());

        ProcessingResult<String> remove = service.removeBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(remove.getSuccess(), "Authorized remove must succeed: " + remove.getMessage());

        ProcessingResult<Boolean> existAfter = service.checkBinaryArtifactExistence(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(existAfter.getSuccess());
        assertEquals(Boolean.FALSE, existAfter.getData());
    }

    // TESTS — the service is a pure gate: repository validation failures
    // propagate unchanged (never re-wrapped as SECURITY)
    @Test
    public void repositoryValidationErrorPropagatesThroughTheService(
    ) {
        ProcessingResult<String> result = service.placeBinaryArtifact(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION,
            "", null, null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1}));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus(),
            "Repository validation errors must pass through the service gate unchanged.");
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

    private void assertBucketUntouched(
    ) {
        assertTrue(this.factory.getCalls().stream().noneMatch(call -> call.startsWith("gridfs:")),
            "A denied binary call must never resolve the GridFS bucket.");
    }

    private static void closeQuietly(
        java.io.InputStream input
    ) {
        try {
            if (input != null) input.close();
        }
        catch (Exception ignored) {
        }
    }

    private static byte[] readAll(
        java.io.InputStream input
    ) {
        try {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[256];
            int read;
            while ((read = input.read(chunk)) != -1)
                buffer.write(chunk, 0, read);
            return buffer.toByteArray();
        }
        catch (Exception e) {
            throw new IllegalStateException("Failed to read the fake download stream.", e);
        }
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
