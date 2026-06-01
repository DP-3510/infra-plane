package com.bridge.services;

import org.springframework.stereotype.Service;

import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.repositories.implementations.Universal_RepositoryImpl;
import com.bridge.security.VerifyAccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.models.service.*;
import org.bson.Document;
import java.util.List;

@Service
public class Universal_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    private final Universal_RepositoryImpl universalRepository;
    
    // CONSTRUCTORS
    public Universal_Service(Universal_RepositoryImpl universalRepository, Services_RepositoryImpl servicesRepository) {
        this.universalRepository = universalRepository;
        this.servicesRepository = servicesRepository;    
    }

    // OTHER
    private Universal_DTO<Boolean> validateInfrastructureDbAccess(String dataBaseName) {
        if (dataBaseName != null && dataBaseName.equals(AppConfig.INFRASTRUCTURE_DATA_BASE))
            return Universal_DTO.error(LogStatus.WARNING, "Permission denied to data base [" + AppConfig.INFRASTRUCTURE_DATA_BASE + "].", false);
        
        return Universal_DTO.error(LogStatus.INFO, "Pemission granted.", true);
    }

    // READ
    public Universal_DTO<Boolean> existData(String requestMakerId, String authHashKey, 
        String dataBaseName, String collectionName, String id
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog()); 
            
            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.existData(dataBaseName, collectionName, id);
        } 
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed check data existance by id.", e);
            
            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        } 
    }   
    
    public Universal_DTO<Document> getDataById(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, String id
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog()); 

            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.getData(dataBaseName, collectionName, id);
        }
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed find data by id.", e);
            
            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<List<Document>> getAllData(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());

            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.getAllData(dataBaseName, collectionName);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get all data.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
    
    // WRITE
    public Universal_DTO<String> saveData(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, Document body
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());

            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.saveData(dataBaseName, collectionName, body);
        }
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed save data.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<String> updateData(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, Document body
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());

            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.updateData(dataBaseName, collectionName, body);
        }
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed update data by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // DELETE
    public Universal_DTO<String> deleteDataById(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, String id
    ) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return Universal_DTO.error(securityResult.getLog());
            
            Universal_DTO<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return Universal_DTO.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.deleteData(dataBaseName, collectionName, id);
        }
        catch(Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed delete data by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
}
