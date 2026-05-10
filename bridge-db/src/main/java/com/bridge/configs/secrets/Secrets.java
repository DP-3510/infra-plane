package com.bridge.configs.secrets;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

import java.util.Arrays;

public class Secrets {
    // SSL
    private static char[] KEY_STORE_PWD;
    private static char[] TRUST_STORE_PWD;

    // OTHER
    private static char[] MONGO_AUTH_PWD;

    // KEY STORE PWD
    public static char[] getKEY_STORE_PWD() { return KEY_STORE_PWD; }
    public static void setKEY_STORE_PWD(char[] NEW_PWD) { KEY_STORE_PWD = NEW_PWD; }

    // TRUST STORE PWD
    public static char[] getTRUST_STORE_PWD() { return TRUST_STORE_PWD; }
    public static void setTRUST_STORE_PWD(char[] NEW_PWD) { TRUST_STORE_PWD = NEW_PWD; }

    // MONGO AUTH PWD
    public static char[] getMONGO_AUTH_PWD() { return MONGO_AUTH_PWD; }
    public static void setMONGO_AUTH_PWD(char[] NEW_PWD) { MONGO_AUTH_PWD = NEW_PWD; }

    public static void clear() {
        // SSL
        if (KEY_STORE_PWD != null) Arrays.fill(KEY_STORE_PWD, '\0');
        if (TRUST_STORE_PWD != null) Arrays.fill(TRUST_STORE_PWD, '\0');

        // MONGO-DB
        if (MONGO_AUTH_PWD != null) Arrays.fill(MONGO_AUTH_PWD, '\0');
        
        Universal_DTO message = Universal_DTO.success(LogStatus.INFO, "Secrets were cleared successfully.");
        System.out.println(message.getLog());
    }

    public static void validate() {
        // SSL
        if (AppConfig.SSL_ENABLED) {
            if (KEY_STORE_PWD == null || KEY_STORE_PWD.length == 0) {
                Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Secret [KEY_STORE_PWD] is not set or empty.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }
            if (TRUST_STORE_PWD == null || TRUST_STORE_PWD.length == 0) {
                Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Secret [TRUST_STORE_PWD] is not set or empty.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }
        }

        // MONGO-DB
        if (MONGO_AUTH_PWD == null || MONGO_AUTH_PWD.length == 0) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Secret [MONGO_AUTH_PWD] is not set or empty.");
            throw new IllegalStateException(exceptionMessage.getLog());
        }
    }
}
