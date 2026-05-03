package com.bridge.security;

import java.util.Optional;
import com.bridge.models.service.Service_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.dto.Universal_DTO;

public class VerifyAccess {
    
    public static Universal_DTO<String> withPermission(Optional<Service_Model> requestMakerService, String AUTH_HASH_KEY, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        if (requestMakerService.isEmpty() || requestMakerService.get() == null){
            return Universal_DTO.error("[EXCEPTION] Can`t find service by id [" + requestMakerService.get().getId() + "]," +
             "can`t proceed with out authentication.");
        }
        if (!requestMakerService.get().getIsActive()) {
            return Universal_DTO.error("[EXCEPTION] Service [" + requestMakerService.get().getId() + "] currently is inactive.");
        }
        if (!Auth.service(requestMakerService, AUTH_HASH_KEY)) {
            return Universal_DTO.error("[EXCEPTION] Authentication failed.");
        }
        if (!ValidatePermission.service(requestMakerService, requiredPermission, requiredDataBase, requiredCollection)) {
            return Universal_DTO.error("[EXCEPTION] The service [" + requestMakerService.get().getId() + "] has no permission: [" + requiredPermission + "]" +
            " For collection: [" + requiredCollection + "].");
        }

        return Universal_DTO.success("[LOG] All verifications passed successfully.");
    }

    public static Universal_DTO<String> withOutPermission(Optional<Service_Model> requestMakerService, String AUTH_HASH_KEY
    ) {
        if (requestMakerService.isEmpty() || requestMakerService.get() == null){
            return Universal_DTO.error("[EXCEPTION] Can`t find service by id [" + requestMakerService.get().getId() + "]," + 
            "can`t proceed with out authentication.");
        }
        if (!requestMakerService.get().getIsActive()) {
            return Universal_DTO.error("[EXCEPTION] Service [" + requestMakerService.get().getId() + "] currently is inactive.");
        }
        if (!Auth.service(requestMakerService, AUTH_HASH_KEY)) {
            return Universal_DTO.error("[EXCEPTION] Authentication failed.");
        }

        return Universal_DTO.success("[LOG] All verifications passed successfully.");
    }
}
