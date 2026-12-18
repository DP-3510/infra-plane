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
import io.github.dp3510.infra_plane.execution.SavedEntitiesExecutor;
import io.github.dp3510.infra_plane.execution.SavedServiceReportsStoreAdapter;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;

public class ReloadSavedReportsCommand implements LxCommandInt {

    @Override
    public void processing() {
        try {
            // the reload runs as a core execution-engine workload —
            // progress bars, cancellation token and metrics come from
            // the engine, per-item failures are handled inside the task
            ProcessingResult<String> reloadResult = SavedEntitiesExecutor.reload(SavedServiceReportsStoreAdapter.INSTANCE);

            if (!reloadResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to reload saved reports through the execution engine.");
                return;
            }

            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("TOTAL_ELEMENTS", SavedServiceReports.keySet().size());
            outputRows.put("WORKLOAD_RUN_ID", reloadResult.getData());
            outputRows.put("MESSAGE", "Saved reports were reloaded from the database.");

            Output.printSection("Reload saved reports", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [ReloadSavedReportsCommand].", e);
        }
    }
}
