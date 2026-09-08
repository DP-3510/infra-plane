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
        List<String> savedReports = new ArrayList<>(SavedServiceReports.keySet());
        if (savedReports.size() == 0) {
            System.out.println("For now there is no saved reports in ram.");
            return;
        }
        
        System.out.println("\tSaved report\t:\tremaining seconds to purge from ram");
        HashMap<String, Long> lastActivity = SavedServiceReports.lastActivityList();

        for (int i = 0; i < savedReports.size(); i++) {
            System.out.println("\t[" + savedReports.get(i) + "]\t" + ":" + 
            "\t[" + (((60_000L * 10L) - (System.currentTimeMillis() - lastActivity.get(savedReports.get(i)) ))) / 1000L + "]");
        }
    }

}
