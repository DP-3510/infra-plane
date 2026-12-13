package io.github.dp3510.infra_plane.additional_modules;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.LxAppStarterInt;
import io.github.dp3510.core.interfaces.LxTerminalProgressControllerInt;
import io.github.dp3510.core.interfaces.LxTerminalProgressInt;
import io.github.dp3510.core.interfaces.LxTerminalProgressTaskInt;
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.tools.progress.TerminalProgressRunner;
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
            ModuleManager.initTerminalProgressController();
            LxTerminalProgressControllerInt progressController = ModuleManager.getTerminalProgressController();

            if (progressController == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to initialize terminal progress controller.", false);

            TerminalProgressRunner progressRunner = new TerminalProgressRunner(progressController);

            return progressRunner.processing("l2-bootstrap", 4, "Starting L2 infra-plane modules.", new LxTerminalProgressTaskInt() {
                @Override
                public ProcessingResult<Boolean> processing(
                    LxTerminalProgressInt progress
                ) {
                    try {
                        ProcessingResult.success(LogStatus.MESSAGE, "<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>");

                        AdditionalDataLoadController_Impl additionalLoader = new AdditionalDataLoadController_Impl(environment);

                        ProcessingResult<Boolean> envDataResult = additionalLoader.loadEnvDataWithResult();
                        progress.advanceStep();

                        if (!envDataResult.getSuccess())
                            return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment data.", false);

                        ProcessingResult<Boolean> envSecretsResult = additionalLoader.loadEnvSecretsWithResult();
                        progress.advanceStep();

                        if (!envSecretsResult.getSuccess())
                            return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment secrets.", false);

                        ProcessingResult<Boolean> remoteSecretsResult = additionalLoader.loadRemoteSecretsWithResult();
                        progress.advanceStep();

                        if (!remoteSecretsResult.getSuccess())
                            return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 remote secrets.", false);

                        new L1CommandSetter().processing();
                        progress.advanceStep();

                        ProcessingResult.success(LogStatus.MESSAGE, "<=== L2 ADDITIONAL-INFRA-PLANE LAYER LOGS ENDS HERE ===>");
                        return ProcessingResult.success(LogStatus.MESSAGE, "L2 bootstrap completed successfully.", true);
                    }
                    catch (Exception e) {
                        return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting L2AppStarter.", e);
                    }
                }
            });
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting L2AppStarter.", e);
        }
    }
}
