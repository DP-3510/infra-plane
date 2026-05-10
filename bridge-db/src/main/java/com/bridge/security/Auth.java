package com.bridge.security;

import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.dto.Universal_DTO;
import com.bridge.models.service.Service_Model;

public class Auth {

    public static Universal_DTO<Boolean> service(Service_Model service, String authHashKey) {
        
        if (service == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Can`t proceed, [service] is null");
        
        if (authHashKey == null || authHashKey.isEmpty()) 
            return Universal_DTO.error(LogStatus.WARNING, "Can`t proceed [authHashKey] is null or empty.");
        
        Boolean result = authHashKey.equals(service.getAuthHashKey());

        if (result) return Universal_DTO.success(LogStatus.INFO, "Authentication passed successfully.", result);
        else return Universal_DTO.error(LogStatus.WARNING, "Authentication has been failed.", result);
    }
}
