package io.github.dp3510.infra_plane.services;
// java
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.security.SecurityController;

@Service
public class Tokens_Service {
    // VARIABLES
    private final Tokens_RepositoryImpl tokensRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.TOKENS_COLLECTION_NAME;
    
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return tokensRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token by id", e);
        }
    }

    public ProcessingResult<List<Token_Model>> fetchAll(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return tokensRepository.fetchAll();
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all tokens", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Token_Model newToken
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))            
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE))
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
            if (SecurityController.isAuthorizedTokenUsage(requestMakerId, authHashKey, requestedEndPoint, tokenOwnerId, tokenId))
                return ProcessingResult.success(LogStatus.INFO, "Access approved.", true);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.", false);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while approving access to end point", e);
        }   
    }
}
