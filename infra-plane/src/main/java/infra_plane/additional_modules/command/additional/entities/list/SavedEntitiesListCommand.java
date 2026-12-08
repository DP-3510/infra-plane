package infra_plane.additional_modules.command.additional.entities.list;
// java
// mvn
// core
import core.interfaces.LxNonInteractiveCommandInt;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class SavedEntitiesListCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            new SavedServicesListCommand().processing();
            new SavedConfigsListCommand().processing();
            new SavedReportsListCommand().processing();
            new SavedTokensListCommand().processing();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [SavedEntitiesListCommand].", e);
        }
    }
}
