package bridge_db.repositories.interfaces;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
// own
import bridge_db.models.service_report.ServiceReport_Model;

public interface ServiceReports_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<ServiceReport_Model> fetchById(String id);
    public ProcessingResult<List<ServiceReport_Model>> fetchAll();
    // WRITE
    public ProcessingResult<String> place(ServiceReport_Model serviceReport);
    public ProcessingResult<String> replaceById(ServiceReport_Model serviceReport);
    // DELETE
    public ProcessingResult<String> removeById(String id);
}
