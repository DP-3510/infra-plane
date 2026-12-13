package io.github.dp3510.infra_plane.additional_modules;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxDataLoadControllerInt;
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.InfraPlanePerformanceConfigurations;
import io.github.dp3510.infra_plane.additional_modules.configs.builders.env.InfraPlanePerformanceConfigurationsBuilder;
import io.github.dp3510.infra_plane.additional_modules.loaders.env.AdditionalVautlSecrets_EnvLoader;
import io.github.dp3510.infra_plane.additional_modules.loaders.env.MongoDBConfigurations_EnvLoader;
import io.github.dp3510.infra_plane.additional_modules.loaders.env.MongoDBSecrets_EnvLoader;
import io.github.dp3510.infra_plane.additional_modules.loaders.remote.AdditionalSecrets_Loader;

public class AdditionalDataLoadController_Impl implements LxDataLoadControllerInt {

    private final Environment environment;

    public AdditionalDataLoadController_Impl() {
        this(ModuleManager.getEnvironment());
    }

    public AdditionalDataLoadController_Impl(
        Environment environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    @Override
    public void loadEnvData() {
        loadEnvDataWithResult();
    }

    public ProcessingResult<Boolean> loadEnvDataWithResult() {
        try {
            ProcessingResult<Boolean> mongoDBConfigurationsResult = new MongoDBConfigurations_EnvLoader(environment).processing();
            if (!mongoDBConfigurationsResult.getSuccess())
                return mongoDBConfigurationsResult;

            // performance knobs are non-fatal: a bad env var logs the builder
            // error but bootstrap continues on defaults
            ProcessingResult<InfraPlanePerformanceConfigurations> perfConfigResult =
                new InfraPlanePerformanceConfigurationsBuilder(environment).processingWithResult();

            InfraPlanePerformanceConfigurations performanceConfig;
            if (perfConfigResult.getSuccess())
                performanceConfig = perfConfigResult.getData();
            else
                performanceConfig = new InfraPlanePerformanceConfigurations();

            if (!ModuleManager.addAdditionalModule("infra-plane-performance-config", performanceConfig))
                ProcessingResult.error(LogStatus.WARNING, "Infra-plane performance config module was not registered.");

            return mongoDBConfigurationsResult;
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 environment data.", e);
        }
    }

    @Override
    public void loadRemoteData() {
        loadRemoteDataWithResult();
    }

    public ProcessingResult<Boolean> loadRemoteDataWithResult() {
        return ProcessingResult.success(LogStatus.INFO, "L2 remote data loading was skipped because no remote data is configured.", true);
    }

    @Override
    public void loadEnvSecrets() {
        loadEnvSecretsWithResult();
    }

    public ProcessingResult<Boolean> loadEnvSecretsWithResult() {
        try {
            return new MongoDBSecrets_EnvLoader(environment).processing();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 environment secrets.", e);
        }
    }

    @Override
    public void loadRemoteSecrets() {
        loadRemoteSecretsWithResult();
    }

    public ProcessingResult<Boolean> loadRemoteSecretsWithResult() {
        try {
            ProcessingResult<Boolean> additionalVaultSecretsResult = new AdditionalVautlSecrets_EnvLoader(environment).processing();
            if (!additionalVaultSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load additional Vault secrets from environment.");

            return new AdditionalSecrets_Loader().processing();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 remote secrets.", e);
        }
    }
}
