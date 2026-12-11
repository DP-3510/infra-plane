package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class PurgeSavedEntitiesCommand implements LxNonInteractiveCommandInt {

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
