package infra_plane.additional_modules.command.additional.entities.reload;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
// own

public class ReloadSavedEntitiesCommand implements LxCommandInt {
    
    @Override
    public void processing() {
        new ReloadSavedServicesCommand().processing();
        new ReloadSavedConfigsCommand().processing();
        new ReloadSavedReportsCommand().processing();
        new ReloadSavedTokensCommand().processing();
    }

}
