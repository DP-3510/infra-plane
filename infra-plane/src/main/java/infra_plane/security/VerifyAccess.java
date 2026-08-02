package infra_plane.security;
// java
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Service_Model;
import infra_plane.models.service.Permissions_Model;

public class VerifyAccess {
    
    public static ProcessingResult withPermission(Service_Model requestMakerService, String authHashKey, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        ProcessingResult result;

        if (requestMakerService == null){
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requestMakerService] is null.");
        }
        if (!requestMakerService.getIsActive()) {
            result = ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");    
            return result;
        }
        
        ProcessingResult<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess()) {
            result = ProcessingResult.error(authResult.getLog());
            return result;
        }
        if (!ValidatePermission.service(requestMakerService, requiredPermission, requiredDataBase, requiredCollection).getData()) {
            result = ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] has no permission: [" + requiredPermission + "]" +
            " for collection: [" + requiredCollection + "].");                    
            return result;
        }

        return ProcessingResult.success(LogStatus.INFO,"All verifications passed successfully.");
    }

    public static ProcessingResult withOutPermission(Service_Model requestMakerService, String authHashKey
    ) {
        ProcessingResult result;

        if (requestMakerService == null)
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requestMakerService] is null.");
        
        if (!requestMakerService.getIsActive()) {
            result = ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");                    
            return result;
        }            
        
        ProcessingResult<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess()) {
            result = ProcessingResult.error(authResult.getLog());                    
            return result;
        }            

        return ProcessingResult.success(LogStatus.INFO, "All verifications passed successfully.");
    }
}
