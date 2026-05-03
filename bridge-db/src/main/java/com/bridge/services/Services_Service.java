package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.security.VerifyAccess;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
public class Services_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = AppConfig.INFRASTRUCTURE_DATA_BASE;
    public final String collectionName = AppConfig.SERVICES_COLLECTION_NAME;

    // CONSTRUCTORS
    public Services_Service(Services_RepositoryImpl servicesRepository) {
        this.servicesRepository = servicesRepository;
    }

    // READ
    public Universal_DTO<Boolean> serviceExist(String requestMakerId, String AUTH_HASH_KEY, String requestedServiceId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            return Universal_DTO.success("[LOG] Service existence checked successfully. ", servicesRepository.exist(requestedServiceId));
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while checking service existence [" + e + "].");
        }
    }

    public Universal_DTO<Service_Model> getServiceById(String requestMakerId, String AUTH_HASH_KEY, String requestedServiceId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            return Universal_DTO.success("[LOG] Service has been found successfully.", requestMakerService.get());
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding service by id [" + e + "].");
        }
    }

    // WRITE
    public Universal_DTO<String> createService(String requestMakerId, String AUTH_HASH_KEY, Service_Model newService) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            servicesRepository.save(newService);
            return Universal_DTO.success("[LOG] New service has been added successfully.");
        }
        catch(Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while saving new service [" + e + "].");
        }
    }

    public Universal_DTO<String> updateService(String requestMakerId, String AUTH_HASH_KEY, Service_Model serviceToUpdate) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            if (!servicesRepository.exist(serviceToUpdate.getId()))
                return Universal_DTO.error("[EXCEPTION] Requested service to update is not found.");

            servicesRepository.update(serviceToUpdate);
            return Universal_DTO.success("[LOG] Update of service passed successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while updating service [" + e + "].");
        }
    }

    // DELETE
    public Universal_DTO<String> deleteById(String requestMakerId, String AUTH_HASH_KEY, String serviceToDeleteById) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            if (!servicesRepository.exist(serviceToDeleteById))
                return Universal_DTO.error("[EXCEPTION] Requested service to delete is not found.");
            
            servicesRepository.deleteById(serviceToDeleteById);
            return Universal_DTO.success("[LOG] Deletion of service by id passed successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while deleting service [" + e + "].");
        }
    }
}
