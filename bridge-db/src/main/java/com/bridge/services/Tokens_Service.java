package com.bridge.services;

import java.util.Optional;
import java.util.List;
import java.util.ArrayList;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
import com.bridge.repositories.implementations.Services_RepositoryImpl;
import com.bridge.repositories.implementations.Tokens_RepositoryImpl;
import com.bridge.tools.VerifyAccess;
import com.bridge.models.token.Token_Model;

import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;

import org.springframework.stereotype.Service;

@Service
public class Tokens_Service {
    private final Services_RepositoryImpl servicesRepositoryImpl;
    private final Tokens_RepositoryImpl tokensRepositoryImpl;
    public final String collectionName = AppConfig.TOKENS_COLLECTION_NAME;

    public Tokens_Service(Services_RepositoryImpl servicesRepositoryImpl, Tokens_RepositoryImpl tokensRepositoryImpl) {
        this.servicesRepositoryImpl = servicesRepositoryImpl;
        this.tokensRepositoryImpl = tokensRepositoryImpl;
    }

    // READ
    public UniversalResult_DTO<Boolean> tokenExist(String requestMakerId, String AUTH_CLEAR_KEY, String requestedTokenId) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.READ, 
                servicesRepositoryImpl);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            return UniversalResult_DTO.success("[LOG] Token existence checked successfully. ", tokensRepositoryImpl.exist(requestedTokenId));
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while checking token existence [" + e + "].");
        }
    }

    public UniversalResult_DTO<Token_Model> getTokenById(String requestMakerId, String AUTH_CLEAR_KEY, String requestedTokenId) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.READ, 
                servicesRepositoryImpl);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());
            
            Optional<Token_Model> requestedToken = tokensRepositoryImpl.findById(requestedTokenId);
            if (requestedToken.isEmpty()) return UniversalResult_DTO.error("[EXCEPTION] Requested token is not found.");
            
            return UniversalResult_DTO.success("[LOG] Token retrieved successfully.", requestedToken.get());
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding token by id [" + e + "].");
        }
    }

    public UniversalResult_DTO<List<Token_Model>> getAllTokens(String requestMakerId, String AUTH_CLEAR_KEY) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.READ, 
                servicesRepositoryImpl);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            List<Token_Model> tokens = tokensRepositoryImpl.findAll();
            if (tokens == null) tokens = new ArrayList<>();

            //return UniversalResult_DTO.success("[LOG] Tokens retrieved successfully.", tokens.);
            return null;
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while finding the list of tokens [" + e + "].");
        }
    }
    
    public UniversalResult_DTO<Token_Model> authorizeEndPointRequest(String requestMakerId, String AUTH_CLEAR_KEY, 
        String requestedServiceId, String endPointOfRequestedService) {
        try {
            
        }
        catch(Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while authorizing request of end point [" + endPointOfRequestedService + 
            "] of service [" + requestedServiceId + "], [" + e + "].");
        }
        return UniversalResult_DTO.error("[LOG] Null returned", null);
    }

    public UniversalResult_DTO<Boolean> approveAccessToTheEndPoint(String requestMakerId, String AUTH_HASH_KEY, String tokenId, String endPoint) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withOutPermission(requestMakerId, AUTH_HASH_KEY, servicesRepositoryImpl);
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            Optional<Token_Model> token = tokensRepositoryImpl.findById(tokenId);

            if (token.isEmpty()) return UniversalResult_DTO.error("[EXCEPTION] Exception while searching this token by hash [" + tokenId + "].");
            if (!token.get().getIsActive()) return UniversalResult_DTO.error("[EXCEPTION] Token [" + tokenId + "] is currently innactive.", false);
            
            Boolean hasAccess = token.get().getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(endPoint);

            if (hasAccess) return UniversalResult_DTO.success("[LOG] Access has been approved.", true);
            else return UniversalResult_DTO.error("[EXCEPTION] Access hasn`t approved.", false);

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while approving access to the end point [" + endPoint + 
            "] of service [" + requestMakerId + "].", false);
        }   
    }

    // WRITE
    /* 
    public UniversalResult_DTO<String> createToken(String requestMakerId, String AUTH_CLEAR_KEY, Token_Model newToken) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            tokensRepositoryImpl.save(newToken);
            return UniversalResult_DTO.success("[LOG] Token created successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving the new token [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateToken(String requestMakerId, String AUTH_CLEAR_KEY, Token_Model tokenToUpdate) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.WRITE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!tokensRepositoryImpl.exist(tokenToUpdate.getTokenId()))
                return UniversalResult_DTO.error("[EXCEPTION] Requested token to update is not found.");

            tokensRepositoryImpl.update(tokenToUpdate);
            return UniversalResult_DTO.success("[LOG] Token updated successfully.");

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while updating token [" + e + "].");
        }
    }
    */

    // DELETE
    public UniversalResult_DTO<String> deleteTokenById(String requestMakerId, String AUTH_CLEAR_KEY, String tokenToDeleteById) {
        try {
            UniversalResult_DTO<String> response = VerifyAccess.withPermission(requestMakerId, AUTH_CLEAR_KEY, Permissions_Model.DELETE,
                servicesRepositoryImpl
            );
            if (!response.getSuccess()) return UniversalResult_DTO.error(response.getLog());

            if (!tokensRepositoryImpl.exist(tokenToDeleteById))
                return UniversalResult_DTO.error("[EXCEPTION] Requested token to delete is not found.");

            tokensRepositoryImpl.deleteById(tokenToDeleteById);
            return UniversalResult_DTO.success("[LOG] Token deleted successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while deleting token [" + e + "].");
        }
    }
}
