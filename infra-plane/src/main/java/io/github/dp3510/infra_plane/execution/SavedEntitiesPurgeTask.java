package io.github.dp3510.infra_plane.execution;
// java
import java.util.concurrent.atomic.AtomicLong;
// mvn
// core
import io.github.dp3510.core.interfaces.configuration.LxTaskConfigurationInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationTokenInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionContextInt;
import io.github.dp3510.core.interfaces.execution.LxTaskInt;
import io.github.dp3510.core.interfaces.execution.LxTaskProcessorInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// single-task body of a saved-entity purge workload — mirrors the
// previous pg-* command semantics: count the cached entries, wipe the
// whole cache, report the count through the per-run AtomicLong channel
// (WorkloadRunResult carries no payload). The wipe is one O(n) map
// clear delegated to the store, so no nested item bar is needed — the
// engine task-level session already covers the observable action
public class SavedEntitiesPurgeTask implements LxTaskInt, LxTaskProcessorInt {

    // VARIABLES
    private final SavedEntityStoreInt store;
    private final AtomicLong purgedCount;

    // CONSTRUCTORS
    public SavedEntitiesPurgeTask(
        SavedEntityStoreInt store,
        AtomicLong purgedCount
    ) {
        this.store = store;
        this.purgedCount = purgedCount;
    }

    // GETTERS & SETTERS
    public SavedEntityStoreInt getStore() {
        return this.store;
    }

    public AtomicLong getPurgedCount() {
        return this.purgedCount;
    }

    // VALIDATORS
    @Override
    public ProcessingResult<Boolean> validate() {
        try {
            if (this.store == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [store] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            if (this.purgedCount == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [purgedCount] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            return ProcessingResult.success(LogStatus.INFO, "Task [" + getTaskId() + "] validated.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while validating task [" + getTaskId() + "].", e);
        }
    }

    // LxTaskInt
    @Override
    public String getTaskId() {
        // null-safe — validate()/processTask() error paths call this
        // even when the store was never injected
        return "purge-saved-" + (this.store == null ? "unknown" : this.store.getEntityKey());
    }

    @Override
    public LxTaskConfigurationInt getConfiguration() {
        return null;
    }

    // LxTaskProcessorInt
    @Override
    public ProcessingResult<Boolean> processTask(
        LxExecutionContextInt context
    ) {
        try {
            if (context == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [context] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            if (this.store == null || this.purgedCount == null)
                return ProcessingResult.error(LogStatus.ERROR, "Task [" + getTaskId() + "] has no saved entity store or count channel.");

            LxCancellationTokenInt cancellationToken = context.getTaskCancellationToken();
            String entityLabel = this.store.getStoreName().toLowerCase();

            // checkpoint BEFORE the wipe — a pre-cancelled purge must
            // never delete the saved entities it was asked to keep
            if (cancellationToken != null && !cancellationToken.checkpoint("saved-" + this.store.getEntityKey() + "-purge-start"))
                return ProcessingResult.error(LogStatus.WARNING, entityLabel + " purge cancelled before start.");

            long purged = this.store.purge();
            this.purgedCount.set(purged);

            if (context.getMetrics() != null)
                context.getMetrics().incrementCounter("saved-" + this.store.getEntityKey() + "-purge.items", purged);

            return ProcessingResult.success(LogStatus.INFO, entityLabel + " purge finished for [" + purged + "] entities.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing task [" + getTaskId() + "].", e);
        }
    }
}
