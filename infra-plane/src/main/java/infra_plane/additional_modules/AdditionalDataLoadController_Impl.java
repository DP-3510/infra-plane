package infra_plane.additional_modules;
// java
// mvn
// core
import core.interfaces.LxDataLoadControllerInt;
// own
import infra_plane.additional_modules.loaders.env.AdditionalVautlSecrets_EnvLoader;
import infra_plane.additional_modules.loaders.env.MongoDBConfigurations_EnvLoader;
import infra_plane.additional_modules.loaders.env.MongoDBSecrets_EnvLoader;
import infra_plane.additional_modules.loaders.remote.AdditionalSecrets_Loader;

public class AdditionalDataLoadController_Impl implements LxDataLoadControllerInt{
    
    @Override
    public void loadEnvData() {
        MongoDBConfigurations_EnvLoader mongoDBConfigurations_EnvLoader = new MongoDBConfigurations_EnvLoader();
        mongoDBConfigurations_EnvLoader.processing();
    }
    @Override
    public void loadRemoteData() {
        
    }
    
    @Override
    public void loadEnvSecrets() {
        MongoDBSecrets_EnvLoader.processing();
    }
    @Override
    public void loadRemoteSecrets() {
        AdditionalVautlSecrets_EnvLoader additionalVautlSecrets_EnvLoader = new AdditionalVautlSecrets_EnvLoader(); 
        additionalVautlSecrets_EnvLoader.processing();

        AdditionalSecrets_Loader additionalSecrets_Loader = new AdditionalSecrets_Loader();
        additionalSecrets_Loader.processing();
    }
}
