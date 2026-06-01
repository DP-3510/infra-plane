package com.bridge.services;

import java.util.List;
import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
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
    public Universal_DTO<Boolean> tokenExist(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return tokensRepository.exist(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed check token existance by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<Token_Model> getTokenById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());
            
            return tokensRepository.findById(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get token by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    public Universal_DTO<List<Token_Model>> getAllTokens(String requestMakerId, String authHashKey) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());
            
            return tokensRepository.findAll();
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed get all tokens.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }

    // WRITE
    /* 
    public UniversalResult_DTO<String> createToken(String requestMakerId, String authHashKey, Token_Model newToken) {
        try {
            UniversalResult_DTO<String> securityResult = VerifyAccess.withPermission(requestMakerId, authHashKey, Permissions_Model.WRITE,
                servicesRepository
            );
            if (!securityResult.getSuccess()) return UniversalResult_DTO.error(securityResult.getLog());

            tokensRepository.save(newToken);
            return UniversalResult_DTO.success("[INFO] Token created successfully.");
        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while saving the new token [" + e + "].");
        }
    }

    public UniversalResult_DTO<String> updateToken(String requestMakerId, String authHashKey, Token_Model tokenToUpdate) {
        try {
            UniversalResult_DTO<String> securityResult = VerifyAccess.withPermission(requestMakerId, authHashKey, Permissions_Model.WRITE,
                servicesRepository
            );
            if (!securityResult.getSuccess()) return UniversalResult_DTO.error(securityResult.getLog());

            if (!tokensRepository.exist(tokenToUpdate.getTokenId()))
                return UniversalResult_DTO.error("[EXCEPTION] Requested token to update is not found.");

            tokensRepository.update(tokenToUpdate);
            return UniversalResult_DTO.success("[INFO] Token updated successfully.");

        }
        catch (Exception e) {
            return UniversalResult_DTO.error("[EXCEPTION] Exception while updating token [" + e + "].");
        }
    }
    */

    // DELETE
    public Universal_DTO<String> deleteTokenById(String requestMakerId, String authHashKey, String id) {
        try {
            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog());

            return tokensRepository.deleteById(id);
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed delete token by id.", e);

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog());
        }
    }
    
    // OTHER
    public Universal_DTO<Boolean> approveAccessToTheEndPoint(String requestMakerId, String authHashKey, String tokenOwner, String tokenId, String endPoint) {
        try {
            Universal_DTO result;

            Universal_DTO<Service_Model> serviceResult = servicesRepository.findById(requestMakerId);
            Universal_DTO securityResult = 
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return Universal_DTO.error(securityResult.getLog(), false);
            
            Universal_DTO<Service_Model> tokenOwnerResult = servicesRepository.findById(tokenOwner);
            if (!tokenOwnerResult.getSuccess()) {
                result = Universal_DTO.error(LogStatus.WARNING, tokenOwnerResult.getLog(), false);
                
                System.out.println(tokenOwnerResult.getLog());
                return result;
            }

            if (!tokenOwnerResult.getData().getIsActive()) {
                result = Universal_DTO.error(LogStatus.WARNING, "Indicated token owner [" + tokenOwner + "] currently is innactive.", false);
                
                System.out.println(result.getLog());
                return result;
            }
            
            Universal_DTO<Token_Model> tokenResult = tokensRepository.findById(tokenId);
            if (!tokenResult.getSuccess()) {
                result = Universal_DTO.error(LogStatus.WARNING, tokenResult.getLog(), false);
                
                System.out.println(tokenResult.getLog());
                return result;
            }
            
            if (!tokenResult.getData().getOwnServiceId().equals(tokenOwner) || !tokenOwner.equals(tokenResult.getData().getOwnServiceId())) {
                String neededSpace = "\t\t\t\t\t\t";

                result = Universal_DTO.error(LogStatus.WARNING, "Mistmatch of token owner\n" +
                neededSpace + "token id [" + tokenId + "],\n" +
                neededSpace + "real owner [" + tokenResult.getData().getOwnServiceId() + "],\n" + 
                neededSpace + "indicated token owner [" + tokenOwner + "],\n" +
                neededSpace + "request maker [" + requestMakerId + "].");

                System.out.println(result.getLog());
                return result;
            }

            if (!tokenResult.getData().getIsActive()) {
                result = Universal_DTO.error(LogStatus.WARNING, "Token [" + tokenId + "] send by [" + requestMakerId + "] currently is inactive.", false);
                
                System.out.println(result.getLog());
                return result;
            }                
            
            Boolean hasAccess = tokenResult.getData().getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(endPoint);

            if (hasAccess) {
                result = 
                Universal_DTO.success(LogStatus.INFO, "Access to end point [" + endPoint + "] of service [" + requestMakerId + "] has been approved.", true);
                return result;
            }
            else {
                result = Universal_DTO.error(LogStatus.WARNING, 
                    "Access to end point [" + endPoint + "] of service [" + requestMakerId + "] by token [" + tokenId + "] hasn`t been approved.", false);
                
                System.out.println(result.getLog());
                return result;
            }
        }
        catch (Exception e) {
            Universal_DTO exceptionResult = Universal_DTO.error(LogStatus.EXCEPTION, "Failed approve access to end point.", e);            

            System.out.println(exceptionResult.getLog() + exceptionResult.getStackTrace());
            return Universal_DTO.error(exceptionResult.getLog(), false);
        }   
    }
}
