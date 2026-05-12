package com.bridge.configs.secrets.loaders;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.tools.Parse;

public class NotOptionalEnvSecretsLoader {

    private static void setSecrets() {
        if (AppConfig.VAULT_USE) {
            EnvSecrets.setVAULT_SECRET_PATH(Parse.toCharArray("VAULT_SECRET_PATH", System.getenv("VAULT_SECRET_PATH")));
            EnvSecrets.setVAULT_SECRET_TOKEN(Parse.toCharArray("VAULT_SECRET_TOKEN", System.getenv("VAULT_SECRET_TOKEN")));
        }
    }

    public static void load() {
        setSecrets();
        EnvSecrets.validate();
    }
}
