package io.github.dp3510.infra_plane.loaders;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.modules.LxBuildableInt;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.core.BuilderRegistry;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.builders.env.modules.InfraPlanePerformanceModuleBuilder;
import io.github.dp3510.infra_plane.loaders.env.AdditionalVaultSecrets_EnvLoader;
import io.github.dp3510.infra_plane.loaders.env.MongoDBModule_EnvLoader;
import io.github.dp3510.infra_plane.loaders.env.MongoDBSecrets_EnvLoader;
import io.github.dp3510.infra_plane.loaders.remote.AdditionalSecrets_Loader;

public class L2DataLoadController implements LxDataLoadControllerInt {

    public static final String INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance";

    private final LxEnvironmentInt environment;

    public L2DataLoadController() {
        this(ModuleManager.getEnvironment());
    }

    public L2DataLoadController(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    @Override
    public ProcessingResult<Boolean> loadEnvData() {
        try {
            ProcessingResult<Boolean> mongoDBModuleResult = new MongoDBModule_EnvLoader(environment).processing();
            if (!mongoDBModuleResult.getSuccess())
                return mongoDBModuleResult;

            // the env builder is registered in the BuilderRegistry under its
            // kebab-case key for rebuild tooling; core's $ rb-modules iterates
            // only its own fixed module-key lists, so this registration is
            // convention/future-proofing and does not make the module
            // rebuildable via that command
            InfraPlanePerformanceModuleBuilder performanceModuleBuilder =
                new InfraPlanePerformanceModuleBuilder(environment);
            registerPerformanceModuleBuilder(performanceModuleBuilder);

            // performance knobs are non-fatal: a bad env var logs the builder
            // error but bootstrap continues on defaults
            ProcessingResult<InfraPlanePerformanceModule> perfConfigResult = performanceModuleBuilder.build();

            InfraPlanePerformanceModule performanceConfig;
            if (perfConfigResult.getSuccess())
                performanceConfig = perfConfigResult.getData();
            else
                performanceConfig = new InfraPlanePerformanceModule();

            if (!upsertPerformanceModule(performanceConfig))
                ProcessingResult.error(LogStatus.WARNING, "Infra-plane performance module was not registered.");

            return mongoDBModuleResult;
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 environment data.", e);
        }
    }

    @Override
    public ProcessingResult<Boolean> loadRemoteData() {
        return ProcessingResult.success(LogStatus.INFO, "L2 remote data loading was skipped because no remote data is configured.", true);
    }

    @Override
    public ProcessingResult<Boolean> loadEnvSecrets() {
        try {
            return new MongoDBSecrets_EnvLoader(environment).processing();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 environment secrets.", e);
        }
    }

    @Override
    public ProcessingResult<Boolean> loadRemoteSecrets() {
        try {
            ProcessingResult<Boolean> additionalVaultSecretsResult = new AdditionalVaultSecrets_EnvLoader(environment).processing();
            if (!additionalVaultSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load additional Vault secrets from environment.");

            return new AdditionalSecrets_Loader().processing();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading L2 remote secrets.", e);
        }
    }

    // OTHER
    private void registerPerformanceModuleBuilder(
        InfraPlanePerformanceModuleBuilder builder
    ) {
        try {
            BuilderRegistry builderRegistry = ModuleManager.getBuilderRegistry();

            if (builderRegistry == null) {
                ProcessingResult.error(LogStatus.WARNING, "The builder registry is not available, the infra-plane performance module builder was not registered.");
                return;
            }

            LxBuildableInt<?> existingBuilder = builderRegistry.getBuilder(INFRA_PLANE_PERFORMANCE_MODULE_KEY);

            if (existingBuilder == null) {
                builderRegistry.addBuilder(INFRA_PLANE_PERFORMANCE_MODULE_KEY, builder);
                return;
            }

            // foreign builder replacements are preserved; only our own
            // entry is refreshed with the current environment
            if (existingBuilder.getClass() == builder.getClass())
                builderRegistry.replaceBuilder(INFRA_PLANE_PERFORMANCE_MODULE_KEY, builder);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering the infra-plane performance module builder.", e);
        }
    }

    private boolean upsertPerformanceModule(
        InfraPlanePerformanceModule performanceModule
    ) {
        try {
            if (ModuleManager.existModule(InfraPlanePerformanceModule.class))
                return ModuleManager.replaceModule(InfraPlanePerformanceModule.class, performanceModule);

            return ModuleManager.addModule(InfraPlanePerformanceModule.class, performanceModule);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering the infra-plane performance module.", e);
            return false;
        }
    }
}
