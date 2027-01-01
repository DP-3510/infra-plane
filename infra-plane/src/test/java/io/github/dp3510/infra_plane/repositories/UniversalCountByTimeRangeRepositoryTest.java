package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
// mvn
import com.mongodb.MongoClientSettings;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-22 (A1) count-by-time-range repository half:
// Universal_RepositoryImpl.countByTimeRange must apply the SAME
// validated range inputs and the SAME gte(from)/lt(to) filter as
// scanByTimeRange — the request rejections are identical — while issuing
// ONE countDocuments and NO find/sort/limit/projection. limit/cursor are
// paging-only fields and must not narrow the count. The ensured compound
// index is shared with the scan path (same once-per-key cache), failures
// propagate as ProcessingResult and never throw. Runs entirely on the
// ip-06 RepositoryTestFakes — no live MongoDB
public class UniversalCountByTimeRangeRepositoryTest {

    private static final String DATA_BASE = "series-db";
    private static final String COLLECTION = "trades";
    private static final String TIME_FIELD = "timestampUs";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        // st-16: the index-creation policy is read per call from
        // ModuleManager.getEnvironment(); "auto" preserves the
        // pre-st-16 behavior the index-ensure tests below pin
        ModuleManager.setEnvironment(EnvironmentModule.of(
            Collections.singletonMap("INFRA_PLANE_SCAN_INDEX_POLICY", "auto")));
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — request validation: identical rejections to the scan core
    // (resolveTimeRangeBounds is shared), all clean ERROR results
    @Test
    public void nullRequestReturnsErrorResult(
    ) {
        assertCountError(repository.countByTimeRange(DATA_BASE, COLLECTION, null), "request");
    }

    @Test
    public void invalidTimeFieldReturnsErrorResult(
    ) {
        String[] invalidFields = {null, "", "_id", "a..b", ".leading", "trailing.", "has space", "has$operator"};

        for (int i = 0; i < invalidFields.length; i++) {
            ProcessingResult<Long> result = repository.countByTimeRange(
                DATA_BASE, COLLECTION, request(invalidFields[i], 0L, 100L, null, null));

            assertFalse(result.getSuccess(), "timeField [" + invalidFields[i] + "] must be rejected.");
            assertEquals(LogStatus.ERROR, result.getLogStatus());
        }
    }

    @Test
    public void missingOrInvertedRangeBoundsReturnErrorResult(
    ) {
        assertCountError(repository.countByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, null, 100L, null, null)), "fromInclusive");
        assertCountError(repository.countByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, null, null, null)), "toExclusive");
        assertCountError(repository.countByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 200L, 100L, null, null)), "fromInclusive");
    }

    // TESTS — happy path: one countDocuments over the range filter, the
    // count returned verbatim, and NO find/sort/limit/projection traffic
    @Test
    public void countMatchesTheFixtureCardinality(
    ) {
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L),
            document("id-c", 300L)
        ));

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess(), "Count must succeed: " + result.getMessage());
        // the fake reports the scripted page size when no count is
        // scripted — the count equals the scan cardinality of the
        // fixture, the st-22 acceptance invariant
        assertEquals(3L, result.getData());
        assertEquals(LogStatus.INFO, result.getLogStatus());

        List<RepositoryTestFakes.RecordedFindCall> calls = this.factory.getFindCalls();
        assertEquals(1, calls.size(), "The count must issue exactly one recorded call: " + calls);
        assertEquals("countDocuments", calls.get(0).getMethod());
        assertEquals(COLLECTION, calls.get(0).getCollectionName());

        // filter = and(gte(timeField, from), lt(timeField, to)) — the
        // SAME range predicate the scan applies
        Document filter = bsonToDocument(calls.get(0).getArgument());
        List<?> andClauses = (List<?>) filter.get("$and");
        assertEquals(2, andClauses.size());
        assertRangeBound((Document) andClauses.get(0), "$gte", 0L);
        assertRangeBound((Document) andClauses.get(1), "$lt", 9000L);
    }

    @Test
    public void scriptedCountIsReturnedVerbatim(
    ) {
        this.factory.setCountDocumentsResult(41L);

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(41L, result.getData());
    }

    @Test
    public void emptyRangeCountsZeroWithoutError(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 100L, 100L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(0L, result.getData());
    }

    // TESTS — paging fields do not narrow the count: limit and cursor are
    // ignored by contract, so the filter carries NO resume predicate and
    // no page bound reaches the driver call
    @Test
    public void limitAndCursorDoNotNarrowTheCount(
    ) throws Exception {
        ProcessingResult<String> cursorResult = UniversalScanCursor.encode(5000L, "mid-id");
        assertTrue(cursorResult.getSuccess());

        this.factory.setCountDocumentsResult(7L);

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, 1, cursorResult.getData()));

        assertTrue(result.getSuccess());
        assertEquals(7L, result.getData());

        String filterJson = this.factory.getFindCalls().get(0).getArgumentJson();
        assertFalse(filterJson.contains("$or"),
            "A cursor must not add the scan resume predicate to the count filter: " + filterJson);
        assertFalse(filterJson.contains("5000"),
            "The cursor time must not leak into the count filter: " + filterJson);
    }

    // TESTS — the ensured compound index is SHARED with the scan path:
    // a scan followed by a count on the same (db, collection, timeField)
    // records exactly one createIndex
    @Test
    public void countSharesTheScanIndexEnsureCache(
    ) {
        this.factory.setFindResults(documents(document("id-a", 100L)));

        assertTrue(repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null)).getSuccess());
        assertTrue(repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null)).getSuccess());

        assertEquals(1, this.factory.getIndexSpecs().size(),
            "The count must reuse the scan's ensured index — one createIndex for both calls.");
    }

    @Test
    public void indexEnsureFailurePropagatesThroughTheCount(
    ) {
        this.factory.setIndexCreationFailure(new RuntimeException("index build failed"));

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertFalse(result.getSuccess());
        assertTrue(result.getMessage() != null && result.getMessage().contains("time-range scan index"),
            "The index-ensure failure must reach the caller: " + result.getMessage());
    }

    // TESTS — failure propagation and exception discipline
    @Test
    public void factoryErrorResultPropagatesThroughTheCount(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [trades] does not exist."));

        ProcessingResult<Long> result = repository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertFalse(result.getSuccess());
        assertTrue(result.getMessage().contains("trades"),
            "The factory failure log must reach the caller: " + result.getMessage());
    }

    @Test
    public void throwingFactoryBecomesAnExceptionResultNeverAThrownException(
    ) {
        MongoDBSetter.MongoCollectionFactory throwingFactory =
            new RepositoryTestFakes.RecordingCollectionFactory() {
                @Override
                public ProcessingResult<com.mongodb.client.MongoCollection<Document>> getCollection(
                    String dataBaseName,
                    String collectionName
                ) {
                    throw new RuntimeException("mongo exploded");
                }
            };

        Universal_RepositoryImpl throwingRepository = new Universal_RepositoryImpl(throwingFactory);

        ProcessingResult<Long> result = throwingRepository.countByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.EXCEPTION, result.getLogStatus());
    }

    // TOOLS
    private static TimeRangeScanRequest request(
        String timeField,
        Long fromInclusive,
        Long toExclusive,
        Integer limit,
        String cursor
    ) {
        return new TimeRangeScanRequest(timeField, fromInclusive, toExclusive, limit, cursor);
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

    private static Document bsonToDocument(
        Object argument
    ) {
        // the driver renders every Bson to a BsonDocument; the relaxed
        // JSON round-trip restores plain Java values (Long bounds)
        BsonDocument bsonDocument = ((Bson) argument).toBsonDocument(
            BsonDocument.class, MongoClientSettings.getDefaultCodecRegistry());
        return Document.parse(bsonDocument.toJson());
    }

    private static void assertRangeBound(
        Document clause,
        String operator,
        long expectedValue
    ) {
        Document fieldOperations = (Document) clause.get(TIME_FIELD);
        assertNotNull(fieldOperations, "Expected a [" + TIME_FIELD + "] clause: " + clause);
        assertEquals(expectedValue, ((Number) fieldOperations.get(operator)).longValue(),
            "Expected [" + operator + "] bound " + expectedValue + " in " + clause);
    }

    private static void assertCountError(
        ProcessingResult<?> result,
        String expectedMessagePart
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertTrue(result.getMessage() != null && result.getMessage().contains(expectedMessagePart),
            "Expected an ERROR mentioning [" + expectedMessagePart + "], got: " + result.getMessage());
    }
}
