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
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

// SavedEntityStoreInt over the SavedServices RAM cache — stateless
// singleton module wired into the reload/purge workloads by the
// rl-services/pg-services commands
public final class SavedServicesStoreAdapter implements SavedEntityStoreInt {

    // CONSTANTS
    public static final SavedServicesStoreAdapter INSTANCE = new SavedServicesStoreAdapter();

    private static final String ENTITY_KEY = "services";
    private static final String STORE_NAME = "Saved services";

    // CONSTRUCTORS
    private SavedServicesStoreAdapter(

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
        return new ArrayList<>(SavedServices.keySet());
    }

    @Override
    public void wipe() {
        SavedServices.deleteAll();
    }

    @Override
    public boolean refetchItem(
        String id
    ) {
        // QuickEntitiesAccess.fetchService re-populates SavedServices on
        // a successful repository fetch — same path the previous
        // SavedServices.reloadAll() loop used
        return QuickEntitiesAccess.fetchService(id) != null;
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
        // SavedServices.addBatch (one eviction sweep per chunk, not per
        // item). A failed batch result leaves the whole chunk
        // unresolved — the same continue-on-failure semantics the
        // per-item loop had — while a repository exception still
        // escapes to the task exactly like a throwing fetchById did
        if (ids == null || ids.isEmpty())
            return 0;

        ProcessingResult<Services_RepositoryInt> repositoryResult = ModuleManager.requireModule(Services_RepositoryInt.class);
        if (!repositoryResult.getSuccess() || repositoryResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Services repository module is not registered; [" + ids.size() + "] saved services stay unresolved.");
            return 0;
        }

        ProcessingResult<List<Service_Model>> fetchResult = repositoryResult.getData().fetchByIds(ids);
        if (!fetchResult.getSuccess() || fetchResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Saved services batch refetch failed for [" + ids.size() + "] ids: " + fetchResult.getMessage());
            return 0;
        }

        Map<String, Service_Model> resolved = new HashMap<>();
        List<Service_Model> models = fetchResult.getData();
        for (int i = 0; i < models.size(); i++) {
            Service_Model model = models.get(i);
            if (model == null || model.getId() == null) continue;
            resolved.put(model.getId(), model);
        }

        SavedServices.addBatch(resolved);
        return resolved.size();
    }

    @Override
    public int purge() {
        int purgedCount = SavedServices.keySet().size();
        SavedServices.deleteAll();
        return purgedCount;
    }
}
