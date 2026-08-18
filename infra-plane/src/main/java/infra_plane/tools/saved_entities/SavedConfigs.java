package infra_plane.tools.saved_entities;
// java
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
// mvn
// core
// own
import infra_plane.models.config.Config_Model;

public class SavedConfigs {
    
    private static HashMap<String, Config_Model> configs = new HashMap<>();
    private static HashMap<String, Long> lastActivity = new HashMap<>();

    private static void tryToClear() {
        List<String> keys = new ArrayList<>(lastActivity.keySet());

        for (int i = 0; i < keys.size(); i++) {
            long keepTime = System.currentTimeMillis() - lastActivity.get(keys.get(i));
            if (keepTime < (60_000 * 10)) continue;
            else {
                configs.remove(keys.get(i));
                lastActivity.remove(keys.get(i));
            }
        }
    }

    public static boolean contains(String id) {
        if (id == null) return false;
        if (!configs.containsKey(id)) return false;

        lastActivity.replace(id, System.currentTimeMillis());
        tryToClear();
        
        return true;       
    }

    public static Config_Model get(String id) {
        if (id == null) return null;
        if (!configs.containsKey(id)) return null;

        lastActivity.replace(id, System.currentTimeMillis());
        
        tryToClear();
        return configs.get(id);
    }

    public static void add(String id, Config_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (configs.containsKey(id)) return;

        configs.put(id, service);
        lastActivity.put(id, System.currentTimeMillis());
        
        tryToClear();
    }

    public static void update(String id, Config_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (!configs.containsKey(id)) return;

        configs.replace(id, service);
        lastActivity.replace(id, System.currentTimeMillis());
        
        tryToClear();
    }

    public static void delete(String id) {
        if (id == null) return;
        if (!configs.containsKey(id)) return;
        
        configs.remove(id);
        lastActivity.remove(id);
    }

}
