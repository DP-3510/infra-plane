package com.bridge.tools;

import java.util.Optional;
import org.springframework.stereotype.Service;

import com.bridge.security.*;
import com.bridge.models.service.Service_Model;
import com.bridge.models.service.Permissions_Model;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
import com.bridge.repositories.implementations.Services_RepositoryImpl;


@Service
public class VerifyAccess {
    public static UniversalResult_DTO<String> withPermission(String requestMakerId, String AUTH_HASH_KEY, 
        Permissions_Model requiredPermission, Services_RepositoryImpl servicesRepositoryImpl
    ) {

        Optional<Service_Model> requestMakerService = servicesRepositoryImpl.findById(requestMakerId);

        if (requestMakerService.isEmpty() || requestMakerService.get() == null){
            return UniversalResult_DTO.error("[EXCEPTION] Can`t find service by id [" + requestMakerId + "]," +
             "can`t proceed with out authentication.");
        }
        if (!requestMakerService.get().getIsActive()) {
            return UniversalResult_DTO.error("[EXCEPTION] Service [" + requestMakerId + "] currently is inactive.");
        }
        if (!Auth.service(requestMakerService, AUTH_HASH_KEY)) {
            return UniversalResult_DTO.error("[EXCEPTION] Authentication failed.");
        }
        if (!ValidatePermission.service(requestMakerService, AppConfig.SERVICES_COLLECTION_NAME, requiredPermission)) {
            return UniversalResult_DTO.error("[EXCEPTION] No permission: [" + requiredPermission + "]" +
            "For collection: [" + AppConfig.SERVICES_COLLECTION_NAME + "].");
        }

        return UniversalResult_DTO.success("[LOG] All verifications passed successfully.");
    }

    public static UniversalResult_DTO<String> withOutPermission(String requestMakerId, String AUTH_HASH_KEY,
        Services_RepositoryImpl servicesRepositoryImpl
    ) {
        Optional<Service_Model> requestMakerService = servicesRepositoryImpl.findById(requestMakerId);

        if (requestMakerService.isEmpty() || requestMakerService.get() == null){
            return UniversalResult_DTO.error("[EXCEPTION] Can`t find service by id [" + requestMakerId + "]," + 
            "can`t proceed with out authentication.");
        }
        if (!requestMakerService.get().getIsActive()) {
            return UniversalResult_DTO.error("[EXCEPTION] Service [" + requestMakerId + "] currently is inactive.");
        }
        if (!Auth.service(requestMakerService, AUTH_HASH_KEY)) {
            return UniversalResult_DTO.error("[EXCEPTION] Authentication failed.");
        }

        return UniversalResult_DTO.success("[LOG] All verifications passed successfully.");
    }
}
