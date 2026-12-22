package io.github.dp3510.infra_plane.controllers;
// java
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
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
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.BinaryTestFakes;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-29 (GridFS C9/F6) controller half of the universal
// binary endpoints: fetchBinary resolves the GridFSDownloadStream
// EAGERLY through the real service+repository chain BEFORE the 200
// commits (a stream-open failure therefore surfaces as a non-2xx JSON
// ProcessingResult, never a truncated 200), maps WARNING->404 /
// EXCEPTION->500 through binaryErrorResponse, and wraps the
// StreamingResponseBody transferTo so a mid-stream failure (the
// delete-during-active-read residual) is logged at EXCEPTION and
// rethrown — aborting the response loudly instead of ending it
// silently. There is no mocking framework in this module: the happy
// path and the 404 run over the REAL Universal_Service +
// Universal_RepositoryImpl + BinaryTestFakes chain (same approved
// fallback as UniversalControllerScanTest), while the two failure
// windows script the service's fetchBinaryArtifact return directly —
// the repository-level equivalents are pinned by
// UniversalBinaryRepositoryTest's ScriptedGridFS tests
public class UniversalControllerBinaryTest {

    private static final String SERVICE_ID = "svc-binary-controller";
    private static final String CLEAR_KEY = "binary-controller-clear-key";
    private static final String DATA_BASE = "artifact-db";
    private static final String COLLECTION = "model_artifact_payloads";
    private static final String ARTIFACT_ID = "ma-model-ctrl-0001";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;
    private Universal_Controller controller;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) throws Exception {
        ModuleManager.resetForTests();
        registerPerformanceModule();

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.factory.setGridFSBucket(BinaryTestFakes.inMemoryBucket());

        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));
        this.controller = new Universal_Controller(this.service);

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

    // TESTS — happy path through the real chain: place via the
    // repository, fetch via the controller; the 200 carries
    // application/octet-stream + the stored length and the
    // StreamingResponseBody reproduces the uploaded bytes
    @Test
    public void fetchBinaryStreamsThePayloadThroughTheRealChain(
    ) throws Exception {
        byte[] payload = "binary-controller-payload".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        ProcessingResult<String> place = new Universal_RepositoryImpl(this.factory).placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, "application/octet-stream", null, null,
            false, (long) payload.length, new ByteArrayInputStream(payload));
        assertTrue(place.getSuccess(), "Seed place must succeed: " + place.getMessage());

        ResponseEntity<Object> response = this.controller.fetchBinary(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.APPLICATION_OCTET_STREAM, response.getHeaders().getContentType());
        assertEquals(payload.length, response.getHeaders().getContentLength());

        Object body = response.getBody();
        assertTrue(body instanceof StreamingResponseBody,
            "A successful fetch must return a streaming body, got: " + body);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ((StreamingResponseBody) body).writeTo(out);
        assertArrayEquals(payload, out.toByteArray());
    }

    // TESTS — failure mapping: an absent artifact is a WARNING result
    // mapped to 404 with the ProcessingResult JSON envelope — NOT a
    // streaming body, proving the error resolves before the 200 commit
    @Test
    public void fetchBinaryMissingArtifactReturnsNotFoundJson(
    ) {
        ResponseEntity<Object> response = this.controller.fetchBinary(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, "ma-absent");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertFalse(response.getBody() instanceof StreamingResponseBody,
            "A failed fetch must return the JSON error envelope, not a stream.");
        assertTrue(response.getBody() instanceof ProcessingResult);
    }

    // TESTS — stream-open failure (delete between find and
    // openDownloadStream): the repository already resolved the stream
    // eagerly, so the failure is an EXCEPTION result mapped to 500 —
    // the response can never commit a truncated 200 for this window
    @Test
    public void fetchBinaryStreamOpenFailureReturnsErrorBeforeCommit(
    ) {
        Universal_Controller failingController = new Universal_Controller(
            serviceReturning(ProcessingResult.error(LogStatus.EXCEPTION,
                "Simulated GridFS stream-open failure.",
                new RuntimeException("delete-during-open"))));

        ResponseEntity<Object> response = failingController.fetchBinary(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertFalse(response.getBody() instanceof StreamingResponseBody,
            "A stream-open failure must surface as a non-2xx JSON result.");
    }

    // TESTS — mid-stream failure honesty (delete-during-active-read
    // residual): the 200 is already committed when the chunk cursor
    // dies, so the StreamingResponseBody must log the failure at
    // EXCEPTION (ProcessingResult.error inside the controller IS the
    // logging call) and rethrow — the test proves the exception
    // propagates out of writeTo (loud abort) and the content stream is
    // still closed by the try-with-resources
    @Test
    public void fetchBinaryMidStreamFailurePropagatesAndCloses(
    ) {
        FailingInputStream failingContent = new FailingInputStream();
        Universal_Controller failingController = new Universal_Controller(
            serviceReturning(ProcessingResult.success(LogStatus.INFO,
                "Simulated mid-stream download.",
                new BinaryArtifactDownload(ARTIFACT_ID, failingContent, 16L, "application/octet-stream"))));

        ResponseEntity<Object> response = failingController.fetchBinary(
            SERVICE_ID, CLEAR_KEY, DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        StreamingResponseBody body = (StreamingResponseBody) response.getBody();

        assertThrows(IOException.class, () -> body.writeTo(new ByteArrayOutputStream()),
            "A mid-stream failure must abort the response loudly, not end it silently.");
        assertTrue(failingContent.closed,
            "The download stream must be closed even when the copy fails.");
    }

    // TESTS — endpoint wiring: fetchBinary is the ONE deliberate GET
    // among the all-POST universal endpoints and carries the contract
    // path constant
    @Test
    public void fetchBinaryEndpointIsMappedToTheContractPath(
    ) throws Exception {
        assertEquals("/fetch-binary", EndPointModule.UNIVERSAL_FETCH_BINARY_END_POINT);

        Method method = Universal_Controller.class.getMethod("fetchBinary",
            String.class, String.class, String.class, String.class, String.class);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        assertNotNull(mapping, "fetchBinary must be a @GetMapping endpoint.");
        assertEquals(EndPointModule.UNIVERSAL_FETCH_BINARY_END_POINT, mapping.value()[0]);
    }

    // TOOLS — a Universal_Service whose fetchBinaryArtifact returns the
    // scripted result; every other method keeps the real behavior (only
    // fetchBinary is exercised by these tests)
    private Universal_Service serviceReturning(
        ProcessingResult<BinaryArtifactDownload> scripted
    ) {
        return new Universal_Service(new Universal_RepositoryImpl(this.factory)) {
            @Override
            public ProcessingResult<BinaryArtifactDownload> fetchBinaryArtifact(
                String requestMakerId,
                String authHashKey,
                String dataBaseName,
                String collectionName,
                String artifactId
            ) {
                return scripted;
            }
        };
    }

    private static void registerPerformanceModule(
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000, 1024L, null));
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

    // OTHER — InputStream whose first read dies like a lost GridFS
    // chunk cursor; records close() so the test can prove the
    // try-with-resources in the StreamingResponseBody still releases
    // the caller-owned stream on the failure path
    private static final class FailingInputStream extends InputStream {

        private boolean closed;

        @Override
        public int read() throws IOException {
            throw new IOException("Simulated GridFS chunk-cursor loss mid-read.");
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            throw new IOException("Simulated GridFS chunk-cursor loss mid-read.");
        }

        @Override
        public void close() {
            this.closed = true;
        }
    }
}
