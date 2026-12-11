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
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

public class ReloadSavedConfigsCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            SavedConfigs.reloadAll();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("TOTAL_ELEMENTS", SavedConfigs.keySet().size());
            outputRows.put("MESSAGE", "Saved configs were reloaded from the database.");

            Output.printSection("Reload saved configs", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [ReloadSavedConfigsCommand].", e);
        }
    }
}
