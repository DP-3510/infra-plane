package com.bridge.configs.secrets;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

import java.util.Arrays;

public class EnvSecrets {
    // VAULT
    private static char[] VAULT_SECRET_PATH;
    private static char[] VAULT_SECRET_TOKEN;

    // VAULT SECRET PATH
    public static char[] getVAULT_SECRET_PATH() { return VAULT_SECRET_PATH; }
    public static void setVAULT_SECRET_PATH(char[] newPATH) { VAULT_SECRET_PATH = newPATH; }

    // VAULT SECRET TOKEN
    public static char[] getVAULT_SECRET_TOKEN() { return VAULT_SECRET_TOKEN; }
    public static void setVAULT_SECRET_TOKEN(char[] newTOKEN) { VAULT_SECRET_TOKEN = newTOKEN; }

    public static void clear() {
        // VAULT
        if (VAULT_SECRET_PATH != null) Arrays.fill(VAULT_SECRET_PATH, '\0');
        if (VAULT_SECRET_TOKEN != null) Arrays.fill(VAULT_SECRET_TOKEN, '\0');

        Universal_DTO message = Universal_DTO.success(LogStatus.INFO, "Env secrets were cleared successfully.");
        System.out.println(message.getLog());
    }

    public static void validate() {
        // VAULT
        if (AppConfig.VAULT_USE) {
            if (VAULT_SECRET_PATH == null || VAULT_SECRET_PATH.length == 0) {
                Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Varaible [VAULT_SECRET_PATH] is null or empty.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }
            if (VAULT_SECRET_TOKEN == null || VAULT_SECRET_TOKEN.length == 0) {
                Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Varaible [VAULT_SECRET_TOKEN] is null or empty.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }
        }
    }
}
