package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;
import io.github.dp3510.infra_plane.execution.ExecutionTestFakes.FakeCancellationToken;
import io.github.dp3510.infra_plane.execution.ExecutionTestFakes.FakeExecutionContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
        // chunk, #3 = second chunk -> cancel requested from the third
        // checkpoint on; batchSize=1 keeps one id per chunk so the
        // checkpoint granularity matches the old per-item loop
        FakeCancellationToken token = new FakeCancellationToken();
        token.cancelAfterCheckpoints = 3;

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, Arrays.asList("thing-a", "thing-b", "thing-c"), 1);
        FakeExecutionContext context = new FakeExecutionContext(token);

        ProcessingResult<Boolean> result = task.processTask(context);

        assertFalse(result.getSuccess());
        // the wipe already happened and the first chunk was reloaded
        assertEquals(1, this.store.size());
        assertTrue(this.store.contains("thing-a"));
    }

    @Test
    public void processTaskRefetchesIdsInBatches(
    ) {
        // st-15b: 5 ids at batchSize 2 -> 3 store-seam batch fetches of
        // sizes 2,2,1 — ceil(N/batch) calls instead of N refetchItem
        // round-trips
        List<String> ids = Arrays.asList("thing-a", "thing-b", "thing-c", "thing-d", "thing-e");
        for (int i = 0; i < ids.size(); i++)
            this.store.put(ids.get(i));

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, ids, 2);
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        assertEquals(3, this.store.batchFetchCalls());
        assertEquals(Arrays.asList(2, 2, 1), this.store.batchFetchSizes());
        assertEquals(5, this.store.size());
        for (int i = 0; i < ids.size(); i++)
            assertEquals("refetched:" + ids.get(i), this.store.cachedValue(ids.get(i)));
        assertEquals(5L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
        assertEquals(0L, context.getMetricsHandle().counterValue(METRIC_UNRESOLVED));
    }

    @Test
    public void processTaskHonorsCancellationBetweenChunks(
    ) {
        List<String> ids = Arrays.asList("thing-a", "thing-b", "thing-c", "thing-d");
        for (int i = 0; i < ids.size(); i++)
            this.store.put(ids.get(i));

        // checkpoint #1 = reload-start, #2 = first chunk, #3 = second
        // chunk -> the second batch fetch never runs
        FakeCancellationToken token = new FakeCancellationToken();
        token.cancelAfterCheckpoints = 3;

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, ids, 2);
        FakeExecutionContext context = new FakeExecutionContext(token);

        ProcessingResult<Boolean> result = task.processTask(context);

        assertFalse(result.getSuccess());
        assertEquals(1, this.store.batchFetchCalls(), "only the first chunk may be fetched before the cancel checkpoint fires.");
        assertEquals(2, this.store.size());
        assertTrue(this.store.contains("thing-a"));
        assertTrue(this.store.contains("thing-b"));
    }

    @Test
    public void processTaskCountsUnresolvedIdsAcrossChunks(
    ) {
        List<String> ids = Arrays.asList("thing-a", "thing-b", "thing-c", "thing-d", "thing-e");
        for (int i = 0; i < ids.size(); i++)
            this.store.put(ids.get(i));

        // one failing id per chunk — unresolved counts must aggregate
        // across batch boundaries exactly like the old per-item loop
        this.store.failRefetchFor("thing-b");
        this.store.failRefetchFor("thing-d");

        SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(this.store, ids, 2);
        FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

        ProcessingResult<Boolean> result = task.processTask(context);

        assertTrue(result.getSuccess());
        assertEquals(3, this.store.batchFetchCalls());
        assertEquals(3, this.store.size());
        assertFalse(this.store.contains("thing-b"));
        assertFalse(this.store.contains("thing-d"));
        assertEquals(5L, context.getMetricsHandle().counterValue(METRIC_ITEMS));
        assertEquals(2L, context.getMetricsHandle().counterValue(METRIC_UNRESOLVED));
    }

    @Test
    public void processTaskUsesAdapterBatchFetchAgainstRealCache(
    ) {
        // st-15b adapter path: the real SavedTokensStoreAdapter
        // resolves the registered Tokens_RepositoryInt, refetches the
        // chunk through fetchByIds and fills SavedTokens via addBatch —
        // the cached instances are the repository's own models and an
        // id absent from the repository stays unresolved
        FakeTokensRepository tokensRepository = new FakeTokensRepository();
        Token_Model tokenA = new Token_Model();
        tokenA.setId("token-a");
        Token_Model tokenB = new Token_Model();
        tokenB.setId("token-b");
        tokensRepository.place(tokenA);
        tokensRepository.place(tokenB);

        // stale cache entries are the snapshot source — the reload
        // must wipe and re-fetch them through the batch seam
        SavedTokens.add("token-a", new Token_Model());
        SavedTokens.add("token-b", new Token_Model());
        SavedTokens.add("token-missing", new Token_Model());

        ModuleManager.addModule(Tokens_RepositoryInt.class, tokensRepository);

        try {
            SavedEntitiesReloadTask task = new SavedEntitiesReloadTask(
                SavedTokensStoreAdapter.INSTANCE,
                Arrays.asList("token-a", "token-b", "token-missing"),
                2
            );
            FakeExecutionContext context = new FakeExecutionContext(new FakeCancellationToken());

            ProcessingResult<Boolean> result = task.processTask(context);

            assertTrue(result.getSuccess());
            assertEquals(2, SavedTokens.keySet().size());
            assertSame(tokenA, SavedTokens.get("token-a"));
            assertSame(tokenB, SavedTokens.get("token-b"));
            assertEquals(3L, context.getMetricsHandle().counterValue("saved-tokens-reload.items"));
            assertEquals(1L, context.getMetricsHandle().counterValue("saved-tokens-reload.unresolved"));
        }
        finally {
            ModuleManager.resetForTests();
            SavedTokens.deleteAll();
        }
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
