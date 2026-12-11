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
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.security.SecurityController;

@Service
public class Services_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.SERVICES_COLLECTION_NAME;

    // CONSTRUCTORS
    public Services_Service(
        Services_RepositoryImpl servicesRepository
    ) {
        this.servicesRepository = servicesRepository;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return servicesRepository.checkExistanceById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service existance by id", e);
        }
    }

    public ProcessingResult<Service_Model> fetchById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return servicesRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fethcing service by id", e);
        }
    }

    public ProcessingResult<List<Service_Model>> fetchAll(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return servicesRepository.fetchAll();
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fethcing all services", e);
        }
    }    

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Service_Model serviceToPlace
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return servicesRepository.place(serviceToPlace);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service", e);
        }
    }

    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey, 
        Service_Model serviceToReplace
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return servicesRepository.replaceById(serviceToReplace);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service by id", e);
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
                return servicesRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service by id", e);
        }
    }
}
