package infra_plane.additional_modules.command.additional.entities.purge;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own

public class PurgeSavedEntitiesCommand implements LxCommandInt{
    
    @Override
    public void processing() {
        new PurgeSavedServicesCommand().processing();
        new PurgeSavedConfigsCommand().processing();
        new PurgeSavedReportsCommand().processing();
        new PurgeSavedTokensCommand().processing();
    }

}
