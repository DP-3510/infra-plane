package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedTokens;

public class ReloadSavedTokensCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedTokens.reloadAll();
        System.out.println("\nSuccessfully reloaded all saved tokens.\n");
    }

}
