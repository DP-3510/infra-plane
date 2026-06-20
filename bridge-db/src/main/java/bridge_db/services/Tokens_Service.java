package bridge_db.services;
// java
import java.util.List;
// spring
import org.springframework.stereotype.Service;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.repositories.implementations.Services_RepositoryImpl;
import bridge_db.repositories.implementations.Tokens_RepositoryImpl;
import bridge_db.security.VerifyAccess;
import bridge_db.models.token.Token_Model;
import bridge_db.models.service.Permissions_Model;
import bridge_db.models.service.Service_Model;

@Service
public class Tokens_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    private final Tokens_RepositoryImpl tokensRepository;
    
    public final String dataBaseName = MongoDB_Confgurations.INFRASTRUCTURE_DB_NAME;
    public final String collectionName = MongoDB_Confgurations.TOKENS_COLLECTION_NAME;
    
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
                result = ProcessingResult.error(LogStatus.WARNING, "Indicated token owner [" + tokenOwner + "] currently is innactive.", false);
                
                System.out.println(result.getLog());
                return result;
            }
            
            ProcessingResult<Token_Model> tokenResult = tokensRepository.fetchById(tokenId);
            if (!tokenResult.getSuccess()) {
                result = ProcessingResult.error(LogStatus.WARNING, tokenResult.getLog(), false);
                
                System.out.println(tokenResult.getLog());
                return result;
            }
            
            if (!tokenResult.getData().getOwnServiceId().equals(tokenOwner) || !tokenOwner.equals(tokenResult.getData().getOwnServiceId())) {
                String neededSpace = "\t\t\t\t\t\t";

                result = ProcessingResult.error(LogStatus.WARNING, "Mistmatch of token owner\n" +
                neededSpace + "token id [" + tokenId + "],\n" +
                neededSpace + "real owner [" + tokenResult.getData().getOwnServiceId() + "],\n" + 
                neededSpace + "indicated token owner [" + tokenOwner + "],\n" +
                neededSpace + "request maker [" + requestMakerId + "].");

                System.out.println(result.getLog());
                return result;
            }

            if (!tokenResult.getData().getIsActive()) {
                result = ProcessingResult.error(LogStatus.WARNING, "Token [" + tokenId + "] send by [" + requestMakerId + "] currently is inactive.", false);
                
                System.out.println(result.getLog());
                return result;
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
