package com.bridge.configs.loaders;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.Secrets;
import com.bridge.tools.Parse;

public class OptionalEnvSecretsLoader {

    private static boolean checkConfig() {
        if (AppConfig.VAULT_USE) System.out.println("[LOG] Using [OptionalVaultSecretsLoader.java] to load secrets.");
        return !AppConfig.VAULT_USE;
    }

    private static void setSecrets() {
        // SSL
        Secrets.setKEY_STORE_PWD(Parse.toCharArray("KEY_STORE_PWD", System.getenv("KEY_STORE_PWD")));
        Secrets.setTRUST_STORE_PWD(Parse.toCharArray("TRUST_STORE_PWD", System.getenv("TRUST_STORE_PWD")));

        // MONGO-DB
        Secrets.setMONGO_AUTH_PWD(Parse.toCharArray("MONGO_AUTH_PWD", System.getenv("MONGO_AUTH_PWD")));
    }

    public static void load() {
        if (checkConfig()) {
            setSecrets();
            Secrets.validate();
        }
    }
}
