package io.github.dp3510.infra_plane.commands.status;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;

public class InfraPlanePerformanceStatsCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();

            InfraPlanePerformanceModule module = ModuleManager.getModule(InfraPlanePerformanceModule.class);

            if (module == null) {
                outputRows.put("REGISTRATION", "NOT_REGISTERED");
                Output.printSection("Infra-plane performance stats", outputRows);
                return;
            }

            outputRows.put("REGISTRATION", "REGISTERED");
            outputRows.put("ARE_SET", module.getAreSet());
            outputRows.put("SAVED_ENTITIES_IDLE_TTL_MS", module.getSavedEntitiesIdleTtlMs());
            outputRows.put("SAVED_ENTITIES_MAX_SIZE", module.getSavedEntitiesMaxSize());
            outputRows.put("UNIVERSAL_BATCH_SIZE", module.getUniversalBatchSize());
            outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize());
            outputRows.put("BINARY_MAX_BYTES", module.getBinaryMaxBytes());

            Output.printSection("Infra-plane performance stats", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [InfraPlanePerformanceStatsCommand].", e);
        }
    }
}
