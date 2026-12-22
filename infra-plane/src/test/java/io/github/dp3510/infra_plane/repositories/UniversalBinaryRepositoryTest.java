package io.github.dp3510.infra_plane.repositories;
// java
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import com.mongodb.MongoClientSettings;
import com.mongodb.DuplicateKeyException;
import com.mongodb.MongoGridFSException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteConcernResult;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSDownloadStream;
import com.mongodb.client.gridfs.GridFSFindIterable;
import com.mongodb.client.gridfs.GridFSUploadStream;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.gridfs.model.GridFSUploadOptions;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonObjectId;
import org.bson.BsonString;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    // TESTS — GridFS C9/F6 stream-open honesty: the repository resolves
    // openDownloadStream BEFORE handing out the download, so a file
    // deleted between find and stream-open fails THIS call and returns
    // an EXCEPTION error result — the controller can then answer a
    // non-2xx instead of committing a truncated 200
    @Test
    public void downloadStreamOpenFailureReturnsErrorResult(
    ) {
        ScriptedGridFS store = new ScriptedGridFS();
        Universal_RepositoryImpl scriptedRepository =
            new Universal_RepositoryImpl(scriptedRepositoryFactory(store));

        assertTrue(scriptedRepository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false,
            4L, new ByteArrayInputStream(payload("open"))).getSuccess());

        // simulate the delete-during-open race: find() still resolves
        // the file but the stream open fails like the real driver does
        // when the file document vanished underneath it
        store.failDownloadOpen = true;

        ProcessingResult<BinaryArtifactDownload> result = scriptedRepository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);

        assertFalse(result.getSuccess(), "A failed stream open must surface as an error result.");
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertNull(result.getData(), "No download stream may be handed out after a failed open.");
    }

    // TESTS — GridFS C9/F6 residual honesty: when the stream DOES open
    // but the chunk cursor dies mid-read (delete-during-active-read),
    // the failure surfaces on read() to the caller — the controller's
    // StreamingResponseBody logs it at EXCEPTION and aborts (covered by
    // UniversalControllerBinaryTest); the repository contract is that
    // the exception propagates, never a silent short read
    @Test
    public void downloadReadFailurePropagatesToTheCaller(
    ) {
        ScriptedGridFS store = new ScriptedGridFS();
        Universal_RepositoryImpl scriptedRepository =
            new Universal_RepositoryImpl(scriptedRepositoryFactory(store));

        byte[] payload = payload("mid-stream-loss");
        assertTrue(scriptedRepository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false,
            (long) payload.length, new ByteArrayInputStream(payload)).getSuccess());

        store.failDownloadRead = true;

        ProcessingResult<BinaryArtifactDownload> fetch = scriptedRepository.fetchBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID);
        assertTrue(fetch.getSuccess(), "The open stream is handed out before any read.");

        InputStream content = fetch.getData().getContent();
        assertThrows(MongoGridFSException.class, content::read,
            "A dead chunk cursor must fail loudly on read, not truncate silently.");
        closeQuietly(content);
        assertTrue(store.downloadClosed.get() > 0, "The caller-owned stream must be closable after the failure.");
    }

    // TESTS — GridFS C9/F6 overwrite race: two concurrent overwrite=true
    // places of the same artifactId both pass find->delete and both
    // stream an upload; the unique metadata.artifactId index (ensured
    // at bucket setup by MongoCollectionFactory.getGridFSBucket)
    // arbitrates — exactly one file document wins the insert on
    // uploadStream.close(), the loser's close throws a duplicate-key
    // error which the repository converts into an EXCEPTION result
    // after abortQuietly discards the partial upload. The loser gets a
    // clean error, never a hang and never a second file
    @Test
    public void concurrentOverwriteLoserAbortsCleanlyViaUniqueIndex(
    ) throws Exception {
        ScriptedGridFS store = new ScriptedGridFS();
        Universal_RepositoryImpl scriptedRepository =
            new Universal_RepositoryImpl(scriptedRepositoryFactory(store));

        byte[] original = payload("original-bytes");
        byte[] first = payload("winner-payload-A");
        byte[] second = payload("loser-payload-B");

        assertTrue(scriptedRepository.placeBinaryArtifact(
            DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, false,
            (long) original.length, new ByteArrayInputStream(original)).getSuccess());

        // armed only now: the barrier inside openUploadStream forces
        // both racers to be mid-upload before either closes — the
        // exact interleaving the unique index exists to arbitrate
        store.uploadOpenBarrier = new CyclicBarrier(2);
        int commitsBeforeRace = store.committedUploads.get();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ProcessingResult<String>> firstFuture = executor.submit(() ->
                scriptedRepository.placeBinaryArtifact(
                    DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, true,
                    (long) first.length, new ByteArrayInputStream(first)));
            Future<ProcessingResult<String>> secondFuture = executor.submit(() ->
                scriptedRepository.placeBinaryArtifact(
                    DATA_BASE, COLLECTION, ARTIFACT_ID, null, null, null, true,
                    (long) second.length, new ByteArrayInputStream(second)));

            ProcessingResult<String> firstResult = firstFuture.get(30, TimeUnit.SECONDS);
            ProcessingResult<String> secondResult = secondFuture.get(30, TimeUnit.SECONDS);

            int successes = (firstResult.getSuccess() ? 1 : 0) + (secondResult.getSuccess() ? 1 : 0);
            assertEquals(1, successes,
                "Exactly one overwrite may win the unique artifactId index: " +
                firstResult.getLogStatus() + " / " + secondResult.getLogStatus());

            ProcessingResult<String> loser = firstResult.getSuccess() ? secondResult : firstResult;
            assertFalse(loser.getSuccess());
            assertEquals(LogStatus.EXCEPTION, loser.getLogStatus(),
                "The overwrite loser must surface a clean EXCEPTION result, not a hang.");

            assertEquals(commitsBeforeRace + 1, store.committedUploads.get(),
                "Only the winning upload may commit a file document.");
            assertTrue(store.duplicateRejections.get() >= 1,
                "The loser must have been rejected by the unique artifactId index.");
            assertTrue(store.abortedUploads.get() >= 1,
                "The loser's partial upload must be aborted via abortQuietly.");

            // exactly one artifact survives and it carries a winner's bytes
            ProcessingResult<BinaryArtifactDownload> fetch = scriptedRepository.fetchBinaryArtifact(
                DATA_BASE, COLLECTION, ARTIFACT_ID);
            assertTrue(fetch.getSuccess());
            byte[] stored = readAll(fetch.getData().getContent());
            closeQuietly(fetch.getData().getContent());
            assertTrue(java.util.Arrays.equals(first, stored) || java.util.Arrays.equals(second, stored),
                "The surviving artifact must be one of the two raced payloads.");
        }
        finally {
            executor.shutdownNow();
        }
    }

    // TOOLS
    private RepositoryTestFakes.RecordingCollectionFactory scriptedRepositoryFactory(
        ScriptedGridFS store
    ) {
        RepositoryTestFakes.RecordingCollectionFactory scriptedFactory =
            new RepositoryTestFakes.RecordingCollectionFactory();
        scriptedFactory.setGridFSBucket(store.bucket());
        return scriptedFactory;
    }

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

    // OTHER — scripted GridFS bucket for the st-29 race/lifecycle
    // tests. Unlike BinaryTestFakes it enforces the unique
    // metadata.artifactId index that MongoCollectionFactory guarantees
    // at bucket setup: two uploads carrying the same artifactId cannot
    // both commit — the second close() throws a DuplicateKeyException
    // exactly like the real driver's insert against
    // the unique index. It also scripts the two GridFS C9/F6 failure
    // windows: failDownloadOpen makes openDownloadStream throw (the
    // delete-between-find-and-open race) and failDownloadRead makes the
    // handed-out stream throw IOException on read (the
    // delete-during-active-read residual). uploadOpenBarrier, when set,
    // is awaited inside openUploadStream so a test can force two
    // concurrent uploads to be in flight before either closes
    private static final class ScriptedGridFS {

        private static final int FAKE_CHUNK_SIZE = 261120;

        private final Map<ObjectId, StoredFile> files = new ConcurrentHashMap<>();
        private final Map<String, ObjectId> artifactIndex = new ConcurrentHashMap<>();

        private volatile boolean failDownloadOpen;
        private volatile boolean failDownloadRead;
        private volatile CyclicBarrier uploadOpenBarrier;

        private final AtomicInteger committedUploads = new AtomicInteger();
        private final AtomicInteger duplicateRejections = new AtomicInteger();
        private final AtomicInteger abortedUploads = new AtomicInteger();
        private final AtomicInteger downloadClosed = new AtomicInteger();

        private GridFSBucket bucket(
        ) {
            try {
                InvocationHandler handler = new InvocationHandler() {
                    @Override
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] args
                    ) {
                        String name = method.getName();

                        if ("getBucketName".equals(name)) return "fake_fs";
                        if ("getChunkSizeBytes".equals(name)) return FAKE_CHUNK_SIZE;

                        if ("find".equals(name))
                            return findIterable(filterArtifactId(args));

                        if ("openUploadStream".equals(name)) {
                            String filename = args != null && args.length > 0 && args[0] instanceof String
                                ? (String) args[0] : "unnamed";
                            GridFSUploadOptions options = args != null && args.length > 1 && args[args.length - 1] instanceof GridFSUploadOptions
                                ? (GridFSUploadOptions) args[args.length - 1] : null;
                            return new ScriptedUploadStream(filename, options);
                        }

                        if ("openDownloadStream".equals(name)) {
                            if (failDownloadOpen)
                                throw new MongoGridFSException("Simulated delete between find and stream open.");

                            ObjectId id = toObjectId(args != null && args.length > 0 ? args[0] : null);
                            StoredFile file = id == null ? null : files.get(id);
                            if (file == null)
                                throw new MongoGridFSException("No such GridFS file: " + id);
                            return new ScriptedDownloadStream(file.data);
                        }

                        if ("delete".equals(name)) {
                            ObjectId id = toObjectId(args != null && args.length > 0 ? args[0] : null);
                            if (id != null) deleteFile(id);
                            return null;
                        }

                        if ("drop".equals(name)) {
                            files.clear();
                            artifactIndex.clear();
                            return null;
                        }

                        return defaultValue(method.getReturnType());
                    }
                };

                return (GridFSBucket) Proxy.newProxyInstance(
                    UniversalBinaryRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {GridFSBucket.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the scripted GridFS bucket.", e);
            }
        }

        // the unique-index commit point: runs inside upload close()
        // under the store monitor so exactly one of two racing uploads
        // carrying the same artifactId registers; the loser gets the
        // duplicate-key error shape the real driver raises against the
        // metadata_artifactId_unique index
        private void commitUpload(
            ScriptedUploadStream upload
        ) {
            synchronized (this.files) {
                String artifactId = upload.metadata == null ? null : upload.metadata.getString("artifactId");

                if (artifactId != null && artifactIndex.containsKey(artifactId)) {
                    duplicateRejections.incrementAndGet();
                    // the exact exception shape the real driver raises
                    // when the insert hits metadata_artifactId_unique
                    throw new DuplicateKeyException(
                        new BsonDocument("code", new BsonInt32(11000))
                            .append("errmsg", new BsonString(
                                "E11000 duplicate key error collection: fake_fs.files index: metadata_artifactId_unique dup key: { metadata.artifactId: \"" + artifactId + "\" }"))
                            .append("keyPattern", new BsonDocument("metadata.artifactId", new BsonInt32(1))),
                        new ServerAddress("localhost", 27017),
                        WriteConcernResult.acknowledged(1, false, null));
                }

                files.put(upload.objectId, new StoredFile(upload.filename, upload.metadata, upload.buffer.toByteArray(), new Date()));
                if (artifactId != null)
                    artifactIndex.put(artifactId, upload.objectId);
                committedUploads.incrementAndGet();
            }
        }

        private void deleteFile(
            ObjectId id
        ) {
            StoredFile removed = files.remove(id);
            if (removed != null && removed.metadata != null) {
                String artifactId = removed.metadata.getString("artifactId");
                if (artifactId != null) artifactIndex.remove(artifactId, id);
            }
        }

        private void abortUpload(
        ) {
            abortedUploads.incrementAndGet();
        }

        private String filterArtifactId(
            Object[] args
        ) {
            if (args == null || args.length == 0 || !(args[0] instanceof Bson))
                return null;

            try {
                BsonDocument filter = ((Bson) args[0]).toBsonDocument(
                    Document.class, MongoClientSettings.getDefaultCodecRegistry());
                BsonValue value = filter.get("metadata.artifactId");
                if (value == null || value.isNull()) return null;

                if (value.isString()) return value.asString().getValue();
                if (value.isDocument()) {
                    BsonValue eqValue = value.asDocument().get("$eq");
                    if (eqValue != null && eqValue.isString())
                        return eqValue.asString().getValue();
                }
            }
            catch (Exception ignored) {
            }

            return null;
        }

        private GridFSFindIterable findIterable(
            String artifactId
        ) {
            try {
                final List<GridFSFile> matches = new ArrayList<>();

                for (Map.Entry<ObjectId, StoredFile> entry : files.entrySet()) {
                    StoredFile file = entry.getValue();
                    String fileArtifactId = file.metadata == null ? null : file.metadata.getString("artifactId");

                    if (artifactId == null || artifactId.equals(fileArtifactId))
                        matches.add(new GridFSFile(new BsonObjectId(entry.getKey()), file.filename,
                            file.data.length, FAKE_CHUNK_SIZE, file.uploadDate, file.metadata));
                }

                InvocationHandler handler = new InvocationHandler() {
                    @Override
                    @SuppressWarnings("unchecked")
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] args
                    ) {
                        String name = method.getName();

                        if ("first".equals(name))
                            return matches.isEmpty() ? null : matches.get(0);

                        if ("iterator".equals(name))
                            return matches.iterator();

                        if ("into".equals(name) && args != null && args.length == 1 &&
                            args[0] instanceof Collection) {
                            Collection<GridFSFile> target = (Collection<GridFSFile>) args[0];
                            target.addAll(matches);
                            return args[0];
                        }

                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (GridFSFindIterable) Proxy.newProxyInstance(
                    UniversalBinaryRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {GridFSFindIterable.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the scripted GridFS find iterable.", e);
            }
        }

        private static ObjectId toObjectId(
            Object id
        ) {
            if (id instanceof ObjectId) return (ObjectId) id;
            if (id instanceof BsonObjectId) return ((BsonObjectId) id).getValue();
            if (id instanceof BsonValue && ((BsonValue) id).isObjectId()) return ((BsonValue) id).asObjectId().getValue();
            return null;
        }

        private static Object defaultValue(
            Class<?> type
        ) {
            if (!type.isPrimitive()) return null;
            if (type == boolean.class) return Boolean.FALSE;
            if (type == char.class) return Character.valueOf('\0');
            if (type == byte.class) return Byte.valueOf((byte) 0);
            if (type == short.class) return Short.valueOf((short) 0);
            if (type == int.class) return Integer.valueOf(0);
            if (type == long.class) return Long.valueOf(0L);
            if (type == float.class) return Float.valueOf(0.0f);
            if (type == double.class) return Double.valueOf(0.0d);
            return null;
        }

        // OTHER — stored file record
        private static final class StoredFile {

            private final String filename;
            private final Document metadata;
            private final byte[] data;
            private final Date uploadDate;

            private StoredFile(
                String filename,
                Document metadata,
                byte[] data,
                Date uploadDate
            ) {
                this.filename = filename;
                this.metadata = metadata;
                this.data = data;
                this.uploadDate = uploadDate;
            }
        }

        // OTHER — upload stream mirroring the real driver's lifecycle:
        // bytes buffer until close(), close() is the commit point where
        // the unique artifactId index arbitrates (duplicate -> the
        // repository's catch aborts via abortQuietly), abort() discards
        // the buffer so a rejected upload leaves nothing behind
        private final class ScriptedUploadStream extends GridFSUploadStream {

            private final String filename;
            private final Document metadata;
            private final ObjectId objectId = new ObjectId();
            private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            private boolean finished;

            private ScriptedUploadStream(
                String filename,
                GridFSUploadOptions options
            ) {
                this.filename = filename;
                this.metadata = options != null ? options.getMetadata() : null;

                // the race window: both concurrent uploads must be open
                // (and past find->delete) before either may commit —
                // bounded so a broken test fails instead of hanging
                CyclicBarrier barrier = uploadOpenBarrier;
                if (barrier != null) {
                    try {
                        barrier.await(30, TimeUnit.SECONDS);
                    }
                    catch (Exception e) {
                        barrier.reset();
                        throw new IllegalStateException("Timed out waiting for the racing upload.", e);
                    }
                }
            }

            @Override
            public ObjectId getObjectId() {
                return this.objectId;
            }

            @Override
            public BsonValue getId() {
                return new BsonObjectId(this.objectId);
            }

            @Override
            public void abort() {
                this.finished = true;
                this.buffer.reset();
                ScriptedGridFS.this.abortUpload();
            }

            @Override
            public void write(int value) {
                this.buffer.write(value);
            }

            @Override
            public void write(byte[] bytes) {
                this.buffer.write(bytes, 0, bytes.length);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) {
                this.buffer.write(bytes, offset, length);
            }

            @Override
            public void close() {
                if (this.finished) return;
                this.finished = true;
                ScriptedGridFS.this.commitUpload(this);
            }
        }

        // OTHER — download stream over the stored bytes; failDownloadRead
        // simulates the delete-during-active-read residual: the open
        // succeeds (headers can still commit) but the first read kills
        // the chunk cursor
        private final class ScriptedDownloadStream extends GridFSDownloadStream {

            private final ByteArrayInputStream input;
            private boolean closed;

            private ScriptedDownloadStream(
                byte[] data
            ) {
                this.input = new ByteArrayInputStream(data);
            }

            @Override
            public GridFSFile getGridFSFile() {
                return null;
            }

            @Override
            public GridFSDownloadStream batchSize(int batchSize) {
                return this;
            }

            // the driver's GridFSDownloadStream narrows read() to
            // unchecked — a dead chunk cursor surfaces as
            // MongoGridFSException, never a checked IOException
            @Override
            public int read() {
                if (failDownloadRead)
                    throw new MongoGridFSException("Simulated GridFS chunk-cursor loss mid-read.");
                return this.input.read();
            }

            @Override
            public int read(byte[] bytes) {
                return read(bytes, 0, bytes.length);
            }

            @Override
            public int read(byte[] bytes, int offset, int length) {
                if (failDownloadRead)
                    throw new MongoGridFSException("Simulated GridFS chunk-cursor loss mid-read.");
                return this.input.read(bytes, offset, length);
            }

            @Override
            public long skip(long count) {
                return this.input.skip(count);
            }

            @Override
            public int available() {
                return this.input.available();
            }

            @Override
            public void mark() {
                this.input.mark(Integer.MAX_VALUE);
            }

            @Override
            public void reset() {
                this.input.reset();
            }

            @Override
            public void close() {
                this.closed = true;
                downloadClosed.incrementAndGet();
                // ByteArrayInputStream.close() is a no-op; the fake
                // needs no resource release
            }
        }
    }
}
