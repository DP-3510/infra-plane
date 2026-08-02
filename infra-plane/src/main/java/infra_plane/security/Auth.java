package infra_plane.security;
// java
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Service_Model;

public class Auth {

    public static ProcessingResult<Boolean> service(Service_Model service, String authHashKey) {
        if (service == null)
            return ProcessingResult.error(LogStatus.ERROR, "Can`t proceed, variable [service] is null");
        
        if (authHashKey == null || authHashKey.isEmpty()) 
            return ProcessingResult.error(LogStatus.ERROR, "Can`t proceed variable [authHashKey] is null or empty.");
        
        Boolean result = authHashKey.equals(service.getAuthHashKey());

        if (result) return ProcessingResult.success(LogStatus.INFO, "Authentication passed successfully.", result);
        else return ProcessingResult.error(LogStatus.ERROR, "Authentication has been failed.", result);
    }
}
