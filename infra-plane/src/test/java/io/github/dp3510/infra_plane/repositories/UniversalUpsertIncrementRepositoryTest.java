package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
// mvn
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.ReturnDocument;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-04 repository half of POST /universal/upsert-by-id and
// POST /universal/increment-field: upsert create-then-replace semantics
// on a single replaceOne(upsert=true) call, the atomic $inc contract —
// N parallel increments must land the exact sum through ONE
// findOneAndUpdate call each (no read-modify-write pre-pass) — plus
// request validation, the recorded upsert/AFTER options, dotted field
// paths, and the degraded MONGO_DB_USE=false path — no live MongoDB
public class UniversalUpsertIncrementRepositoryTest {

    private static final String DATA_BASE = "counter-db";
    private static final String COLLECTION = "id_counters";
    private static final String ID = "counter-run-01";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private Universal_RepositoryImpl repository;

    // SETUP
    @BeforeEach
    public void setUp(
    ) {
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    // TESTS — upsert-by-id create-then-replace: the first call inserts
    // the document, the second replaces it WHOLE (no field merge), and
    // every call is exactly one replaceOne carrying upsert=true
    @Test
    public void upsertByIdCreatesThenReplacesTheWholeDocument(
    ) {
        Document first = new Document("_id", ID).append("value", 1).append("tag", "first");
        ProcessingResult<String> create = this.repository.upsertById(DATA_BASE, COLLECTION, first);

        assertTrue(create.getSuccess(), "First upsert must succeed: " + create.getMessage());
        assertEquals(ID, create.getData());
        assertEquals(1, this.state.countCalls("replaceOne"));

        Document stored = this.state.get(ID);
        assertNotNull(stored);
        assertEquals(1, stored.get("value"));
        assertEquals("first", stored.get("tag"));

        // the replace carries different fields — upsert must REPLACE the
        // whole document, not merge: "tag" disappears, "other" appears
        Document second = new Document("_id", ID).append("value", 2).append("other", "second");
        ProcessingResult<String> replace = this.repository.upsertById(DATA_BASE, COLLECTION, second);

        assertTrue(replace.getSuccess(), "Second upsert must succeed: " + replace.getMessage());
        assertEquals(2, this.state.countCalls("replaceOne"),
            "Each upsert is exactly one replaceOne call.");

        Document replaced = this.state.get(ID);
        assertNotNull(replaced);
        assertEquals(2, replaced.get("value"));
        assertEquals("second", replaced.get("other"));
        assertNull(replaced.get("tag"), "A whole-document replace must drop fields absent from the new body.");

        // the recorded options must pin upsert=true — the atomic create
        // semantic this endpoint exists for
        List<WriteTestFakes.RecordedWriteCall> calls = this.state.getCalls();
        for (WriteTestFakes.RecordedWriteCall call : calls) {
            if (!"replaceOne".equals(call.getMethod())) continue;
            Object[] args = call.getArguments();
            assertTrue(args.length >= 3 && args[2] instanceof ReplaceOptions,
                "replaceOne must carry ReplaceOptions.");
            assertTrue(((ReplaceOptions) args[2]).isUpsert(),
                "replaceOne must run with upsert=true.");
        }
    }

    // TESTS — upsert validation mirrors place/replaceById: empty body
    // and missing _id fail BEFORE any write reaches the collection
    @Test
    public void upsertByIdRejectsEmptyBodyAndMissingId(
    ) {
        assertEquals(LogStatus.ERROR, this.repository.upsertById(
            DATA_BASE, COLLECTION, null).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.upsertById(
            DATA_BASE, COLLECTION, new Document()).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.upsertById(
            DATA_BASE, COLLECTION, new Document("value", 1)).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.upsertById(
            DATA_BASE, COLLECTION, new Document("_id", "")).getLogStatus());

        assertEquals(0, this.state.countCalls("replaceOne"),
            "Rejected upserts must never reach the collection.");
    }

    // TESTS — increment-field cold start: an absent document is created
    // atomically as {_id, field: delta} and the returned value is delta
    @Test
    public void incrementFieldCreatesMissingDocumentAndReturnsDelta(
    ) {
        ProcessingResult<Long> result = this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 5L);

        assertTrue(result.getSuccess(), "Cold increment must succeed: " + result.getMessage());
        assertEquals(Long.valueOf(5L), result.getData());

        Document stored = this.state.get(ID);
        assertNotNull(stored, "The upserted counter document must exist.");
        assertEquals(ID, stored.getString("_id"));
        assertEquals(5L, ((Number) stored.get("counter")).longValue());

        // the recorded call must pin upsert=true + ReturnDocument.AFTER —
        // the atomic single-round-trip contract
        List<WriteTestFakes.RecordedWriteCall> calls = this.state.getCalls();
        assertEquals(1, calls.size());
        WriteTestFakes.RecordedWriteCall call = calls.get(0);
        assertEquals("findOneAndUpdate", call.getMethod());
        Object[] args = call.getArguments();
        assertTrue(args.length >= 3 && args[2] instanceof FindOneAndUpdateOptions,
            "findOneAndUpdate must carry FindOneAndUpdateOptions.");
        FindOneAndUpdateOptions options = (FindOneAndUpdateOptions) args[2];
        assertTrue(options.isUpsert(), "increment-field must upsert the cold counter.");
        assertEquals(ReturnDocument.AFTER, options.getReturnDocument(),
            "increment-field must return the post-update document.");
    }

    // TESTS — accumulation: sequential increments return the running
    // value and the stored document reflects the exact sum
    @Test
    public void incrementFieldAccumulatesAcrossCalls(
    ) {
        assertEquals(Long.valueOf(10L), this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 10L).getData());
        assertEquals(Long.valueOf(25L), this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 15L).getData());
        assertEquals(Long.valueOf(24L), this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", -1L).getData(),
            "Negative deltas must decrement.");

        assertEquals(24L, ((Number) this.state.get(ID).get("counter")).longValue());
        assertEquals(3, this.state.countCalls("findOneAndUpdate"),
            "Every increment is exactly one findOneAndUpdate — never a find+write pair.");
    }

    // TESTS — the pinned atomicity proof: THREADS parallel increments of
    // the same counter must land the exact sum. Each call issues ONE
    // findOneAndUpdate ($inc applied server-side under the document
    // lock); a read-modify-write implementation would lose updates and
    // fail this test
    @Test
    public void incrementFieldIsAtomicUnderConcurrentCalls(
    ) throws Exception {
        final int threads = 8;
        final int incrementsPerThread = 250;
        final long delta = 3L;
        final long expected = (long) threads * incrementsPerThread * delta;

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ProcessingResult<Long>>> futures = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();

                ProcessingResult<Long> last = null;
                for (int i = 0; i < incrementsPerThread; i++)
                    last = this.repository.incrementField(DATA_BASE, COLLECTION, ID, "counter", delta);
                return last;
            }));
        }

        assertTrue(ready.await(10, TimeUnit.SECONDS), "All workers must start.");
        start.countDown();

        for (Future<ProcessingResult<Long>> future : futures) {
            ProcessingResult<Long> result = future.get(60, TimeUnit.SECONDS);
            assertTrue(result.getSuccess(), "Every concurrent increment must succeed: " + result.getMessage());
        }

        executor.shutdown();
        assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

        Document stored = this.state.get(ID);
        assertNotNull(stored);
        assertEquals(expected, ((Number) stored.get("counter")).longValue(),
            "N parallel $inc calls must land the exact sum — a lost update means the endpoint is not atomic.");
        assertEquals((long) threads * incrementsPerThread, this.state.countCalls("findOneAndUpdate"),
            "Every increment must be exactly one findOneAndUpdate call.");
    }

    // TESTS — distinct ids increment independently: the atomicity is
    // per-document, and a second counter never observes the first's
    // updates
    @Test
    public void incrementFieldOnDistinctIdsIsIndependent(
    ) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<ProcessingResult<Long>> first = executor.submit(() -> {
            start.await();
            return this.repository.incrementField(DATA_BASE, COLLECTION, "counter-a", "hits", 4L);
        });
        Future<ProcessingResult<Long>> second = executor.submit(() -> {
            start.await();
            return this.repository.incrementField(DATA_BASE, COLLECTION, "counter-b", "hits", 7L);
        });

        start.countDown();
        assertEquals(Long.valueOf(4L), first.get(30, TimeUnit.SECONDS).getData());
        assertEquals(Long.valueOf(7L), second.get(30, TimeUnit.SECONDS).getData());

        executor.shutdown();
        assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(4L, ((Number) this.state.get("counter-a").get("hits")).longValue());
        assertEquals(7L, ((Number) this.state.get("counter-b").get("hits")).longValue());
    }

    // TESTS — dotted field paths: $inc creates intermediate
    // sub-documents like MongoDB and the returned value resolves the
    // nested leaf
    @Test
    public void incrementFieldSupportsDottedFieldPaths(
    ) {
        ProcessingResult<Long> first = this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "stats.hits", 2L);
        assertTrue(first.getSuccess(), first.getMessage());
        assertEquals(Long.valueOf(2L), first.getData());

        ProcessingResult<Long> second = this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "stats.hits", 3L);
        assertEquals(Long.valueOf(5L), second.getData());

        Document stats = (Document) this.state.get(ID).get("stats");
        assertNotNull(stats);
        assertEquals(5L, ((Number) stats.get("hits")).longValue());
    }

    // TESTS — request validation: every malformed input fails as ERROR
    // before any write reaches the collection
    @Test
    public void incrementFieldRejectsInvalidInputs(
    ) {
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, null, "counter", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, "", "counter", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, null, 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", null).getLogStatus());

        // "_id" can never be incremented; malformed paths fail fast
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "_id", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "a..b", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, ".a", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "a.", 1L).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "$inc", 1L).getLogStatus());

        // fractional deltas are rejected — the response contract is a
        // Long new value and a fractional $inc would make it lossy
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 1.5).getLogStatus());
        assertEquals(LogStatus.ERROR, this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 2.0f).getLogStatus());

        assertEquals(0, this.state.countCalls("findOneAndUpdate"),
            "Rejected increments must never reach the collection.");
    }

    // TESTS — degraded mode: a real null-client factory
    // (MONGO_DB_USE=false) surfaces the clean "Mongo client is not
    // available." error on both endpoints instead of an NPE
    @Test
    public void degradedModeReturnsCleanError(
    ) {
        Universal_RepositoryImpl degraded = new Universal_RepositoryImpl(
            new MongoDBSetter.MongoCollectionFactory(null));

        ProcessingResult<String> upsert = degraded.upsertById(
            DATA_BASE, COLLECTION, new Document("_id", ID));
        assertFalse(upsert.getSuccess());
        assertEquals(LogStatus.ERROR, upsert.getLogStatus());
        assertTrue(upsert.getMessage() != null && upsert.getMessage().contains("Mongo client is not available."),
            "Degraded upsert must surface the standard client-unavailable error, got: " + upsert.getMessage());

        ProcessingResult<Long> increment = degraded.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 1L);
        assertFalse(increment.getSuccess());
        assertEquals(LogStatus.ERROR, increment.getLogStatus());
        assertTrue(increment.getMessage() != null && increment.getMessage().contains("Mongo client is not available."),
            "Degraded increment must surface the standard client-unavailable error, got: " + increment.getMessage());
    }

    // TESTS — factory failures propagate through the standard
    // ProcessingResult.error(log) collapse every universal method uses
    @Test
    public void factoryFailurePropagates(
    ) {
        this.factory.setScriptedResult(
            ProcessingResult.error(LogStatus.WARNING, "Collection does not exist."));

        assertFalse(this.repository.upsertById(
            DATA_BASE, COLLECTION, new Document("_id", ID)).getSuccess());
        assertFalse(this.repository.incrementField(
            DATA_BASE, COLLECTION, ID, "counter", 1L).getSuccess());
        assertEquals(0, this.state.countCalls("findOneAndUpdate"));
        assertEquals(0, this.state.countCalls("replaceOne"));
    }
}
