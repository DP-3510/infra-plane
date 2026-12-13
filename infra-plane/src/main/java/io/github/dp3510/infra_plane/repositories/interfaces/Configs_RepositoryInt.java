package io.github.dp3510.infra_plane.repositories.interfaces;
// java
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;

public interface Configs_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<Config_Model> fetchById(String id);
    // WRITE
    public ProcessingResult<String> place(Config_Model config);
    public ProcessingResult<String> replaceById(Config_Model config);
    // DELETE
    public ProcessingResult<String> removeById(String id);
}
