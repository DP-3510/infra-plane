package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.reload;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.LxCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

public class ReloadSavedTokensCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            SavedTokens.reloadAll();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("TOTAL_ELEMENTS", SavedTokens.keySet().size());
            outputRows.put("MESSAGE", "Saved tokens were reloaded from the database.");

            Output.printSection("Reload saved tokens", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [ReloadSavedTokensCommand].", e);
        }
    }
}
