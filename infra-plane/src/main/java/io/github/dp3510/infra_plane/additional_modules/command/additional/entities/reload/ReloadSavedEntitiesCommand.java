package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxCommandInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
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
