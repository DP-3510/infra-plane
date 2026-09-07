package infra_plane.additional_modules.command.additional.entities.list;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own

public class SavedEntitiesListCommand implements LxCommandInt{
    
    @Override
    public void processing() {
        new SavedServicesListCommand().processing();
        new SavedConfigsListCommand().processing();
        new SavedReportsListCommand().processing();
        new SavedTokensListCommand().processing();
    }

}
