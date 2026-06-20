package bridge_db.repositories.interfaces;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
// own
import bridge_db.models.config.Config_Model;

public interface Configs_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<Config_Model> fetchById(String id);
    public ProcessingResult<List<Config_Model>> fetchAll();
    // WRITE
    public ProcessingResult<String> place(Config_Model config);
    public ProcessingResult<String> replaceById(Config_Model config);

    // DELETE
    public ProcessingResult<String> removeById(String id);

}
