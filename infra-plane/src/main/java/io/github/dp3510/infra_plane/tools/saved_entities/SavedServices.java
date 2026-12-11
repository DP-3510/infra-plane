package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
// mvn
// core
// own
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

public class SavedServices {

    private static HashMap<String, Service_Model> services = new HashMap<>();
    private static HashMap<String, Long> lastActivity = new HashMap<>();

    private static void tryToClear() {
        List<String> keys = new ArrayList<>(lastActivity.keySet());

        for (int i = 0; i < keys.size(); i++) {
            long keepTime = System.currentTimeMillis() - lastActivity.get(keys.get(i));
            if (keepTime < (60_000 * 10)) continue;
            else {
                services.remove(keys.get(i));
                lastActivity.remove(keys.get(i));
            }
        }
    }

    public static boolean contains(String id) {
        if (id == null) return false;
        if (!services.containsKey(id)) return false;

        lastActivity.replace(id, System.currentTimeMillis());
        tryToClear();

        return true;
    }

    public static Service_Model get(String id) {
        if (id == null) return null;
        if (!services.containsKey(id)) return null;

        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
        return services.get(id);
    }

    public static Set<String> keySet() {
        return services.keySet();
    }

    public static Map<String, Long> lastActivityList() {
        return lastActivity;
    }

    public static void add(String id, Service_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (services.containsKey(id)) return;

        services.put(id, service);
        lastActivity.put(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void update(String id, Service_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (!services.containsKey(id)) return;

        services.replace(id, service);
        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void delete(String id) {
        if (id == null) return;
        if (!services.containsKey(id)) return;

        services.remove(id);
        lastActivity.remove(id);
    }

    public static void deleteAll() {
        List<String> ids = new ArrayList<>(services.keySet());

        for (int i = 0; i < ids.size(); i++) {
            services.remove(ids.get(i));
            lastActivity.remove(ids.get(i));
        }
    }

    // additional
    public static void reloadAll() {
        List<String> ids = new ArrayList<>(services.keySet());

        deleteAll();
        for (int i = 0; i < ids.size(); i++) {
            Service_Model service = QuickEntitiesAccess.fetchService(ids.get(i));
            if (service == null) continue;

            add(ids.get(i), service);
        }
    }
}
