package io.github.dp3510.infra_plane.services;
// java
// mvn
// core
// own
import io.github.dp3510.core.main.ModuleManager;

public class Base_Service {
    public static String status() {
        String mesage = 
        "Core version" + "\t\t\t" + ModuleManager.getMainConfigurations().CORE_VERSION + "\n" +
        ModuleManager.getMainConfigurations().APP_NAME + "\t\t\tis up\n" +
        ModuleManager.getMainConfigurations().APP_NAME + "\t\t\tport " + ModuleManager.getNetworkConfigurations().APP_PORT + "\n";
        
        return mesage;
    }
}
