package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
import com.bridge.security.Auth;
import com.bridge.security.ValidatePermission;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class Services_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepositoryImpl;
    public final String collectionName = AppConfig.SERVICES_COLLECTION_NAME;

    // CONSTRUCTORS
    public Services_Service(Services_RepositoryImpl servicesRepositoryImpl) {
        this.servicesRepositoryImpl = servicesRepositoryImpl;
    }

    // OTHER
    private UniversalResult_DTO<String> verifyAccess(String requestMakerId, String AUTH_CLEAR_KEY, Permissions_Model requiredPermission) {
        Optional<Service_Model> requestMakerService = servicesRepositoryImpl.findById(requestMakerId);

        if (requestMakerService.isEmpty() || requestMakerService.get() == null){
            return UniversalResult_DTO.error("[EXCEPTION] Can`t search service by id [" + requestMakerId + "], can`t proceed with out authentication.");
        }
        if (!requestMakerService.get().getIsActive()) {
            return UniversalResult_DTO.error("[EXCEPTION] Service [" + requestMakerId + "] currently is inactive.");
        }
        if (!Auth.service(requestMakerService, AUTH_CLEAR_KEY)) {
            return UniversalResult_DTO.error("[EXCEPTION] Authentication failed.");
        }
        if (!ValidatePermission.service(requestMakerService, collectionName, requiredPermission)) {
            return UniversalResult_DTO.error("[EXCEPTION] No permission: [" + requiredPermission + "] - For collection: [" + collectionName + "].");
        }

        return UniversalResult_DTO.success("[LOG] All verifications passed successfully.");
    }

    // READ
    public UniversalResult_DTO<Boolean> serviceExist(String requestMakerId, String AUTH_CLEAR_KEY, String requestedServiceId) {
        try {
            UniversalResult_DTO<String> response = verifyAccess(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.READ);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            return UniversalResult_DTO.success("[LOG] Service existence checked successfully. ", servicesRepositoryImpl.exist(requestedServiceId));
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while checking service existence [" + e + "].");
        }
    }

    public UniversalResult_DTO<Service_Model> getServiceById(String requestMakerId, String AUTH_CLEAR_KEY, String requestedServiceId) {
        try {

            UniversalResult_DTO<String> response = verifyAccess(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.READ);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            Optional<Service_Model> requestedService = servicesRepositoryImpl.findById(requestedServiceId);
            if (requestedService.isEmpty()) return UniversalResult_DTO.error("[EXCEPTION] Requested service is not found.");

            return UniversalResult_DTO.success("[LOG] Service has been found successfully.", requestedService.get());
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding service by id [" + e + "].");
        }
    }

    // WRITE
    public UniversalResult_DTO<String> createService(String requestMakerId, String AUTH_CLEAR_KEY, Service_Model newService) {
        try {
            UniversalResult_DTO<String> response = verifyAccess(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            servicesRepositoryImpl.save(newService);
            return UniversalResult_DTO.success("[LOG] New service has been added successfully.");
        }
        catch(Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving new service [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateService(String requestMakerId, String AUTH_CLEAR_KEY, Service_Model serviceToUpdate) {
        try {
            UniversalResult_DTO<String> response = verifyAccess(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!servicesRepositoryImpl.exist(serviceToUpdate.getId()))
                return UniversalResult_DTO.error("[EXCEPTION] Requested service to update is not found.");

            servicesRepositoryImpl.update(serviceToUpdate);
            return UniversalResult_DTO.success("[LOG] Update of service passed successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while updating service [" + e + "].");
        }
    }

    // DELETE
    public UniversalResult_DTO<String> deleteById(String requestMakerId, String AUTH_CLEAR_KEY, String serviceToDeleteById) {
        try {
            UniversalResult_DTO<String> response = verifyAccess(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.DELETE);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!servicesRepositoryImpl.exist(serviceToDeleteById))
                return UniversalResult_DTO.error("[EXCEPTION] Requested service to delete is not found.");

            servicesRepositoryImpl.deleteById(serviceToDeleteById);
            return UniversalResult_DTO.success("[LOG] Deletion of service by id passed successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while deleting service [" + e + "].");
        }
    }
}
