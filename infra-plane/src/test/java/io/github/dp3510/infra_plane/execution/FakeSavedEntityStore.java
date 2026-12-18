package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
// mvn
// core
// own

// in-memory SavedEntityStoreInt for execution tests — snapshotIds
// returns a detached copy of the cached ids, refetchItem re-marks the
// id as refreshed (or fails for failingIds), wipe clears the cache and
// purge performs the count-then-wipe sequence; cachedValues lets tests
// prove a reload actually re-fetched (values change from "stale" to
// "refetched")
public class FakeSavedEntityStore implements SavedEntityStoreInt {

    // VARIABLES
    private final String entityKey;
    private final String storeName;
    private final Map<String, String> cache = new LinkedHashMap<>();
    private final Map<String, Boolean> failingIds = new LinkedHashMap<>();

    // CONSTRUCTORS
    public FakeSavedEntityStore(
        String entityKey,
        String storeName
    ) {
        this.entityKey = entityKey;
        this.storeName = storeName;
    }

    // SavedEntityStoreInt
    @Override
    public String getEntityKey() {
        return this.entityKey;
    }

    @Override
    public String getStoreName() {
        return this.storeName;
    }

    @Override
    public List<String> snapshotIds() {
        return new ArrayList<>(this.cache.keySet());
    }

    @Override
    public void wipe() {
        this.cache.clear();
    }

    @Override
    public boolean refetchItem(
        String id
    ) {
        if (this.failingIds.containsKey(id))
            return false;

        this.cache.put(id, "refetched:" + id);
        return true;
    }

    @Override
    public int purge() {
        int purgedCount = this.cache.size();
        this.cache.clear();
        return purgedCount;
    }

    // TOOLS
    public void put(
        String id
    ) {
        this.cache.put(id, "stale:" + id);
    }

    public void failRefetchFor(
        String id
    ) {
        this.failingIds.put(id, true);
    }

    public int size() {
        return this.cache.size();
    }

    public boolean contains(
        String id
    ) {
        return this.cache.containsKey(id);
    }

    public String cachedValue(
        String id
    ) {
        return this.cache.get(id);
    }
}
