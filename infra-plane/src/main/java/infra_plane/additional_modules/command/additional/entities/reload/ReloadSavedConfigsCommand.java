package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedConfigs;

public class ReloadSavedConfigsCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedConfigs.reloadAll();
        System.out.println("\nSuccessfully reloaded all saved configs.\n");
    }

}
