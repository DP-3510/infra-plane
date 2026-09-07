package infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServices;

public class SavedServicesListCommand implements LxCommandInt {

    @Override
    public void processing() {
        List<String> savedServices = new ArrayList<>(SavedServices.keySet());
        if (savedServices.size() == 0) System.out.println("For now there is no saved services in ram.");

        System.out.println("\tSaved service\t:\tremaining seconds to purge from ram");
        HashMap<String, Long> lastActivity = SavedServices.lastActivityList();

        for (int i = 0; i < savedServices.size(); i++) {
            System.out.println("\t[" + savedServices.get(i) + "]\t" + ":" +
            "\t[" + (600_000L - (lastActivity.get(savedServices.get(i)) - System.currentTimeMillis())) / 1000L + "]");
        }
    }

}
