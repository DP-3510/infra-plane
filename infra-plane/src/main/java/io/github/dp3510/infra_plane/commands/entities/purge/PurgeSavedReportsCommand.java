package io.github.dp3510.infra_plane.commands.entities.purge;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.execution.SavedEntitiesExecutor;
import io.github.dp3510.infra_plane.execution.SavedEntitiesPurgeResult;
import io.github.dp3510.infra_plane.execution.SavedServiceReportsStoreAdapter;

public class PurgeSavedReportsCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            // the purge runs as a core execution-engine workload — the
            // engine owns progress, cancellation and the honest outcome
            // contract; the purged count comes back through the run
            // result payload
            ProcessingResult<SavedEntitiesPurgeResult> purgeResult = SavedEntitiesExecutor.purge(SavedServiceReportsStoreAdapter.INSTANCE);

            if (!purgeResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to purge saved reports through the execution engine.");
                return;
            }

            SavedEntitiesPurgeResult purgeData = purgeResult.getData();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("PURGED_ELEMENTS", purgeData.getPurgedElements());
            outputRows.put("WORKLOAD_RUN_ID", purgeData.getWorkloadRunId());
            outputRows.put("MESSAGE", "Saved reports were purged from RAM.");

            Output.printSection("Purge saved reports", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedReportsCommand].", e);
        }
    }
}
