package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.Map;
import java.util.Set;
// mvn
// core
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;

public class SavedReportsListCommand extends SavedEntitiesListCommandBase {

    public SavedReportsListCommand() {
        super("Saved reports", "SAVED_REPORTS", "There are no saved reports in RAM.");
    }

    @Override
    protected Set<String> fetchSavedEntityIds() {
        return SavedServiceReports.keySet();
    }

    @Override
    protected Map<String, Long> fetchLastActivity() {
        return SavedServiceReports.lastActivityList();
    }
}
