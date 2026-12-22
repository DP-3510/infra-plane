package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import com.mongodb.MongoBulkWriteException;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoException;
import com.mongodb.ServerAddress;
import com.mongodb.bulk.BulkWriteError;
import com.mongodb.bulk.BulkWriteResult;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.ReplaceOneModel;
import com.mongodb.client.result.DeleteResult;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-09 ordered-bulk-write contract of the universal
// repository: placeMany/replaceManyById issue bulkWrite with
// ordered(true) per chunk and stop at the first failure, and every
// mid-batch failure reports the committed prefix honestly ("processed
// N of M ... before failure") inferred from the first
// MongoBulkWriteException write-error index — the driver (5.13) does
// not report a committed count. removeManyById keeps its chunked
// deleteMany loop and reports the ids of the fully completed chunks
// when a chunk fails. The in-memory fake applies ordered semantics
// itself (prefix ops committed, failing op and everything after it
// unattempted) so the tests pin the REAL partial-commit behavior
// without a live MongoDB
public class UniversalBulkWriteRepositoryTest {

    private static final String DATA_BASE = "bulk-db";
    private static final String COLLECTION = "bulk-collection";
    private static final int BATCH_SIZE = 2;

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private BulkWriteFakeState state;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        // a tiny universal batch size keeps the chunked paths multi-chunk
        // with a handful of documents
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, BATCH_SIZE));

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = new BulkWriteFakeState();
        this.factory.setScriptedResult(ProcessingResult.successWithoutOutput(
            LogStatus.INFO, "Fake bulk-write collection was retrieved.", this.state.collectionProxy()));
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — happy path: every chunk is written ordered and the whole
    // batch lands; the recorded BulkWriteOptions must pin ordered=true
    // on EVERY chunk — the st-09 semantic this endpoint now guarantees
    @Test
    public void placeManyWritesEveryChunkOrdered(
    ) {
        List<Document> bodies = bodies("p1", "p2", "p3", "p4", "p5");

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertTrue(result.getSuccess(), "placeMany must succeed: " + result.getMessage());
        assertEquals(5, this.state.size());
        assertEquals(3, this.state.bulkCallCount(), "5 docs / batch 2 -> 3 chunks.");
        assertEquals(List.of(2, 2, 1), this.state.bulkOpCounts());
        for (Boolean ordered : this.state.bulkOrderedFlags()) {
            assertTrue(ordered, "Every bulkWrite chunk must run ordered=true.");
        }
    }

    // TESTS — the pinned partial-commit contract: an ordered bulkWrite
    // that hits a duplicate _id commits the ops BEFORE the failing
    // index and reports "processed N of M" — here chunk 1 commits only
    // its first op (the duplicate is op index 1), so 1 of 5 is reported
    // and the remaining chunks are never attempted. st-33: an
    // all-duplicate-key failure is a client-side _id conflict and
    // surfaces as WARNING (not EXCEPTION) while keeping the honest
    // committed-prefix count
    @Test
    public void placeManyDuplicateKeyReportsCommittedPrefix(
    ) {
        this.state.documents.put("dup", new Document("_id", "dup").append("seeded", true));

        List<Document> bodies = bodies("ok1", "dup", "ok2", "ok3", "ok4");

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
        assertNotNull(result.getStackTrace());
        assertTrue(result.getMessage().contains("Duplicate key conflict"),
            "The warning must name the duplicate-key conflict, got: " + result.getMessage());
        assertTrue(result.getMessage().contains("processed 1 of 5"),
            "The error must state the committed prefix, got: " + result.getMessage());

        // only the pre-failure prefix landed: ok1 plus the seeded dup —
        // ok2/ok3/ok4 were never attempted
        assertEquals(2, this.state.size());
        assertNotNull(this.state.get("ok1"));
        assertNull(this.state.get("ok2"));
        assertNull(this.state.get("ok3"));
        assertNull(this.state.get("ok4"));
        assertEquals(1, this.state.bulkCallCount(), "The loop must stop at the failing chunk.");
    }

    // TESTS — committed count spans chunks: chunk 1 commits fully, the
    // scripted failure hits op index 1 of chunk 2, so the report is
    // 2 (chunk 1) + 1 (chunk-2 prefix) = 3 of 5
    @Test
    public void placeManyScriptedMidChunkFailureCountsEarlierChunks(
    ) {
        this.state.bulkFailAtCall = 2;
        this.state.bulkFailOpIndex = 1;

        List<Document> bodies = bodies("d1", "d2", "d3", "d4", "d5");

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertTrue(result.getMessage().contains("processed 3 of 5"),
            "Committed = earlier chunk (2) + first-error index (1), got: " + result.getMessage());

        assertEquals(3, this.state.size());
        assertNotNull(this.state.get("d1"));
        assertNotNull(this.state.get("d2"));
        assertNotNull(this.state.get("d3"));
        assertNull(this.state.get("d4"), "Ops at/after the failing index are unattempted.");
        assertNull(this.state.get("d5"));
        assertEquals(2, this.state.bulkCallCount());
    }

    // TESTS — replaceManyById carries the same ordered + committed-count
    // contract: a scripted failure at op index 2 of chunk 1 commits the
    // first two replacements and reports 2 of 5
    @Test
    public void replaceManyByIdReportsCommittedPrefix(
    ) {
        this.state.documents.put("r1", new Document("_id", "r1").append("v", 1));
        this.state.documents.put("r2", new Document("_id", "r2").append("v", 1));
        this.state.documents.put("r3", new Document("_id", "r3").append("v", 1));
        this.state.documents.put("r4", new Document("_id", "r4").append("v", 1));
        this.state.bulkFailAtCall = 1;
        this.state.bulkFailOpIndex = 1;

        List<Document> bodies = bodies("r1", "r2", "r3", "r4", "r5");
        for (Document body : bodies) body.append("replaced", true);

        ProcessingResult<String> result = this.repository.replaceManyById(DATA_BASE, COLLECTION, bodies);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertTrue(result.getMessage().contains("processed 1 of 5"),
            "Committed = first-error index within chunk 1, got: " + result.getMessage());

        // r1 carries the replacement, r2..r4 keep the original body,
        // r5 was never attempted (replace on an absent id is a no-op
        // anyway, but the op must not even run)
        assertEquals(Boolean.TRUE, this.state.get("r1").get("replaced"));
        assertNull(this.state.get("r2").get("replaced"));
        assertNull(this.state.get("r3").get("replaced"));
        assertNull(this.state.get("r4").get("replaced"));
        assertNull(this.state.get("r5"));
        assertEquals(1, this.state.bulkCallCount());
    }

    // TESTS — removeManyById: a failing deleteMany chunk reports the
    // ids of the fully completed chunks (2 of 5); the failing chunk's
    // own outcome is honestly declared unknown
    @Test
    public void removeManyByIdReportsProcessedIdsOnChunkFailure(
    ) {
        this.state.documents.put("i1", new Document("_id", "i1"));
        this.state.documents.put("i2", new Document("_id", "i2"));
        this.state.documents.put("i3", new Document("_id", "i3"));
        this.state.documents.put("i4", new Document("_id", "i4"));
        this.state.documents.put("i5", new Document("_id", "i5"));
        this.state.deleteManyFailAtCall = 2;

        ProcessingResult<String> result = this.repository.removeManyById(
            DATA_BASE, COLLECTION, List.of("i1", "i2", "i3", "i4", "i5"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertTrue(result.getMessage().contains("processed 2 of 5"),
            "Only the completed chunk's ids are reported, got: " + result.getMessage());
        assertTrue(result.getMessage().contains("outcome is unknown"),
            "The failing chunk's outcome must be declared unknown, got: " + result.getMessage());

        assertNull(this.state.get("i1"));
        assertNull(this.state.get("i2"));
        assertNotNull(this.state.get("i3"));
        assertNotNull(this.state.get("i4"));
        assertNotNull(this.state.get("i5"));
        assertEquals(2, this.state.deleteManyCallCount());
    }

    // TESTS — success paths stay intact: replaceManyById and
    // removeManyById complete every chunk and report their totals
    @Test
    public void replaceManyByIdAndRemoveManyByIdSucceedAcrossChunks(
    ) {
        this.state.documents.put("r1", new Document("_id", "r1").append("v", 1));
        this.state.documents.put("r2", new Document("_id", "r2").append("v", 1));
        this.state.documents.put("r3", new Document("_id", "r3").append("v", 1));

        ProcessingResult<String> replace = this.repository.replaceManyById(
            DATA_BASE, COLLECTION, bodies("r1", "r2", "r3"));
        assertTrue(replace.getSuccess(), "replaceManyById must succeed: " + replace.getMessage());
        assertEquals(2, this.state.bulkCallCount(), "3 docs / batch 2 -> 2 chunks.");
        assertEquals(3, this.state.size());
        for (Boolean ordered : this.state.bulkOrderedFlags()) {
            assertTrue(ordered, "Every bulkWrite chunk must run ordered=true.");
        }

        ProcessingResult<String> remove = this.repository.removeManyById(
            DATA_BASE, COLLECTION, List.of("r1", "r2", "r3"));
        assertTrue(remove.getSuccess(), "removeManyById must succeed: " + remove.getMessage());
        assertTrue(remove.getMessage().contains("[3]"),
            "The deleted count must be reported, got: " + remove.getMessage());
        assertEquals(0, this.state.size());
    }

    // TOOLS — body list builder
    private static List<Document> bodies(
        String... ids
    ) {
        List<Document> bodies = new ArrayList<>();
        for (String id : ids) {
            bodies.add(new Document("_id", id).append("value", id));
        }
        return bodies;
    }

    // OTHER — in-memory MongoCollection fake with ordered bulkWrite
    // semantics: ops apply sequentially; a scripted failure (or a
    // natural duplicate-_id insert, mirroring the server's E11000)
    // throws MongoBulkWriteError-indexed MongoBulkWriteException AFTER
    // the prefix ops committed — exactly what the real driver does in
    // ordered mode. deleteMany decodes the in("_id", ...) filter the
    // repository issues and honours a scripted per-call failure
    private static final class BulkWriteFakeState {

        private final Map<String, Document> documents = new ConcurrentHashMap<>();
        private final List<RecordedBulkCall> bulkCalls = new CopyOnWriteArrayList<>();
        private final AtomicInteger bulkCallCounter = new AtomicInteger(0);
        private final AtomicInteger deleteManyCallCounter = new AtomicInteger(0);

        // scripted failures: 1-based call number + op index inside that
        // call's request list (-1 disables); the scripted error code
        // defaults to a NON-duplicate write error so scripted failures
        // exercise the EXCEPTION path — st-33 maps all-duplicate-key
        // failures to WARNING, and natural duplicate-_id inserts below
        // still raise code 11000
        private volatile int bulkFailAtCall = -1;
        private volatile int bulkFailOpIndex = -1;
        private volatile int bulkFailCode = 121;
        private volatile int deleteManyFailAtCall = -1;

        @SuppressWarnings("unchecked")
        private MongoCollection<Document> collectionProxy(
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

                        if ("bulkWrite".equals(name)) {
                            return applyBulkWrite(args);
                        }

                        if ("deleteMany".equals(name) || "deleteOne".equals(name)) {
                            return applyDelete(name, args);
                        }

                        // self-returning fluent methods keep the proxy
                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (MongoCollection<Document>) Proxy.newProxyInstance(
                    UniversalBulkWriteRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {MongoCollection.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake bulk-write collection.", e);
            }
        }

        // ordered bulkWrite: ops before the failing index commit, the
        // failing op throws MongoBulkWriteException carrying a
        // BulkWriteError at that index, and ops after it never run —
        // the exact partial-commit shape of the real driver
        private BulkWriteResult applyBulkWrite(
            Object[] args
        ) {
            int callNumber = this.bulkCallCounter.incrementAndGet();
            List<?> models = args != null && args.length > 0 && args[0] instanceof List
                ? (List<?>) args[0]
                : List.of();
            BulkWriteOptions options = args != null && args.length > 1 && args[1] instanceof BulkWriteOptions
                ? (BulkWriteOptions) args[1]
                : null;

            this.bulkCalls.add(new RecordedBulkCall(models.size(), options));

            boolean scriptedFailure = callNumber == this.bulkFailAtCall;

            for (int i = 0; i < models.size(); i++) {
                if (scriptedFailure && i == this.bulkFailOpIndex)
                    throw bulkException(i, this.bulkFailCode);

                Object model = models.get(i);
                Document document = documentOf(model);
                String id = document != null ? document.getString("_id") : null;

                if (id == null)
                    throw bulkException(i);

                // natural duplicate-_id detection mirrors the server's
                // unique index: an InsertOneModel on an existing id is
                // the E11000 failure ordered bulk stops at
                if (model instanceof InsertOneModel && this.documents.containsKey(id))
                    throw bulkException(i);

                if (model instanceof InsertOneModel) {
                    this.documents.put(id, new Document(document));
                }
                else if (model instanceof ReplaceOneModel) {
                    // replaceOne without upsert: a missing id is a
                    // successful no-op, a present id is replaced whole
                    if (this.documents.containsKey(id))
                        this.documents.put(id, new Document(document));
                }
            }

            return BulkWriteResult.unacknowledged();
        }

        private DeleteResult applyDelete(
            String name,
            Object[] args
        ) {
            int callNumber = this.deleteManyCallCounter.incrementAndGet();
            if (callNumber == this.deleteManyFailAtCall)
                throw new MongoException("Injected deleteMany failure.");

            if (args == null || args.length == 0 || !(args[0] instanceof Bson))
                return DeleteResult.acknowledged(0);

            if ("deleteOne".equals(name)) {
                String id = filterId((Bson) args[0]);
                return DeleteResult.acknowledged(id != null && this.documents.remove(id) != null ? 1 : 0);
            }

            // deleteMany: only the in("_id", ids) shape the repository
            // issues is decoded
            BsonDocument filterDocument = toBsonDocument((Bson) args[0]);
            if (filterDocument == null) return DeleteResult.acknowledged(0);

            BsonValue inClause = filterDocument.get("_id");
            if (inClause == null || !inClause.isDocument()) return DeleteResult.acknowledged(0);

            BsonValue values = inClause.asDocument().get("$in");
            if (values == null || !values.isArray()) return DeleteResult.acknowledged(0);

            long deleted = 0;
            for (BsonValue value : values.asArray().getValues()) {
                if (value.isString() && this.documents.remove(value.asString().getValue()) != null)
                    deleted++;
            }
            return DeleteResult.acknowledged(deleted);
        }

        private MongoBulkWriteException bulkException(
            int index
        ) {
            return bulkException(index, 11000);
        }

        private MongoBulkWriteException bulkException(
            int index,
            int code
        ) {
            return new MongoBulkWriteException(
                BulkWriteResult.unacknowledged(),
                List.of(new BulkWriteError(code,
                    "E" + code + " write error", new BsonDocument(), index)),
                null,
                new ServerAddress("localhost", 27017),
                Set.of());
        }

        private Document documentOf(
            Object model
        ) {
            if (model instanceof InsertOneModel)
                return (Document) ((InsertOneModel<?>) model).getDocument();
            if (model instanceof ReplaceOneModel)
                return (Document) ((ReplaceOneModel<?>) model).getReplacement();
            return null;
        }

        private String filterId(
            Bson filter
        ) {
            BsonDocument filterDocument = toBsonDocument(filter);
            if (filterDocument == null) return null;

            BsonValue idValue = filterDocument.get("_id");
            if (idValue == null) return null;
            if (idValue.isString()) return idValue.asString().getValue();
            return idValue.toString();
        }

        private BsonDocument toBsonDocument(
            Bson bson
        ) {
            try {
                return bson.toBsonDocument(Document.class, MongoClientSettings.getDefaultCodecRegistry());
            }
            catch (Exception e) {
                return null;
            }
        }

        // GETTERS & SETTERS
        public Document get(
            String id
        ) {
            Document document = this.documents.get(id);
            return document == null ? null : new Document(document);
        }

        public int size(
        ) {
            return this.documents.size();
        }

        public int bulkCallCount(
        ) {
            return this.bulkCallCounter.get();
        }

        public int deleteManyCallCount(
        ) {
            return this.deleteManyCallCounter.get();
        }

        public List<Integer> bulkOpCounts(
        ) {
            List<Integer> counts = new ArrayList<>();
            for (RecordedBulkCall call : this.bulkCalls) counts.add(call.opCount);
            return counts;
        }

        public List<Boolean> bulkOrderedFlags(
        ) {
            List<Boolean> flags = new ArrayList<>();
            for (RecordedBulkCall call : this.bulkCalls) {
                flags.add(call.options != null && call.options.isOrdered());
            }
            return flags;
        }
    }

    // OTHER — one recorded bulkWrite invocation
    private static final class RecordedBulkCall {

        private final int opCount;
        private final BulkWriteOptions options;

        private RecordedBulkCall(
            int opCount,
            BulkWriteOptions options
        ) {
            this.opCount = opCount;
            this.options = options;
        }
    }

    // OTHER — shared helpers
    private static Object defaultValue(
        Class<?> type
    ) {
        if (!type.isPrimitive())
            return null;

        if (type == boolean.class) return Boolean.FALSE;
        if (type == char.class) return Character.valueOf('\0');
        if (type == byte.class) return Byte.valueOf((byte) 0);
        if (type == short.class) return Short.valueOf((short) 0);
        if (type == int.class) return Integer.valueOf(0);
        if (type == long.class) return Long.valueOf(0L);
        if (type == float.class) return Float.valueOf(0f);
        if (type == double.class) return Double.valueOf(0d);

        return null;
    }
}
