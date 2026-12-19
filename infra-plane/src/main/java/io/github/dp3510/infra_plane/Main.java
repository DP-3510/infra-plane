package io.github.dp3510.infra_plane;
// java
// mvn
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
// core
import io.github.dp3510.core.core.CoreBootstrapModule;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.lifecycle.ShutdownControllerModule;
import io.github.dp3510.core.terminal.TerminalModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.main.L2AppStarterImpl;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.tools.InfraPlaneVersion;

@ComponentScan(basePackages = {"io.github.dp3510.infra_plane", "io.github.dp3510.core"})
@SpringBootApplication
public class Main {

    public static void main(String[] args) {
        try {
            LxEnvironmentInt environment = ModuleManager.getEnvironment();

            ProcessingResult<Boolean> coreStartResult = CoreBootstrapModule.builder()
                .appVersion(InfraPlaneVersion.get())
                .environment(environment)
                .startTerminal(false)
                .build()
                .start();

            if (!coreStartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start core layer.");
                ShutdownControllerModule.shutdown(1);
                return;
            }

            // non-daemon terminal thread keeps the JVM alive after the
            // Tomcat threads die on $ spring-stop
            ModuleManager.initTerminal(false);

            L2AppStarterImpl l2AppStarterImpl = new L2AppStarterImpl(environment);
            ProcessingResult<Boolean> l2StartResult = l2AppStarterImpl.processingWithResult();

            if (!l2StartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start L2 application layer.");
                ShutdownControllerModule.shutdown(1);
                return;
            }

            ProcessingResult<Boolean> springBootStartResult = springBootStart(environment, args);

            if (!springBootStartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start the spring application layer.");
                ShutdownControllerModule.shutdown(1);
                return;
            }

            TerminalModule terminal = ModuleManager.getTerminal();
            if (terminal == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, TERMINAL module is null.");
                ShutdownControllerModule.shutdown(1);
                return;
            }

            terminal.start();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Failed to start up [" + ModuleManager.getMainModule().APP_NAME + "]", e);
            ShutdownControllerModule.shutdown(1);
        }
    }

    private static ProcessingResult<Boolean> springBootStart(
        LxEnvironmentInt environment,
        String[] args
    ) {
        try {
            SpringRuntimeModule springRuntimeModule = new SpringRuntimeModule(environment);

            if (!ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, springRuntimeModule)) {
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register the spring runtime module.");
            }

            // no secret reseed on the boot path: secrets were loaded once
            // by the core and L2 bootstrap and have not been cleared yet
            ProcessingResult<Boolean> launchInitialResult = springRuntimeModule.launchInitial(args);
            if (!launchInitialResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to launch the spring application context.");

            ProcessingResult<Boolean> clearSecretsResult = springRuntimeModule.clearSecrets();
            if (!clearSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to clear the spring runtime secrets.");

            return ProcessingResult.success(LogStatus.INFO, "The spring application context was launched.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while starting the spring application context.", e);
        }
    }

}
