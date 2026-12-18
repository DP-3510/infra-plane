package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
// own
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
    public int purge() {
        int purgedCount = SavedServiceReports.keySet().size();
        SavedServiceReports.deleteAll();
        return purgedCount;
    }
}
