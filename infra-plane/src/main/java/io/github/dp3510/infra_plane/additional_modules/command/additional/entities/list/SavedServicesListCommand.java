package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.Map;
import java.util.Set;
// mvn
// core
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

public class SavedServicesListCommand extends SavedEntitiesListCommandBase {

    public SavedServicesListCommand() {
        super("Saved services", "SAVED_SERVICES", "There are no saved services in RAM.");
    }

    @Override
    protected Set<String> fetchSavedEntityIds() {
        return SavedServices.keySet();
    }

    @Override
    protected Map<String, Long> fetchLastActivity() {
        return SavedServices.lastActivityList();
    }
}
