package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

@Service
public class Configs_Service {
    // VARIABLES
    private final Configs_RepositoryImpl configsRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.CONFIGS_COLLECTION_NAME;

    // CONSTRUCTORS
    public Configs_Service(
        Configs_RepositoryImpl configsRepositoryImpl
    ) {
        this.configsRepository = configsRepositoryImpl;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(
        String requestMakerId,
        String authHashKey,
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return configsRepository.checkExistanceById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking config existance by id", e);
        }
    }

    public ProcessingResult<Config_Model> fetchById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return configsRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id", e);
        }
    }

    public ProcessingResult<List<Config_Model>> fetchAll(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return configsRepository.fetchAll();
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all configs", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        Config_Model newConfig
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return configsRepository.place(newConfig);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config", e);
        }
    }

    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey, 
        Config_Model configToUpdate
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return configsRepository.replaceById(configToUpdate);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing config by id", e);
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
                return configsRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<Config_Model> fetchOwnedById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasAccessForConfig(requestMakerId, authHashKey, id))
                return configsRepository.fetchById(id);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned config by id", e);
        }
    }

    public ProcessingResult<List<Config_Model>> fetchOwnedList(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if(SecurityController.isServiceAuthorized(requestMakerId, authHashKey)) {
                List<String> ownedConfigs = QuickEntitiesAccess.fetchService(requestMakerId).getOwnedConfigs();
                List<Config_Model> configs = new ArrayList<>();

                for (int i = 0; i < ownedConfigs.size(); i++) {
                    Config_Model config = QuickEntitiesAccess.fetchConfig(ownedConfigs.get(i));
                    
                    if (config != null) {
                        if (config.getIsActive() && SecurityController.approveConfigOwnerShip(requestMakerId, ownedConfigs.get(i))) {
                            configs.add(config);
                        }
                    }
                }
                return ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available config list", configs);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned configs list", e);
        }
    }
}
