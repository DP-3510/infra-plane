package infra_plane.additional_modules.command.additional.entities.list;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedTokens;

public class SavedTokensListCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        List<String> savedTokens = new ArrayList<>(SavedTokens.keySet());
        if (savedTokens.size() == 0) System.out.println("For now there is no saved tokens in ram.");

        System.out.println("\tSaved token\t:\tremaining seconds to purge from ram");
        HashMap<String, Long> lastActivity = SavedTokens.lastActivityList();

        for (int i = 0; i < savedTokens.size(); i++) {
            System.out.println("\t[" + savedTokens.get(i) + "]\t" + ":" +
            "\t[" + (600_000L - (lastActivity.get(savedTokens.get(i)) - System.currentTimeMillis())) / 1000L + "]");
        }
    }

}
