package bridge_db.services;
// java
// spring
// core
import core.configs.Main_Configurations;
import core.configs.Network_Configurations;
// own

public class Base_Service {
    public static String status() {
        String mesage = 
        "Core version" + "\t\t\t" + Main_Configurations.CORE_VERSION + "\n" +
        Main_Configurations.APP_NAME + "\t\t\tis up\n" +
        Main_Configurations.APP_NAME + "\t\t\tport " + Network_Configurations.APP_PORT + "\n";
        
        return mesage;
    }
}
