package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

public class SavedServiceReports {

    // residency bound (streaming discipline): SAVED_ENTITIES_MAX_SIZE is
    // enforced at most once per INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS
    // sweep, so the transient resident size is
    // O(maxSize + adds-per-sweep-interval) — bounded by request rate,
    // never by history; idle-TTL eviction likewise lags at most one sweep
    // interval, giving an effective staleness bound of TTL + interval
    private static HashMap<String, ServiceReport_Model> serviceReports = new HashMap<>();
    private static HashMap<String, Long> lastActivity = new HashMap<>();
    private static long lastSweep = 0;
    private static volatile InfraPlanePerformanceModule performanceConfig;

    // every static method that touches the two maps is synchronized on the
    // class monitor so check-then-act sequences and the tryToClear /
    // enforceSizeBound / deleteAll sweeps are atomic; keySet() and
    // lastActivityList() return defensive snapshots so no live map view can
    // escape the monitor; reloadAll() stays unsynchronized on purpose — it
    // composes the synchronized primitives and must not hold the monitor
    // across QuickEntitiesAccess repository fetches
    private static synchronized InfraPlanePerformanceModule performanceConfig() {
        if (performanceConfig == null)
            performanceConfig = InfraPlanePerformanceModule.resolve();
        return performanceConfig;
    }

    // drops the cached InfraPlanePerformanceModule so the next access
    // re-resolves the instance registered by the latest rebuild; runs
    // under the same class monitor as every other static cache method
    public static synchronized void resetPerformanceConfig() {
        performanceConfig = null;
    }

    // amortized O(n) sweep: at most one pass per
    // INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS; lastSweep is only
    // touched under the class monitor. An interval <= 0 (reachable only
    // through the direct InfraPlanePerformanceModule ctor — the env
    // builder enforces >= 1) preserves the legacy sweep-every-access
    // behavior and exists as a test seam
    private static synchronized void tryToClear() {
        long now = System.currentTimeMillis();
        long sweepIntervalMs = performanceConfig().getSavedEntitiesSweepIntervalMs();
        if (sweepIntervalMs > 0 && now - lastSweep < sweepIntervalMs)
            return;
        lastSweep = now;

        long idleTtlMs = performanceConfig().getSavedEntitiesIdleTtlMs();

        List<String> keys = new ArrayList<>(lastActivity.keySet());

        for (int i = 0; i < keys.size(); i++) {
            long keepTime = System.currentTimeMillis() - lastActivity.get(keys.get(i));
            if (keepTime < idleTtlMs) continue;
            else {
                serviceReports.remove(keys.get(i));
                lastActivity.remove(keys.get(i));
            }
        }

        enforceSizeBound();
    }

    // single-pass size bound: snapshot the (key, activity) pairs once,
    // sort oldest-first and evict the excess in one selection —
    // O(n log n) once per sweep instead of the previous O(n · excess)
    // repeated-min loop
    private static synchronized void enforceSizeBound() {
        int maxSize = performanceConfig().getSavedEntitiesMaxSize();
        if (maxSize < 0) return;
        int excess = serviceReports.size() - maxSize;
        if (excess <= 0) return;

        List<Map.Entry<String, Long>> byAge = new ArrayList<>(lastActivity.entrySet());
        byAge.sort((first, second) -> Long.compare(first.getValue(), second.getValue()));

        int evicted = 0;
        for (int i = 0; i < byAge.size() && evicted < excess; i++) {
            String key = byAge.get(i).getKey();
            lastActivity.remove(key);
            if (serviceReports.remove(key) != null)
                evicted++;
        }

        // defensive tail: entries present in serviceReports but missing
        // from lastActivity (invariant violation) still must not break
        // the cap
        if (serviceReports.size() > maxSize) {
            for (String key : new ArrayList<>(serviceReports.keySet())) {
                if (serviceReports.size() <= maxSize) break;
                serviceReports.remove(key);
                lastActivity.remove(key);
            }
        }

        ProcessingResult.error(LogStatus.WARNING, "Saved service reports cache exceeded [" + maxSize + "], evicted oldest entries.");
    }

    public static synchronized boolean contains(String id) {
        if (id == null) return false;
        if (!serviceReports.containsKey(id)) return false;

        lastActivity.replace(id, System.currentTimeMillis());
        tryToClear();

        return true;
    }

    public static synchronized ServiceReport_Model get(String id) {
        return getIfPresent(id);
    }

    // atomic contains+get under a single monitor acquisition: the
    // eviction sweep can no longer slip between the presence check and
    // the fetch, so callers never observe a transient false miss
    // (concurrency-audit F7 / C7); still refreshes lastActivity like get
    public static synchronized ServiceReport_Model getIfPresent(String id) {
        if (id == null) return null;

        ServiceReport_Model report = serviceReports.get(id);
        if (report == null) return null;

        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
        return report;
    }

    public static synchronized Set<String> keySet() {
        return new HashSet<>(serviceReports.keySet());
    }

    public static synchronized Map<String, Long> lastActivityList() {
        return new HashMap<>(lastActivity);
    }

    public static synchronized void add(String id, ServiceReport_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (serviceReports.containsKey(id)) return;

        serviceReports.put(id, service);
        lastActivity.put(id, System.currentTimeMillis());

        tryToClear();
    }

    // bulk insert for reload paths (st-15b chunked refetch): same
    // skip-existing/null semantics as add() but amortizes the sweep —
    // one tryToClear() at the end of the batch instead of one per item
    public static synchronized void addBatch(Map<String, ServiceReport_Model> entries) {
        if (entries == null || entries.isEmpty()) return;

        long now = System.currentTimeMillis();
        for (Map.Entry<String, ServiceReport_Model> entry : entries.entrySet()) {
            String id = entry.getKey();
            ServiceReport_Model report = entry.getValue();
            if (id == null || report == null) continue;
            if (serviceReports.containsKey(id)) continue;

            serviceReports.put(id, report);
            lastActivity.put(id, now);
        }

        tryToClear();
    }

    public static synchronized void update(String id, ServiceReport_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (!serviceReports.containsKey(id)) return;

        serviceReports.replace(id, service);
        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
    }

    public static synchronized void delete(String id) {
        if (id == null) return;
        if (!serviceReports.containsKey(id)) return;

        serviceReports.remove(id);
        lastActivity.remove(id);
    }

    public static synchronized void deleteAll() {
        serviceReports.clear();
        lastActivity.clear();
    }

    // additional
    public static void reloadAll() {
        List<String> ids = new ArrayList<>(keySet());

        deleteAll();
        for (int i = 0; i < ids.size(); i++) {
            ServiceReport_Model report = QuickEntitiesAccess.fetchServiceReport(ids.get(i));
            if (report == null) continue;

            add(ids.get(i), report);
        }
    }

}
