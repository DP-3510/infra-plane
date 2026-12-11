package io.github.dp3510.infra_plane.additional_modules;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxAppStarterInt;
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.setters.L1CommandSetter;

public class L2AppStarterImpl implements LxAppStarterInt {

    private final Environment environment;

    public L2AppStarterImpl() {
        this(ModuleManager.getEnvironment());
    }

    public L2AppStarterImpl(
        Environment environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    public void processing() {
        processingWithResult();
    }

    public ProcessingResult<Boolean> processingWithResult() {
        try {
            ProcessingResult.success(LogStatus.MESSAGE, "<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>");
            AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl(environment);

            ProcessingResult<Boolean> envDataResult = additionalLoader.loadEnvDataWithResult();
            if (!envDataResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment data.");

            ProcessingResult<Boolean> envSecretsResult = additionalLoader.loadEnvSecretsWithResult();
            if (!envSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment secrets.");

            ProcessingResult<Boolean> remoteSecretsResult = additionalLoader.loadRemoteSecretsWithResult();
            if (!remoteSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 remote secrets.");

            new L1CommandSetter().processing();
            ProcessingResult.success(LogStatus.MESSAGE, "<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>");
            return ProcessingResult.success(LogStatus.MESSAGE, "L2 application starter completed successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting L2AppStarter.", e);
        }
    }
}
