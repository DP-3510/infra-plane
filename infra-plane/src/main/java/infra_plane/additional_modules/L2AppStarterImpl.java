package infra_plane.additional_modules;
// java
// mvn
// core
import core.interfaces.LxAppStarterInt;
import core.main.ModuleManager;
// own
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import infra_plane.additional_modules.setters.L1CommandSetter;

public class L2AppStarterImpl implements LxAppStarterInt {
    
    public void processing() {
        ProcessingResult result;
        try {
            result = ProcessingResult.success(LogStatus.INFO, "<==================== L2 ADIITIONAL-INFRA-PLANE STARTED ====================>");
            if (!ModuleManager.getDebuggingConfigurations().INFO_OUT_PUT) System.out.println(result.getLog());

            AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl();
            
            additionalLoader.loadEnvData();
            additionalLoader.loadEnvSecrets();
            additionalLoader.loadRemoteSecrets();

            new L1CommandSetter().processing();

            ProcessingResult.success(LogStatus.WARNING, "<==================== L2 ADIITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ====================>");
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting L2AppStarter.", e);
        }
    }
}
