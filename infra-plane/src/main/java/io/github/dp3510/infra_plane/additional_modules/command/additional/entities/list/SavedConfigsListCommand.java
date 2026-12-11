package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.Map;
import java.util.Set;
// mvn
// core
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

public class SavedConfigsListCommand extends SavedEntitiesListCommandBase {

    public SavedConfigsListCommand() {
        super("Saved configs", "SAVED_CONFIGS", "There are no saved configs in RAM.");
    }

    @Override
    protected Set<String> fetchSavedEntityIds() {
        return SavedConfigs.keySet();
    }

    @Override
    protected Map<String, Long> fetchLastActivity() {
        return SavedConfigs.lastActivityList();
    }
}
