package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServices;

public class ReloadSavedServicesCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedServices.reloadAll();
        System.out.println("\nSuccessfully reloaded all saved services.\n");
    }

}
