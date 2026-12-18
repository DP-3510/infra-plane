package io.github.dp3510.infra_plane.execution;
// java
import java.util.concurrent.atomic.AtomicLong;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers SavedEntitiesPurgeTask.processTask — count-then-wipe
// semantics, the per-run count channel, cancellation before the wipe
// and empty input
public class SavedEntitiesPurgeTaskTest {

    private static final String ENTITY_KEY = "testthings";
    private static final String METRIC_ITEMS = "saved-" + ENTITY_KEY + "-purge.items";

    private FakeSavedEntityStore store;

    @BeforeEach
    public void setUp(
    ) {
        this.store = new FakeSavedEntityStore(ENTITY_KEY, "Saved test things");
    }

    // TESTS
    @Test
    public void processTaskPurgesEveryCachedEntry(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");
        this.store.put("thing-c");

        AtomicLong purgedCount = new AtomicLong(-1L);
        SavedEntitiesPurgeTask task = new SavedEntitiesPurgeTask(this.store, purgedCount);
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        assertEquals(0, this.store.size());
        assertEquals(3L, purgedCount.get());
        assertEquals(3L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
    }

    @Test
    public void processTaskHonorsCancellationBeforeWipe(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");

        FakeCancellationToken token = new FakeCancellationToken();
        token.requestCancellation("test-cancel", false);

        AtomicLong purgedCount = new AtomicLong(-1L);
        SavedEntitiesPurgeTask task = new SavedEntitiesPurgeTask(this.store, purgedCount);
        FakeExecutionContext context = new FakeExecutionContext(token);

        ProcessingResult<Boolean> result = task.processTask(context);

        assertFalse(result.getSuccess());
        // the checkpoint runs BEFORE the wipe — a cancelled purge must
        // leave the saved entities untouched and record no count
        assertEquals(2, this.store.size());
        assertEquals(-1L, purgedCount.get());
    }

    @Test
    public void processTaskHandlesEmptyCache(
    ) {
        AtomicLong purgedCount = new AtomicLong(-1L);
        SavedEntitiesPurgeTask task = new SavedEntitiesPurgeTask(this.store, purgedCount);
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        assertEquals(0L, purgedCount.get());
    }

    @Test
    public void processTaskRejectsNullContext(
    ) {
        SavedEntitiesPurgeTask task = new SavedEntitiesPurgeTask(this.store, new AtomicLong(-1L));

        ProcessingResult<Boolean> result = task.processTask(null);

        assertFalse(result.getSuccess());
    }

    @Test
    public void processTaskRejectsMissingStoreOrChannel(
    ) {
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        assertFalse(new SavedEntitiesPurgeTask(null, new AtomicLong(-1L)).processTask(context).getSuccess());
        assertFalse(new SavedEntitiesPurgeTask(this.store, null).processTask(context).getSuccess());
    }

    @Test
    public void validateRejectsMissingInputs(
    ) {
        assertFalse(new SavedEntitiesPurgeTask(null, new AtomicLong(-1L)).validate().getSuccess());
        assertFalse(new SavedEntitiesPurgeTask(this.store, null).validate().getSuccess());
    }

    @Test
    public void taskExposesDerivedIds(
    ) {
        AtomicLong purgedCount = new AtomicLong(-1L);
        SavedEntitiesPurgeTask task = new SavedEntitiesPurgeTask(this.store, purgedCount);

        assertEquals("purge-saved-testthings", task.getTaskId());
        assertEquals(this.store, task.getStore());
        assertEquals(purgedCount, task.getPurgedCount());
    }
}
