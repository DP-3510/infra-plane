package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServices;

public class PurgeSavedServicesCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedServices.deleteAll();
        System.out.println("\nAll services were successfully purged.\n");
    }

}
