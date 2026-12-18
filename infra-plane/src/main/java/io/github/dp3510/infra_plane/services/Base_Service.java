package io.github.dp3510.infra_plane.services;
// java
// mvn
// core
// own
import io.github.dp3510.core.core.ModuleManager;

public class Base_Service {
    public static String status() {
        String message =
        "Core version" + "\t\t\t" + ModuleManager.getMainModule().CORE_VERSION + "\n" +
        ModuleManager.getMainModule().APP_NAME + "\t\t\tis up\n" +
        ModuleManager.getMainModule().APP_NAME + "\t\t\tport " + ModuleManager.getNetworkModule().APP_PORT + "\n";
        
        return message;
    }
}
