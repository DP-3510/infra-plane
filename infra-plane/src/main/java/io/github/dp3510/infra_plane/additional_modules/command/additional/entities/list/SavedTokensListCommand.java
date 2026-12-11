package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.Map;
import java.util.Set;
// mvn
// core
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

public class SavedTokensListCommand extends SavedEntitiesListCommandBase {

    public SavedTokensListCommand() {
        super("Saved tokens", "SAVED_TOKENS", "There are no saved tokens in RAM.");
    }

    @Override
    protected Set<String> fetchSavedEntityIds() {
        return SavedTokens.keySet();
    }

    @Override
    protected Map<String, Long> fetchLastActivity() {
        return SavedTokens.lastActivityList();
    }
}
