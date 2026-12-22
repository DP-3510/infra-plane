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
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

// SavedEntityStoreInt over the SavedConfigs RAM cache — stateless
// singleton module wired into the reload/purge workloads by the
// rl-configs/pg-configs commands
public final class SavedConfigsStoreAdapter implements SavedEntityStoreInt {

    // CONSTANTS
    public static final SavedConfigsStoreAdapter INSTANCE = new SavedConfigsStoreAdapter();

    private static final String ENTITY_KEY = "configs";
    private static final String STORE_NAME = "Saved configs";

    // CONSTRUCTORS
    private SavedConfigsStoreAdapter(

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
        return new ArrayList<>(SavedConfigs.keySet());
    }

    @Override
    public void wipe() {
        SavedConfigs.deleteAll();
    }

    @Override
    public boolean refetchItem(
        String id
    ) {
        // QuickEntitiesAccess.fetchConfig re-populates SavedConfigs on a
        // successful repository fetch — same path the previous
        // SavedConfigs.reloadAll() loop used
        return QuickEntitiesAccess.fetchConfig(id) != null;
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
        // SavedConfigs.addBatch (one eviction sweep per chunk, not per
        // item). A failed batch result leaves the whole chunk
        // unresolved — the same continue-on-failure semantics the
        // per-item loop had — while a repository exception still
        // escapes to the task exactly like a throwing fetchById did
        if (ids == null || ids.isEmpty())
            return 0;

        ProcessingResult<Configs_RepositoryInt> repositoryResult = ModuleManager.requireModule(Configs_RepositoryInt.class);
        if (!repositoryResult.getSuccess() || repositoryResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Configs repository module is not registered; [" + ids.size() + "] saved configs stay unresolved.");
            return 0;
        }

        ProcessingResult<List<Config_Model>> fetchResult = repositoryResult.getData().fetchByIds(ids);
        if (!fetchResult.getSuccess() || fetchResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Saved configs batch refetch failed for [" + ids.size() + "] ids: " + fetchResult.getMessage());
            return 0;
        }

        Map<String, Config_Model> resolved = new HashMap<>();
        List<Config_Model> models = fetchResult.getData();
        for (int i = 0; i < models.size(); i++) {
            Config_Model model = models.get(i);
            if (model == null || model.getId() == null) continue;
            resolved.put(model.getId(), model);
        }

        SavedConfigs.addBatch(resolved);
        return resolved.size();
    }

    @Override
    public int purge() {
        int purgedCount = SavedConfigs.keySet().size();
        SavedConfigs.deleteAll();
        return purgedCount;
    }
}
