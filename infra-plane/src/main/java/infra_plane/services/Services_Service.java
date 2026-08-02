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
import infra_plane.security.VerifyAccess;
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Service_Model;

@Service
public class Services_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.SERVICES_COLLECTION_NAME;

    // CONSTRUCTORS
    public Services_Service(Services_RepositoryImpl servicesRepository) {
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

            return servicesRepository.checkExistanceById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service existance by id", e);
        }
    }

    public ProcessingResult<Service_Model> fetchById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return servicesRepository.fetchById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fethcing service by id", e);
        }
    }

    public ProcessingResult<List<Service_Model>> fetchAll(String requestMakerId, String authHashKey) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return servicesRepository.fetchAll();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fethcing all services", e);
        }
    }    

    // WRITE
    public ProcessingResult<String> place(String requestMakerId, String authHashKey, Service_Model serviceToPlace) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            if (!securityResult.getSuccess()) return ProcessingResult.error(securityResult.getLog());
            return servicesRepository.place(serviceToPlace);
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service", e);
        }
    }

    public ProcessingResult<String> replaceById(String requestMakerId, String authHashKey, Service_Model serviceToReplace) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            return servicesRepository.replaceById(serviceToReplace);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service by id", e);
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
            
            return servicesRepository.removeById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service by id", e);
        }
    }
}
