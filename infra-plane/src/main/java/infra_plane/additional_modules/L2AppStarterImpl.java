package infra_plane.additional_modules;
// java
// mvn
// core
import core.interfaces.LxAppStarterInt;
// own
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;

public class L2AppStarterImpl implements LxAppStarterInt {
    
    public void processing() {
        AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl();
        
        additionalLoader.loadEnvData();
        additionalLoader.loadEnvSecrets();
        additionalLoader.loadRemoteSecrets();

        ProcessingResult.success(LogStatus.WARNING, "L2 LAYER LOGS ENDS HERE.");

    }
}
