package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServiceReports;

public class ReloadSavedReportsCommand implements LxCommandInt {
    
    @Override 
    public void processing() {
        SavedServiceReports.reloadAll();
        System.out.println("\nSuccessfully reloaded all saved services reports.\n");
    }

}
