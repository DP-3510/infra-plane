package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedTokens;

public class PurgeSavedTokensCommand implements LxCommandInt {
    
    @Override 
    public void processing() {
        SavedTokens.deleteAll();
        System.out.println("\nAll tokens were purged successfully.\n");
    }

}
