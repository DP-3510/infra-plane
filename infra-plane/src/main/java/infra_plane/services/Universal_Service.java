package infra_plane.services;
// java
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
import org.bson.Document;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;
import infra_plane.repositories.implementations.Services_RepositoryImpl;
import infra_plane.repositories.implementations.Universal_RepositoryImpl;
import infra_plane.security.VerifyAccess;
import infra_plane.models.service.*;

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
    private ProcessingResult<Boolean> validateInfrastructureDbAccess(String dataBaseName) {
        if (dataBaseName != null && dataBaseName.equals(MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME))
            return ProcessingResult.error(LogStatus.WARNING, "Permission denied to data base [" + MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME + "].", false);
        
        return ProcessingResult.error(LogStatus.INFO, "Pemission granted.", true);
    }

    // READ
    public ProcessingResult<Boolean> chekExistanceById(String requestMakerId, String authHashKey, 
        String dataBaseName, String collectionName, String id
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog()); 
            
            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.checkExistanceById(dataBaseName, collectionName, id);
        } 
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking data existance by id", e);
        } 
    }   
    
    public ProcessingResult<Document> fetchById(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, String id
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog()); 

            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.fetchById(dataBaseName, collectionName, id);
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching data by id", e);
        }
    }

    public ProcessingResult<List<Document>> fetchAll(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog());

            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.fetchAll(dataBaseName, collectionName);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all data", e);
        }
    }
    
    // WRITE
    public ProcessingResult<String> place(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, Document body
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog());

            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.place(dataBaseName, collectionName, body);
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing data", e);
        }
    }

    public ProcessingResult<String> replaceById(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, Document body
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog());

            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.replaceById(dataBaseName, collectionName, body);
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing data by id", e);
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(String requestMakerId, String authHashKey,
        String dataBaseName, String collectionName, String id
    ) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);
            if (!securityResult.getSuccess()) 
                return ProcessingResult.error(securityResult.getLog());
            
            ProcessingResult<Boolean> permissionResult = validateInfrastructureDbAccess(dataBaseName);
            if (!permissionResult.getData())
                return ProcessingResult.error(permissionResult.getLogStatus(), permissionResult.getLog());

            return universalRepository.removeById(dataBaseName, collectionName, id);
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing data by id", e);
        }
    }
}
