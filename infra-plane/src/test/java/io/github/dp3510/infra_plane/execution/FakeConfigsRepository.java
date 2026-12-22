package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;

// in-memory Configs_RepositoryInt for saved-entities adapter tests —
// fetchById resolves ids present in the backing map
public class FakeConfigsRepository implements Configs_RepositoryInt {

    // VARIABLES
    private final Map<String, Config_Model> configs = new HashMap<>();

    // CONSTRUCTORS
    public FakeConfigsRepository(

    ) {
    }

    // CONFIGS_REPOSITORY_INT
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            return ProcessingResult.success(LogStatus.INFO, "Checked config existence [" + id + "].", this.configs.containsKey(id));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking config existence.", e);
        }
    }

    @Override
    public ProcessingResult<Config_Model> fetchById(
        String id
    ) {
        try {
            Config_Model config = this.configs.get(id);

            if (config == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config [" + id + "] does not exist.");

            return ProcessingResult.success(LogStatus.INFO, "Config [" + id + "] fetched.", config);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config.", e);
        }
    }

    @Override
    public ProcessingResult<List<Config_Model>> fetchByIds(
        List<String> ids
    ) {
        try {
            List<Config_Model> found = new ArrayList<>();

            if (ids != null) {
                for (String id : ids) {
                    Config_Model config = this.configs.get(id);

                    if (config != null)
                        found.add(config);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Configs fetched by ids.", found);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching configs by ids.", e);
        }
    }

    @Override
    public ProcessingResult<String> place(
        Config_Model config
    ) {
        try {
            if (config == null || config.getId() == null)
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

            this.configs.put(config.getId(), config);
            return ProcessingResult.success(LogStatus.INFO, "Config placed.", config.getId());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config.", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Config_Model config
    ) {
        return place(config);
    }

    @Override
    public ProcessingResult<String> removeById(
        String id
    ) {
        try {
            this.configs.remove(id);
            return ProcessingResult.success(LogStatus.INFO, "Config removed.", id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config.", e);
        }
    }

    // TOOLS
    public void putConfig(
        String id
    ) {
        Config_Model config = new Config_Model();
        config.setId(id);
        this.configs.put(id, config);
    }
}
