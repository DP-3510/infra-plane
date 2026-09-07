package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedConfigs;

public class PurgeSavedConfigsCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedConfigs.deleteAll();
        System.out.println("\nAll configs were successfully purged.\n");
    }

}
