package com.bridge;

import com.bridge.configs.AppConfigLoader;
import com.bridge.configs.loaders.NotOptionalEnvSecretsLoader;
import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.configs.secrets.Secrets;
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
            System.err.println("[FATAL] Failed to start up application [" + e.getMessage() + "].");
            e.printStackTrace();
            System.exit(1);
        }

        // Start Spring Boot
        SpringApplication.run(BridgeDBApplication.class, args);
        System.out.println("[LOG] Server is up successfully.");

        // Secrets clear
        Secrets.clear();
        EnvSecrets.clear();

    }
}
