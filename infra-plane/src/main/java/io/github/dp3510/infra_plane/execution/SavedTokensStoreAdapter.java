package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
// own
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
    public int purge() {
        int purgedCount = SavedTokens.keySet().size();
        SavedTokens.deleteAll();
        return purgedCount;
    }
}
