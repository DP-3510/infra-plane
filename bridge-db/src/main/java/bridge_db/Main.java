package bridge_db;
// java
// spring
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.CoreStarter;
import core.configs.Main_Configurations;
import core.secrets.Network_Secrets;
import core.secrets.Vault_Secrets;
import core.terminal.Terminal;
// own
import bridge_db.additional_modules.AdditionalCoreStarter_Impl;
import bridge_db.additional_modules.secrets.AdditionalVault_Secrets;
import bridge_db.additional_modules.secrets.MongoDB_Secrets;

@ComponentScan(basePackages = {"bridge_db", "core"})
@SpringBootApplication
public class Main {
    public static void main(String[] args) throws Exception {
        try {
            CoreStarter coreStarter = new CoreStarter();
            AdditionalCoreStarter_Impl additionalCoreStarter = new AdditionalCoreStarter_Impl();
            
            coreStarter.start();
            additionalCoreStarter.tryTostart();
            
            new Thread(Terminal::start).start();
            springBootStart(args);
            
            MongoDB_Secrets.clear();
            Network_Secrets.clear();
            Vault_Secrets.clearNTW_VAULT_SECRETS();
            AdditionalVault_Secrets.clear();

        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Failed to start up [" + Main_Configurations.APP_NAME + "]", e);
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
}