package infra_plane.additional_modules.command.additional.entities.purge;
// java
import java.util.LinkedHashMap;
// mvn
// core
import core.interfaces.LxCommandInt;
import core.tools.Output;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.tools.saved_entities.SavedServices;

public class PurgeSavedServicesCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            int totalElements = SavedServices.keySet().size();
            SavedServices.deleteAll();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("PURGED_ELEMENTS", totalElements);
            outputRows.put("MESSAGE", "Saved services were purged from RAM.");

            Output.printSection("Purge saved services", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedServicesCommand].", e);
        }
    }
}
