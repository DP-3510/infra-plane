package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.models.config.ServicesConfigs_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import com.bridge.repositories.implementations.ServicesConfigs_RepositoryImpl;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.security.VerifyAccess;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ServicesConfigs_Service {
    // VARIABLES
    private final ServicesConfigs_RepositoryImpl servicesConfigsRepository;
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = AppConfig.INFRASTRUCTURE_DATA_BASE;
    public final String collectionName = AppConfig.CONFIGS_COLLECTION_NAME;

    // CONSTRUCTORS
    public ServicesConfigs_Service(ServicesConfigs_RepositoryImpl servicesConfigsRepository, Services_RepositoryImpl servicesRepository) {
        this.servicesConfigsRepository = servicesConfigsRepository;
        this.servicesRepository = servicesRepository;
    }

    // READ
    public Universal_DTO<Boolean> configExist(String requestMakerId, String AUTH_HASH_KEY, String requestedConfigId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            return Universal_DTO.success("[LOG] Config existence checked successfully. ", servicesConfigsRepository.exist(requestedConfigId));
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while checking config existence [" + e + "].");
        }
    }

    public Universal_DTO<ServicesConfigs_Model> getConfigById(String requestMakerId, String AUTH_HASH_KEY, String requestedConfigId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            Optional<ServicesConfigs_Model> requestedConfig = servicesConfigsRepository.findById(requestedConfigId);
            if (requestedConfig.isEmpty()) return Universal_DTO.error("[EXCEPTION] Requested config is not found.");

            return Universal_DTO.success("[LOG] Config retrieved successfully.", requestedConfig.get());
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding config by id [" + e + "].");
        }
    }

    public Universal_DTO<List<ServicesConfigs_Model>> getAllConfigs(String requestMakerId, String AUTH_HASH_KEY) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            List<ServicesConfigs_Model> configs = servicesConfigsRepository.findAll();
            if (configs == null) configs = new ArrayList<>();

            return Universal_DTO.success("[LOG] Configs retrieved successfully.", configs);

        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding the list of configs [" + e + "].");
        }
    }

    public Universal_DTO<List<ServicesConfigs_Model>> getOwnedConfigs(String requestMakerId, String AUTH_HASH_KEY) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withOutPermission(requestMakerService, AUTH_HASH_KEY);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            List<String> ownedConfigsId = requestMakerService.get().getConfigsId();
            List<ServicesConfigs_Model> ownedConfigs_Model = new ArrayList<>();

            for (int i = 0; i < ownedConfigsId.size(); i++) {
                Optional<ServicesConfigs_Model> config = servicesConfigsRepository.findById(ownedConfigsId.get(i));

                if (!config.isEmpty() && config.get().getIsActive())
                    ownedConfigs_Model.add(servicesConfigsRepository.findById(ownedConfigsId.get(i)).get());
            }

            if (ownedConfigs_Model.isEmpty()) return Universal_DTO.error("[EXCEPTION] No currently available configs for [" + requestMakerId + "].");
            else return Universal_DTO.success("[LOG] Owned configs retrieved successfully.", ownedConfigs_Model);
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding the list of owned configs [" + e + "].");
        }
    }

    // WRITE
    public Universal_DTO<String> createConfig(String requestMakerId, String AUTH_HASH_KEY, ServicesConfigs_Model newConfig) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            servicesConfigsRepository.save(newConfig);
            return Universal_DTO.success("[LOG] Config created successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while saving the new config [" + e + "].");
        }
    }

    public Universal_DTO<String> updateConfig(String requestMakerId, String AUTH_HASH_KEY, ServicesConfigs_Model configToUpdate) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            if (!servicesConfigsRepository.exist(configToUpdate.getConfigId()))
                return Universal_DTO.error("[EXCEPTION]Requested config to update is not found.");

            servicesConfigsRepository.update(configToUpdate);
            return Universal_DTO.success("[LOG] Config updated successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while updating config [" + e + "].");
        }
    }

    // DELETE
    public Universal_DTO<String> deleteConfigById(String requestMakerId, String AUTH_HASH_KEY, String configToDeleteById) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId); 
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            if (!servicesConfigsRepository.exist(configToDeleteById))
                return Universal_DTO.error("[EXCEPTION] Requested config to delete is not found.");

            servicesConfigsRepository.deleteById(configToDeleteById);
            return Universal_DTO.success("[LOG] Config deleted successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while deleting config [" + e + "].");
        }
    }
}
