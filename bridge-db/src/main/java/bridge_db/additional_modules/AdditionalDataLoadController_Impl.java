package bridge_db.additional_modules;
// java
// spring
// core
import core.interfaces.AdditionalDataLoadController_Int;
// own
import bridge_db.additional_modules.loaders.env.AdditionalVautlSecrets_EnvLoader;
import bridge_db.additional_modules.loaders.env.MongoDBConfigurations_EnvLoader;
import bridge_db.additional_modules.loaders.env.MongoDBSecrets_EnvLoader;
import bridge_db.additional_modules.loaders.remote.AdditionalSecrets_Loader;

public class AdditionalDataLoadController_Impl implements AdditionalDataLoadController_Int{
    @Override
    public void tryToLoadAdditionalEnvConfigurations() {
        MongoDBConfigurations_EnvLoader.processing();
    }
    
    @Override
    public void tryToLoadAdditionalSecrets() {
        AdditionalVautlSecrets_EnvLoader.processing();
        MongoDBSecrets_EnvLoader.processing();
        AdditionalSecrets_Loader.processing();
    }
}
