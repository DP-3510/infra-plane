package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
// mvn
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.ReplaceOneModel;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.WriteModel;
import com.mongodb.client.result.DeleteResult;

import org.bson.Document;
import org.bson.conversions.Bson;
import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gt;
import static com.mongodb.client.model.Filters.gte;
import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Filters.lt;
import static com.mongodb.client.model.Filters.or;

import org.springframework.stereotype.Repository;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.repositories.interfaces.Universal_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;

@Repository
public class Universal_RepositoryImpl implements Universal_RepositoryInt{

    // DESIGN NOTE (feat-02c): the five chunked "many" ops below stay
    // synchronous request-scoped loops and are deliberately NOT execution
    // engine workloads. These methods serve Universal_Controller REST
    // endpoints whose callers block on the ProcessingResult payload
    // (existence map, fetched documents, deleted count) — WorkloadRunResult
    // carries no payload, so engine dispatch would need per-run side
    // channels, and runWorkloadSync's bounded drain
    // (EXECUTION_MODULE_SHUTDOWN_DRAIN_MS) returns "outcome unknown"
    // while large batches are still running — strictly worse than the
    // synchronous contract, especially for the write ops where an
    // ambiguous response invites unsafe client retries. Engine
    // serialization (ENGINE_LOCK pattern) would also collapse all
    // universal REST traffic into one global lock shared with the
    // saved-entity runs, and HTTP request abort cannot reach a
    // cancellation token without new plumbing. BatchingSupport.chunkRanges
    // + INFRA_PLANE_UNIVERSAL_BATCH_SIZE is the correct batching layer
    // here: it bounds per-request memory and per-chunk latency while the
    // request thread keeps full synchronous semantics.

    // VARIABLES
    private static final int UNIVERSAL_SCAN_PAGE_SIZE_CEILING = 10000;
    private static final Pattern TIME_FIELD_PATTERN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.]*$");

    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;
    // keys "dataBaseName.collectionName.timeField" of the compound
    // (timeField ASC, _id ASC) indexes already ensured on the server;
    // only SUCCESSFUL ensures are cached — a failed createIndex is never
    // recorded so the next request retries it. Racy first-accesses may
    // issue a benign duplicate idempotent createIndex (same spec is a
    // server-side no-op), which is the pinned concurrency semantic
    private final ConcurrentHashMap<String, Boolean> ensuredScanIndexes = new ConcurrentHashMap<>();
    
    // CONSTRUCTORS
    public Universal_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
    }
    
    // GET
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document dataDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (dataDocument == null) return ProcessingResult.error(LogStatus.INFO,"Data existance checked by id successfully.", false);

            return ProcessingResult.success(LogStatus.INFO, "Data existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while checking data existance by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    @Override
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");
            
            HashMap<String, Boolean> data = new HashMap<>();

            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                data.put(id, false);
            }

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    Document document = chunkDocuments.get(j);

                    String id = document.getString("_id");
                    data.put(id, true);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "All required data existance by id checked successfully.", data);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while checking many data existance by id [" + ids.toString() + "], in collecton [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    

    @Override
    public ProcessingResult<Document> fetchById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());
            
            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document dataDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (dataDocument == null) return ProcessingResult.error(LogStatus.INFO, "No data found.");
            
            return ProcessingResult.success(LogStatus.INFO, "Data fetched successfully.", dataDocument);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching data by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    
    @Override
    public ProcessingResult<List<Document>> fetchManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            List<Document> documents = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());
                documents.addAll(chunkDocuments);
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully fetched many data by id", documents);
        }      
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<TimeRangeIdsPage> fetchIdsByTimeRange(
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            // the ids variant shares the single scan core with the docs
            // variant; the projection still carries timeField because the
            // nextCursor of the last returned document needs it
            ProcessingResult<TimeRangeDocumentsPage> scanResult = scanByTimeRange(dataBaseName, collectionName, request, true);
            if (!scanResult.getSuccess()) return ProcessingResult.error(scanResult.getLog());

            TimeRangeDocumentsPage scanPage = scanResult.getData();
            List<String> ids = new ArrayList<>();

            for (int i = 0; i < scanPage.getDocuments().size(); i++) {
                ids.add(scanPage.getDocuments().get(i).getString("_id"));
            }

            return ProcessingResult.success(LogStatus.INFO, "Ids fetched by time range successfully.",
                new TimeRangeIdsPage(ids, scanPage.getNextCursor(), scanPage.getHasMore()));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while fetching ids by time range, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<TimeRangeDocumentsPage> fetchDocsByTimeRange(
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            return scanByTimeRange(dataBaseName, collectionName, request, false);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while fetching documents by time range, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(String dataBaseName, String collectionName, Document bodyDocument) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
    
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place is empty.");
            
            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place doesn`t contain [_id] param.");
            
            if (collectionResult.getData().find(eq("_id", id)).first() !=  null)
                return ProcessingResult.error(LogStatus.WARNING, "Data to place by id [" + id + "] already exist.");

            collectionResult.getData().insertOne(bodyDocument);
            return ProcessingResult.success(LogStatus.INFO,"Data placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while placing data in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    @Override
    public ProcessingResult<String> placeMany(
        String dataBaseName,
        String collectionName,
        List<Document> bodies
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (bodies == null || bodies.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable bodies is null or empty");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(bodies.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    operations.add(new InsertOneModel<Document>(chunkBodies.get(j)));
                }

                collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(false));
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully placed many data.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while placing many data in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        String dataBaseName, 
        String collectionName, 
        Document bodyDocument
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
            
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to replace is empty.");

            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR, "BodyDocument to replace doesn`t contain [_id] param.");
            
            collectionResult.getData().replaceOne(eq("_id", id), bodyDocument);
            return ProcessingResult.success(LogStatus.INFO, "Data replaced by id successfully.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while replacing data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override 
    public ProcessingResult<String> replaceManyById(
        String dataBaseName,
        String collectionName,
        List<Document> bodies
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (bodies == null || bodies.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable bodies is null or empty.");

            for (int i = 0; i < bodies.size(); i++) {
                String id = bodies.get(i).getString("_id");
                if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Element [" + i + "], doesn`t have [_id] in it`s body.");
            }

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(bodies.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    String id = chunkBodies.get(j).getString("_id");

                    operations.add(new ReplaceOneModel<Document>(eq("_id", id), chunkBodies.get(j)));
                }

                collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(false));
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully replaced many data by id.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while replacing many data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult<String> removeById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");

            collectionResult.getData().deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Data removed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while removing data by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<String> removeManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) { 
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            long deletedCount = 0;

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                DeleteResult result = collectionResult.getData().deleteMany(in("_id", chunkIds));
                deletedCount += result.getDeletedCount();
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully removed many data by id, [" + deletedCount + "].");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while removing many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // TIME-RANGE SCAN
    // single indexed range query per page: filter gte(timeField, from)
    // AND lt(timeField, to) AND the strictly-after cursor resume
    // predicate, sort compound (timeField ASC, _id ASC), limit
    // pageSize + 1 as the hasMore probe. Unlike the chunked "many" ops
    // above this is deliberately NOT an execution-engine workload: the
    // result is one bounded page that fits the synchronous request
    // contract, so no payload side channels are needed
    private ProcessingResult<TimeRangeDocumentsPage> scanByTimeRange(
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request,
        boolean idsOnly
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (request == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [request] is null.");

            String timeField = request.getTimeField();
            if (timeField == null || timeField.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable [timeField] is null or empty.");

            // the regex already excludes '$' and every operator character,
            // so the value is a pure BSON field path; the extra rejections
            // cover paths the regex permits but Mongo cannot serve
            if (!TIME_FIELD_PATTERN.matcher(timeField).matches()
                || "_id".equals(timeField)
                || timeField.contains("..")
                || timeField.startsWith(".")
                || timeField.endsWith(".")) {
                return ProcessingResult.error(LogStatus.ERROR, "Variable [timeField] [" + timeField + "] is not a valid top-level field path.");
            }

            Long fromInclusive = request.getFromInclusive();
            if (fromInclusive == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [fromInclusive] is required but absent.");

            Long toExclusive = request.getToExclusive();
            if (toExclusive == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [toExclusive] is required but absent.");

            if (fromInclusive > toExclusive) return ProcessingResult.error(LogStatus.ERROR, "Variable [fromInclusive] is greater than [toExclusive].");

            Integer requestedLimit = request.getLimit();
            if (requestedLimit != null && requestedLimit < 1) return ProcessingResult.error(LogStatus.ERROR, "Variable [limit] must be >= 1.");

            int configuredPageSize = requestedLimit != null ? requestedLimit : performanceConfig().getUniversalScanPageSize();
            int pageSize = Math.min(configuredPageSize, UNIVERSAL_SCAN_PAGE_SIZE_CEILING);
            if (pageSize < 1) return ProcessingResult.error(LogStatus.ERROR, "Variable [limit] resolved to an unusable page size.");

            UniversalScanCursor scanCursor = null;
            String cursor = request.getCursor();
            if (cursor != null && !cursor.isEmpty()) {
                ProcessingResult<UniversalScanCursor> cursorResult = UniversalScanCursor.decode(cursor);
                if (!cursorResult.getSuccess()) return ProcessingResult.error(cursorResult.getLog());
                scanCursor = cursorResult.getData();
            }

            ProcessingResult<Boolean> indexResult = ensureScanIndex(collectionResult.getData(), dataBaseName, collectionName, timeField);
            if (!indexResult.getSuccess()) return ProcessingResult.error(indexResult.getLog());

            Bson rangeFilter = and(gte(timeField, fromInclusive), lt(timeField, toExclusive));
            Bson filter = rangeFilter;

            if (scanCursor != null) {
                // strictly-after resume predicate of the (timeField, _id)
                // total order: time greater than the cursor time, or equal
                // time with a strictly greater _id — no document is ever
                // returned twice across pages
                Bson resumePredicate = or(
                    gt(timeField, scanCursor.getLastTimeUs()),
                    and(eq(timeField, scanCursor.getLastTimeUs()), gt("_id", scanCursor.getLastId()))
                );
                filter = and(rangeFilter, resumePredicate);
            }

            FindIterable<Document> findIterable = collectionResult.getData()
                .find(filter)
                .sort(Sorts.orderBy(Sorts.ascending(timeField), Sorts.ascending("_id")))
                .limit(pageSize + 1);

            if (idsOnly) {
                // _id is always projected; timeField is added because the
                // nextCursor of the last returned document needs its value
                findIterable.projection(Projections.include(timeField));
            }

            List<Document> fetchedDocuments = findIterable.into(new ArrayList<>());

            boolean hasMore = fetchedDocuments.size() > pageSize;
            int returnedCount = Math.min(fetchedDocuments.size(), pageSize);
            List<Document> pageDocuments = new ArrayList<>();

            for (int i = 0; i < returnedCount; i++) {
                pageDocuments.add(fetchedDocuments.get(i));
            }

            String nextCursor = null;

            if (hasMore) {
                Document lastDocument = pageDocuments.get(returnedCount - 1);
                Long lastTimeUs = extractTimeUs(lastDocument, timeField);
                String lastId = lastDocument.getString("_id");

                if (lastTimeUs == null || lastId == null) {
                    return ProcessingResult.error(LogStatus.ERROR,
                        "The last scanned document in collection [" + collectionName + "], in database [" + dataBaseName + "] does not carry a numeric [" + timeField + "] value and a string [_id].");
                }

                ProcessingResult<String> cursorEncodeResult = UniversalScanCursor.encode(lastTimeUs, lastId);
                if (!cursorEncodeResult.getSuccess()) return ProcessingResult.error(cursorEncodeResult.getLog());
                nextCursor = cursorEncodeResult.getData();
            }

            return ProcessingResult.success(LogStatus.INFO, "Data scanned by time range successfully.",
                new TimeRangeDocumentsPage(pageDocuments, nextCursor, hasMore));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while scanning data by time range, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // lazily ensures the compound (timeField ASC, _id ASC) index that
    // serves the range predicate, the total-order sort and the cursor
    // resume predicate without an in-memory sort; only successful ensures
    // are cached in ensuredScanIndexes, so a transient createIndex failure
    // is retried by the next request instead of disabling the scan
    // permanently. Racy first-accesses may both reach createIndex — the
    // same-spec create is idempotent server-side, so the duplicate is
    // benign and both threads record the same TRUE marker
    private ProcessingResult<Boolean> ensureScanIndex(
        MongoCollection<Document> collection,
        String dataBaseName,
        String collectionName,
        String timeField
    ) {
        try {
            String indexKey = dataBaseName + "." + collectionName + "." + timeField;

            if (this.ensuredScanIndexes.containsKey(indexKey)) {
                return ProcessingResult.success(LogStatus.INFO, "The time-range scan index is already ensured.", true);
            }

            collection.createIndex(Indexes.compoundIndex(Indexes.ascending(timeField), Indexes.ascending("_id")));
            this.ensuredScanIndexes.put(indexKey, Boolean.TRUE);

            return ProcessingResult.success(LogStatus.INFO, "The time-range scan index was ensured.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while ensuring the time-range scan index on [" + timeField + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // resolves a possibly dotted field path ("a.b") down nested
    // sub-documents and returns the numeric value as long; null when the
    // path is absent or the terminal value is not numeric — matched scan
    // documents always satisfy this, so null marks a data anomaly
    private Long extractTimeUs(
        Document document,
        String timeField
    ) {
        try {
            String[] pathSegments = timeField.split("\\.");
            Object value = document;

            for (int i = 0; i < pathSegments.length; i++) {
                if (!(value instanceof Document)) return null;
                value = ((Document) value).get(pathSegments[i]);
            }

            if (value instanceof Number) return ((Number) value).longValue();
            return null;
        }
        catch (Exception e) {
            return null;
        }
    }

    // OTHER
    // drops the cached InfraPlanePerformanceModule so the next call
    // re-resolves the instance registered by the latest rebuild; invoked
    // by the [$ rb-modules] overlay on the live bean
    public void resetPerformanceConfig() {
        this.performanceConfig = null;
    }

    // resolves the infra-plane performance module once and caches it;
    // resolve() is never called per request because the typed module lookup
    // goes through ModuleManager.getModule
    private InfraPlanePerformanceModule performanceConfig(
    ) {
        try {
            if (this.performanceConfig == null)
                this.performanceConfig = InfraPlanePerformanceModule.resolve();

            return this.performanceConfig;
        }
        catch (Exception e) {
            return new InfraPlanePerformanceModule();
        }
    }
}
