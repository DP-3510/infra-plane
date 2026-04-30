package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;

import com.bridge.tools.VerifyAccess;

import com.bridge.models.config.ServicesConfigs_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import com.bridge.repositories.implementations.ServicesConfigs_RepositoryImpl;
import com.bridge.repositories.implementations.Services_RepositoryImpl;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ServicesConfigs_Service {
    // VARIABLES
    private final ServicesConfigs_RepositoryImpl servicesConfigsRepositoryImpl;
    private final Services_RepositoryImpl servicesRepositoryImpl;
    public final String collectionName = AppConfig.CONFIGS_COLLECTION_NAME;

    // CONSTRUCTORS
    public ServicesConfigs_Service(ServicesConfigs_RepositoryImpl servicesConfigsRepositoryImpl, Services_RepositoryImpl servicesRepositoryImpl) {
        this.servicesConfigsRepositoryImpl = servicesConfigsRepositoryImpl;
        this.servicesRepositoryImpl = servicesRepositoryImpl;
    }

    // READ
    public UniversalResult_DTO<Boolean> configExist(String requestMakerId, String AUTH_HASH_KEY, String requestedConfigId) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.READ,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            return UniversalResult_DTO.success("[LOG] Config existence checked successfully. ", servicesConfigsRepositoryImpl.exist(requestedConfigId));
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while checking config existence [" + e + "].");
        }
    }

    public UniversalResult_DTO<ServicesConfigs_Model> getConfigById(String requestMakerId, String AUTH_HASH_KEY, String requestedConfigId) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.READ,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            Optional<ServicesConfigs_Model> requestedConfig = servicesConfigsRepositoryImpl.findById(requestedConfigId);
            if (requestedConfig.isEmpty()) return UniversalResult_DTO.error("[EXCEPTION] Requested config is not found.");

            return UniversalResult_DTO.success("[LOG] Config retrieved successfully.", requestedConfig.get());
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding config by id [" + e + "].");
        }
    }

    public UniversalResult_DTO<List<ServicesConfigs_Model>> getAllConfigs(String requestMakerId, String AUTH_HASH_KEY) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.READ,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            List<ServicesConfigs_Model> configs = servicesConfigsRepositoryImpl.findAll();
            if (configs == null) configs = new ArrayList<>();

            return UniversalResult_DTO.success("[LOG] Configs retrieved successfully.", configs);

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding the list of configs [" + e + "].");
        }
    }

    public UniversalResult_DTO<List<ServicesConfigs_Model>> getOwnedConfigs(String requestMakerId, String AUTH_HASH_KEY) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withOutPermission(requestMakerId, AUTH_HASH_KEY, servicesRepositoryImpl);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            Optional<Service_Model> requestMakerService = servicesRepositoryImpl.findById(requestMakerId);
            List<String> ownedConfigsId = requestMakerService.get().getConfigsId();
            
            List<ServicesConfigs_Model> ownedConfigs_Model = new ArrayList<>();

            for (int i = 0; i < ownedConfigsId.size(); i++) {
                Optional<ServicesConfigs_Model> config = servicesConfigsRepositoryImpl.findById(ownedConfigsId.get(i));

                if (!config.isEmpty() && config.get().getIsActive())
                    ownedConfigs_Model.add(servicesConfigsRepositoryImpl.findById(ownedConfigsId.get(i)).get());
            }

            if (ownedConfigs_Model.isEmpty()) return UniversalResult_DTO.error("[EXCEPTION] No currently available configs for [" + requestMakerId + "].");
            else return UniversalResult_DTO.success("[LOG] Owned configs retrieved successfully.", ownedConfigs_Model);
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding the list of owned configs [" + e + "].");
        }
    }

    // WRITE
    public UniversalResult_DTO<String> createConfig(String requestMakerId, String AUTH_CLEAR_KEY, ServicesConfigs_Model newConfig) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            servicesConfigsRepositoryImpl.save(newConfig);
            return UniversalResult_DTO.success("[LOG] Config created successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving the new config [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateConfig(String requestMakerId, String AUTH_CLEAR_KEY, ServicesConfigs_Model configToUpdate) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!servicesConfigsRepositoryImpl.exist(configToUpdate.getConfigId()))
                return UniversalResult_DTO.error("[EXCEPTION]Requested config to update is not found.");

            servicesConfigsRepositoryImpl.update(configToUpdate);
            return UniversalResult_DTO.success("[LOG] Config updated successfully.");

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while updating config [" + e + "].");
        }
    }

    // DELETE
    public UniversalResult_DTO<String> deleteConfigById(String requestMakerId, String AUTH_CLEAR_KEY, String configToDeleteById) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.DELETE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!servicesConfigsRepositoryImpl.exist(configToDeleteById))
                return UniversalResult_DTO.error("[EXCEPTION] Requested config to delete is not found.");

            servicesConfigsRepositoryImpl.deleteById(configToDeleteById);
            return UniversalResult_DTO.success("[LOG] Config deleted successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while deleting config [" + e + "].");
        }
    }
}
