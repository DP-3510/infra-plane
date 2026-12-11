package io.github.dp3510.infra_plane.tools.saved_entities;
// java
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
// mvn
// core
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

public class SavedTokens {

    private static HashMap<String, Token_Model> tokens = new HashMap<>();
    private static HashMap<String, Long> lastActivity = new HashMap<>();

    private static void tryToClear() {
        List<String> keys = new ArrayList<>(lastActivity.keySet());

        for (int i = 0; i < keys.size(); i++) {
            long keepTime = System.currentTimeMillis() - lastActivity.get(keys.get(i));
            if (keepTime < (60_000 * 10)) continue;
            else {
                tokens.remove(keys.get(i));
                lastActivity.remove(keys.get(i));
            }
        }
    }

    public static boolean contains(String id) {
        if (id == null) return false;
        if (!tokens.containsKey(id)) return false;

        lastActivity.replace(id, System.currentTimeMillis());
        tryToClear();

        return true;
    }

    public static Token_Model get(String id) {
        if (id == null) return null;
        if (!tokens.containsKey(id)) return null;

        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
        return tokens.get(id);
    }

    public static Set<String> keySet() {
        return tokens.keySet();
    }

    public static Map<String, Long> lastActivityList() {
        return lastActivity;
    }

    public static void add(String id, Token_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (tokens.containsKey(id)) return;

        tokens.put(id, service);
        lastActivity.put(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void update(String id, Token_Model service) {
        if (id == null) return;
        if (service == null) return;
        if (!tokens.containsKey(id)) return;

        tokens.replace(id, service);
        lastActivity.replace(id, System.currentTimeMillis());

        tryToClear();
    }

    public static void delete(String id) {
        if (id == null) return;
        if (!tokens.containsKey(id)) return;

        tokens.remove(id);
        lastActivity.remove(id);
    }

    public static void deleteAll() {
        List<String> ids = new ArrayList<>(tokens.keySet());

        for (int i = 0; i < ids.size(); i++) {
            tokens.remove(ids.get(i));
            lastActivity.remove(ids.get(i));
        }
    }

    // additional
    public static void reloadAll() {
        List<String> ids = new ArrayList<>(tokens.keySet());

        deleteAll();
        for (int i = 0; i < ids.size(); i++) {
            Token_Model token = QuickEntitiesAccess.fetchToken(ids.get(i));
            if (token == null) continue;

            add(ids.get(i), token);
        }
    }
}
