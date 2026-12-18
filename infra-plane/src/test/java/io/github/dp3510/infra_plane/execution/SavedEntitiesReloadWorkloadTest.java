package io.github.dp3510.infra_plane.execution;
// java
import java.util.Arrays;
import java.util.List;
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

// covers SavedEntitiesReloadWorkload — derived id/name contract,
// per-run task fetch and the once-per-run id snapshot semantics
public class SavedEntitiesReloadWorkloadTest {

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
        SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(this.store);

        assertEquals("saved-testthings-reload", workload.getWorkloadId());
        assertEquals("Saved test things reload", workload.getWorkloadName());
        assertEquals(this.store, workload.getStore());
        assertTrue(workload.validate().getSuccess());
    }

    @Test
    public void fetchTasksSnapshotsCachedIdsOncePerRun(
    ) {
        this.store.put("thing-b");
        this.store.put("thing-a");

        SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(this.store);

        ProcessingResult<List<LxTaskInt>> firstFetch = workload.fetchTasks();
        ProcessingResult<List<LxTaskInt>> secondFetch = workload.fetchTasks();

        assertTrue(firstFetch.getSuccess());
        assertTrue(secondFetch.getSuccess());
        assertEquals(1, firstFetch.getData().size());
        assertEquals(1, secondFetch.getData().size());

        // fetchTasks runs once per run — every call returns a FRESH task
        // list, never a cached one
        assertNotSame(firstFetch.getData(), secondFetch.getData());
        assertNotSame(firstFetch.getData().get(0), secondFetch.getData().get(0));

        SavedEntitiesReloadTask firstTask = (SavedEntitiesReloadTask) firstFetch.getData().get(0);
        SavedEntitiesReloadTask secondTask = (SavedEntitiesReloadTask) secondFetch.getData().get(0);

        // deterministic sorted snapshot of the cached ids
        assertEquals(Arrays.asList("thing-a", "thing-b"), firstTask.getEntityIds());
        assertEquals(Arrays.asList("thing-a", "thing-b"), secondTask.getEntityIds());
    }

    @Test
    public void fetchTasksSnapshotIsIsolatedFromLaterCacheChanges(
    ) {
        this.store.put("thing-a");

        SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(this.store);
        ProcessingResult<List<LxTaskInt>> fetchResult = workload.fetchTasks();

        // mutating the cache after fetchTasks must not leak into the
        // already-built task — the engine runs it later on a worker
        this.store.put("thing-b");
        this.store.wipe();

        SavedEntitiesReloadTask task = (SavedEntitiesReloadTask) fetchResult.getData().get(0);

        assertEquals(1, task.getEntityIds().size());
        assertEquals("thing-a", task.getEntityIds().get(0));
    }

    @Test
    public void fetchTasksHandlesEmptyCache(
    ) {
        SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(this.store);

        ProcessingResult<List<LxTaskInt>> fetchResult = workload.fetchTasks();

        assertTrue(fetchResult.getSuccess());
        assertEquals(1, fetchResult.getData().size());

        SavedEntitiesReloadTask task = (SavedEntitiesReloadTask) fetchResult.getData().get(0);
        assertTrue(task.getEntityIds().isEmpty());
        assertTrue(task.validate().getSuccess());
    }

    @Test
    public void fetchTasksAndValidateRejectMissingStore(
    ) {
        SavedEntitiesReloadWorkload workload = new SavedEntitiesReloadWorkload(null);

        assertFalse(workload.validate().getSuccess());
        assertFalse(workload.fetchTasks().getSuccess());
    }
}
