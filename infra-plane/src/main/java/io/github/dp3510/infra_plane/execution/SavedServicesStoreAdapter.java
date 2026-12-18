package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
// own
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
    public int purge() {
        int purgedCount = SavedServices.keySet().size();
        SavedServices.deleteAll();
        return purgedCount;
    }
}
