package com.bridge;

import com.bridge.configs.AppConfigLoader;
import com.bridge.configs.loaders.NotOptionalEnvSecretsLoader;
import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.configs.secrets.Secrets;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.configs.loaders.OptionalEnvSecretsLoader;
import com.bridge.configs.loaders.OptionalVaultSecretsLoader;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BridgeDBApplication {
    public static void main(String[] args) throws Exception {
        try {
            // Load all data from env
            AppConfigLoader.load();

            // Load secrets from env
            NotOptionalEnvSecretsLoader.load();

            // Optional load of rest of the secrets
            OptionalEnvSecretsLoader.load();
            OptionalVaultSecretsLoader.load();
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to start up server.", e);
            
            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            System.exit(1);
        }

        // Start Spring Boot
        SpringApplication.run(BridgeDBApplication.class, args);
        Universal_DTO successResult = Universal_DTO.success(LogStatus.INFO, "Server is up.");
        System.out.println(successResult.getLog());

        // Secrets clear
        Secrets.clear();
        EnvSecrets.clear();
    }
}
