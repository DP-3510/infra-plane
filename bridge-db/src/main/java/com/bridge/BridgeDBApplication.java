package com.bridge;

import com.bridge.configs.AppConfig;
import com.bridge.configs.AppConfigEnvLoader;
import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.configs.secrets.Secrets;
import com.bridge.configs.secrets.loaders.NotOptionalEnvSecretsLoader;
import com.bridge.configs.secrets.loaders.OptionalEnvSecretsLoader;
import com.bridge.configs.secrets.loaders.OptionalVaultSecretsLoader;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.Banner;

@SpringBootApplication
public class BridgeDBApplication {
    public static void main(String[] args) throws Exception {
        try {
            AppConfigEnvLoader.load();
            NotOptionalEnvSecretsLoader.load();
            
            OptionalEnvSecretsLoader.load();
            OptionalVaultSecretsLoader.load();
        
            // Disabled SpringBoot logs
            System.setProperty("logging.level.root", "WARN");
            System.setProperty("logging.level.org.springframework", "WARN");
    
            SpringApplication app = new SpringApplication(BridgeDBApplication.class);
            app.setBannerMode(Banner.Mode.OFF);
            app.setLogStartupInfo(false);
            app.run(args);
        
            // secrets clear
            Secrets.clear();
            EnvSecrets.clear();
            

            // Log status vars
            LogStatus logStatusSsl;
            if (AppConfig.SSL_ENABLED)
                logStatusSsl = LogStatus.INFO;
            else logStatusSsl = LogStatus.WARNING;

            LogStatus logStatusVault;
            if (AppConfig.VAULT_USE)
                logStatusVault = LogStatus.INFO;
            else logStatusVault = LogStatus.WARNING;

            // Messages
            Universal_DTO successMessage = Universal_DTO.success(LogStatus.INFO, "[" + AppConfig.APP_NAME + "] is up.");
            Universal_DTO portMessage = Universal_DTO.success(LogStatus.INFO, "PORT: \t \t" + "[" +AppConfig.PORT + "].");
            Universal_DTO sslMessage = Universal_DTO.success(logStatusSsl, "SSL_ENABLED: \t" + "[" +  AppConfig.SSL_ENABLED + "].");
            Universal_DTO vaultMessage = Universal_DTO.success(logStatusVault, "VAULT_USE: \t" + "[" + AppConfig.VAULT_USE + "].");

            // Out put
            System.out.println(successMessage.getLog());
            System.out.println(portMessage.getLog());
            System.out.println(sslMessage.getLog());
            System.out.println(vaultMessage.getLog());

        } catch (Exception e) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to start up [" + AppConfig.APP_NAME + "].", e);
            System.out.println(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
            System.exit(1);
        }
    }
}
