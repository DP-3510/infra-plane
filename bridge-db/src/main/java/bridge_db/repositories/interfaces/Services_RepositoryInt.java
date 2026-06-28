package bridge_db.repositories.interfaces;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
// own
import bridge_db.models.service.Service_Model;

public interface Services_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<Service_Model> fetchById(String id);
    public ProcessingResult<List<Service_Model>> fetchAll();
    // WRITE
    public ProcessingResult<String> place(Service_Model service);
    public ProcessingResult<String> replaceById(Service_Model service);
    // DELETE
    public ProcessingResult<String> removeById(String id);
}
