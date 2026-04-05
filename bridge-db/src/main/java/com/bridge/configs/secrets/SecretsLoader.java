package com.bridge.configs.secrets;

import com.bridge.configs.AppConfig;
import com.bridge.tools.Parse;

public class SecretsLoader {

    private static boolean checkConfig() {
        if (AppConfig.VAULT_USE) System.out.println("[LOG] Using [VaultSecretsLoader.java] to load secrets.");
        return !AppConfig.VAULT_USE;
    }

    private static void setSecrets() {
        Secrets.setKEY_STORE_PWD(Parse.toCharArray("KEY_STORE_PWD", System.getenv("KEY_STORE_PWD")));
        Secrets.setTRUST_STORE_PWD(Parse.toCharArray("TRUST_STORE_PWD", System.getenv("TRUST_STORE_PWD")));
        Secrets.setMONGO_AUTH_PWD(Parse.toCharArray("MONGO_AUTH_PWD", System.getenv("MONGO_AUTH_PWD")));
    }

    public static void load() {
        if (checkConfig()) {
            setSecrets();
            Secrets.validate();
        }
    }
}
