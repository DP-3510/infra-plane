package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own
import infra_plane.tools.saved_entities.SavedServiceReports;

public class PurgeSavedReportsCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        SavedServiceReports.deleteAll();
        System.out.println("\nAll service reports were successfully purged.\n");
    }

}
