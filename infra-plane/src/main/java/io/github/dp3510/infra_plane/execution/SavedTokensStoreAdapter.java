package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

// SavedEntityStoreInt over the SavedTokens RAM cache — stateless
// singleton module wired into the reload/purge workloads by the
// rl-tokens/pg-tokens commands
public final class SavedTokensStoreAdapter implements SavedEntityStoreInt {

    // CONSTANTS
    public static final SavedTokensStoreAdapter INSTANCE = new SavedTokensStoreAdapter();

    private static final String ENTITY_KEY = "tokens";
    private static final String STORE_NAME = "Saved tokens";

    // CONSTRUCTORS
    private SavedTokensStoreAdapter(

    ) {
    }

    // SavedEntityStoreInt
    @Override
    public String getEntityKey() {
        return ENTITY_KEY;
    }

    @Override
    public String getStoreName() {
        return STORE_NAME;
    }

    @Override
    public List<String> snapshotIds() {
        return new ArrayList<>(SavedTokens.keySet());
    }

    @Override
    public void wipe() {
        SavedTokens.deleteAll();
    }

    @Override
    public boolean refetchItem(
        String id
    ) {
        // QuickEntitiesAccess.fetchToken re-populates SavedTokens on a
        // successful repository fetch — same path the previous
        // SavedTokens.reloadAll() loop used
        return QuickEntitiesAccess.fetchToken(id) != null;
    }

    @Override
    public int refetchItems(
        List<String> ids
    ) {
        // chunked reload path (st-15b, P5/F5): one fetchByIds call per
        // chunk — the repository impl internally splits by
        // INFRA_PLANE_UNIVERSAL_BATCH_SIZE, so a reload of N ids costs
        // ceil(N/batch) round-trips instead of N sequential
        // find().first() calls; resolved models go in through
        // SavedTokens.addBatch (one eviction sweep per chunk, not per
        // item). A failed batch result leaves the whole chunk
        // unresolved — the same continue-on-failure semantics the
        // per-item loop had — while a repository exception still
        // escapes to the task exactly like a throwing fetchById did
        if (ids == null || ids.isEmpty())
            return 0;

        ProcessingResult<Tokens_RepositoryInt> repositoryResult = ModuleManager.requireModule(Tokens_RepositoryInt.class);
        if (!repositoryResult.getSuccess() || repositoryResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Tokens repository module is not registered; [" + ids.size() + "] saved tokens stay unresolved.");
            return 0;
        }

        ProcessingResult<List<Token_Model>> fetchResult = repositoryResult.getData().fetchByIds(ids);
        if (!fetchResult.getSuccess() || fetchResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Saved tokens batch refetch failed for [" + ids.size() + "] ids: " + fetchResult.getMessage());
            return 0;
        }

        Map<String, Token_Model> resolved = new HashMap<>();
        List<Token_Model> models = fetchResult.getData();
        for (int i = 0; i < models.size(); i++) {
            Token_Model model = models.get(i);
            if (model == null || model.getId() == null) continue;
            resolved.put(model.getId(), model);
        }

        SavedTokens.addBatch(resolved);
        return resolved.size();
    }

    @Override
    public int purge() {
        int purgedCount = SavedTokens.keySet().size();
        SavedTokens.deleteAll();
        return purgedCount;
    }
}
