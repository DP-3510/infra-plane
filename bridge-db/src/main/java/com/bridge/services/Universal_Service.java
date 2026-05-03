package com.bridge.services;

import org.springframework.stereotype.Service;

import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.repositories.implementations.Universal_RepositoryImpl;
import com.bridge.security.VerifyAccess;
import com.bridge.dto.Universal_DTO;
import com.bridge.models.service.*;
import org.bson.Document;
import java.util.List;
import java.util.Optional;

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

    // READ
    public Universal_DTO<Boolean> existData(String requestMakerId, String AUTH_HASH_KEY, 
        String dataBase, String collection, String id
    ) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, Permissions_Model.READ, dataBase, collection);

            if (!response.getSuccess()) return Universal_DTO.error(response.getLog(), response.getSuccess()); 
            
            return universalRepository.existData(dataBase, collection, id);
        } 
        catch(Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while cheking existance of object [" + id + "] " + 
            "in data base [" + dataBase + "] in collection [" + collection + "]", e);
        } 
    }   
    
    public Universal_DTO<Document> getDataById(String requestMakerId, String AUTH_HASH_KEY,
        String dataBase, String collection, String id
    ) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, Permissions_Model.READ, dataBase, collection);

            if (!response.getSuccess()) return Universal_DTO.error(response.getLog(), new Document());

            return universalRepository.getData(dataBase, collection, id);
        }
        catch(Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while getting the object by id [" + id + "] " +
            "in data base [" + dataBase + "] in collection [" + collection + "].", e);
        }
    }

    public Universal_DTO<List<Document>> getAllData(String requestMakerId, String AUTH_HASH_KEY,
        String dataBase, String collection
    ) {
        try {
            return universalRepository.getAllData(dataBase, collection);
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while getting all data from " +
            "data base [" + dataBase + "] in collection [" + collection + "]." , e);
        }
    }
    
    // WRITE

    // DELETE

}
