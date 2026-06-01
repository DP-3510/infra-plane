package com.bridge.security;

import com.bridge.models.service.Service_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

public class VerifyAccess {
    
    public static Universal_DTO withPermission(Service_Model requestMakerService, String authHashKey, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        Universal_DTO result;

        if (requestMakerService == null){
            return Universal_DTO.error(LogStatus.WARNING, "[requestMakerService] is null.");
        }
        if (!requestMakerService.getIsActive()) {
            result = Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");
            
            System.out.println(result.getLog());
            return result;
        }
        
        Universal_DTO<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess()) {
            result = Universal_DTO.error(authResult.getLog());
            
            System.out.println(result.getLog());
            return result;
        }
        if (!ValidatePermission.service(requestMakerService, requiredPermission, requiredDataBase, requiredCollection).getData()) {
            result = Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] has no permission: [" + requiredPermission + "]" +
            " for collection: [" + requiredCollection + "].");
            
            System.out.println(result.getLog());
            return result;
        }

        return Universal_DTO.success(LogStatus.INFO,"All verifications passed successfully.");
    }

    public static Universal_DTO withOutPermission(Service_Model requestMakerService, String authHashKey
    ) {
        Universal_DTO result;

        if (requestMakerService == null)
            return Universal_DTO.error(LogStatus.WARNING, "[requestMakerService] is null.");
        
        if (!requestMakerService.getIsActive()) {
            result = Universal_DTO.error(LogStatus.WARNING, "Service [" + requestMakerService.getId() + "] currently is inactive.");
            
            System.out.println(result.getLog());
            return result;
        }            
        
        Universal_DTO<Boolean> authResult = Auth.service(requestMakerService, authHashKey);
        if (!authResult.getSuccess()) {
            result = Universal_DTO.error(authResult.getLog());
            
            System.out.println(result.getLog());
            return result;
        }            

        return Universal_DTO.success(LogStatus.INFO, "All verifications passed successfully.");
    }
}
