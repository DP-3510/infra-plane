package io.github.dp3510.infra_plane.commands.entities.reload;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.execution.SavedConfigsStoreAdapter;
import io.github.dp3510.infra_plane.execution.SavedEntitiesExecutor;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

public class ReloadSavedConfigsCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            // the reload runs as a core execution-engine workload —
            // progress bars, cancellation token and metrics come from
            // the engine, per-item failures are handled inside the task
            ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(SavedConfigsStoreAdapter.INSTANCE);

            if (!reloadResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload saved configs through the execution engine.");
                return;
            }

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("TOTAL_ELEMENTS", SavedConfigs.keySet().size());
            outputRows.put("WORKLOAD_RUN_ID", reloadResult.getData());
            outputRows.put("MESSAGE", "Saved configs were reloaded from the database.");

            Output.printSection("Reload saved configs", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [ReloadSavedConfigsCommand].", e);
        }
    }
}
