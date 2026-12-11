package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.purge;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

public class PurgeSavedTokensCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            int totalElements = SavedTokens.keySet().size();
            SavedTokens.deleteAll();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("PURGED_ELEMENTS", totalElements);
            outputRows.put("MESSAGE", "Saved tokens were purged from RAM.");

            Output.printSection("Purge saved tokens", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedTokensCommand].", e);
        }
    }
}
