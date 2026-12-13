package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.InfraPlanePerformanceConfigurations;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

public class SavedServiceReports {

    private static HashMap<String, ServiceReport_Model> serviceReports = new HashMap<>();
    private static HashMap<String, Long> lastActivity = new HashMap<>();
    private static volatile InfraPlanePerformanceConfigurations performanceConfig;

    private static InfraPlanePerformanceConfigurations performanceConfig() {
        if (performanceConfig == null)
            performanceConfig = InfraPlanePerformanceConfigurations.resolve();
        return performanceConfig;
    }

    private static void tryToClear() {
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

    private static void enforceSizeBound() {
        int maxSize = performanceConfig().getSavedEntitiesMaxSize();
        if (maxSize < 0) return;
        if (serviceReports.size() <= maxSize) return;

        while (serviceReports.size() > maxSize) {
            List<String> keys = new ArrayList<>(lastActivity.keySet());
            String oldestKey = null;
            long oldestActivity = Long.MAX_VALUE;

            for (int i = 0; i < keys.size(); i++) {
                Long activity = lastActivity.get(keys.get(i));
                if (activity == null) continue;
                if (oldestKey == null || activity < oldestActivity) {
                    oldestKey = keys.get(i);
                    oldestActivity = activity;
                }
            }

            if (oldestKey == null) break;

            serviceReports.remove(oldestKey);
            lastActivity.remove(oldestKey);
        }

        ProcessingResult.error(LogStatus.WARNING, "Saved service reports cache exceeded [" + maxSize + "], evicted oldest entries.");
    }

    public static boolean contains(String id) {
        if (id == null) return false;
        if (!serviceReports.containsKey(id)) return false;

        lastActivity.replace(id, System.currentTimeMillis());
        tryToClear();

        return true;
    }

    public static ServiceReport_Model get(String id) {
        if (id == null) return null;
        if (!serviceReports.containsKey(id)) return null;

        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
        return serviceReports.get(id);
    }

    public static Set<String> keySet() {
        return serviceReports.keySet();
    }

    public static Map<String, Long> lastActivityList() {
        return lastActivity;
    }

    public static void add(String id, ServiceReport_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (serviceReports.containsKey(id)) return;

        serviceReports.put(id, service);
        lastActivity.put(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void update(String id, ServiceReport_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (!serviceReports.containsKey(id)) return;

        serviceReports.replace(id, service);
        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void delete(String id) {
        if (id == null) return;
        if (!serviceReports.containsKey(id)) return;

        serviceReports.remove(id);
        lastActivity.remove(id);
    }

    public static void deleteAll() {
        List<String> ids = new ArrayList<>(serviceReports.keySet());

        for (int i = 0; i < ids.size(); i++) {
            serviceReports.remove(ids.get(i));
            lastActivity.remove(ids.get(i));
        }
    }

    // additional
    public static void reloadAll() {
        List<String> ids = new ArrayList<>(serviceReports.keySet());

        deleteAll();
        for (int i = 0; i < ids.size(); i++) {
            ServiceReport_Model report = QuickEntitiesAccess.fetchServiceReport(ids.get(i));
            if (report == null) continue;

            add(ids.get(i), report);
        }
    }

}
