package io.github.dp3510.infra_plane.execution;
// java
import java.util.List;
// mvn
// core
// own

// contract between a Saved* RAM cache (tools.saved_entities) and the
// execution-engine workloads — one module per saved entity kind, wired
// into SavedEntitiesReloadWorkload/SavedEntitiesPurgeWorkload by
// composition. Implementations are thin stateless adapters over the
// static Saved* caches; every method is a simple delegation that cannot
// fail on its own (cache misses and repository errors surface as
// null/false/counts, never exceptions), so no ProcessingResult wrapper
// is needed at this boundary — the calling task owns error handling.
public interface SavedEntityStoreInt {

    // identity — stable kebab key used in workload/task/metric names
    // ("saved-<key>-reload", "saved-<key>-purge", "saved-<key>-reload.items")
    public String getEntityKey();

    // display name used in workload names and log messages
    // ("Saved tokens", "Saved services", ...)
    public String getStoreName();

    // snapshot of the currently cached ids — must return a detached
    // copy; the live keySet view must never leak into a task
    public List<String> snapshotIds();

    // wipe the whole cache — reload calls this BEFORE refetching the
    // snapshotted ids; purge performs its own count-then-wipe inside
    // purge() instead
    public void wipe();

    // re-fetch one id through QuickEntitiesAccess (which re-populates
    // the cache on success) — returns true when the entity resolved
    public boolean refetchItem(
        String id
    );

    // purge semantics — count the cached entries, wipe the cache and
    // return the number of removed entries; mirrors the previous
    // keySet().size() + deleteAll() command sequence
    public int purge();
}
