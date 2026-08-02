package infra_plane.services;
// java
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;
import infra_plane.repositories.implementations.Services_RepositoryImpl;
import infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import infra_plane.security.VerifyAccess;
import infra_plane.models.token.Token_Model;
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Service_Model;

@Service
public class Tokens_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    private final Tokens_RepositoryImpl tokensRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.TOKENS_COLLECTION_NAME;
    
    // CONSTRUCTORS
    public Tokens_Service(Tokens_RepositoryImpl tokensRepository, Services_RepositoryImpl servicesRepository) {
        this.tokensRepository = tokensRepository;
        this.servicesRepository = servicesRepository;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return tokensRepository.checkExistanceById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking token existance by id", e);
        }
    }

    public ProcessingResult<Token_Model> fetchById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return tokensRepository.fetchById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token by id", e);
        }
    }

    public ProcessingResult<List<Token_Model>> fetchAll(String requestMakerId, String authHashKey) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return tokensRepository.fetchAll();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all tokens", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(String requestMakerId, String authHashKey, Token_Model newToken) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return tokensRepository.place(newToken);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token", e);
        }
    }

    public ProcessingResult<String> replaceById(String requestMakerId, String authHashKey, Token_Model tokenToUpdate) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return tokensRepository.replaceById(tokenToUpdate);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing token by id", e);
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return tokensRepository.removeById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing token by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<Boolean> approveAccessToEndPoint(String requestMakerId, String authHashKey, String tokenOwner, String tokenId, String endPoint) {
        try {
            ProcessingResult result;

            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = 
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog(), false);
            
            ProcessingResult<Service_Model> tokenOwnerResult = servicesRepository.fetchById(tokenOwner);
            if (!tokenOwnerResult.getSuccess()) {
                result = ProcessingResult.error(LogStatus.WARNING, tokenOwnerResult.getLog(), false);
                
                System.out.println(tokenOwnerResult.getLog());
                return result;
            }

            if (!tokenOwnerResult.getData().getIsActive()) {
                result = ProcessingResult.error(LogStatus.WARNING, "Service [" + tokenOwner + "] is signed as innactive.", false);
                
                System.out.println(result.getLog());
                return result;
            }
            
            ProcessingResult<Token_Model> tokenResult = tokensRepository.fetchById(tokenId);
            if (!tokenResult.getSuccess()) {
                result = ProcessingResult.error(LogStatus.WARNING, tokenResult.getLog(), false);
                
                System.out.println(tokenResult.getLog());
                return result;
            }
            
            if (!tokenResult.getData().getIsActive()) {
                result = ProcessingResult.error(LogStatus.WARNING, "Token [" + tokenId + "] is signed as innactive", false);
                
                System.out.println(result.getLog());
                return result;
            }

            if (!tokenResult.getData().getOwners().contains(tokenOwner)) {
                
                return ProcessingResult.error(LogStatus.WARNING, "Service [" + tokenOwner + "] is not signed as owner of [" + tokenId + "].");
            }                
            
            Boolean hasAccess = tokenResult.getData().getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(endPoint);

            if (hasAccess) {
                result = 
                ProcessingResult.success(LogStatus.INFO, "Access to end point [" + endPoint + "] of service [" + requestMakerId + "] has been approved.", true);
                return result;
            }
            else {
                result = ProcessingResult.error(LogStatus.WARNING, 
                    "Access to end point [" + endPoint + "] of service [" + requestMakerId + "] by token [" + tokenId + "] hasn`t been approved.", false);
                
                System.out.println(result.getLog());
                return result;
            }
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while approving access to end point", e);
        }   
    }
}
