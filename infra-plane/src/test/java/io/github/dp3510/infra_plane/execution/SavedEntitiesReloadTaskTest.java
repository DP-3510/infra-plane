package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.Arrays;
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.execution.ExecutionTestFakes.FakeCancellationToken;
import io.github.dp3510.infra_plane.execution.ExecutionTestFakes.FakeExecutionContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers SavedEntitiesReloadTask.processTask against a fake store and
// fake execution context — success path, per-item failure continue,
// cancellation checkpoints (before start and mid-loop) and empty input
public class SavedEntitiesReloadTaskTest {

    private static final String ENTITY_KEY = "testthings";
    private static final String METRIC_ITEMS = "saved-" + ENTITY_KEY + "-reload.items";
    private static final String METRIC_UNRESOLVED = "saved-" + ENTITY_KEY + "-reload.unresolved";
    private static final String METRIC_FETCH_DURATION = "saved-" + ENTITY_KEY + "-reload.fetch-nanos";

    private FakeSavedEntityStore store;

    @BeforeEach
    public void setUp(
    ) {
        this.store = new FakeSavedEntityStore(ENTITY_KEY, "Saved test things");
    }

    // TESTS
    @Test
    public void processTaskReloadsEveryCachedId(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");
        this.store.put("thing-c");

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a", "thing-b", "thing-c"));
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        assertEquals(3, this.store.size());
        assertEquals("refetched:thing-a", this.store.cachedValue("thing-a"));
        assertEquals("refetched:thing-b", this.store.cachedValue("thing-b"));
        assertEquals("refetched:thing-c", this.store.cachedValue("thing-c"));
        assertEquals(3L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
        assertEquals(0L, context.getMetricsHandle().counterValue(METRIC_UNRESOLVED));
        assertTrue(context.getMetricsHandle().durationCount(METRIC_FETCH_DURATION) > 0);
    }

    @Test
    public void processTaskContinuesAfterPerItemFailure(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");
        this.store.put("thing-c");

        this.store.failRefetchFor("thing-b");

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a", "thing-b", "thing-c"));
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        // the task itself still succeeds — per-item failure is a
        // WARNING-level partial outcome, never an engine task failure
        assertTrue(result.getSuccess());
        assertEquals(2, this.store.size());
        assertTrue(this.store.contains("thing-a"));
        assertFalse(this.store.contains("thing-b"));
        assertTrue(this.store.contains("thing-c"));
        assertEquals(3L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
        assertEquals(1L, context.getMetricsHandle().counterValue(METRIC_UNRESOLVED));
    }

    @Test
    public void processTaskHonorsCancellationBeforeStart(
    ) {
        this.store.put("thing-a");

        FakeCancellationToken token = new FakeCancellationToken();
        token.requestCancellation("test-cancel", false);

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a"));
        FakeExecutionContext context = new FakeExecutionContext(token);

        ProcessingResult<Boolean> result = task.processTask(context);

        assertFalse(result.getSuccess());
        // the checkpoint runs BEFORE the cache wipe — a cancelled run
        // must leave the saved entities untouched
        assertEquals(1, this.store.size());
        assertTrue(this.store.contains("thing-a"));
    }

    @Test
    public void processTaskHonorsCancellationMidLoop(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");
        this.store.put("thing-c");

        // checkpoint #1 = "saved-testthings-reload-start", #2 = first
        // item, #3 = second item -> cancel requested from the third
        // checkpoint on
        FakeCancellationToken token = new FakeCancellationToken();
        token.cancelAfterCheckpoints = 3;

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a", "thing-b", "thing-c"));
        FakeExecutionContext context = new FakeExecutionContext(token);

        ProcessingResult<Boolean> result = task.processTask(context);

        assertFalse(result.getSuccess());
        // the wipe already happened and the first item was reloaded
        assertEquals(1, this.store.size());
        assertTrue(this.store.contains("thing-a"));
    }

    @Test
    public void processTaskHandlesEmptyInput(
    ) {
        this.store.put("thing-a");

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, new ArrayList<>());
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        // an empty reload still clears the cache — same as reloadAll()
        assertEquals(0, this.store.size());
        assertEquals(0L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
    }

    @Test
    public void processTaskRejectsNullContext(
    ) {
        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a"));

        ProcessingResult<Boolean> result = task.processTask(null);

        assertFalse(result.getSuccess());
    }

    @Test
    public void processTaskRejectsMissingStoreOrSnapshot(
    ) {
        SavedEntitiesReloadTask noStore = new SavedEntitiesReloadTask(null, Arrays.asList("thing-a"));
        SavedEntitiesReloadTask noSnapshot = new SavedEntitiesReloadTask(this.store, null);
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        assertFalse(noStore.processTask(context).getSuccess());
        assertFalse(noSnapshot.processTask(context).getSuccess());
    }

    @Test
    public void validateRejectsMissingInputs(
    ) {
        assertFalse(new SavedEntitiesReloadTask(null, Arrays.asList("thing-a")).validate().getSuccess());
        assertFalse(new SavedEntitiesReloadTask(this.store, null).validate().getSuccess());
        assertNull(new SavedEntitiesReloadTask(null, null).validate().getData());
    }

    @Test
    public void taskExposesDerivedIds(
    ) {
        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a"));

        assertEquals("reload-saved-testthings", task.getTaskId());
        assertEquals(this.store, task.getStore());
        assertEquals(Arrays.asList("thing-a"), task.getEntityIds());
    }
}
