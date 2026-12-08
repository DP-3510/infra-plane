package infra_plane.additional_modules.command.additional.entities.purge;
// java
import java.util.LinkedHashMap;
// mvn
// core
import core.interfaces.LxNonInteractiveCommandInt;
import core.tools.Output;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.tools.saved_entities.SavedConfigs;

public class PurgeSavedConfigsCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            int totalElements = SavedConfigs.keySet().size();
            SavedConfigs.deleteAll();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("PURGED_ELEMENTS", totalElements);
            outputRows.put("MESSAGE", "Saved configs were purged from RAM.");

            Output.printSection("Purge saved configs", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedConfigsCommand].", e);
        }
    }
}
