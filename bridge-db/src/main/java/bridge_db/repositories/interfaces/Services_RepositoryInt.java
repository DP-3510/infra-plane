package bridge_db.repositories.interfaces;

import core.tools.debugging.ProcessingResult;
import bridge_db.models.service.Service_Model;


public interface Services_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<Service_Model> fetchById(String id);

    // WRITE
    public ProcessingResult<String> place(Service_Model service);
    public ProcessingResult<String> replaceById(Service_Model service);

    // DELETE
    public ProcessingResult<String> removeById(String id);

}
