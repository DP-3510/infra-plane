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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import com.mongodb.DuplicateKeyException;
import com.mongodb.MongoBulkWriteException;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteConcernResult;
import com.mongodb.bulk.BulkWriteError;
import com.mongodb.bulk.BulkWriteResult;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.result.InsertOneResult;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonNull;
import org.bson.BsonString;
import org.bson.Document;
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

// covers the st-33 single-place-atomic-write contract of the universal
// repository: place() no longer runs a find().first() existence
// pre-check — the single insertOne IS the atomic guard and a lost
// race/repeat surfaces as DuplicateKeyException mapped to WARNING
// "already exists"; placeMany() keeps its ordered bulkWrite path and an
// all-duplicate-key bulk failure is likewise WARNING (with the honest
// committed-prefix count) while mixed/non-dup failures stay EXCEPTION.
// The in-memory fake enforces the unique _id index itself (putIfAbsent
// semantics, DuplicateKeyException on the loser) so the concurrent
// place race is proven without a live MongoDB
public class UniversalPlaceAtomicRepositoryTest {

    private static final String DATA_BASE = "place-db";
    private static final String COLLECTION = "place-collection";
    private static final int BATCH_SIZE = 2;

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private PlaceFakeState state;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, BATCH_SIZE));

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = new PlaceFakeState();
        this.factory.setScriptedResult(ProcessingResult.successWithoutOutput(
            LogStatus.INFO, "Fake place collection was retrieved.", this.state.collectionProxy()));
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — happy path: one insertOne, ZERO find() calls (the
    // pre-check is gone), the document lands
    @Test
    public void placeHappyPathIssuesSingleInsertWithoutFind(
    ) {
        ProcessingResult<String> result = this.repository.place(
            DATA_BASE, COLLECTION, new Document("_id", "p1").append("v", 1));

        assertTrue(result.getSuccess(), "place must succeed: " + result.getMessage());
        assertEquals(1, this.state.insertCalls.get(), "Exactly one insertOne must run.");
        assertEquals(0, this.state.findCalls.get(),
            "place must not run a find().first() existence pre-check.");
        assertNotNull(this.state.get("p1"));
        assertEquals(1, this.state.get("p1").getInteger("v"));
    }

    // TESTS — duplicate _id: the second place loses the insert race and
    // surfaces WARNING "already exists" — not EXCEPTION — and the stored
    // document is untouched
    @Test
    public void placeDuplicateKeyReturnsWarning(
    ) {
        assertTrue(this.repository.place(
            DATA_BASE, COLLECTION, new Document("_id", "dup").append("v", 1)).getSuccess());

        ProcessingResult<String> duplicate = this.repository.place(
            DATA_BASE, COLLECTION, new Document("_id", "dup").append("v", 2));

        assertFalse(duplicate.getSuccess());
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus(),
            "A duplicate _id must be a WARNING, got: " + duplicate.getLogStatus());
        assertTrue(duplicate.getMessage().contains("already exists"),
            "The warning must name the conflict, got: " + duplicate.getMessage());
        assertEquals(0, this.state.findCalls.get(),
            "The duplicate path must not consult find() either.");
        assertEquals(1, this.state.get("dup").getInteger("v"),
            "The losing write must not overwrite the stored document.");
    }

    // TESTS — repository failure: a non-duplicate insertOne failure is
    // an honest EXCEPTION with the driver error attached
    @Test
    public void placeRepositoryFailureReturnsException(
    ) {
        this.state.nextInsertFailure = new MongoException("Injected insertOne failure.");

        ProcessingResult<String> result = this.repository.place(
            DATA_BASE, COLLECTION, new Document("_id", "boom"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertNotNull(result.getStackTrace());
        assertNull(this.state.get("boom"));
    }

    // TESTS — concurrent-place simulation: N threads race place() on
    // the same _id; the unique index admits exactly one winner and
    // every loser gets WARNING — never EXCEPTION, never a silent
    // overwrite
    @Test
    public void placeConcurrentRaceHasSingleWinner(
    ) throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<ProcessingResult<String>>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await(5, TimeUnit.SECONDS);
                }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return this.repository.place(
                    DATA_BASE, COLLECTION, new Document("_id", "race").append("v", 1));
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS), "All workers must start.");
        go.countDown();

        int successes = 0;
        int warnings = 0;
        for (Future<ProcessingResult<String>> future : futures) {
            ProcessingResult<String> result = future.get(10, TimeUnit.SECONDS);
            if (result.getSuccess()) successes++;
            else {
                assertEquals(LogStatus.WARNING, result.getLogStatus(),
                    "Every losing place must be a WARNING, got: " + result.getLogStatus());
                warnings++;
            }
        }
        pool.shutdownNow();

        assertEquals(1, successes, "Exactly one concurrent place may win.");
        assertEquals(threads - 1, warnings);
        assertEquals(1, this.state.size(), "Only one document may exist for the raced id.");
        assertEquals(0, this.state.findCalls.get(),
            "No place call may run a find() pre-check.");
    }

    // TESTS — placeMany all-duplicate-key bulk failure: WARNING naming
    // the conflict AND the honest committed prefix (1 of 3 — chunk 1
    // committed its first op before hitting the dup at index 1)
    @Test
    public void placeManyAllDuplicateKeyFailureIsWarningWithPrefix(
    ) {
        this.state.documents.put("dup", new Document("_id", "dup"));

        List<Document> bodies = bodies("ok1", "dup", "ok2");

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "An all-duplicate-key bulk failure must be a WARNING, got: " + result.getLogStatus());
        assertTrue(result.getMessage().contains("Duplicate key conflict"),
            "The warning must name the conflict, got: " + result.getMessage());
        assertTrue(result.getMessage().contains("processed 1 of 3"),
            "The committed prefix must be reported, got: " + result.getMessage());

        assertNotNull(this.state.get("ok1"), "The pre-failure prefix must be committed.");
        assertNotNull(this.state.get("dup"));
        assertNull(this.state.get("ok2"), "Ops at/after the failing index are unattempted.");
    }

    // TESTS — placeMany mixed/non-dup bulk failure stays EXCEPTION:
    // a scripted bulk error with a non-duplicate code keeps the
    // server-fault classification
    @Test
    public void placeManyNonDuplicateBulkFailureStaysException(
    ) {
        this.state.bulkFailAtCall = 1;
        this.state.bulkFailOpIndex = 0;
        this.state.bulkFailCode = 121; // DocumentValidationFailure — not a dup key

        ProcessingResult<String> result = this.repository.placeMany(
            DATA_BASE, COLLECTION, bodies("m1", "m2"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus(),
            "A non-duplicate bulk failure must stay EXCEPTION, got: " + result.getLogStatus());
        assertTrue(result.getMessage().contains("processed 0 of 2"),
            "The committed prefix must still be reported, got: " + result.getMessage());
        assertEquals(0, this.state.size());
    }

    // TESTS — placeMany generic (non-bulk) failure stays EXCEPTION
    // with the unknown-outcome caveat for the failing chunk
    @Test
    public void placeManyGenericFailureStaysException(
    ) {
        this.state.bulkFailure = new MongoException("Injected bulkWrite failure.");

        ProcessingResult<String> result = this.repository.placeMany(
            DATA_BASE, COLLECTION, bodies("g1", "g2"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
        assertTrue(result.getMessage().contains("outcome is unknown"),
            "The failing chunk outcome must be declared unknown, got: " + result.getMessage());
    }

    // TESTS — placeMany success path unaffected: every doc lands
    // ordered across chunks
    @Test
    public void placeManyHappyPathStillSucceeds(
    ) {
        ProcessingResult<String> result = this.repository.placeMany(
            DATA_BASE, COLLECTION, bodies("h1", "h2", "h3"));

        assertTrue(result.getSuccess(), "placeMany must succeed: " + result.getMessage());
        assertEquals(3, this.state.size());
        assertEquals(2, this.state.bulkCallCount(), "3 docs / batch 2 -> 2 chunks.");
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

    // OTHER — in-memory MongoCollection fake enforcing the unique _id
    // index: insertOne applies putIfAbsent semantics and throws the
    // same DuplicateKeyException the real driver raises for E11000;
    // bulkWrite applies InsertOneModels in order and throws
    // MongoBulkWriteException carrying a BulkWriteError at the failing
    // index (natural dup or scripted failure) after the prefix ops
    // committed — the exact ordered-mode partial-commit shape.
    // find() is counted but yields nothing: the st-33 contract is that
    // place paths never call it
    private final class PlaceFakeState {

        private final Map<String, Document> documents = new ConcurrentHashMap<>();
        private final AtomicInteger findCalls = new AtomicInteger(0);
        private final AtomicInteger insertCalls = new AtomicInteger(0);
        private final AtomicInteger bulkCallCounter = new AtomicInteger(0);
        private final List<Integer> bulkOpCounts = new CopyOnWriteArrayList<>();

        private volatile RuntimeException nextInsertFailure;
        private volatile RuntimeException bulkFailure;
        private volatile int bulkFailAtCall = -1;
        private volatile int bulkFailOpIndex = -1;
        private volatile int bulkFailCode = 11000;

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

                        if ("insertOne".equals(name)) {
                            return applyInsertOne(args);
                        }

                        if ("bulkWrite".equals(name)) {
                            return applyBulkWrite(args);
                        }

                        if ("find".equals(name)) {
                            findCalls.incrementAndGet();
                            return proxyFindIterable();
                        }

                        // self-returning fluent methods keep the proxy
                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (MongoCollection<Document>) Proxy.newProxyInstance(
                    UniversalPlaceAtomicRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {MongoCollection.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake place collection.", e);
            }
        }

        private InsertOneResult applyInsertOne(
            Object[] args
        ) {
            insertCalls.incrementAndGet();

            RuntimeException failure = nextInsertFailure;
            if (failure != null) {
                nextInsertFailure = null;
                throw failure;
            }

            if (args != null && args.length > 0 && args[0] instanceof Document) {
                Document document = (Document) args[0];
                String id = document.getString("_id");
                if (id != null && documents.putIfAbsent(id, new Document(document)) != null)
                    throw duplicateKeyException(id);

                return InsertOneResult.acknowledged(id != null ? new BsonString(id) : BsonNull.VALUE);
            }
            return InsertOneResult.acknowledged(BsonNull.VALUE);
        }

        private BulkWriteResult applyBulkWrite(
            Object[] args
        ) {
            int callNumber = bulkCallCounter.incrementAndGet();
            List<?> models = args != null && args.length > 0 && args[0] instanceof List
                ? (List<?>) args[0]
                : List.of();
            BulkWriteOptions options = args != null && args.length > 1 && args[1] instanceof BulkWriteOptions
                ? (BulkWriteOptions) args[1]
                : null;

            bulkOpCounts.add(models.size());
            assertTrue(options == null || options.isOrdered(),
                "placeMany chunks must run ordered=true.");

            RuntimeException injected = bulkFailure;
            if (callNumber == bulkFailAtCall && injected == null) {
                // scripted MongoBulkWriteException at the given op index
                int failIndex = Math.min(bulkFailOpIndex, models.size() - 1);
                for (int i = 0; i < failIndex; i++) applyModel(models.get(i));
                throw bulkException(failIndex, bulkFailCode);
            }
            if (injected != null) {
                bulkFailure = null;
                throw injected;
            }

            for (int i = 0; i < models.size(); i++) {
                Object model = models.get(i);
                // natural duplicate-_id detection mirrors the server's
                // unique index: an InsertOneModel on an existing id is
                // the E11000 failure ordered bulk stops at
                if (model instanceof InsertOneModel) {
                    Document document = (Document) ((InsertOneModel<?>) model).getDocument();
                    String id = document.getString("_id");
                    if (id != null && documents.containsKey(id))
                        throw bulkException(i, 11000);
                }
                applyModel(model);
            }

            return BulkWriteResult.unacknowledged();
        }

        private void applyModel(
            Object model
        ) {
            if (model instanceof InsertOneModel) {
                Document document = (Document) ((InsertOneModel<?>) model).getDocument();
                String id = document.getString("_id");
                if (id != null)
                    documents.putIfAbsent(id, new Document(document));
            }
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

        private static DuplicateKeyException duplicateKeyException(
            String id
        ) {
            BsonDocument response = new BsonDocument()
                .append("errmsg", new BsonString("E11000 duplicate key error collection: fake." + id))
                .append("code", new BsonInt32(11000))
                .append("codeName", new BsonString("DuplicateKey"));

            return new DuplicateKeyException(response,
                new ServerAddress("localhost", 27017),
                WriteConcernResult.acknowledged(1, false, null));
        }

        @SuppressWarnings("unchecked")
        private FindIterable<Document> proxyFindIterable(
        ) {
            try {
                InvocationHandler iterableHandler = new InvocationHandler() {
                    @Override
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] args
                    ) {
                        String name = method.getName();

                        // the st-33 contract: place paths never call
                        // find(); if a regression reintroduces the
                        // pre-check this yields null so the insert path
                        // still runs and the findCalls counter exposes it
                        if ("first".equals(name))
                            return null;

                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (FindIterable<Document>) Proxy.newProxyInstance(
                    UniversalPlaceAtomicRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {FindIterable.class},
                    iterableHandler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake find iterable.", e);
            }
        }

        private Document get(
            String id
        ) {
            Document document = documents.get(id);
            return document == null ? null : new Document(document);
        }

        private int size(
        ) {
            return documents.size();
        }

        private int bulkCallCount(
        ) {
            return bulkCallCounter.get();
        }
    }

    // OTHER — shared helpers
    private static Object defaultValue(
        Class<?> type
    ) {
        if (!type.isPrimitive())
            return null;

        if (type == boolean.class)
            return false;
        if (type == char.class)
            return '\0';
        if (byte.class == type)
            return (byte) 0;
        if (short.class == type)
            return (short) 0;
        if (int.class == type)
            return 0;
        if (long.class == type)
            return 0L;
        if (float.class == type)
            return 0f;
        if (double.class == type)
            return 0d;

        return null;
    }
}
