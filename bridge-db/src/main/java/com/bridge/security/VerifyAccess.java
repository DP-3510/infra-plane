package com.bridge.security;

import com.bridge.models.service.Service_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

public class VerifyAccess {
    
    public static Universal_DTO<String> withPermission(Service_Model requestMakerService, String authHashKey, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        if (requestMakerService == null){
            return Universal_DTO.error(LogStatus.WARNING, "[requestMakerService] is null.");
        }
        if (!requestMakerService.getIsActive()) {
            return Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");
        }
        
        Universal_DTO<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess()) {
            return Universal_DTO.error(authResult.getLog());
        }
        if (!ValidatePermission.service(requestMakerService, requiredPermission, requiredDataBase, requiredCollection).getData()) {
            return Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] has no permission: [" + requiredPermission + "]" +
            " for collection: [" + requiredCollection + "].");
        }

        return Universal_DTO.success(LogStatus.INFO,"All verifications passed successfully.");
    }

    public static Universal_DTO<String> withOutPermission(Service_Model requestMakerService, String authHashKey
    ) {
        if (requestMakerService == null)
            return Universal_DTO.error(LogStatus.WARNING, "[requestMakerService] is null.");
        
        if (!requestMakerService.getIsActive())
            return Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");
        
        Universal_DTO<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess())
            return Universal_DTO.error(authResult.getLog());

        return Universal_DTO.success(LogStatus.INFO, "All verifications passed successfully.");
    }
}
