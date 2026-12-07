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
import core.main.CoreStarter;
import core.main.ModuleManager;
import core.secrets.SecretManager;
// own
import infra_plane.additional_modules.L2AppStarterImpl;

@ComponentScan(basePackages = {"infra_plane", "core"})
@SpringBootApplication
public class Main {
    public static void main(String[] args) throws Exception {
        try {
            ModuleManager.initTerminal();

            CoreStarter coreStarter = new CoreStarter();
            L2AppStarterImpl l2AppStarterImpl = new L2AppStarterImpl();
            
            ProcessingResult<Boolean> coreStartResult = coreStarter.processingWithResult();

            if (!coreStartResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start core layer.");
                System.exit(1);
                return;
            }

            l2AppStarterImpl.processing();
            
            springBootStart(args);        
            clearSecrets();

            ModuleManager.getTerminal().start();

        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Failed to start up [" + ModuleManager.getMainConfigurations().APP_NAME + "]", e);
            System.exit(1);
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