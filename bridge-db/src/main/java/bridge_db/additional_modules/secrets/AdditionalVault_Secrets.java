package bridge_db.additional_modules.secrets;
// java
import java.util.Arrays;
// spring
// core
// own

public class AdditionalVault_Secrets {
    private static char[] ADDITIONAL_VAULT_SECRET_PATH;
    private static char[] ADDITIONAL_VAULT_SECRET_TOKEN;

    private static boolean ADDITIONAL_VAULT_SECRETS_ARE_SET = false;
    

    public static char[] getADDITIONAL_VAULT_SECRET_PATH() { return ADDITIONAL_VAULT_SECRET_PATH; }
    public static void setADDITIONAL_VAULT_SECRET_PATH(char[] newADDITIONAL_VAULT_SECRET_PATH) {
        ADDITIONAL_VAULT_SECRET_PATH = newADDITIONAL_VAULT_SECRET_PATH;
        validateADDITIONAL_VAULT_SECRETS();
    }

    public static char[] getADDITIONAL_VAULT_SECRET_TOKEN() { return ADDITIONAL_VAULT_SECRET_TOKEN; }
    public static void setADDITIONAL_VAULT_SECRET_TOKEN(char[] newADDITIONAL_VAULT_SECRET_TOKEN) {
        ADDITIONAL_VAULT_SECRET_TOKEN = newADDITIONAL_VAULT_SECRET_TOKEN;
        validateADDITIONAL_VAULT_SECRETS();
    }

    public static boolean getMONGO_DB_VAULT_SECRETS_ARE_SET() { return ADDITIONAL_VAULT_SECRETS_ARE_SET; }
    private static void validateADDITIONAL_VAULT_SECRETS() {
        boolean result = true;

        if (ADDITIONAL_VAULT_SECRET_PATH == null || ADDITIONAL_VAULT_SECRET_PATH.length == 0)
            result = false;
        if (ADDITIONAL_VAULT_SECRET_TOKEN == null || ADDITIONAL_VAULT_SECRET_TOKEN.length == 0)
            result = false;

        ADDITIONAL_VAULT_SECRETS_ARE_SET = result;
    }

    public static void clear() {
        if (ADDITIONAL_VAULT_SECRET_PATH != null) Arrays.fill(ADDITIONAL_VAULT_SECRET_PATH, '\0');
        if (ADDITIONAL_VAULT_SECRET_TOKEN != null) Arrays.fill(ADDITIONAL_VAULT_SECRET_TOKEN, '\0');
        
        ADDITIONAL_VAULT_SECRETS_ARE_SET = false;   
    }

}
