package io.github.dp3510.infra_plane.main;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.lifecycle.LxAppStarterInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.interfaces.progress.LxProgressControllerInt;
import io.github.dp3510.core.interfaces.progress.LxProgressSessionInt;
import io.github.dp3510.core.interfaces.progress.LxProgressTaskInt;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.tools.progress.TerminalProgressRunnerModule;
// own
import io.github.dp3510.infra_plane.loaders.L2DataLoadController;
import io.github.dp3510.infra_plane.setters.L1CommandSetter;

public class L2AppStarterImpl implements LxAppStarterInt {

    private final LxEnvironmentInt environment;

    public L2AppStarterImpl() {
        this(ModuleManager.getEnvironment());
    }

    public L2AppStarterImpl(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    public void processing() {
        processingWithResult();
    }

    public ProcessingResult<Boolean> processingWithResult() {
        try {
            ModuleManager.initTerminalProgressController();
            LxProgressControllerInt progressController = ModuleManager.getTerminalProgressController();

            if (progressController == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to initialize terminal progress controller.", false);

            TerminalProgressRunnerModule progressRunner = new TerminalProgressRunnerModule(progressController);

            return progressRunner.processing("l2-bootstrap", 4, "Starting L2 infra-plane modules.", new LxProgressTaskInt() {
                @Override
                public ProcessingResult<Boolean> processing(
                    LxProgressSessionInt progress
                ) {
                    try {
                        ProcessingResult.success(LogStatus.MESSAGE, "<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>");

                        L2DataLoadController additionalLoader = new L2DataLoadController(environment);

                        ProcessingResult<Boolean> envDataResult = additionalLoader.loadEnvData();
                        progress.advanceStep();

                        if (!envDataResult.getSuccess())
                            return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment data.", false);

                        ProcessingResult<Boolean> envSecretsResult = additionalLoader.loadEnvSecrets();
                        progress.advanceStep();

                        if (!envSecretsResult.getSuccess())
                            return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to load L2 environment secrets.", false);

                        ProcessingResult<Boolean> remoteSecretsResult = additionalLoader.loadRemoteSecrets();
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
