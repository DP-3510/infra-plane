package io.github.dp3510.infra_plane.repositories.interfaces;
// java
import java.io.InputStream;
import java.util.List;
import java.util.HashMap;
// mvn
import org.bson.Document;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;

public interface Universal_RepositoryInt {
    // GET
    public ProcessingResult<Boolean> checkExistanceById(String dataBase, String collection, String id);
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(String dataBase, String collection, List<String> ids);

    public ProcessingResult<Document> fetchById(String dataBase, String collection, String id);
    public ProcessingResult<List<Document>> fetchManyById(String dataBase, String collection, List<String> ids);
    public ProcessingResult<TimeRangeIdsPage> fetchIdsByTimeRange(String dataBase, String collection, TimeRangeScanRequest request);
    public ProcessingResult<TimeRangeDocumentsPage> fetchDocsByTimeRange(String dataBase, String collection, TimeRangeScanRequest request);
    // countDocuments equivalent of the time-range scan: the SAME
    // gte(from)/lt(to) range filter and the same request validation;
    // limit/cursor are paging-only fields and do not narrow the count —
    // it always covers the whole [fromInclusive, toExclusive) window
    public ProcessingResult<Long> countByTimeRange(String dataBase, String collection, TimeRangeScanRequest request);
    // WRITE
    public ProcessingResult<String> place(String dataBase, String collection, Document body);
    public ProcessingResult<String> placeMany(String dataBase, String collection, List<Document> bodies);
    
    public ProcessingResult<String> replaceById(String dataBase, String collection, Document body);
    public ProcessingResult<String> replaceManyById(String dataBase, String collection, List<Document> bodies);
    // atomic single-round-trip writes (Proposal C): upsertById is
    // replaceOne({_id}, body, upsert=true); incrementField is
    // findOneAndUpdate({_id}, {$inc: {field: delta}}, upsert=true,
    // ReturnDocument.AFTER) returning the new field value — both fix the
    // exist→place/replace and read-modify-write TOCTOU races of the
    // two-call variants
    public ProcessingResult<String> upsertById(String dataBase, String collection, Document body);
    public ProcessingResult<Long> incrementField(String dataBase, String collection, String id, String field, Number delta);
    // COLLECTION PROVISIONING — idempotent createCollection; each indexSpecs
    // entry is {"keys": {...}, "name"?, "unique"?, "sparse"?,
    // "expireAfterSeconds"?} (see CreateCollectionRequest)
    public ProcessingResult<String> createCollection(String dataBase, String collection, List<Document> indexSpecs);
    // DELETE
    public ProcessingResult<String> removeById(String dataBase, String collection, String id);
    public ProcessingResult<String> removeManyById(String dataBase, String collection, List<String> ids);
    // BINARY — GridFS artifacts; the caller-facing artifactId lives in
    // file metadata (metadata.artifactId), the GridFS ObjectId is the
    // internal locator resolved by every method
    public ProcessingResult<String> placeBinaryArtifact(String dataBase, String collection, String artifactId, String contentType, String sha256, String metadataJson, boolean overwrite, Long contentLength, InputStream content);
    public ProcessingResult<BinaryArtifactDownload> fetchBinaryArtifact(String dataBase, String collection, String artifactId);
    public ProcessingResult<Document> fetchBinaryArtifactMetadata(String dataBase, String collection, String artifactId);
    public ProcessingResult<Boolean> checkBinaryArtifactExistence(String dataBase, String collection, String artifactId);
    public ProcessingResult<String> removeBinaryArtifact(String dataBase, String collection, String artifactId);
}
