package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
// mvn
// core
import io.github.dp3510.core.interfaces.configuration.LxWorkloadConfigurationInt;
import io.github.dp3510.core.interfaces.execution.LxTaskInt;
import io.github.dp3510.core.interfaces.execution.LxWorkloadInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// generic saved-entity purge workload for the core execution engine —
// one instance per SavedEntityStoreInt module, registered once per
// engine by SavedEntitiesExecutor. The single task wipes the whole
// cache; the purged count travels back through the per-run AtomicLong
// channel because WorkloadRunResult carries no payload — fetchTasks()
// resets the channel on every run so a stale count can never leak
// into a later purge
public class SavedEntitiesPurgeWorkload implements LxWorkloadInt {

    // CONSTANTS
    private static final long NO_PURGE_RECORDED = -1L;

    // VARIABLES
    private final SavedEntityStoreInt store;
    private volatile AtomicLong lastPurgedCount = new AtomicLong(NO_PURGE_RECORDED);

    // CONSTRUCTORS
    public SavedEntitiesPurgeWorkload(
        SavedEntityStoreInt store
    ) {
        this.store = store;
    }

    // GETTERS & SETTERS
    public SavedEntityStoreInt getStore() {
        return this.store;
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
    public String getWorkloadId() {
        // null-safe — validate()/fetchTasks() error paths call this
        // even when the store was never injected
        return "saved-" + (this.store == null ? "unknown" : this.store.getEntityKey()) + "-purge";
    }

    @Override
    public String getWorkloadName() {
        return (this.store == null ? "Saved entities" : this.store.getStoreName()) + " purge";
    }

    @Override
    public ProcessingResult<List<LxTaskInt>> fetchTasks() {
        try {
            if (this.store == null)
                return ProcessingResult.error(LogStatus.ERROR, "Workload has no saved entity store.");

            // fresh count channel per run — the task writes the purged
            // count here and the executor reads it after COMPLETED
            AtomicLong runCount = new AtomicLong(NO_PURGE_RECORDED);
            this.lastPurgedCount = runCount;

            List<LxTaskInt> tasks = new ArrayList<>();
            tasks.add(new SavedEntitiesPurgeTask(this.store, runCount));

            return ProcessingResult.success(LogStatus.INFO, "Purge task fetched for " + this.store.getStoreName().toLowerCase() + ".", tasks);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching saved entities purge tasks.", e);
        }
    }

    @Override
    public LxWorkloadConfigurationInt getConfiguration() {
        return null;
    }

    // OTHER — read by SavedEntitiesExecutor after a COMPLETED run;
    // -1 means the run never recorded a count (cancelled/failed run or
    // a fetchTasks that never ran)
    public long fetchLastPurgedCount() {
        return this.lastPurgedCount.get();
    }
}
