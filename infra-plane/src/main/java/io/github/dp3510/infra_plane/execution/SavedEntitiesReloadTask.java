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
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;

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
    // explicit chunk size override for tests; <= 0 resolves
    // INFRA_PLANE_UNIVERSAL_BATCH_SIZE lazily at run time so a module
    // registered after construction is still honored
    private final int batchSize;

    // CONSTRUCTORS
    public SavedEntitiesReloadTask(
        SavedEntityStoreInt store,
        List<String> entityIds
    ) {
        this(store, entityIds, 0);
    }

    public SavedEntitiesReloadTask(
        SavedEntityStoreInt store,
        List<String> entityIds,
        int batchSize
    ) {
        this.store = store;
        this.entityIds = entityIds == null ? null : new ArrayList<>(entityIds);
        this.batchSize = batchSize;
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
            // wipe first, then re-add every id that still resolves; ids
            // are refetched in chunks so the store seam issues
            // ceil(N/batch) repository round-trips instead of N
            // sequential find().first() calls (st-15b, P5/F5), with a
            // cancellation checkpoint and a throttled progress update
            // per chunk
            this.store.wipe();

            int batchSize = resolveBatchSize();
            int totalIds = this.entityIds.size();

            for (int chunkStart = 0; chunkStart < totalIds; chunkStart += batchSize) {
                int chunkEnd = Math.min(chunkStart + batchSize, totalIds);
                List<String> chunkIds = this.entityIds.subList(chunkStart, chunkEnd);

                if (cancellationToken != null && !cancellationToken.checkpoint("saved-" + this.store.getEntityKey() + "-reload-chunk")) {
                    completeItemProgress(itemProgress, true);
                    return ProcessingResult.error(LogStatus.WARNING, entityLabel + " reload cancelled at chunk [" + chunkStart + " of " + totalIds + "].");
                }

                long fetchStartedAtNanos = System.nanoTime();
                int resolvedInChunk = this.store.refetchItems(chunkIds);
                recordFetchDuration(context, System.nanoTime() - fetchStartedAtNanos);

                // defensive clamp — a store must never report more
                // resolved ids than it was given; a negative count is
                // equally impossible and would corrupt the counters
                if (resolvedInChunk < 0)
                    resolvedInChunk = 0;
                if (resolvedInChunk > chunkIds.size())
                    resolvedInChunk = chunkIds.size();

                // per-chunk failure = unresolved ids counted + loop
                // continues: the store seam already logged the concrete
                // reason when it had one (repository layer logs, failed
                // batch results surface as 0 resolved)
                itemsProcessed += resolvedInChunk;
                itemsUnresolved += chunkIds.size() - resolvedInChunk;

                if (context.getMetrics() != null)
                    context.getMetrics().incrementCounter(metricsName("items"), (long) chunkIds.size());

                // throttled bar update — every session call emits a log
                // line, so per-chunk advanceStep would flood the console
                long nowNanos = System.nanoTime();
                if (itemProgress != null && nowNanos - lastProgressUpdateNanos >= ITEM_PROGRESS_UPDATE_INTERVAL_NANOS) {
                    itemProgress.updateSteps(chunkEnd);
                    lastProgressUpdateNanos = nowNanos;
                }
            }

            // checkpoint after the LAST chunk too — a cancellation that
            // arrived during the final batch fetch must still be honored
            // before the run reports success; the per-chunk checkpoints
            // above only cover fetches that have a successor chunk
            if (cancellationToken != null && !cancellationToken.checkpoint("saved-" + this.store.getEntityKey() + "-reload-finish")) {
                completeItemProgress(itemProgress, true);
                return ProcessingResult.error(LogStatus.WARNING, entityLabel + " reload cancelled after the last chunk.");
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

    // effective chunk size: the explicit constructor override wins;
    // otherwise INFRA_PLANE_UNIVERSAL_BATCH_SIZE resolved lazily (the
    // same knob the repository fetchByIds impls chunk by, so task
    // chunks and repository chunks stay aligned); a non-positive
    // resolved value degrades to single-id chunks rather than risking
    // an infinite loop — the repository seam rejects a non-positive
    // batch size on its own, so every id would surface unresolved
    // either way, but the task still terminates honestly
    private int resolveBatchSize(
    ) {
        if (this.batchSize > 0)
            return this.batchSize;

        int resolved = InfraPlanePerformanceModule.resolve().getUniversalBatchSize();
        return resolved > 0 ? resolved : 1;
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
