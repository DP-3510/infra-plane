package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.interfaces.configuration.LxWorkloadConfigurationInt;
import io.github.dp3510.core.interfaces.execution.LxTaskInt;
import io.github.dp3510.core.interfaces.execution.LxWorkloadInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// generic saved-entity reload workload for the core execution engine —
// one instance per SavedEntityStoreInt module (tokens, services,
// configs, reports), a definition not a thread: SavedEntitiesExecutor
// registers it once per engine and the engine calls fetchTasks() once
// per runWorkload, so the cached id set is snapshotted fresh on every
// run
public class SavedEntitiesReloadWorkload implements LxWorkloadInt {

    // VARIABLES
    private final SavedEntityStoreInt store;

    // CONSTRUCTORS
    public SavedEntitiesReloadWorkload(
        SavedEntityStoreInt store
    ) {
        this.store = store;
    }

    // GETTERS & SETTERS
    public SavedEntityStoreInt getStore() {
        return this.store;
    }

    // LxWorkloadInt
    @Override
    public String getWorkloadId() {
        // null-safe — validate()/fetchTasks() error paths call this
        // even when the store was never injected
        return "saved-" + (this.store == null ? "unknown" : this.store.getEntityKey()) + "-reload";
    }

    @Override
    public String getWorkloadName() {
        return (this.store == null ? "Saved entities" : this.store.getStoreName()) + " reload";
    }

    // VALIDATORS
    @Override
    public ProcessingResult<Boolean> validate() {
        try {
            if (this.store == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [store] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            return ProcessingResult.success(LogStatus.INFO, "Workload [" + getWorkloadId() + "] validated.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while validating workload [" + getWorkloadId() + "].", e);
        }
    }

    // LxWorkloadInt
    @Override
    public ProcessingResult<List<LxTaskInt>> fetchTasks() {
        try {
            if (this.store == null)
                return ProcessingResult.error(LogStatus.ERROR, "Workload has no saved entity store.");

            // snapshot once per run — the live keySet view must not leak
            // into the task, and a deterministic order keeps progress and
            // logs stable between runs
            List<String> entityIds = this.store.snapshotIds();
            Collections.sort(entityIds);

            List<LxTaskInt> tasks = new ArrayList<>();
            tasks.add(new SavedEntitiesReloadTask(this.store, entityIds));

            return ProcessingResult.success(LogStatus.INFO, "Reload tasks fetched for [" + entityIds.size() + "] " + this.store.getStoreName().toLowerCase() + ".", tasks);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching saved entities reload tasks.", e);
        }
    }

    @Override
    public LxWorkloadConfigurationInt getConfiguration() {
        return null;
    }
}
