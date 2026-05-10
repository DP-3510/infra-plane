package com.bridge.services;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.security.VerifyAccess;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;
import org.springframework.stereotype.Service;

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
    public Universal_DTO<Boolean> serviceExist(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLogStatus(), serviceResult.getLog());
            
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLogStatus(), securityResult.getLog());

            return servicesRepository.exist(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed check service existance by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<Service_Model> getServiceById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLog());

            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());
            
            return servicesRepository.findById(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get service by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // WRITE
    public Universal_DTO<String> saveService(String requestMakerId, String authHashKey, Service_Model newService) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLogStatus(), serviceResult.getLog());

            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLogStatus(), securityResult.getLog());

            if (!securityResult.getSuccess()) return Universal_DTO.error(securityResult.getLog());
            return servicesRepository.save(newService);
        }
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to save service.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<String> updateService(String requestMakerId, String authHashKey, Service_Model serviceToUpdate) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLog());
            
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return servicesRepository.update(serviceToUpdate);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to update service by id.");

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // DELETE
    public Universal_DTO<String> deleteById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            if (!serviceResult.getSuccess())
                return Universal_DTO.error(serviceResult.getLog());
            
            Universal_DTO<String> securityResult = VerifyAccess.withPermission(serviceResult.getData(), authHashKey, 
                Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());
            
            return servicesRepository.deleteById(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed to delete service by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
}
