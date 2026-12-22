package io.github.dp3510.infra_plane.repositories.interfaces;
// java
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;

public interface Configs_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<Config_Model> fetchById(String id);
    // batch fetch (st-15a): chunked Filters.in("_id", ...) reads by
    // INFRA_PLANE_UNIVERSAL_BATCH_SIZE — ids that resolve to no document
    // are simply absent from the returned list, never an error
    public ProcessingResult<List<Config_Model>> fetchByIds(List<String> ids);
    // WRITE
    public ProcessingResult<String> place(Config_Model config);
    public ProcessingResult<String> replaceById(Config_Model config);
    // DELETE
    public ProcessingResult<String> removeById(String id);
}
