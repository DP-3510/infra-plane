package io.github.dp3510.infra_plane.services;
// java
// mvn
import org.springframework.stereotype.Service;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.security.SecurityController;

@Service
public class Tokens_Service {
    // VARIABLES
    private final Tokens_RepositoryImpl tokensRepository;

    // CONSTRUCTORS
    public Tokens_Service(
        Tokens_RepositoryImpl tokensRepository
    ) {
        this.tokensRepository = tokensRepository;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName(), Permissions_Model.READ))
                return tokensRepository.checkExistanceById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking token existance by id", e);
        }
    }

    public ProcessingResult<Token_Model> fetchById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName(), Permissions_Model.READ))
                return tokensRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token by id", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Token_Model newToken
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName(), Permissions_Model.WRITE))
                return tokensRepository.place(newToken);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token", e);
        }
    }

    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey, 
        Token_Model tokenToUpdate
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName(), Permissions_Model.WRITE))
                return tokensRepository.replaceById(tokenToUpdate);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing token by id", e);
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName(), Permissions_Model.DELETE))
                return tokensRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing token by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<Boolean> approveAccessToEndPoint(
        String requestMakerId, 
        String authHashKey, 
        String requestedEndPoint,
        String tokenOwnerId,
        String tokenId
    ) {
        try {
            // st-19 / decision D5: tokenId is the RAW _id — the SDK
            // sends the clear token id and the server no longer hashes
            // it; guard presence here so every caller (controller today,
            // any future one tomorrow) gets the same rejection
            if (tokenId == null || tokenId.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [tokenId] is null or empty.");

            if (SecurityController.isAuthorizedTokenUsage(requestMakerId, authHashKey, requestedEndPoint, tokenOwnerId, tokenId))
                return ProcessingResult.success(LogStatus.INFO, "Access approved.", true);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.", false);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while approving access to end point", e);
        }   
    }
}
