package infra_plane;
// java
// mvn
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.Environment;
import core.lifecycle.ShutdownController;
import core.main.CoreBootstrap;
import core.main.ModuleManager;
import core.secrets.SecretManager;
import core.terminal.Terminal;
// own
import infra_plane.additional_modules.L2AppStarterImpl;

@ComponentScan(basePackages = {"infra_plane", "core"})
@SpringBootApplication
public class Main {

    private static final String APP_VERSION = "1.3.0-SNAPSHOT";

    public static void main(String[] args) {
        try {
            Environment environment = ModuleManager.getEnvironment();

            ProcessingResult<Boolean> coreStartResult = CoreBootstrap.builder()
                .appVersion(APP_VERSION)
                .environment(environment)
                .startTerminal(false)
                .build()
                .start();

            if (!coreStartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start core layer.");
                ShutdownController.shutdown(1);
                return;
            }

            ModuleManager.initTerminal();

            L2AppStarterImpl l2AppStarterImpl = new L2AppStarterImpl(environment);
            ProcessingResult<Boolean> l2StartResult = l2AppStarterImpl.processingWithResult();

            if (!l2StartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start L2 application layer.");
                ShutdownController.shutdown(1);
                return;
            }

            springBootStart(args);
            clearSecrets();

            Terminal terminal = ModuleManager.getTerminal();
            if (terminal == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, TERMINAL module is null.");
                ShutdownController.shutdown(1);
                return;
            }

            terminal.start();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Failed to start up [" + ModuleManager.getMainConfigurations().APP_NAME + "]", e);
            ShutdownController.shutdown(1);
        }
    }

    private static void springBootStart(String[] args) {
        // Disabled SpringBoot logs
        System.setProperty("logging.level.root", "WARN");
        System.setProperty("logging.level.org.springframework", "WARN");


        SpringApplication app = new SpringApplication(Main.class);


        app.setBannerMode(Banner.Mode.OFF);
        app.setLogStartupInfo(false);
        app.run(args);
    }

    private static void clearSecrets() {
        SecretManager secretManager = ModuleManager.getSecretManager();

        secretManager.remove("MONGO_DB_AUTH_DATA_BASE");
        secretManager.remove("MONGO_DB_AUTH_USER");
        secretManager.remove("MONGO_DB_AUTH_PWD");

        secretManager.remove("KEY_STORE_PWD");
        secretManager.remove("TRUST_STORE_PWD");
    }

}
