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
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;

// SavedEntityStoreInt over the SavedServiceReports RAM cache —
// stateless singleton module wired into the reload/purge workloads by
// the rl-reports/pg-reports commands
public final class SavedServiceReportsStoreAdapter implements SavedEntityStoreInt {

    // CONSTANTS
    public static final SavedServiceReportsStoreAdapter INSTANCE = new SavedServiceReportsStoreAdapter();

    private static final String ENTITY_KEY = "reports";
    private static final String STORE_NAME = "Saved reports";

    // CONSTRUCTORS
    private SavedServiceReportsStoreAdapter(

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
        return new ArrayList<>(SavedServiceReports.keySet());
    }

    @Override
    public void wipe() {
        SavedServiceReports.deleteAll();
    }

    @Override
    public boolean refetchItem(
        String id
    ) {
        // QuickEntitiesAccess.fetchServiceReport re-populates
        // SavedServiceReports on a successful repository fetch — same
        // path the previous SavedServiceReports.reloadAll() loop used
        return QuickEntitiesAccess.fetchServiceReport(id) != null;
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
        // SavedServiceReports.addBatch (one eviction sweep per chunk,
        // not per item). A failed batch result leaves the whole chunk
        // unresolved — the same continue-on-failure semantics the
        // per-item loop had — while a repository exception still
        // escapes to the task exactly like a throwing fetchById did
        if (ids == null || ids.isEmpty())
            return 0;

        ProcessingResult<ServiceReports_RepositoryInt> repositoryResult = ModuleManager.requireModule(ServiceReports_RepositoryInt.class);
        if (!repositoryResult.getSuccess() || repositoryResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Service reports repository module is not registered; [" + ids.size() + "] saved reports stay unresolved.");
            return 0;
        }

        ProcessingResult<List<ServiceReport_Model>> fetchResult = repositoryResult.getData().fetchByIds(ids);
        if (!fetchResult.getSuccess() || fetchResult.getData() == null) {
            ProcessingResult.error(LogStatus.WARNING, "Saved reports batch refetch failed for [" + ids.size() + "] ids: " + fetchResult.getMessage());
            return 0;
        }

        Map<String, ServiceReport_Model> resolved = new HashMap<>();
        List<ServiceReport_Model> models = fetchResult.getData();
        for (int i = 0; i < models.size(); i++) {
            ServiceReport_Model model = models.get(i);
            if (model == null || model.getId() == null) continue;
            resolved.put(model.getId(), model);
        }

        SavedServiceReports.addBatch(resolved);
        return resolved.size();
    }

    @Override
    public int purge() {
        int purgedCount = SavedServiceReports.keySet().size();
        SavedServiceReports.deleteAll();
        return purgedCount;
    }
}
