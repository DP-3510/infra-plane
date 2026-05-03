package com.bridge.services;

import java.util.Optional;
import java.util.List;
import java.util.ArrayList;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.repositories.implementations.Tokens_RepositoryImpl;
import com.bridge.security.VerifyAccess;
import com.bridge.models.token.Token_Model;

import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import org.springframework.stereotype.Service;

@Service
public class Tokens_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    private final Tokens_RepositoryImpl tokensRepository;
    
    public final String dataBaseName = AppConfig.INFRASTRUCTURE_DATA_BASE;
    public final String collectionName = AppConfig.TOKENS_COLLECTION_NAME;
    
    // CONSTRUCTORS
    public Tokens_Service(Tokens_RepositoryImpl tokensRepository, Services_RepositoryImpl servicesRepository) {
        this.tokensRepository = tokensRepository;
        this.servicesRepository = servicesRepository;
    }

    // READ
    public Universal_DTO<Boolean> tokenExist(String requestMakerId, String AUTH_HASH_KEY, String requestedTokenId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            return Universal_DTO.success("[LOG] Token existence checked successfully. ", tokensRepository.exist(requestedTokenId));
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while checking token existence [" + e + "].");
        }
    }

    public Universal_DTO<Token_Model> getTokenById(String requestMakerId, String AUTH_HASH_KEY, String requestedTokenId) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());
            
            Optional<Token_Model> requestedToken = tokensRepository.findById(requestedTokenId);
            if (requestedToken.isEmpty()) return Universal_DTO.error("[EXCEPTION] Requested token is not found.");
            
            return Universal_DTO.success("[LOG] Token retrieved successfully.", requestedToken.get());
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding token by id [" + e + "].");
        }
    }

    public Universal_DTO<List<Token_Model>> getAllTokens(String requestMakerId, String AUTH_HASH_KEY) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            List<Token_Model> tokens = tokensRepository.findAll();
            if (tokens == null) tokens = new ArrayList<>();

            return Universal_DTO.success("[LOG] Tokens retrieved successfully.", tokens);
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while finding the list of tokens [" + e + "].");
        }
    }
    
    public Universal_DTO<Boolean> approveAccessToTheEndPoint(String requestMakerId, String AUTH_HASH_KEY, String tokenId, String endPoint) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withOutPermission(requestMakerService, AUTH_HASH_KEY);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            Optional<Token_Model> token = tokensRepository.findById(tokenId);

            if (token.isEmpty()) return Universal_DTO.error("[EXCEPTION] Exception while searching this token by hash [" + tokenId + "].");
            if (!token.get().getIsActive()) return Universal_DTO.error("[EXCEPTION] Token [" + tokenId + "] is currently innactive.", false);
            
            Boolean hasAccess = token.get().getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(endPoint);

            if (hasAccess) return Universal_DTO.success("[LOG] Access has been approved.", true);
            else return Universal_DTO.error("[EXCEPTION] Access hasn`t approved.", false);

        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while approving access to the end point [" + endPoint + 
            "] of service [" + requestMakerId + "].", false);
        }   
    }

    // WRITE
    /* 
    public UniversalResult_DTO<String> createToken(String requestMakerId, String AUTH_HASH_KEY, Token_Model newToken) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.WRITE,
                servicesRepository
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            tokensRepository.save(newToken);
            return UniversalResult_DTO.success("[LOG] Token created successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving the new token [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateToken(String requestMakerId, String AUTH_HASH_KEY, Token_Model tokenToUpdate) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_HASH_KEY, Permissions_Model.WRITE,
                servicesRepository
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!tokensRepository.exist(tokenToUpdate.getTokenId()))
                return UniversalResult_DTO.error("[EXCEPTION] Requested token to update is not found.");

            tokensRepository.update(tokenToUpdate);
            return UniversalResult_DTO.success("[LOG] Token updated successfully.");

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while updating token [" + e + "].");
        }
    }
    */

    // DELETE
    public Universal_DTO<String> deleteTokenById(String requestMakerId, String AUTH_HASH_KEY, String tokenToDeleteById) {
        try {
            Optional<Service_Model> requestMakerService = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> response = VerifyAccess.withPermission(requestMakerService, AUTH_HASH_KEY, 
                Permissions_Model.READ, dataBaseName, collectionName);
            
            if (!response.getSuccess()) return Universal_DTO.error(response.getLog());

            if (!tokensRepository.exist(tokenToDeleteById))
                return Universal_DTO.error("[EXCEPTION] Requested token to delete is not found.");

            tokensRepository.deleteById(tokenToDeleteById);
            return Universal_DTO.success("[LOG] Token deleted successfully.");
        }
        catch (Exception e) {
            return Universal_DTO.error("[EXCEPTION] Exception while deleting token [" + e + "].");
        }
    }
}
