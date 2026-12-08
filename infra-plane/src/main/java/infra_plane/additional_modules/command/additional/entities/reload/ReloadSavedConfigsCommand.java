package infra_plane.additional_modules.command.additional.entities.reload;
// java
import java.util.LinkedHashMap;
// mvn
// core
import core.interfaces.LxCommandInt;
import core.tools.Output;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.tools.saved_entities.SavedConfigs;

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
