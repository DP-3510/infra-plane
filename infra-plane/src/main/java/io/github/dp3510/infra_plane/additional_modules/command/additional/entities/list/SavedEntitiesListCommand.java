package io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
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
