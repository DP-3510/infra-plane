package bridge_db.repositories.interfaces;
// java
import java.util.List;
// spring
import org.bson.Document;
// core
import core.tools.debugging.ProcessingResult;
// own

public interface Universal_RepositoryInt {
    // GET
    public ProcessingResult<Boolean> checkExistanceById(String dataBase, String collection, String id);
    public ProcessingResult<Document> fetchById(String dataBase, String collection, String id);
    public ProcessingResult<List<Document>> fetchAll(String dataBase, String collection);

    // WRITE
    public ProcessingResult<String> place(String dataBase, String collection, Document body);
    public ProcessingResult<String> replaceById(String dataBase, String collection, Document body);

    // DELETE
    public ProcessingResult<String> removeById(String dataBase, String collection, String id);
}
