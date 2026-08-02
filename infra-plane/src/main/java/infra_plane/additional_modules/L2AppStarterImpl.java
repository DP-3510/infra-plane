package infra_plane.additional_modules;
// java
// mvn
// core
import core.interfaces.LxAppStarterInt;
// own

public class L2AppStarterImpl implements LxAppStarterInt {
    
    public void processing() {
        AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl();
        
        additionalLoader.loadEnvData();
        additionalLoader.loadEnvSecrets();
        additionalLoader.loadRemoteSecrets();
    }
}
