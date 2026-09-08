package infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedConfigs;

public class SavedConfigsListCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        List<String> savedConfigs = new ArrayList<>(SavedConfigs.keySet());
        if (savedConfigs.size() == 0) {
            System.out.println("For now there is no saved configs in ram.");
            return;
        }

        System.out.println("\tSaved config\t:\tremaining seconds to purge from ram");
        HashMap<String, Long> lastActivity = SavedConfigs.lastActivityList();

        for (int i = 0; i < savedConfigs.size(); i++) {
            System.out.println("\t[" + savedConfigs.get(i) + "]\t" + ":" +
            "\t[" + (((60_000L * 10L) - (System.currentTimeMillis() - lastActivity.get(savedConfigs.get(i)) ))) / 1000L + "]");
        }
    }
}
