package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class ReloadSavedEntitiesCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            new ReloadSavedServicesCommand().processing();
            new ReloadSavedConfigsCommand().processing();
            new ReloadSavedReportsCommand().processing();
            new ReloadSavedTokensCommand().processing();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [ReloadSavedEntitiesCommand].", e);
        }
    }
}
