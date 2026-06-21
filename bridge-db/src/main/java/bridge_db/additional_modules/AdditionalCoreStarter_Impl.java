package bridge_db.additional_modules;
// java
// spring
// core
import core.configs.Main_Configurations;
import core.interfaces.AdditionalCoreStarter_Int;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class AdditionalCoreStarter_Impl implements AdditionalCoreStarter_Int{
    
    public void tryToStart() {
        if (!Main_Configurations.WERE_LOADED) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Can`t start additional core starter, cause main configurations weren`t load yet.");
            throw new IllegalStateException();
        }

        AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl();
        
        additionalLoader.tryToLoadAdditionalEnvConfigurations();
        additionalLoader.tryToLoadAdditionalSecrets();
    }
}
