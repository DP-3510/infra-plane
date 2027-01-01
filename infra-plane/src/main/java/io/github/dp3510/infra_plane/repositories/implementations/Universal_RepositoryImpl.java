package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
// mvn
import com.mongodb.DuplicateKeyException;
import com.mongodb.MongoBulkWriteException;
import com.mongodb.bulk.BulkWriteError;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSDownloadStream;
import com.mongodb.client.gridfs.GridFSUploadStream;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.gridfs.model.GridFSUploadOptions;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.IndexModel;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.ReplaceOneModel;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.model.WriteModel;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;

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
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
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

    // st-16 (perf F4 / decision D6): the scan-index creation policy is
    // read PER CALL through ModuleManager.getEnvironment() — the
    // INFRA_PLANE_ADMIN_DATABASES precedent — so a [$ env-edit]/
    // [$ rb-modules] reload changes behavior without a restart and no
    // builder wiring is needed. POLICY unset/blank resolves to the
    // D6-approved "allowlist" default; FIELDS is the comma-separated
    // timeField allowlist consulted only under "allowlist"; an
    // unrecognized POLICY value fails closed (never creates)
    private static final String SCAN_INDEX_POLICY_ENV_KEY = "INFRA_PLANE_SCAN_INDEX_POLICY";
    private static final String SCAN_INDEX_FIELDS_ENV_KEY = "INFRA_PLANE_SCAN_INDEX_FIELDS";
    private static final String SCAN_INDEX_POLICY_AUTO = "auto";
    private static final String SCAN_INDEX_POLICY_ALLOWLIST = "allowlist";
    private static final String SCAN_INDEX_POLICY_NEVER = "never";

    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;
    // keys "dataBaseName.collectionName.timeField" of the compound
    // (timeField ASC, _id ASC) indexes already ensured on the server;
    // only SUCCESSFUL ensures are cached — a failed createIndex is never
    // recorded so the next request retries it. Racy first-accesses may
    // issue a benign duplicate idempotent createIndex (same spec is a
    // server-side no-op), which is the pinned concurrency semantic.
    // Bounded by INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE (st-16): on
    // overflow new markers simply are not cached, so the next call
    // re-issues the idempotent createIndex — bounded RAM, honest retry
    private final ConcurrentHashMap<String, Boolean> ensuredScanIndexes = new ConcurrentHashMap<>();
    // indexKeys whose policy-skip WARNING was already emitted — bounds
    // the "one-time WARNING" of the never/non-allowlisted path to once
    // per (db,collection,timeField); same CACHE_MAX_SIZE bound, overflow
    // stops recording so extra keys warn again per call (bounded RAM)
    private final Set<String> warnedScanIndexSkips = ConcurrentHashMap.newKeySet();
    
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

    // COUNT BY TIME RANGE (st-22 / A1)
    // the countDocuments equivalent of the scan: the SAME validated
    // range inputs and the SAME gte(from)/lt(to) filter, served by the
    // same ensured compound index. limit/cursor are paging-only fields
    // of TimeRangeScanRequest and do NOT narrow the count — the result
    // always covers the whole [fromInclusive, toExclusive) window, so a
    // caller counting a paged scan must not expect the count of a page
    @Override
    public ProcessingResult<Long> countByTimeRange(
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            ProcessingResult<TimeRangeBounds> boundsResult = resolveTimeRangeBounds(request);
            if (!boundsResult.getSuccess()) return ProcessingResult.error(boundsResult.getLog());

            TimeRangeBounds bounds = boundsResult.getData();

            // shares the scan's ensured (timeField ASC, _id ASC) index so
            // a repeated count on the same (db, collection, timeField)
            // reuses it; the once-per-key cache and the never-cache-
            // failures semantics are identical to the scan path
            ProcessingResult<Boolean> indexResult = ensureScanIndex(
                collectionResult.getData(), dataBaseName, collectionName, bounds.timeField);
            if (!indexResult.getSuccess()) return ProcessingResult.error(indexResult.getLog());

            Bson rangeFilter = and(gte(bounds.timeField, bounds.fromInclusive), lt(bounds.timeField, bounds.toExclusive));

            long count = collectionResult.getData().countDocuments(rangeFilter);

            return ProcessingResult.success(LogStatus.INFO, "Data counted by time range successfully.", count);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while counting data by time range, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(String dataBaseName, String collectionName, Document bodyDocument) {
        // hoisted so the duplicate-key catch below can name the id
        // without re-reading a possibly-null bodyDocument
        String id = null;
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
    
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place is empty.");
            
            id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place doesn`t contain [_id] param.");
            
            // st-33 (perf F6 / concurrency F4): no find().first()
            // existence pre-check — the unique _id index is the atomic
            // guard. A repeated or concurrently racing place loses the
            // insert and surfaces as DuplicateKeyException (E11000),
            // mapped to WARNING below — the same shape as the entity
            // repositories' st-08 fix and the placeMany bulk path
            collectionResult.getData().insertOne(bodyDocument);
            return ProcessingResult.success(LogStatus.INFO,"Data placed successfully.");
        }
        catch (DuplicateKeyException e) {
            return ProcessingResult.error(LogStatus.WARNING,
                "Data to place by id [" + id + "] already exists.");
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

            // st-13 (S6): every document must carry a non-empty string
            // _id — placeMany previously let _id-less documents through
            // and the server minted ObjectIds, silently diverging from
            // the place/replaceById identity contract. The whole request
            // is rejected (WARNING, no partial accept) with the offender
            // count so the caller can fix the payload and retry
            int missingIdCount = 0;
            for (Document body : bodies) {
                Object id = body == null ? null : body.get("_id");
                if (!(id instanceof String) || ((String) id).isEmpty())
                    missingIdCount++;
            }
            if (missingIdCount > 0)
                return ProcessingResult.error(LogStatus.WARNING,
                    "Request rejected: [" + missingIdCount + "] of [" + bodies.size() + "] documents do not carry a non-empty string [_id]; place-many requires every document to declare its _id.");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(bodies.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            // ordered bulk semantics (st-09): every chunk stops at its
            // first failure so a mid-batch error can never leave an
            // unknowable partial application; processedCount tracks the
            // documents committed by the fully completed chunks so the
            // error result can state the committed prefix honestly —
            // a retry can then never silently double-apply them
            long processedCount = 0;

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    operations.add(new InsertOneModel<Document>(chunkBodies.get(j)));
                }

                try {
                    collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(true));
                    processedCount += chunkBodies.size();
                }
                catch (MongoBulkWriteException bulkException) {
                    // ordered mode: every op BEFORE the first write
                    // error's index is committed, the failing op and
                    // everything after it was never attempted; the
                    // driver (mongodb-driver 5.13) does NOT report a
                    // committed count, so the chunk prefix is inferred
                    // from the first error index
                    long committedInChunk = committedPrefixCount(bulkException, operations.size());
                    long committedTotal = committedInChunk < 0 ? processedCount : processedCount + committedInChunk;

                    // st-33: when EVERY write error is a duplicate-key
                    // code the failure is a client-side _id conflict —
                    // WARNING, not EXCEPTION; the committed prefix is
                    // still reported honestly so a retry never
                    // double-applies it. Mixed/non-dup failures stay
                    // EXCEPTION
                    if (allDuplicateKeyErrors(bulkException))
                        return ProcessingResult.error(LogStatus.WARNING,
                            "Duplicate key conflict while placing many data in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + committedTotal + " of " + bodies.size() + " documents before failure.",
                            bulkException);

                    return ProcessingResult.error(LogStatus.EXCEPTION,
                        "Exception while placing many data in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + committedTotal + " of " + bodies.size() + " documents before failure.",
                        bulkException);
                }
                catch (Exception chunkException) {
                    // a non-bulk failure leaves the current chunk's
                    // outcome unknown; only the fully completed chunks
                    // can be counted honestly
                    return ProcessingResult.error(LogStatus.EXCEPTION,
                        "Exception while placing many data in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + processedCount + " of " + bodies.size() + " documents before failure; the failing chunk outcome is unknown.",
                        chunkException);
                }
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
            
            // st-13 (S6): no-match honesty — a replaceOne that matched
            // nothing is a WARNING, not a silent "replaced" success
            UpdateResult result = collectionResult.getData().replaceOne(eq("_id", id), bodyDocument);
            if (result.getMatchedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No document matched id [" + id + "] in collection [" + collectionName + "] in database [" + dataBaseName + "]; nothing was replaced.");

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

            // ordered bulk semantics (st-09): same committed-prefix
            // contract as placeMany — a mid-batch failure reports the
            // documents committed before it so retries cannot
            // double-apply them
            long processedCount = 0;

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    String id = chunkBodies.get(j).getString("_id");

                    operations.add(new ReplaceOneModel<Document>(eq("_id", id), chunkBodies.get(j)));
                }

                try {
                    collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(true));
                    processedCount += chunkBodies.size();
                }
                catch (MongoBulkWriteException bulkException) {
                    long committedInChunk = committedPrefixCount(bulkException, operations.size());
                    long committedTotal = committedInChunk < 0 ? processedCount : processedCount + committedInChunk;

                    return ProcessingResult.error(LogStatus.EXCEPTION,
                        "Exception while replacing many data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + committedTotal + " of " + bodies.size() + " documents before failure.",
                        bulkException);
                }
                catch (Exception chunkException) {
                    return ProcessingResult.error(LogStatus.EXCEPTION,
                        "Exception while replacing many data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + processedCount + " of " + bodies.size() + " documents before failure; the failing chunk outcome is unknown.",
                        chunkException);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully replaced many data by id.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while replacing many data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // ATOMIC WRITES (Proposal C)
    // upsertById/incrementField collapse the exist→place/replace and
    // read-modify-write double calls into ONE server-side atomic
    // operation each — the pinned TOCTOU fix for consumers like QRE's
    // IdCountersRepository. Both are deliberately NOT execution-engine
    // workloads for the same reason the chunked "many" ops are not:
    // they are single bounded round trips that must return their payload
    // synchronously through the ProcessingResult contract
    @Override
    public ProcessingResult<String> upsertById(
        String dataBaseName,
        String collectionName,
        Document bodyDocument
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (bodyDocument == null || bodyDocument.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "BodyDocument to upsert is empty.");

            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "BodyDocument to upsert doesn`t contain [_id] param.");

            // single atomic round trip: the whole document is replaced
            // when the _id exists and inserted when it does not — no
            // exist-check pre-pass, so concurrent upserts of the same id
            // can never interleave a stale read
            collectionResult.getData().replaceOne(
                eq("_id", id), bodyDocument, new ReplaceOptions().upsert(true));

            return ProcessingResult.success(LogStatus.INFO, "Data upserted by id successfully.", id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while upserting data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<Long> incrementField(
        String dataBaseName,
        String collectionName,
        String id,
        String field,
        Number delta
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            if (field == null || field.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [field] is null or empty.");

            // the same field-path grammar the time-range scan applies to
            // timeField: a pure BSON field path (top-level or dotted),
            // never "_id" or operator syntax — $inc on "_id" would be a
            // server error anyway, so it fails fast here as ERROR
            if (!TIME_FIELD_PATTERN.matcher(field).matches()
                || "_id".equals(field)
                || field.contains("..")
                || field.startsWith(".")
                || field.endsWith(".")) {
                return ProcessingResult.error(LogStatus.ERROR,
                    "Variable [field] [" + field + "] is not a valid field path.");
            }

            if (delta == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [delta] is null.");

            // the response contract is ProcessingResult<Long>, so only
            // integral deltas are accepted — a fractional $inc would
            // make the returned new value lossy
            if (!(delta instanceof Byte || delta instanceof Short ||
                  delta instanceof Integer || delta instanceof Long)) {
                return ProcessingResult.error(LogStatus.ERROR,
                    "Variable [delta] must be an integral number, got [" + delta.getClass().getSimpleName() + "].");
            }

            // one atomic round trip: $inc is applied server-side under
            // the document lock, upsert creates {_id, field: delta} on a
            // cold counter, and ReturnDocument.AFTER returns the new
            // value — N concurrent increments can never lose an update
            Document updatedDocument = collectionResult.getData().findOneAndUpdate(
                eq("_id", id),
                Updates.inc(field, delta.longValue()),
                new FindOneAndUpdateOptions()
                    .upsert(true)
                    .returnDocument(ReturnDocument.AFTER));

            if (updatedDocument == null)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No document was updated or created for id [" + id + "] in collection [" + collectionName + "] in database [" + dataBaseName + "].");

            // extractTimeUs is the generic dotted-path numeric extractor
            // shared with the scan core — a matched $inc result always
            // carries a numeric terminal value, so null marks a data
            // anomaly (e.g. the field was overwritten by a non-numeric
            // value between calls is impossible inside one atomic op,
            // but a pre-existing non-numeric field fails the $inc itself)
            Long newValue = extractTimeUs(updatedDocument, field);
            if (newValue == null) {
                return ProcessingResult.error(LogStatus.ERROR,
                    "The updated document for id [" + id + "] in collection [" + collectionName + "] in database [" + dataBaseName + "] does not carry a numeric [" + field + "] value.");
            }

            return ProcessingResult.success(LogStatus.INFO, "Field incremented successfully.", newValue);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while incrementing field [" + field + "] by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // COLLECTION PROVISIONING
    // idempotent namespace creation for POST /universal/create-collection:
    // the physical createCollection + optional index pass live on
    // MongoCollectionFactory (NamespaceExists is success there); this
    // layer owns request validation — namespace names plus the index-spec
    // document shape — before delegating
    @Override
    public ProcessingResult<String> createCollection(
        String dataBaseName,
        String collectionName,
        List<Document> indexSpecs
    ) {
        try {
            if (dataBaseName == null || dataBaseName.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [dataBaseName] is null or empty.");

            if (collectionName == null || collectionName.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [collectionName] is null or empty.");

            ProcessingResult<List<IndexModel>> indexesResult = parseIndexSpecs(indexSpecs);
            if (!indexesResult.getSuccess()) return ProcessingResult.error(indexesResult.getLog());

            ProcessingResult<Boolean> createResult = FACTORY.createCollection(dataBaseName, collectionName, indexesResult.getData());
            if (!createResult.getSuccess()) return ProcessingResult.error(createResult.getLog());

            return ProcessingResult.success(LogStatus.INFO,
                "Collection [" + collectionName + "] in data base [" + dataBaseName + "] was ensured successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while creating collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // parses the optional {"indexes": [...]} spec into driver IndexModels;
    // each entry must be a Document carrying a non-empty "keys" Document —
    // the keys document is passed through verbatim (values 1/-1/"text"/
    // "2dsphere"/"hashed"/... are the driver's own vocabulary) — while
    // "name"/"unique"/"sparse"/"expireAfterSeconds" map onto IndexOptions
    // and unknown keys are ignored. A null/empty spec yields an empty
    // model list: collection creation without extra indexes
    private ProcessingResult<List<IndexModel>> parseIndexSpecs(
        List<Document> indexSpecs
    ) {
        try {
            List<IndexModel> indexModels = new ArrayList<>();

            if (indexSpecs == null || indexSpecs.isEmpty())
                return ProcessingResult.successWithoutOutput(LogStatus.INFO, "No index specs supplied.", indexModels);

            for (int i = 0; i < indexSpecs.size(); i++) {
                Document spec = indexSpecs.get(i);

                if (spec == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Index spec [" + i + "] is null.");

                Object keysObject = spec.get("keys");
                if (!(keysObject instanceof Document) || ((Document) keysObject).isEmpty())
                    return ProcessingResult.error(LogStatus.ERROR,
                        "Index spec [" + i + "] must contain a non-empty [keys] document.");

                IndexOptions options = new IndexOptions();

                Object name = spec.get("name");
                if (name != null) {
                    if (!(name instanceof String) || ((String) name).isEmpty())
                        return ProcessingResult.error(LogStatus.ERROR, "Index spec [" + i + "] [name] must be a non-empty string.");
                    options.name((String) name);
                }

                Object unique = spec.get("unique");
                if (unique != null) {
                    if (!(unique instanceof Boolean))
                        return ProcessingResult.error(LogStatus.ERROR, "Index spec [" + i + "] [unique] must be a boolean.");
                    options.unique((Boolean) unique);
                }

                Object sparse = spec.get("sparse");
                if (sparse != null) {
                    if (!(sparse instanceof Boolean))
                        return ProcessingResult.error(LogStatus.ERROR, "Index spec [" + i + "] [sparse] must be a boolean.");
                    options.sparse((Boolean) sparse);
                }

                Object expireAfterSeconds = spec.get("expireAfterSeconds");
                if (expireAfterSeconds != null) {
                    if (!(expireAfterSeconds instanceof Number))
                        return ProcessingResult.error(LogStatus.ERROR, "Index spec [" + i + "] [expireAfterSeconds] must be a number.");
                    options.expireAfter(((Number) expireAfterSeconds).longValue(), TimeUnit.SECONDS);
                }

                indexModels.add(new IndexModel((Document) keysObject, options));
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                "Index specs parsed successfully.", indexModels);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while parsing index specs.", e);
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

            // st-13 (S6): no-match honesty — a deleteOne that removed
            // nothing is a WARNING, not a silent "removed" success
            DeleteResult result = collectionResult.getData().deleteOne(eq("_id", id));
            if (result.getDeletedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No document matched id [" + id + "] in collection [" + collectionName + "] in database [" + dataBaseName + "]; nothing was removed.");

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
            // ids covered by the fully completed chunks — deleteMany is
            // a single command per chunk (no per-op index to infer a
            // prefix from), so a mid-loop failure can only honestly
            // report the ids of the chunks that finished (st-09)
            long processedIds = 0;

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                try {
                    DeleteResult result = collectionResult.getData().deleteMany(in("_id", chunkIds));
                    deletedCount += result.getDeletedCount();
                    processedIds += chunkIds.size();
                }
                catch (Exception chunkException) {
                    return ProcessingResult.error(LogStatus.EXCEPTION,
                        "Exception while removing many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "] — processed " + processedIds + " of " + ids.size() + " ids before failure; the failing chunk outcome is unknown.",
                        chunkException);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully removed many data by id, [" + deletedCount + "].");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while removing many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // infers the committed prefix of a failed ORDERED bulkWrite from the
    // first write error's index: every operation before that index was
    // committed, the failing operation and all later operations were
    // never attempted; mongodb-driver 5.13 does NOT report a committed
    // count, so the first error index is the only honest source. The
    // result is clamped to [0, chunkSize]. Returns -1 when the exception
    // carries no usable write errors — the chunk's outcome is then
    // unknowable and the caller must count only the fully completed
    // chunks
    private long committedPrefixCount(
        MongoBulkWriteException bulkException,
        int chunkSize
    ) {
        try {
            List<BulkWriteError> writeErrors = bulkException.getWriteErrors();
            if (writeErrors == null || writeErrors.isEmpty()) return -1;

            long firstErrorIndex = writeErrors.get(0).getIndex();
            if (firstErrorIndex < 0) return 0;
            if (firstErrorIndex > chunkSize) return chunkSize;
            return firstErrorIndex;
        }
        catch (Exception e) {
            return -1;
        }
    }

    // st-33: true when EVERY write error in a failed bulkWrite carries
    // a duplicate-key code (11000/11001/12582/16460 — the same set the
    // driver maps to DuplicateKeyException for single writes). A mixed
    // failure (dup + anything else) or an error list the driver did
    // not populate stays non-dup so the caller keeps EXCEPTION
    // semantics; an empty error list is NOT treated as duplicate-only
    private boolean allDuplicateKeyErrors(
        MongoBulkWriteException bulkException
    ) {
        try {
            List<BulkWriteError> writeErrors = bulkException.getWriteErrors();
            if (writeErrors == null || writeErrors.isEmpty()) return false;

            for (BulkWriteError writeError : writeErrors) {
                int code = writeError.getCode();
                if (code != 11000 && code != 11001 && code != 12582 && code != 16460)
                    return false;
            }
            return true;
        }
        catch (Exception e) {
            return false;
        }
    }

    // TIME-RANGE SCAN
    // validated range inputs shared by the scan core and countByTimeRange:
    // the timeField grammar, the required boxed bounds and the from <= to
    // ordering produce the IDENTICAL ERROR rejections on both paths, so a
    // request the scan rejects is rejected the same way by the count.
    // Paging fields (limit, cursor) are deliberately NOT validated here —
    // they are scan-page concerns the count ignores by contract
    private ProcessingResult<TimeRangeBounds> resolveTimeRangeBounds(
        TimeRangeScanRequest request
    ) {
        try {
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

            return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                "Time range bounds resolved successfully.",
                new TimeRangeBounds(timeField, fromInclusive, toExclusive));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving time range bounds.", e);
        }
    }

    // immutable carrier for the validated range inputs — the boxed Longs
    // keep the explicit-bound contract (absent bounds are null and were
    // already rejected, never silently defaulted)
    private static final class TimeRangeBounds {

        private final String timeField;
        private final Long fromInclusive;
        private final Long toExclusive;

        private TimeRangeBounds(
            String timeField,
            Long fromInclusive,
            Long toExclusive
        ) {
            this.timeField = timeField;
            this.fromInclusive = fromInclusive;
            this.toExclusive = toExclusive;
        }
    }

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

            ProcessingResult<TimeRangeBounds> boundsResult = resolveTimeRangeBounds(request);
            if (!boundsResult.getSuccess()) return ProcessingResult.error(boundsResult.getLog());

            TimeRangeBounds bounds = boundsResult.getData();
            String timeField = bounds.timeField;
            Long fromInclusive = bounds.fromInclusive;
            Long toExclusive = bounds.toExclusive;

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
    // benign and both threads record the same TRUE marker.
    // st-16 (P4/D6): creation is gated per call by
    // INFRA_PLANE_SCAN_INDEX_POLICY — "auto" keeps the historical
    // behavior, "allowlist" (the default when unset/blank) creates only
    // for timeFields listed in INFRA_PLANE_SCAN_INDEX_FIELDS, "never"
    // and any unrecognized value never create; a skipped ensure still
    // returns SUCCESS so the scan runs unindexed, emitting a bounded
    // one-time WARNING per index key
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

            String skipReason = scanIndexCreationSkipReason(timeField);
            if (skipReason != null) {
                boolean firstWarning = markScanIndexSkipWarned(indexKey);
                String message = "The time-range scan index on [" + timeField + "], in collection [" +
                    collectionName + "], in database [" + dataBaseName + "] was not ensured (" + skipReason +
                    "); the scan runs without it.";
                if (firstWarning) {
                    return ProcessingResult.success(LogStatus.WARNING,
                        message + " Set [" + SCAN_INDEX_POLICY_ENV_KEY + "]/[" + SCAN_INDEX_FIELDS_ENV_KEY +
                        "] to allow index creation.", true);
                }
                return ProcessingResult.success(LogStatus.INFO, message + " (warning already emitted)", true);
            }

            collection.createIndex(Indexes.compoundIndex(Indexes.ascending(timeField), Indexes.ascending("_id")));

            int cacheMaxSize = performanceConfig().getScanIndexCacheMaxSize();
            if (cacheMaxSize < 0 || this.ensuredScanIndexes.size() < cacheMaxSize) {
                this.ensuredScanIndexes.putIfAbsent(indexKey, Boolean.TRUE);
            }

            return ProcessingResult.success(LogStatus.INFO, "The time-range scan index was ensured.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while ensuring the time-range scan index on [" + timeField + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // returns null when the per-call policy allows creating the index
    // for this timeField, otherwise the human-readable skip reason;
    // the environment is read on EVERY call (no caching) so a runtime
    // env reload takes effect on the next scan — the same contract as
    // the ADMIN_DATABASES allowlist reads in SecurityController
    private String scanIndexCreationSkipReason(
        String timeField
    ) {
        try {
            LxEnvironmentInt environment = ModuleManager.getEnvironment();
            // no environment published at all (unmanaged dev/test
            // contexts): preserve the pre-st-16 auto behavior — the D6
            // allowlist default applies once an environment exists but
            // leaves POLICY unset
            if (environment == null) return null;

            String rawPolicy = environment.get(SCAN_INDEX_POLICY_ENV_KEY);
            String policy = rawPolicy == null ? "" : rawPolicy.trim().toLowerCase(Locale.ROOT);

            if (SCAN_INDEX_POLICY_AUTO.equals(policy)) return null;
            if (SCAN_INDEX_POLICY_NEVER.equals(policy))
                return "policy [" + SCAN_INDEX_POLICY_NEVER + "]";

            // unset/blank and "allowlist" share the D6 default path;
            // anything else fails closed with an explicit reason so a
            // typo'd knob can never silently re-enable auto-creation
            if (!policy.isEmpty() && !SCAN_INDEX_POLICY_ALLOWLIST.equals(policy))
                return "unrecognized policy [" + rawPolicy.trim() + "] treated as [" + SCAN_INDEX_POLICY_NEVER + "]";

            String rawFields = environment.get(SCAN_INDEX_FIELDS_ENV_KEY);
            if (rawFields != null) {
                for (String entry : rawFields.split(",")) {
                    if (entry.trim().equals(timeField)) return null;
                }
            }

            return "policy [" + SCAN_INDEX_POLICY_ALLOWLIST + "] and [" + timeField +
                "] is not in [" + SCAN_INDEX_FIELDS_ENV_KEY + "]";
        }
        catch (Exception e) {
            // env access itself failed: fail closed — never create an
            // index on a policy that cannot be evaluated
            ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while evaluating " + SCAN_INDEX_POLICY_ENV_KEY + "/" + SCAN_INDEX_FIELDS_ENV_KEY +
                " for time field [" + timeField + "]; index creation skipped.", e);
            return "policy evaluation failed";
        }
    }

    // records the indexKey in warnedScanIndexSkips and returns true when
    // THIS call owns the one-time WARNING; an already-warned key returns
    // false, and a full bounded set returns true without recording so
    // the warning repeats rather than the map growing past its cap
    private boolean markScanIndexSkipWarned(
        String indexKey
    ) {
        if (this.warnedScanIndexSkips.contains(indexKey)) return false;

        int cacheMaxSize = performanceConfig().getScanIndexCacheMaxSize();
        if (cacheMaxSize >= 0 && this.warnedScanIndexSkips.size() >= cacheMaxSize) return true;

        this.warnedScanIndexSkips.add(indexKey);
        return true;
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

    // BINARY (GridFS)
    // the five binary endpoints of the universal domain (GridFS
    // Proposal A): caller-facing artifact ids live in the GridFS file's
    // metadata.artifactId (unique index ensured at bucket setup by
    // MongoCollectionFactory.getGridFSBucket); the GridFS ObjectId stays
    // the internal locator and every method resolves ?id through
    // Filters.eq("metadata.artifactId", id). Uploads and downloads are
    // streamed through GridFSUploadStream/GridFSDownloadStream — the
    // request InputStream is copied in BINARY_COPY_BUFFER_SIZE chunks so
    // RAM stays O(chunk), never O(payload); there is deliberately NO
    // Range support in v1
    private static final int BINARY_COPY_BUFFER_SIZE = 65536;

    @Override
    public ProcessingResult<String> placeBinaryArtifact(
        String dataBaseName,
        String collectionName,
        String artifactId,
        String contentType,
        String sha256,
        String metadataJson,
        boolean overwrite,
        Long contentLength,
        InputStream content
    ) {
        GridFSUploadStream uploadStream = null;
        try {
            if (artifactId == null || artifactId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            if (content == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [content] is null.");

            ProcessingResult<GridFSBucket> bucketResult = FACTORY.getGridFSBucket(dataBaseName, collectionName);
            if (!bucketResult.getSuccess()) return ProcessingResult.error(bucketResult.getLog());
            GridFSBucket bucket = bucketResult.getData();

            long maxBytes = performanceConfig().getBinaryMaxBytes();

            // cheap pre-check on the declared Content-Length before any
            // byte is streamed; the authoritative cap is enforced while
            // copying below because the header may be absent or wrong
            if (contentLength != null && contentLength > maxBytes)
                return ProcessingResult.error(LogStatus.ERROR,
                    "Binary artifact [" + artifactId + "] declared size [" + contentLength +
                    "] exceeds INFRA_PLANE_BINARY_MAX_BYTES [" + maxBytes + "].");

            GridFSFile existingFile = findBinaryFile(bucket, artifactId);
            if (existingFile != null) {
                if (!overwrite)
                    return ProcessingResult.error(LogStatus.WARNING,
                        "Binary artifact [" + artifactId + "] already exist.");

                // overwrite race (GridFS C9/F6): two concurrent
                // overwrite=true places can both pass this find and
                // both delete; arbitration is delegated to the unique
                // metadata.artifactId index ensured at bucket setup —
                // only one file document wins the insert on
                // uploadStream.close(), the loser's close throws a
                // duplicate-key error which the catch below converts
                // into an EXCEPTION result after abortQuietly discards
                // its partial upload. Wasted streamed bytes are the
                // accepted cost; no app-level lock is taken
                bucket.delete(existingFile.getId());
            }

            Document metadata = binaryMetadata(artifactId, collectionName, contentType, sha256, metadataJson);
            if (metadata == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [metadata] is not a valid JSON object.");

            uploadStream = bucket.openUploadStream(artifactId, new GridFSUploadOptions().metadata(metadata));

            byte[] buffer = new byte[BINARY_COPY_BUFFER_SIZE];
            long totalBytes = 0;
            int read;
            while ((read = content.read(buffer)) != -1) {
                totalBytes += read;
                if (totalBytes > maxBytes) {
                    uploadStream.abort();
                    uploadStream = null;
                    return ProcessingResult.error(LogStatus.ERROR,
                        "Binary artifact [" + artifactId + "] exceeds INFRA_PLANE_BINARY_MAX_BYTES [" + maxBytes + "].");
                }
                uploadStream.write(buffer, 0, read);
            }
            uploadStream.close();
            uploadStream = null;

            return ProcessingResult.success(LogStatus.INFO,
                "Binary artifact [" + artifactId + "] placed successfully.", artifactId);
        }
        catch (Exception e) {
            abortQuietly(uploadStream);
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while placing binary artifact [" + artifactId + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<BinaryArtifactDownload> fetchBinaryArtifact(
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (artifactId == null || artifactId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            ProcessingResult<GridFSBucket> bucketResult = FACTORY.getGridFSBucket(dataBaseName, collectionName);
            if (!bucketResult.getSuccess()) return ProcessingResult.error(bucketResult.getLog());
            GridFSBucket bucket = bucketResult.getData();

            GridFSFile file = findBinaryFile(bucket, artifactId);
            if (file == null)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No binary artifact found by id [" + artifactId + "] in collection [" + collectionName + "], in database [" + dataBaseName + "].");

            // EAGER stream resolution (GridFS C9/F6): openDownloadStream
            // runs HERE, before the result reaches the controller and
            // long before the 200 response commits — the driver resolves
            // the GridFS file document inside openDownloadStream, so a
            // delete/overwrite racing the find fails THIS call and
            // surfaces as a clean error result instead of a truncated
            // 200. The chunk cursor itself still opens lazily on the
            // first read inside StreamingResponseBody; a delete during
            // that active read is the documented residual — true
            // delete-during-read consistency would need GridFS revision
            // pinning or app-level read locks and is out of scope (the
            // controller logs mid-stream failures at EXCEPTION). The
            // download stream is handed to the caller unbuffered; the
            // servlet response owns closing it
            GridFSDownloadStream downloadStream = bucket.openDownloadStream(file.getId());

            String contentType = null;
            Document fileMetadata = file.getMetadata();
            if (fileMetadata != null)
                contentType = fileMetadata.getString("contentType");

            return ProcessingResult.success(LogStatus.INFO,
                "Binary artifact [" + artifactId + "] fetched successfully.",
                new BinaryArtifactDownload(artifactId, downloadStream, file.getLength(), contentType));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while fetching binary artifact [" + artifactId + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<Document> fetchBinaryArtifactMetadata(
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (artifactId == null || artifactId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            ProcessingResult<GridFSBucket> bucketResult = FACTORY.getGridFSBucket(dataBaseName, collectionName);
            if (!bucketResult.getSuccess()) return ProcessingResult.error(bucketResult.getLog());
            GridFSBucket bucket = bucketResult.getData();

            GridFSFile file = findBinaryFile(bucket, artifactId);
            if (file == null)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No binary artifact found by id [" + artifactId + "] in collection [" + collectionName + "], in database [" + dataBaseName + "].");

            // the GridFS file document shape minus any payload: internal
            // ObjectId locator plus length/chunkSize/uploadDate/metadata
            Document fileDocument = new Document()
                .append("_id", file.getId())
                .append("filename", file.getFilename())
                .append("length", file.getLength())
                .append("chunkSize", file.getChunkSize())
                .append("uploadDate", file.getUploadDate())
                .append("metadata", file.getMetadata());

            return ProcessingResult.success(LogStatus.INFO,
                "Binary artifact metadata [" + artifactId + "] fetched successfully.", fileDocument);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while fetching binary artifact metadata [" + artifactId + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<Boolean> checkBinaryArtifactExistence(
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (artifactId == null || artifactId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            ProcessingResult<GridFSBucket> bucketResult = FACTORY.getGridFSBucket(dataBaseName, collectionName);
            if (!bucketResult.getSuccess()) return ProcessingResult.error(bucketResult.getLog());
            GridFSBucket bucket = bucketResult.getData();

            boolean exists = findBinaryFile(bucket, artifactId) != null;
            return ProcessingResult.success(LogStatus.INFO,
                "Binary artifact existance checked by id successfully.", exists);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while checking binary artifact existance by id [" + artifactId + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<String> removeBinaryArtifact(
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (artifactId == null || artifactId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            ProcessingResult<GridFSBucket> bucketResult = FACTORY.getGridFSBucket(dataBaseName, collectionName);
            if (!bucketResult.getSuccess()) return ProcessingResult.error(bucketResult.getLog());
            GridFSBucket bucket = bucketResult.getData();

            GridFSFile file = findBinaryFile(bucket, artifactId);
            if (file == null)
                return ProcessingResult.error(LogStatus.WARNING,
                    "No binary artifact found by id [" + artifactId + "] in collection [" + collectionName + "], in database [" + dataBaseName + "].");

            // GridFS delete removes the file document and every chunk
            bucket.delete(file.getId());
            return ProcessingResult.success(LogStatus.INFO,
                "Binary artifact [" + artifactId + "] removed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while removing binary artifact [" + artifactId + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // OTHER
    // resolves the caller-facing artifact id to its GridFS file through
    // the metadata.artifactId locator; the unique index ensured at bucket
    // setup keeps this a single indexed lookup
    private GridFSFile findBinaryFile(
        GridFSBucket bucket,
        String artifactId
    ) {
        return bucket.find(eq("metadata.artifactId", artifactId)).first();
    }

    // builds the GridFS file metadata: caller-supplied JSON object fields
    // merged first, then the server-owned keys (artifactId,
    // collectionName, contentType, sha256) appended so a caller can never
    // override the locator contract; returns null on unparseable input
    private Document binaryMetadata(
        String artifactId,
        String collectionName,
        String contentType,
        String sha256,
        String metadataJson
    ) {
        try {
            Document metadata = new Document();

            if (metadataJson != null && !metadataJson.isEmpty()) {
                Document parsed = Document.parse(metadataJson);
                if (parsed == null) return null;
                metadata.putAll(parsed);
            }

            metadata.put("artifactId", artifactId);
            metadata.put("collectionName", collectionName);

            if (contentType != null && !contentType.isEmpty())
                metadata.put("contentType", contentType);

            if (sha256 != null && !sha256.isEmpty())
                metadata.put("sha256", sha256);

            return metadata;
        }
        catch (Exception e) {
            return null;
        }
    }

    private void abortQuietly(
        GridFSUploadStream uploadStream
    ) {
        try {
            if (uploadStream != null) uploadStream.abort();
        }
        catch (Exception ignored) {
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
