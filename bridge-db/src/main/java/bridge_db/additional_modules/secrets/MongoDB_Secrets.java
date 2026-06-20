package bridge_db.additional_modules.secrets;
// java
import java.util.Arrays;
// spring
// core
// own

public class MongoDB_Secrets {
    private static char[] MONGO_DB_AUTH_DATA_BASE;
    
    private static char[] MONGO_DB_AUTH_USER;
    private static char[] MONGO_DB_AUTH_PWD;

    private static boolean ARE_SET = false;
    public static boolean getARE_SET() { return ARE_SET; }

    public static char[] getMONGO_DB_AUTH_DATA_BASE() { return MONGO_DB_AUTH_DATA_BASE; }
    public static void setMONGO_DB_AUTH_DATA_BASE(char[] newMONGO_DB_AUTH_DATA_BASE) { 
        MONGO_DB_AUTH_DATA_BASE = newMONGO_DB_AUTH_DATA_BASE;
        validate();
    }

    public static char[] getMONGO_DB_AUTH_USER() { return MONGO_DB_AUTH_USER; }
    public static void setMONGO_DB_AUTH_USER(char[] newMONGO_DB_AUTH_USER) { 
        MONGO_DB_AUTH_USER = newMONGO_DB_AUTH_USER;
        validate();
    }

    public static char[] getMONGO_DB_AUTH_PWD() { return MONGO_DB_AUTH_PWD; }
    public static void setMONGO_DB_AUTH_PWD(char[] newMONGO_DB_AUTH_PWD) { 
        MONGO_DB_AUTH_PWD = newMONGO_DB_AUTH_PWD;
        validate();
    }

    private static void validate() {
        boolean result = true;

        if (MONGO_DB_AUTH_DATA_BASE == null || MONGO_DB_AUTH_DATA_BASE.length == 0)
            result = false;
        if (MONGO_DB_AUTH_USER == null || MONGO_DB_AUTH_USER.length == 0)
            result = false;
        if (MONGO_DB_AUTH_PWD == null || MONGO_DB_AUTH_PWD.length == 0)
            result= false;
        
        ARE_SET = result;
    }

    public static void clear() {
        if (MONGO_DB_AUTH_DATA_BASE != null) Arrays.fill(MONGO_DB_AUTH_DATA_BASE, '\0');
        if (MONGO_DB_AUTH_USER != null) Arrays.fill(MONGO_DB_AUTH_USER, '\0');
        if (MONGO_DB_AUTH_PWD != null) Arrays.fill(MONGO_DB_AUTH_PWD, '\0');
        
        ARE_SET = false;
    }

}
