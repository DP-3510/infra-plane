package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.tools.VerifyAccess;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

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

    // READ
    public UniversalResult_DTO<Boolean> serviceExist(String requestMakerId, String AUTH_HASH_KEY, String requestedServiceId) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.READ,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            return UniversalResult_DTO.success("[LOG] Service existence checked successfully. ", servicesRepositoryImpl.exist(requestedServiceId));
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while checking service existence [" + e + "].");
        }
    }

    public UniversalResult_DTO<Service_Model> getServiceById(String requestMakerId, String AUTH_HASH_KEY, String requestedServiceId) {
        try {

            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.READ,
                servicesRepositoryImpl
            );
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
    public UniversalResult_DTO<String> createService(String requestMakerId, String AUTH_HASH_KEY, Service_Model newService) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            servicesRepositoryImpl.save(newService);
            return UniversalResult_DTO.success("[LOG] New service has been added successfully.");
        }
        catch(Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving new service [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateService(String requestMakerId, String AUTH_HASH_KEY, Service_Model serviceToUpdate) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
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
    public UniversalResult_DTO<String> deleteById(String requestMakerId, String AUTH_HASH_KEY, String serviceToDeleteById) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.DELETE,
                servicesRepositoryImpl
            );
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
