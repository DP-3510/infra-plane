package infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServiceReports;

public class SavedReportsListCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        System.out.println("\tSaved service report\t:\tremaining seconds to purge from ram");

        List<String> savedConfigs = new ArrayList<>(SavedServiceReports.keySet());
        HashMap<String, Long> lastActivity = SavedServiceReports.lastActivityList();

        for (int i = 0; i < savedConfigs.size(); i++) {
            System.out.println("\t[" + savedConfigs.get(i) + "]\t" + ":" + 
            "\t[" + (600_000L - (lastActivity.get(savedConfigs.get(i)) - System.currentTimeMillis())) / 1000L + "]");
        }
    }

}
