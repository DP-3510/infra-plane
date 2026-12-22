package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;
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
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers every branch of the universal time-range scan core
// (Universal_RepositoryImpl.scanByTimeRange + ensureScanIndex, the ip-03
// output): range filter bounds, the strictly-after cursor resume
// predicate, the pageSize + 1 hasMore probe and nextCursor encoding of the
// LAST RETURNED document, the ids/docs projection split, the once-per-
// (db,collection,timeField) index ensure with the pinned benign-duplicate
// concurrency semantic and failure-never-cached retry, every validation
// rejection, the empty page, and exception-to-ProcessingResult discipline.
// Runs entirely on the ip-06 RepositoryTestFakes — no live MongoDB; the
// scripted findResults stand in for the page Mongo would return after the
// recorded filter/sort/limit/projection
public class UniversalScanRepositoryTest {

    private static final String DATA_BASE = "series-db";
    private static final String COLLECTION = "trades";
    private static final String TIME_FIELD = "timestampUs";
    private static final int SCAN_THREADS = 8;

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.repository = new Universal_RepositoryImpl(this.factory);
        // st-16: the index-creation policy is read per call from
        // ModuleManager.getEnvironment(); "auto" preserves the
        // pre-st-16 behavior every index-ensure test below pins, and
        // each policy test overrides the env for its own scenario
        setScanIndexEnv("auto", null);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — request validation rejections (all clean ERROR results,
    // never exceptions)
    @Test
    public void nullRequestReturnsErrorResult(
    ) {
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION, null), "request");
        assertScanError(repository.fetchDocsByTimeRange(DATA_BASE, COLLECTION, null), "request");
    }

    @Test
    public void nullOrEmptyTimeFieldReturnsErrorResult(
    ) {
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(null, 0L, 100L, null, null)), "timeField");
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("", 0L, 100L, null, null)), "timeField");
    }

    @Test
    public void invalidTimeFieldPathsReturnErrorResult(
    ) {
        // every rejection class of api-and-security.md §2/§9: the reserved
        // _id path, embedded/edge dots the regex permits, and characters
        // outside the field-path alphabet
        String[] invalidFields = {"_id", "a..b", ".leading", "trailing.", "has space", "has$operator", "has-dash"};

        for (int i = 0; i < invalidFields.length; i++) {
            ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
                DATA_BASE, COLLECTION, request(invalidFields[i], 0L, 100L, null, null));

            assertFalse(result.getSuccess(), "timeField [" + invalidFields[i] + "] must be rejected.");
            assertEquals(LogStatus.ERROR, result.getLogStatus());
        }
    }

    @Test
    public void missingRangeBoundsReturnErrorResult(
    ) {
        // boxed Longs: an absent bound is null -> ERROR, never a silent
        // epoch-0 default
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, null, 100L, null, null)), "fromInclusive");
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, null, null, null)), "toExclusive");
    }

    @Test
    public void explicitZeroBoundsAreAccepted(
    ) {
        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.INFO, result.getLogStatus());
    }

    @Test
    public void fromGreaterThanToReturnsErrorResult(
    ) {
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 200L, 100L, null, null)), "fromInclusive");
    }

    @Test
    public void equalBoundsYieldAnEmptyPageNotAnError(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 100L, 100L, null, null));

        assertTrue(result.getSuccess());
        assertTrue(result.getData().getIds().isEmpty());
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
    }

    @Test
    public void limitBelowOneReturnsErrorResult(
    ) {
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, 0, null)), "limit");
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, -5, null)), "limit");
    }

    @Test
    public void limitAboveTheCeilingIsClampedTo10000(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, 20000, null));

        assertTrue(result.getSuccess());
        // the driver limit is the clamped page size + 1 probe document
        assertEquals(Integer.valueOf(10001), findCallArgument(this.factory, "limit"));
    }

    @Test
    public void absentLimitUsesTheConfiguredScanPageSize(
    ) {
        registerPerformanceModule(1000L, 64, 500, 3);
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertTrue(result.getSuccess());
        // knob 3 -> driver limit 4 (pageSize + 1)
        assertEquals(Integer.valueOf(4), findCallArgument(this.factory, "limit"));
    }

    @Test
    public void unusableConfiguredPageSizeReturnsErrorResult(
    ) {
        // the defensive pageSize < 1 branch: reachable only through a
        // hand-built module whose knob bypasses the builder's >= 1 check
        registerPerformanceModule(1000L, 64, 500, 0);
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    @Test
    public void malformedCursorReturnsErrorResult(
    ) {
        // not Base64-url at all, then valid Base64-url with no ':' shape
        String noColonCursor = java.util.Base64.getUrlEncoder().encodeToString("nocolon".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, "!!!not-base64!!!")), "cursor");
        assertScanError(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, noColonCursor)), "cursor");
    }

    @Test
    public void emptyCursorBehavesAsTheFirstPage(
    ) {
        this.factory.setFindResults(documents(document("id-1", 100L)));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, ""));

        assertTrue(result.getSuccess());
        assertEquals(Arrays.asList("id-1"), result.getData().getIds());
        // the resume predicate must NOT be part of the filter
        assertFalse(findCallJson(this.factory, "find").contains("$or"),
            "An empty cursor must behave like an absent cursor.");
    }

    // TESTS — query shape: range bounds, total-order sort, pageSize + 1
    // limit probe and the ids-only projection
    @Test
    public void scanQueryShapeMatchesTheContract(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> idsResult = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 100L, 500L, 7, null));
        assertTrue(idsResult.getSuccess());

        // filter = and(gte(timeField, from), lt(timeField, to))
        Document filter = bsonToDocument(findCallArgument(this.factory, "find"));
        List<?> andClauses = (List<?>) filter.get("$and");
        assertEquals(2, andClauses.size());
        assertRangeBound((Document) andClauses.get(0), "$gte", 100L);
        assertRangeBound((Document) andClauses.get(1), "$lt", 500L);

        // sort = compound (timeField ASC, _id ASC)
        Document sort = bsonToDocument(findCallArgument(this.factory, "sort"));
        assertEquals(1, ((Number) sort.get(TIME_FIELD)).intValue());
        assertEquals(1, ((Number) sort.get("_id")).intValue());

        // limit = requested page size + 1 probe
        assertEquals(Integer.valueOf(8), findCallArgument(this.factory, "limit"));

        // ids variant projects _id (implicit) + timeField so the cursor
        // can encode the last returned document's time
        Document projection = bsonToDocument(findCallArgument(this.factory, "projection"));
        assertEquals(1, ((Number) projection.get(TIME_FIELD)).intValue());

        // docs variant shares the core but runs WITHOUT a projection
        this.factory.clearRecordings();

        ProcessingResult<TimeRangeDocumentsPage> docsResult = repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 100L, 500L, 7, null));
        assertTrue(docsResult.getSuccess());
        assertNull(findCallArgument(this.factory, "projection"),
            "The docs variant must not project away document fields.");
    }

    @Test
    public void cursorResumePredicateIsAddedToTheFilter(
    ) {
        ProcessingResult<String> cursorResult = UniversalScanCursor.encode(5000L, "mid-id");
        assertTrue(cursorResult.getSuccess());

        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, cursorResult.getData()));
        assertTrue(result.getSuccess());

        // filter = and(rangeFilter, or(gt(timeField, t),
        //   and(eq(timeField, t), gt("_id", id)))) — the strictly-after
        // resume predicate of the (timeField, _id) total order
        String filterJson = findCallJson(this.factory, "find");
        assertTrue(filterJson.contains("$or"), "The resume predicate must be an $or: " + filterJson);
        assertTrue(filterJson.contains("$gt"), "The resume predicate must use strict $gt bounds: " + filterJson);
        assertTrue(filterJson.contains("\"_id\""), "The resume predicate must tiebreak on _id: " + filterJson);
        assertTrue(filterJson.contains("5000"), "The cursor time must appear in the filter: " + filterJson);
        assertTrue(filterJson.contains("mid-id"), "The cursor id must appear in the filter: " + filterJson);
    }

    // TESTS — paging: pageSize + 1 probe -> hasMore, nextCursor encodes
    // the LAST RETURNED document (never the probe document)
    @Test
    public void hasMorePageReturnsTwoIdsAndACursorOfTheLastReturnedDocument(
    ) {
        // pageSize 2 -> driver limit 3; the fake returns the scripted
        // page verbatim, so three scripted docs model "two returned +
        // one probe"
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L),
            document("id-c", 300L)
        ));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, 2, null));

        assertTrue(result.getSuccess());
        assertEquals(Arrays.asList("id-a", "id-b"), result.getData().getIds());
        assertTrue(result.getData().getHasMore());
        assertEquals(Integer.valueOf(3), findCallArgument(this.factory, "limit"));

        // the cursor must encode (200, "id-b") — the last RETURNED
        // document — not the probe document (300, "id-c")
        ProcessingResult<UniversalScanCursor> cursorResult =
            UniversalScanCursor.decode(result.getData().getNextCursor());
        assertTrue(cursorResult.getSuccess());
        assertEquals(200L, cursorResult.getData().getLastTimeUs());
        assertEquals("id-b", cursorResult.getData().getLastId());
    }

    @Test
    public void lastPageHasMoreFalseAndNullCursor(
    ) {
        // fewer documents than the probe bound: hasMore stays false and
        // nextCursor is null exactly when there is no continuation
        this.factory.setFindResults(documents(
            document("id-a", 100L),
            document("id-b", 200L)
        ));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, 2, null));

        assertTrue(result.getSuccess());
        assertEquals(Arrays.asList("id-a", "id-b"), result.getData().getIds());
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
    }

    @Test
    public void idsVariantMapsDocumentIdsIntoAStringList(
    ) {
        this.factory.setFindResults(documents(
            document("id-x", 10L),
            document("id-y", 20L)
        ));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(Arrays.asList("id-x", "id-y"), result.getData().getIds());
    }

    @Test
    public void docsVariantReturnsTheScannedDocuments(
    ) {
        List<Document> stored = documents(
            document("id-x", 10L),
            document("id-y", 20L)
        );
        this.factory.setFindResults(stored);

        ProcessingResult<TimeRangeDocumentsPage> result = repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(2, result.getData().getDocuments().size());
        assertEquals("id-x", result.getData().getDocuments().get(0).getString("_id"));
        assertEquals("id-y", result.getData().getDocuments().get(1).getString("_id"));
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
    }

    @Test
    public void emptyPageReturnsASuccessWithAnEmptyList(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertTrue(result.getData().getIds().isEmpty());
        assertFalse(result.getData().getHasMore());
        assertNull(result.getData().getNextCursor());
    }

    // TESTS — dotted timeField paths resolve down nested documents for
    // the cursor encoding, and a non-numeric/missing terminal value on
    // the last returned document is a data-anomaly ERROR
    @Test
    public void dottedTimeFieldResolvesTheNestedValueForTheCursor(
    ) {
        Document first = new Document("_id", "d-1").append("meta", new Document("ts", 111L));
        Document second = new Document("_id", "d-2").append("meta", new Document("ts", 222L));
        this.factory.setFindResults(documents(first, second));

        ProcessingResult<TimeRangeDocumentsPage> result = repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request("meta.ts", 0L, 9000L, 1, null));

        assertTrue(result.getSuccess());
        assertTrue(result.getData().getHasMore());
        assertEquals(1, result.getData().getDocuments().size());

        ProcessingResult<UniversalScanCursor> cursorResult =
            UniversalScanCursor.decode(result.getData().getNextCursor());
        assertTrue(cursorResult.getSuccess());
        assertEquals(111L, cursorResult.getData().getLastTimeUs());
        assertEquals("d-1", cursorResult.getData().getLastId());
    }

    @Test
    public void nonNumericTimeValueOnTheLastReturnedDocumentReturnsError(
    ) {
        // hasMore path: the last RETURNED document carries a String
        // where the numeric time field must be — extractTimeUs returns
        // null and the whole scan reports a data anomaly
        Document bad = new Document("_id", "bad-1").append(TIME_FIELD, "not-a-number");
        Document probe = document("probe-1", 300L);
        this.factory.setFindResults(documents(bad, probe));

        ProcessingResult<TimeRangeDocumentsPage> result = repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, 1, null));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    @Test
    public void missingIdOnTheLastReturnedDocumentReturnsError(
    ) {
        Document noId = new Document(TIME_FIELD, 100L);
        Document probe = document("probe-1", 300L);
        this.factory.setFindResults(documents(noId, probe));

        ProcessingResult<TimeRangeDocumentsPage> result = repository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, 1, null));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    // TESTS — index ensure: once per (db, collection, timeField), the
    // compound (timeField ASC, _id ASC) spec, failure never cached,
    // and the pinned benign-duplicate concurrency semantic
    @Test
    public void indexIsEnsuredOncePerDatabaseCollectionAndTimeField(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 100L, 200L, null, null)).getSuccess());

        assertEquals(1, this.factory.getIndexSpecs().size(),
            "A second scan on the same (db, collection, timeField) must not re-create the index.");

        // a DIFFERENT timeField on the same collection is a new ensure key
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("otherTs", 0L, 100L, null, null)).getSuccess());
        assertEquals(2, this.factory.getIndexSpecs().size());

        // a different collection is a new ensure key too
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, "bookTicker",
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());
        assertEquals(3, this.factory.getIndexSpecs().size());
    }

    @Test
    public void ensuredIndexSpecIsTheCompoundTimeFieldThenIdIndex(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());

        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());

        List<RepositoryTestFakes.RecordedIndexSpec> specs = this.factory.getIndexSpecs();
        assertEquals(1, specs.size());
        assertEquals(DATA_BASE, specs.get(0).getDataBaseName());
        assertEquals(COLLECTION, specs.get(0).getCollectionName());

        Document keys = bsonToDocument(specs.get(0).getIndexKeys());
        assertEquals(1, ((Number) keys.get(TIME_FIELD)).intValue());
        assertEquals(1, ((Number) keys.get("_id")).intValue());
    }

    @Test
    public void createIndexFailureIsReportedAndNeverCached(
    ) {
        this.factory.setFindResults(new ArrayList<Document>());
        this.factory.setIndexCreationFailure(new RuntimeException("index build failed"));

        ProcessingResult<TimeRangeIdsPage> failed = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        // ensureScanIndex itself produces the EXCEPTION result (the
        // EXCEPTION log line is emitted); the propagated page result
        // carries ERROR because ProcessingResult.error(getLog())
        // re-wraps any inner failure as ERROR — the same propagation
        // idiom every existing repository op uses
        assertFalse(failed.getSuccess());
        assertTrue(failed.getMessage() != null && failed.getMessage().contains("time-range scan index"),
            "The index-ensure failure must reach the caller: " + failed.getMessage());

        // the failure is NEVER cached: clearing the scripted failure
        // makes the very next call retry createIndex and succeed
        this.factory.setIndexCreationFailure(null);

        ProcessingResult<TimeRangeIdsPage> retried = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertTrue(retried.getSuccess());
        assertEquals(2, this.factory.getIndexSpecs().size(),
            "Both the failed and the retried createIndex attempts must be recorded.");

        // and a third call hits the now-cached ensure — no third createIndex
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 100L, 200L, null, null)).getSuccess());
        assertEquals(2, this.factory.getIndexSpecs().size());
    }

    @Test
    public void concurrentFirstScansProduceCorrectResultsWithBenignDuplicateEnsures(
    ) throws Exception {
        // pinned semantic (api-and-security.md §6): racing first-accesses
        // may issue a benign duplicate idempotent createIndex — the test
        // asserts AT-LEAST-ONCE ensure recording plus correct results for
        // every thread, never an unindexed scan
        List<Document> stored = documents(
            document("id-a", 100L),
            document("id-b", 200L)
        );
        this.factory.setFindResults(stored);

        AtomicReferenceArray<ProcessingResult<TimeRangeIdsPage>> results =
            new AtomicReferenceArray<>(SCAN_THREADS);
        Throwable[] failures = new Throwable[SCAN_THREADS];
        CountDownLatch startGate = new CountDownLatch(1);
        Thread[] threads = new Thread[SCAN_THREADS];

        for (int i = 0; i < SCAN_THREADS; i++) {
            final int threadIndex = i;
            threads[i] = new Thread(new Runnable() {
                @Override
                public void run(
                ) {
                    try {
                        startGate.await();
                        results.set(threadIndex, repository.fetchIdsByTimeRange(
                            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null)));
                    }
                    catch (Throwable t) {
                        failures[threadIndex] = t;
                    }
                }
            });
            threads[i].start();
        }

        startGate.countDown();

        for (int i = 0; i < SCAN_THREADS; i++) {
            threads[i].join(TimeUnit.SECONDS.toMillis(30));
            assertFalse(threads[i].isAlive(), "Scan thread [" + i + "] did not finish.");
            assertNull(failures[i], "Scan thread [" + i + "] threw: " + failures[i]);

            ProcessingResult<TimeRangeIdsPage> result = results.get(i);
            assertNotNull(result, "Scan thread [" + i + "] produced no result.");
            assertTrue(result.getSuccess(),
                "Scan thread [" + i + "] failed: " + result.getMessage());
            assertEquals(Arrays.asList("id-a", "id-b"), result.getData().getIds());
            assertFalse(result.getData().getHasMore());
        }

        // at-least-once createIndex, at most one per racing thread —
        // duplicates are the pinned benign semantic
        int ensureAttempts = this.factory.getIndexSpecs().size();
        assertTrue(ensureAttempts >= 1 && ensureAttempts <= SCAN_THREADS,
            "Expected 1.." + SCAN_THREADS + " createIndex attempts, got " + ensureAttempts);
    }

    // TESTS — st-16 scan-index creation policy (P4/D6): per-call env
    // read, auto/allowlist/never modes, fail-closed unknown values and
    // the bounded ensuredScanIndexes map
    @Test
    public void neverPolicySkipsIndexCreationAndTheScanStillExecutes(
    ) {
        setScanIndexEnv("never", null);
        this.factory.setFindResults(documents(document("id-a", 100L)));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 9000L, null, null));

        assertTrue(result.getSuccess(),
            "A policy-skipped ensure must not fail the scan: " + result.getMessage());
        assertEquals(Arrays.asList("id-a"), result.getData().getIds());
        assertTrue(this.factory.getIndexSpecs().isEmpty(),
            "Policy [never] must never call createIndex.");
        assertFalse(this.factory.getFindCalls().isEmpty(),
            "The scan query must still run unindexed.");

        // a repeated scan stays skipped — still no createIndex
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 9000L, null, null)).getSuccess());
        assertTrue(this.factory.getIndexSpecs().isEmpty());
    }

    @Test
    public void unsetPolicyDefaultsToAllowlistAndEmptyFieldsSkipsCreation(
    ) {
        // D6: POLICY unset resolves to "allowlist"; FIELDS unset means
        // an empty allowlist — nothing is auto-created by default
        setScanIndexEnv(null, null);
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertTrue(result.getSuccess());
        assertTrue(this.factory.getIndexSpecs().isEmpty(),
            "The D6 allowlist default with no FIELDS must not create an index.");
    }

    @Test
    public void allowlistPolicyCreatesOnlyForListedTimeFields(
    ) {
        setScanIndexEnv("allowlist", "timestampUs, meta.ts");
        this.factory.setFindResults(new ArrayList<Document>());

        // listed field -> index ensured exactly once
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());
        assertEquals(1, this.factory.getIndexSpecs().size());

        // unlisted field -> skipped, scan still succeeds
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("otherTs", 0L, 100L, null, null)).getSuccess());
        assertEquals(1, this.factory.getIndexSpecs().size(),
            "A non-allowlisted timeField must not create an index.");

        // dotted allowlist entry matches verbatim
        assertTrue(repository.fetchDocsByTimeRange(DATA_BASE, COLLECTION,
            request("meta.ts", 0L, 100L, null, null)).getSuccess());
        assertEquals(2, this.factory.getIndexSpecs().size());
    }

    @Test
    public void unrecognizedPolicyFailsClosedWithoutCreatingAnIndex(
    ) {
        setScanIndexEnv("sometimes", null);
        this.factory.setFindResults(new ArrayList<Document>());

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));

        assertTrue(result.getSuccess(),
            "An unrecognized policy must fail closed (no index) but not fail the scan.");
        assertTrue(this.factory.getIndexSpecs().isEmpty());
    }

    @Test
    public void policyIsReadPerCallSoAnEnvChangeTakesEffectImmediately(
    ) {
        setScanIndexEnv("never", null);
        this.factory.setFindResults(new ArrayList<Document>());

        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());
        assertTrue(this.factory.getIndexSpecs().isEmpty());

        // the same repository instance picks up the new policy on the
        // very next call — no restart, no cached decision
        setScanIndexEnv("auto", null);
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, "otherCollection",
            request(TIME_FIELD, 0L, 100L, null, null)).getSuccess());
        assertEquals(1, this.factory.getIndexSpecs().size(),
            "Switching POLICY to [auto] must create the index on the next scan.");
    }

    @Test
    public void ensuredIndexCacheStopsCachingAtTheConfiguredBound(
    ) {
        // SCAN_INDEX_CACHE_MAX_SIZE = 1: the second distinct key is
        // created but NOT cached, so its next scan re-issues the
        // idempotent createIndex — bounded RAM, honest retry
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(
                1000L, 64, 500, 1000, 536870912L, 300000L, 4096, 1000L,
                10000, 1000, 64, 1, null));
        this.factory.setFindResults(new ArrayList<Document>());

        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("fieldA", 0L, 100L, null, null)).getSuccess());
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("fieldB", 0L, 100L, null, null)).getSuccess());
        // fieldB was not cached (bound reached) -> createIndex again
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("fieldB", 100L, 200L, null, null)).getSuccess());
        // fieldA IS still cached -> no third createIndex for it
        assertTrue(repository.fetchIdsByTimeRange(DATA_BASE, COLLECTION,
            request("fieldA", 100L, 200L, null, null)).getSuccess());

        // fieldA x1 + fieldB x2 = 3 createIndex attempts
        assertEquals(3, this.factory.getIndexSpecs().size(),
            "The uncached overflow key must re-ensure while the cached key must not.");
    }

    // TESTS — failure propagation and exception discipline
    @Test
    public void factoryErrorResultPropagatesThroughTheScan(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [trades] does not exist."));

        ProcessingResult<TimeRangeIdsPage> result = repository.fetchIdsByTimeRange(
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

        // the docs variant returns scanByTimeRange's own catch result
        // verbatim -> EXCEPTION; the ids variant re-wraps it through
        // ProcessingResult.error(getLog()) -> ERROR status (same
        // propagation idiom as every other repository op)
        ProcessingResult<TimeRangeDocumentsPage> docsResult = throwingRepository.fetchDocsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));
        assertFalse(docsResult.getSuccess());
        assertEquals(LogStatus.EXCEPTION, docsResult.getLogStatus());

        ProcessingResult<TimeRangeIdsPage> idsResult = throwingRepository.fetchIdsByTimeRange(
            DATA_BASE, COLLECTION, request(TIME_FIELD, 0L, 100L, null, null));
        assertFalse(idsResult.getSuccess());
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

    private static void setScanIndexEnv(
        String policy,
        String fields
    ) {
        Map<String, String> variables = new HashMap<>();
        if (policy != null) variables.put("INFRA_PLANE_SCAN_INDEX_POLICY", policy);
        if (fields != null) variables.put("INFRA_PLANE_SCAN_INDEX_FIELDS", fields);
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }

    private static void registerPerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        int universalScanPageSize
    ) {
        ModuleManager.removeModule(InfraPlanePerformanceModule.class);
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(
                savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, universalScanPageSize));
    }

    private static Object findCallArgument(
        RepositoryTestFakes.RecordingCollectionFactory factory,
        String method
    ) {
        List<RepositoryTestFakes.RecordedFindCall> calls = factory.getFindCalls();

        for (int i = 0; i < calls.size(); i++) {
            if (method.equals(calls.get(i).getMethod()))
                return calls.get(i).getArgument();
        }

        return null;
    }

    private static String findCallJson(
        RepositoryTestFakes.RecordingCollectionFactory factory,
        String method
    ) {
        List<RepositoryTestFakes.RecordedFindCall> calls = factory.getFindCalls();

        for (int i = 0; i < calls.size(); i++) {
            if (method.equals(calls.get(i).getMethod()))
                return calls.get(i).getArgumentJson();
        }

        return null;
    }

    private static Document bsonToDocument(
        Object argument
    ) {
        // the driver renders every Bson to a BsonDocument; the relaxed
        // JSON round-trip restores plain Java values (Long bounds,
        // Integer sort directions) for the assertions below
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

    private static void assertScanError(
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
