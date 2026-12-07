package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class PurgeSavedEntitiesCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            new PurgeSavedServicesCommand().processing();
            new PurgeSavedConfigsCommand().processing();
            new PurgeSavedReportsCommand().processing();
            new PurgeSavedTokensCommand().processing();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedEntitiesCommand].", e);
        }
    }
}
