package com.bridge;

import com.bridge.configs.AppConfigLoader;
import com.bridge.configs.secrets.Secrets;
import com.bridge.configs.secrets.SecretsLoader;
import com.bridge.configs.secrets.VaultSecretsLoader;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BridgeDBApplication {
    public static void main(String[] args) throws Exception {
        try {
            // Load all data from env
            AppConfigLoader.load();

            // Load secrets
            VaultSecretsLoader.load();
            SecretsLoader.load();
        }
        catch (Exception e) {
            System.err.println("[FATAL] Failed to start up application [" + e.getMessage() + "].");
            e.printStackTrace();
            System.exit(1);
        }

        //Start Spring Boot
        SpringApplication.run(BridgeDBApplication.class, args);
        System.out.println("[LOG] Server is up successfully.");
        Secrets.clear();
    }
}
