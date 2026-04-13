package com.bridge.configs.secrets;

import com.bridge.configs.AppConfig;

import java.util.Arrays;

public class EnvSecrets {
    // VAULT
    private static char[] VAULT_SECRET_PATH;
    private static char[] VAULT_SECRET_TOKEN;

    // VAULT SECRET PATH
    public static char[] getVAULT_SECRET_PATH() { return VAULT_SECRET_PATH; }
    public static void setVAULT_SECRET_PATH(char[] newPATH) { VAULT_SECRET_PATH = newPATH; }

    // VAULT SECRET PATH
    public static char[] getVAULT_SECRET_TOKEN() { return VAULT_SECRET_TOKEN; }
    public static void setVAULT_SECRET_TOKEN(char[] newTOKEN) { VAULT_SECRET_TOKEN = newTOKEN; }

    public static void clear() {
        // VAULT
        if (VAULT_SECRET_PATH != null) Arrays.fill(VAULT_SECRET_PATH, '\0');
        if (VAULT_SECRET_TOKEN != null) Arrays.fill(VAULT_SECRET_TOKEN, '\0');

        System.out.println("[LOG] Env secrets were cleared successfully.");
    }

    public static void validate() {
        // VAULT
        if (AppConfig.VAULT_USE) {
            if (VAULT_SECRET_PATH == null || VAULT_SECRET_PATH.length == 0) {
                throw new IllegalStateException("[EXCEPTION] Env secret [VAULT_SECRET_PATH] is not set or empty.");
            }
            if (VAULT_SECRET_TOKEN == null || VAULT_SECRET_TOKEN.length == 0) {
                throw new IllegalStateException("[EXCEPTION] Env secret [VAULT_SECRET_TOKEN] is not set or empty.");
            }
        }
    }
}
