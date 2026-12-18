package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.configuration.LxTaskConfigurationInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationTokenInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionContextInt;
import io.github.dp3510.core.interfaces.execution.LxTaskInt;
import io.github.dp3510.core.interfaces.execution.LxTaskProcessorInt;
import io.github.dp3510.core.interfaces.progress.LxProgressControllerInt;
import io.github.dp3510.core.interfaces.progress.LxProgressSessionInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// single-task body of a saved-entity reload workload — mirrors the
// previous Saved*.reloadAll() loop semantics for any SavedEntityStoreInt:
// wipe the cache, then re-fetch every snapshotted id; a per-item fetch
// failure is logged and the loop continues (engine-level FAIL_FAST
// never sees it because the task itself only fails on cancellation or
// an internal error)
public class SavedEntitiesReloadTask implements LxTaskInt, LxTaskProcessorInt {

    // CONSTANTS
    // item-bar updates are throttled like the engine's per-cycle bars —
    // every session update emits a log line, hot loops must not flood
    private static final long ITEM_PROGRESS_UPDATE_INTERVAL_NANOS = 250L * 1000L * 1000L;

    // VARIABLES
    private final SavedEntityStoreInt store;
    private final List<String> entityIds;

    // CONSTRUCTORS
    public SavedEntitiesReloadTask(
        SavedEntityStoreInt store,
        List<String> entityIds
    ) {
        this.store = store;
        this.entityIds = entityIds == null ? null : new ArrayList<>(entityIds);
    }

    // GETTERS & SETTERS
    public SavedEntityStoreInt getStore() {
        return this.store;
    }

    public List<String> getEntityIds() {
        return this.entityIds;
    }

    // VALIDATORS
    @Override
    public ProcessingResult<Boolean> validate() {
        try {
            if (this.store == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [store] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            if (this.entityIds == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [entityIds] is null.");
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
        return "reload-saved-" + (this.store == null ? "unknown" : this.store.getEntityKey());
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
        LxProgressSessionInt itemProgress = null;

        try {
            if (context == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [context] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");
            }

            if (this.store == null || this.entityIds == null)
                return ProcessingResult.error(LogStatus.ERROR, "Task [" + getTaskId() + "] has no saved entity store or id snapshot.");

            LxCancellationTokenInt cancellationToken = context.getTaskCancellationToken();
            String entityLabel = this.store.getStoreName().toLowerCase();

            // checkpoint BEFORE the cache wipe — a pre-cancelled run must
            // never delete the saved entities it was asked to reload
            if (cancellationToken != null && !cancellationToken.checkpoint("saved-" + this.store.getEntityKey() + "-reload-start"))
                return ProcessingResult.error(LogStatus.WARNING, entityLabel + " reload cancelled before start.");

            // nested item bar under the engine task session — NULLABLE per
            // contract, skipped entirely when the engine gave no session
            itemProgress = startItemProgress(context);

            long itemsProcessed = 0L;
            long itemsUnresolved = 0L;
            long lastProgressUpdateNanos = System.nanoTime();

            // data reload — same order as the previous reloadAll loop:
            // wipe first, then re-add every id that still resolves
            this.store.wipe();

            for (int i = 0; i < this.entityIds.size(); i++) {
                String entityId = this.entityIds.get(i);

                if (cancellationToken != null && !cancellationToken.checkpoint("saved-" + this.store.getEntityKey() + "-reload-item")) {
                    completeItemProgress(itemProgress, true);
                    return ProcessingResult.error(LogStatus.WARNING, entityLabel + " reload cancelled at item [" + i + " of " + this.entityIds.size() + "].");
                }

                long fetchStartedAtNanos = System.nanoTime();
                boolean resolved = this.store.refetchItem(entityId);
                recordFetchDuration(context, System.nanoTime() - fetchStartedAtNanos);

                if (!resolved) {
                    // per-item failure = log + continue: the repository
                    // layer already logged the concrete reason when it
                    // had one; the unresolved counter keeps it visible
                    itemsUnresolved++;
                }
                else {
                    itemsProcessed++;
                }

                if (context.getMetrics() != null)
                    context.getMetrics().incrementCounter(metricsName("items"), 1L);

                // throttled bar update — every session call emits a log
                // line, so per-item advanceStep would flood the console
                long nowNanos = System.nanoTime();
                if (itemProgress != null && nowNanos - lastProgressUpdateNanos >= ITEM_PROGRESS_UPDATE_INTERVAL_NANOS) {
                    itemProgress.updateSteps(i + 1L);
                    lastProgressUpdateNanos = nowNanos;
                }
            }

            if (itemProgress != null)
                itemProgress.updateSteps(this.entityIds.size());

            // the bar completed either way — unresolved items are a
            // WARNING-level partial outcome, not a task failure
            completeItemProgress(itemProgress, false);

            if (context.getMetrics() != null && itemsUnresolved > 0L)
                context.getMetrics().incrementCounter(metricsName("unresolved"), itemsUnresolved);

            if (itemsUnresolved > 0L)
                return ProcessingResult.success(LogStatus.WARNING, entityLabel + " reload finished with [" + itemsUnresolved + "] unresolved entities.", true);

            return ProcessingResult.success(LogStatus.INFO, entityLabel + " reload finished for [" + itemsProcessed + "] entities.", true);
        }
        catch (Exception e) {
            // an escaped exception must not leak the live item bar
            failItemProgress(itemProgress);
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing task [" + getTaskId() + "].", e);
        }
    }

    // TOOLS
    private String metricsName(
        String suffix
    ) {
        return "saved-" + this.store.getEntityKey() + "-reload." + suffix;
    }

    private LxProgressSessionInt startItemProgress(
        LxExecutionContextInt context
    ) {
        try {
            if (context.getTaskProgress() == null)
                return null;

            if (this.entityIds.isEmpty())
                return null;

            ModuleManager.initTerminalProgressController();
            LxProgressControllerInt progressController = ModuleManager.getTerminalProgressController();

            if (progressController == null)
                return null;

            ProcessingResult<LxProgressSessionInt> progressResult = progressController.startStepProgress(
                "saved-" + this.store.getEntityKey() + "-reload-items",
                this.entityIds.size(),
                "Reloading [" + this.entityIds.size() + "] " + this.store.getStoreName().toLowerCase() + ";",
                context.getTaskProgress()
            );

            if (!progressResult.getSuccess())
                return null;

            return progressResult.getData();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting saved entities reload progress session.", e);
            return null;
        }
    }

    private void completeItemProgress(
        LxProgressSessionInt itemProgress,
        boolean interrupted
    ) {
        try {
            if (itemProgress == null)
                return;

            if (interrupted)
                itemProgress.completeInterrupted();
            else
                itemProgress.complete();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while completing saved entities reload progress session.", e);
        }
    }

    private void failItemProgress(
        LxProgressSessionInt itemProgress
    ) {
        try {
            if (itemProgress == null)
                return;

            itemProgress.completeFailed();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while failing saved entities reload progress session.", e);
        }
    }

    private void recordFetchDuration(
        LxExecutionContextInt context,
        long durationNanos
    ) {
        try {
            if (context.getMetrics() == null)
                return;

            context.getMetrics().recordDurationNanos(metricsName("fetch-nanos"), durationNanos);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while recording saved entities reload fetch duration.", e);
        }
    }
}
