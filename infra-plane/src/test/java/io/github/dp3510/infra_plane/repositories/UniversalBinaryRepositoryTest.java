package io.github.dp3510.infra_plane.repositories;
// java
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-02 GridFS binary half of Universal_RepositoryImpl:
// place→exist→metadata→fetch→remove round trip through the stateful
// BinaryTestFakes in-memory bucket, duplicate-id rejection with and
// without overwrite, the INFRA_PLANE_BINARY_MAX_BYTES upload cap
// (declared-length pre-check AND the streaming counter), metadata
// merge semantics, and the degraded/unavailable-bucket paths — no live
// MongoDB
public class UniversalBinaryRepositoryTest {

    private static final String DATA_BASE = "artifact-db";
    private static final String COLLECTION = "model_artifact_payloads";
    private static final String ARTIFACT_ID = "ma-model-0001";
    private static final long BINARY_MAX_BYTES = 1024L;

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        registerPerformanceModule(BINARY_MAX_BYTES);

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.factory.setGridFSBucket(BinaryTestFakes.inMemoryBucket());
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — the pinned round trip: place streams the body into the
    // bucket, exist/metadata/fetch resolve the artifactId through
    // metadata.artifactId, remove deletes the file
    @Test
    public void placeExistMetadataFetchRemoveRoundTrip(
    ) {
        byte[] payload = payload("model-zip-bytes-" + ARTIFACT_ID);

        ProcessingResult<String> placeResult = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, "application/zip", null,
            "{\"kind\":\"xgboost\",\"version\":3}", false, (long) payload.length,
            new ByteArrayInputStream(payload));

        assertTrue(placeResult.getSuccess(), "place must succeed: " + placeResult.getMessage());
        assertEquals(ARTIFACT_ID, placeResult.getData());
        assertGridFSBucketResolved();

        ProcessingResult<Boolean> existResult = this.repository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(existResult.getSuccess());
        assertEquals(Boolean.TRUE, existResult.getData());

        ProcessingResult<Document> metadataResult = this.repository.fetchBinaryArtifactMetadata(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(metadataResult.getSuccess(), "metadata fetch must succeed: " + metadataResult.getMessage());
        Document fileDocument = metadataResult.getData();
        assertNotNull(fileDocument.get("_id"), "The internal GridFS locator must be present.");
        assertEquals(payload.length, ((Number) fileDocument.get("length")).longValue());
        Document metadata = fileDocument.get("metadata", Document.class);
        assertNotNull(metadata);
        assertEquals(ARTIFACT_ID, metadata.getString("artifactId"));
        assertEquals(COLLECTION, metadata.getString("collectionName"));
        assertEquals("application/zip", metadata.getString("contentType"));
        assertEquals("xgboost", metadata.get("kind"));
        assertEquals(3, metadata.get("version"));
        assertNull(fileDocument.get("data"), "The metadata document must never carry a payload.");

        ProcessingResult<BinaryArtifactDownload> fetchResult = this.repository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(fetchResult.getSuccess(), "fetch must succeed: " + fetchResult.getMessage());
        BinaryArtifactDownload download = fetchResult.getData();
        assertEquals(ARTIFACT_ID, download.getArtifactId());
        assertEquals(payload.length, download.getContentLength());
        assertEquals("application/zip", download.getContentType());

        byte[] downloaded = readAll(download.getContent());
        closeQuietly(download.getContent());
        assertArrayEquals(payload, downloaded, "The streamed download must reproduce the uploaded bytes.");

        ProcessingResult<Boolean> absentBeforeRemove = this.repository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, "ma-other-9999");
        assertTrue(absentBeforeRemove.getSuccess());
        assertEquals(Boolean.FALSE, absentBeforeRemove.getData());

        ProcessingResult<String> removeResult = this.repository.removeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(removeResult.getSuccess(), "remove must succeed: " + removeResult.getMessage());

        ProcessingResult<Boolean> existAfterRemove = this.repository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(existAfterRemove.getSuccess());
        assertEquals(Boolean.FALSE, existAfterRemove.getData());
    }

    // TESTS — place semantics mirror /place: an existing artifactId is
    // rejected unless overwrite=true, which deletes then re-uploads
    @Test
    public void duplicateArtifactIdIsRejectedUnlessOverwrite(
    ) {
        byte[] first = payload("first-payload");
        byte[] second = payload("second-payload-longer");

        assertTrue(this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false,
            (long) first.length, new ByteArrayInputStream(first)).getSuccess());

        ProcessingResult<String> duplicate = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false,
            (long) second.length, new ByteArrayInputStream(second));
        assertFalse(duplicate.getSuccess());
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus());
        assertTrue(duplicate.getMessage().contains("already exist"),
            "Expected the already-exists message, got: " + duplicate.getMessage());

        // the rejected upload must not have replaced the stored bytes
        ProcessingResult<BinaryArtifactDownload> fetchResult = this.repository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(fetchResult.getSuccess());
        assertArrayEquals(first, readAll(fetchResult.getData().getContent()));
        closeQuietly(fetchResult.getData().getContent());

        ProcessingResult<String> overwrite = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, true,
            (long) second.length, new ByteArrayInputStream(second));
        assertTrue(overwrite.getSuccess(), "overwrite must succeed: " + overwrite.getMessage());

        ProcessingResult<BinaryArtifactDownload> refetch = this.repository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(refetch.getSuccess());
        assertArrayEquals(second, readAll(refetch.getData().getContent()));
        closeQuietly(refetch.getData().getContent());
    }

    // TESTS — the upload cap: a declared Content-Length above
    // BINARY_MAX_BYTES fails before streaming, and a lying/absent
    // header is caught by the streaming byte counter with the partial
    // upload aborted
    @Test
    public void binaryMaxBytesRejectsDeclaredAndStreamedOverflow(
    ) {
        byte[] oversized = payload("x".repeat(2048));

        ProcessingResult<String> declared = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, "ma-too-big", null, null, null, false,
            (long) oversized.length, new ByteArrayInputStream(oversized));
        assertFalse(declared.getSuccess());
        assertEquals(LogStatus.ERROR, declared.getLogStatus());
        assertTrue(declared.getMessage().contains("INFRA_PLANE_BINARY_MAX_BYTES"),
            "Expected the max-bytes message, got: " + declared.getMessage());

        ProcessingResult<String> streamed = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, "ma-lying-length", null, null, null, false,
            null, new ByteArrayInputStream(oversized));
        assertFalse(streamed.getSuccess());
        assertEquals(LogStatus.ERROR, streamed.getLogStatus());

        // both rejected uploads must leave no artifact behind
        ProcessingResult<Boolean> existTooBig = this.repository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, "ma-too-big");
        assertTrue(existTooBig.getSuccess());
        assertEquals(Boolean.FALSE, existTooBig.getData());
        ProcessingResult<Boolean> existLying = this.repository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, "ma-lying-length");
        assertTrue(existLying.getSuccess());
        assertEquals(Boolean.FALSE, existLying.getData());
    }

    // TESTS — validation and resolution failures surface as clean
    // ProcessingResult errors, never throwables
    @Test
    public void invalidInputsAndMissingArtifactsFailCleanly(
    ) {
        assertFalse(this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, "", null, null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1})).getSuccess());

        ProcessingResult<String> badMetadata = this.repository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, "ma-bad-meta", null, null, "not-json{",
            false, 1L, new ByteArrayInputStream(new byte[] {1}));
        assertFalse(badMetadata.getSuccess());
        assertEquals(LogStatus.ERROR, badMetadata.getLogStatus());

        ProcessingResult<BinaryArtifactDownload> missing = this.repository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, "ma-absent");
        assertFalse(missing.getSuccess());
        assertEquals(LogStatus.WARNING, missing.getLogStatus());

        ProcessingResult<Document> missingMetadata = this.repository.fetchBinaryArtifactMetadata(
            DATA_BASE, COLLECTION, "ma-absent");
        assertFalse(missingMetadata.getSuccess());

        ProcessingResult<String> missingRemove = this.repository.removeBinaryArtifact(
            DATA_BASE, COLLECTION, "ma-absent");
        assertFalse(missingRemove.getSuccess());
        assertEquals(LogStatus.WARNING, missingRemove.getLogStatus());
    }

    // TESTS — degraded mode: a factory without a Mongo client (the
    // MONGO_DB_USE=false shape) and an unscripted bucket both surface
    // clean error results on every binary endpoint
    @Test
    public void unavailableBucketFailsCleanly(
    ) {
        MongoDBSetter.MongoCollectionFactory noClientFactory =
            new MongoDBSetter.MongoCollectionFactory(null);
        ProcessingResult<com.mongodb.client.gridfs.GridFSBucket> bucketResult =
            noClientFactory.getGridFSBucket(DATA_BASE, COLLECTION);
        assertFalse(bucketResult.getSuccess());

        RepositoryTestFakes.RecordingCollectionFactory unscripted =
            new RepositoryTestFakes.RecordingCollectionFactory();
        Universal_RepositoryImpl unscriptedRepository = new Universal_RepositoryImpl(unscripted);

        ProcessingResult<String> place = unscriptedRepository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1}));
        assertFalse(place.getSuccess());
        assertTrue(unscripted.getCalls().stream().anyMatch(call -> call.startsWith("gridfs:")),
            "The binary path must resolve the GridFS bucket through the factory.");

        assertFalse(unscriptedRepository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID).getSuccess());
        assertFalse(unscriptedRepository.fetchBinaryArtifactMetadata(
            DATA_BASE, COLLECTION, ARTIFACT_ID).getSuccess());
        assertFalse(unscriptedRepository.checkBinaryArtifactExistence(
            DATA_BASE, COLLECTION, ARTIFACT_ID).getSuccess());
        assertFalse(unscriptedRepository.removeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID).getSuccess());
    }

    // TOOLS
    private void assertGridFSBucketResolved(
    ) {
        assertTrue(this.factory.getCalls().stream().anyMatch(call -> call.startsWith("gridfs:")),
            "Binary operations must resolve through getGridFSBucket.");
    }

    private static void registerPerformanceModule(
        long binaryMaxBytes
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000, binaryMaxBytes, null));
    }

    private static byte[] payload(
        String seed
    ) {
        byte[] bytes = new byte[seed.length()];
        for (int i = 0; i < seed.length(); i++)
            bytes[i] = (byte) seed.charAt(i);
        return bytes;
    }

    private static void closeQuietly(
        InputStream input
    ) {
        try {
            if (input != null) input.close();
        }
        catch (Exception ignored) {
        }
    }

    private static byte[] readAll(
        InputStream input
    ) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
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
}
