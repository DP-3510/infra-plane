package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.models.config.Config_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import com.bridge.repositories.implementations.Configs_RepositoryImpl;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.security.VerifyAccess;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;

@Service
public class Configs_Service {
    // VARIABLES
    private final Configs_RepositoryImpl configsRepository;
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = AppConfig.INFRASTRUCTURE_DATA_BASE;
    public final String collectionName = AppConfig.CONFIGS_COLLECTION_NAME;

    // CONSTRUCTORS
    public Configs_Service(Configs_RepositoryImpl configsRepository, Services_RepositoryImpl servicesRepository) {
        this.configsRepository = configsRepository;
        this.servicesRepository = servicesRepository;
    }

    // READ
    public Universal_DTO<Boolean> configExist(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());
            
            return configsRepository.exist(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed check config existance by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<Config_Model> getConfigById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            Universal_DTO<Config_Model> configResult = configsRepository.findById(id);
            return configResult;
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get config by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<List<Config_Model>> getAllConfigs(String requestMakerId, String authHashKey) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return configsRepository.findAll();
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get all configs.", e);

            System.err.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // WRITE
    public Universal_DTO<String> createConfig(String requestMakerId, String authHashKey, Config_Model newConfig) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return configsRepository.save(newConfig);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to save config.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<String> updateConfig(String requestMakerId, String authHashKey, Config_Model configToUpdate) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return configsRepository.update(configToUpdate);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to update config by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // DELETE
    public Universal_DTO<String> deleteConfigById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return configsRepository.deleteById(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed delete config by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
    
    // OTHER
    public Universal_DTO<Config_Model> getOwnedConfigById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult =
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            List<String> ownedConfigs = serviceResult.getData().getOwnedConfigs();
            if (ownedConfigs == null || ownedConfigs.size() == 0)
                return Universal_DTO.error(LogStatus.INFO, "Service [" + requestMakerId + "] has no owned configs.");

            Universal_DTO<Config_Model> configResult = configsRepository.findById(id);
            if (!configResult.getSuccess())
                return Universal_DTO.error(configResult.getLog());
            
            if (!configResult.getData().getIsActive())
                return Universal_DTO.error(LogStatus.INFO, "Config [" + id + "] is currently inactive.");

            if (!ownedConfigs.contains(id))
                return Universal_DTO.error(LogStatus.INFO, "Service [" + requestMakerId + "] has no owned config named [" + id + "].");

            return configResult;
        }
        catch (Exception e) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get owned config by id.", e);
            
            System.out.println(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
            return Universal_DTO.error(exceptionMessage.getLog());
        }
    }

    public Universal_DTO<List<Config_Model>> getOwnedConfigs(String requestMakerId, String authHashKey) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            if (serviceResult.getData().getOwnedConfigs().size() == 0)
                return Universal_DTO.success(LogStatus.INFO, "Service [" + requestMakerId + "] has no avaliable configs.");

            List<String> ownedConfigsId = serviceResult.getData().getOwnedConfigs();
            List<Config_Model> ownedConfigs = new ArrayList<>();

            for (int i = 0; i < ownedConfigsId.size(); i++) {
                Universal_DTO<Config_Model> configResult = configsRepository.findById(ownedConfigsId.get(i));
                
                if (configResult.getSuccess() && configResult.getData().getIsActive())
                    ownedConfigs.add(configResult.getData());
            }
            
            return Universal_DTO.success(LogStatus.INFO, "Owned configs retrieved successfully.", ownedConfigs);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed retrive owned configs.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
}
