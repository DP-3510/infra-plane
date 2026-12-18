package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
// own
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
    public int purge() {
        int purgedCount = SavedConfigs.keySet().size();
        SavedConfigs.deleteAll();
        return purgedCount;
    }
}
