package io.github.dp3510.infra_plane.execution;
// java
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.interfaces.execution.LxTaskInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers SavedEntitiesPurgeWorkload — derived id/name contract,
// per-run task fetch and the per-run purged-count channel reset
public class SavedEntitiesPurgeWorkloadTest {

    private static final String ENTITY_KEY = "testthings";

    private FakeSavedEntityStore store;

    @BeforeEach
    public void setUp(
    ) {
        this.store = new FakeSavedEntityStore(ENTITY_KEY, "Saved test things");
    }

    // TESTS
    @Test
    public void workloadExposesDerivedContractIds(
    ) {
        SavedEntitiesPurgeWorkload workload = new SavedEntitiesPurgeWorkload(this.store);

        assertEquals("saved-testthings-purge", workload.getWorkloadId());
        assertEquals("Saved test things purge", workload.getWorkloadName());
        assertEquals(this.store, workload.getStore());
        assertTrue(workload.validate().getSuccess());
    }

    @Test
    public void fetchTasksReturnsFreshTaskAndResetsCountChannel(
    ) {
        SavedEntitiesPurgeWorkload workload = new SavedEntitiesPurgeWorkload(this.store);

        ProcessingResult<List<LxTaskInt>> firstFetch = workload.fetchTasks();

        assertTrue(firstFetch.getSuccess());
        assertEquals(1, firstFetch.getData().size());
        assertEquals(-1L, workload.fetchLastPurgedCount());

        // the task writes into the channel the workload just handed out
        SavedEntitiesPurgeTask firstTask = (SavedEntitiesPurgeTask) firstFetch.getData().get(0);
        firstTask.getPurgedCount().set(7L);

        assertEquals(7L, workload.fetchLastPurgedCount());

        // every fetchTasks resets the channel — a stale count from a
        // previous run can never leak into the next purge
        ProcessingResult<List<LxTaskInt>> secondFetch = workload.fetchTasks();

        assertTrue(secondFetch.getSuccess());
        assertEquals(1, secondFetch.getData().size());
        assertNotSame(firstFetch.getData().get(0), secondFetch.getData().get(0));
        assertEquals(-1L, workload.fetchLastPurgedCount());
    }

    @Test
    public void fetchTasksAndValidateRejectMissingStore(
    ) {
        SavedEntitiesPurgeWorkload workload = new SavedEntitiesPurgeWorkload(null);

        assertFalse(workload.validate().getSuccess());
        assertFalse(workload.fetchTasks().getSuccess());
    }

    @Test
    public void countChannelSurvivesTaskWrite(
    ) {
        this.store.put("thing-a");
        this.store.put("thing-b");

        SavedEntitiesPurgeWorkload workload = new SavedEntitiesPurgeWorkload(this.store);
        ProcessingResult<List<LxTaskInt>> fetchResult = workload.fetchTasks();

        SavedEntitiesPurgeTask task = (SavedEntitiesPurgeTask) fetchResult.getData().get(0);
        ProcessingResult<Boolean> taskResult = task.processTask(
            new ExecutionTestFakes.FakeExecutionContext(new ExecutionTestFakes.FakeCancellationToken())
        );

        assertTrue(taskResult.getSuccess());
        assertEquals(0, this.store.size());
        assertEquals(2L, workload.fetchLastPurgedCount());
    }
}
