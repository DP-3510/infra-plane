package io.github.dp3510.infra_plane.repositories.interfaces;
// java
import java.util.List;
import java.util.HashMap;
// mvn
import org.bson.Document;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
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
    // WRITE
    public ProcessingResult<String> place(String dataBase, String collection, Document body);
    public ProcessingResult<String> placeMany(String dataBase, String collection, List<Document> bodies);
    
    public ProcessingResult<String> replaceById(String dataBase, String collection, Document body);
    public ProcessingResult<String> replaceManyById(String dataBase, String collection, List<Document> bodies);
    // DELETE
    public ProcessingResult<String> removeById(String dataBase, String collection, String id);
    public ProcessingResult<String> removeManyById(String dataBase, String collection, List<String> ids);
}
