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
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.security.SecurityController;

@Service
public class Services_Service {
    // VARIABLES
    private final Services_RepositoryImpl servicesRepository;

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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName(), Permissions_Model.READ))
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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName(), Permissions_Model.READ)) {
                ProcessingResult<Service_Model> fetchResult = servicesRepository.fetchById(id);

                // st-18 (S1-safe / D12): fetch-by-id is the only REST
                // surface returning the full model — strip authHashKey on
                // a COPY so the repository-built and SavedServices-cached
                // models keep the credential hash for internal security
                // checks; the cached model is never mutated (concurrency)
                if (fetchResult.getSuccess() && fetchResult.getData() != null)
                    return ProcessingResult.successWithoutOutput(fetchResult.getLogStatus(), fetchResult.getMessage(), fetchResult.getData().sanitizedCopy());

                return fetchResult;
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fethcing service by id", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Service_Model serviceToPlace
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName(), Permissions_Model.WRITE))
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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName(), Permissions_Model.WRITE)
                && SecurityController.hasPermittionForServiceSelfModify(requestMakerId, serviceToReplace == null ? null : serviceToReplace.getId()))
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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName(), Permissions_Model.DELETE)
                && SecurityController.hasPermittionForServiceSelfModify(requestMakerId, id))
                return servicesRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service by id", e);
        }
    }
}
