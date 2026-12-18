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
import io.github.dp3510.infra_plane.execution.SavedConfigsStoreAdapter;
import io.github.dp3510.infra_plane.execution.SavedEntitiesExecutor;
import io.github.dp3510.infra_plane.execution.SavedEntitiesPurgeResult;

public class PurgeSavedConfigsCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            // the purge runs as a core execution-engine workload — the
            // engine owns progress, cancellation and the honest outcome
            // contract; the purged count comes back through the run
            // result payload
            ProcessingResult<SavedEntitiesPurgeResult> purgeResult = SavedEntitiesExecutor.purge(SavedConfigsStoreAdapter.INSTANCE);

            if (!purgeResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to purge saved configs through the execution engine.");
                return;
            }

            SavedEntitiesPurgeResult purgeData = purgeResult.getData();

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("PURGED_ELEMENTS", purgeData.getPurgedElements());
            outputRows.put("WORKLOAD_RUN_ID", purgeData.getWorkloadRunId());
            outputRows.put("MESSAGE", "Saved configs were purged from RAM.");

            Output.printSection("Purge saved configs", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [PurgeSavedConfigsCommand].", e);
        }
    }
}
