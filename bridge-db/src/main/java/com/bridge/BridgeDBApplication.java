package com.bridge;

import com.bridge.configs.AppConfig;
import com.bridge.configs.AppConfigEnvLoader;
import com.bridge.configs.ConfigurationSetter;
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
        
            ConfigurationSetter.set();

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
            LogStatus logStatusmTLS;
            if (AppConfig.SSL_ENABLED) {
                logStatusSsl = LogStatus.INFO;
                if (AppConfig.mTLS_ENABLED) {
                    logStatusmTLS = LogStatus.INFO;
                }
                else logStatusmTLS = LogStatus.WARNING;
            }
            else {
                logStatusSsl = LogStatus.WARNING;
                logStatusmTLS = LogStatus.WARNING;
            }

            LogStatus logStatusVault;
            if (AppConfig.VAULT_USE)
                logStatusVault = LogStatus.INFO;
            else logStatusVault = LogStatus.WARNING;

            // Messages
            Universal_DTO successMessage = Universal_DTO.success(LogStatus.INFO, "[" + AppConfig.APP_NAME + "] is up.");
            Universal_DTO portMessage = Universal_DTO.success(LogStatus.INFO, "PORT: \t \t" + "[" +AppConfig.PORT + "].");
            Universal_DTO sslMessage = Universal_DTO.success(logStatusSsl, "SSL_ENABLED: \t" + "[" +  AppConfig.SSL_ENABLED + "].");
            Universal_DTO tlsVMessage = Universal_DTO.success(LogStatus.INFO, "TLS_VERSION: \t" + "[" + AppConfig.TLS_VERSION + "].");
            Universal_DTO mTLSMessage = Universal_DTO.success(logStatusmTLS, "mTLS_ENABLED: \t" + "[" + AppConfig.mTLS_ENABLED + "].");
            Universal_DTO vaultMessage = Universal_DTO.success(logStatusVault, "VAULT_USE: \t" + "[" + AppConfig.VAULT_USE + "].");

            // Out put
            System.out.println(successMessage.getLog());
            System.out.println(portMessage.getLog());
            System.out.println(sslMessage.getLog());
            if (AppConfig.SSL_ENABLED) System.out.println(tlsVMessage.getLog());
            System.err.println(mTLSMessage.getLog());
            System.out.println(vaultMessage.getLog());

        } catch (Exception e) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to start up [" + AppConfig.APP_NAME + "].", e);
            System.out.println(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
            System.exit(1);
        }
    }
}
