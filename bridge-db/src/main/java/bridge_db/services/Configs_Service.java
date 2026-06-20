package bridge_db.services;
// java
import java.util.ArrayList;
import java.util.List;
// spring
import org.springframework.stereotype.Service;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.models.config.Config_Model;
import bridge_db.models.service.Permissions_Model;
import bridge_db.models.service.Service_Model;
import bridge_db.repositories.implementations.Configs_RepositoryImpl;
import bridge_db.repositories.implementations.Services_RepositoryImpl;
import bridge_db.security.VerifyAccess;

@Service
public class Configs_Service {
    // VARIABLES
    private final Configs_RepositoryImpl configsRepository;
    private final Services_RepositoryImpl servicesRepository;
    
    public final String dataBaseName = MongoDB_Confgurations.INFRASTRUCTURE_DB_NAME;
    public final String collectionName = MongoDB_Confgurations.CONFIGS_COLLECTION_NAME;

    // CONSTRUCTORS
    public Configs_Service(Configs_RepositoryImpl configsRepository, Services_RepositoryImpl servicesRepository) {
        this.configsRepository = configsRepository;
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
            
            return configsRepository.checkExistanceById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking config existance by id", e);
        }
    }

    public ProcessingResult<Config_Model> fetchById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            ProcessingResult<Config_Model> configResult = configsRepository.fetchById(id);
            return configResult;
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id", e);
        }
    }

    public ProcessingResult<List<Config_Model>> fetchAll(String requestMakerId, String authHashKey) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return configsRepository.fetchAll();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all configs", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(String requestMakerId, String authHashKey, Config_Model newConfig) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return configsRepository.place(newConfig);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config", e);
        }
    }

    public ProcessingResult<String> replaceById(String requestMakerId, String authHashKey, Config_Model configToUpdate) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return configsRepository.replaceById(configToUpdate);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing config by id", e);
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

            return configsRepository.removeById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<Config_Model> fetchOwnedById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult =
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            List<String> ownedConfigs = serviceResult.getData().getOwnedConfigs();
            if (ownedConfigs == null || ownedConfigs.size() == 0)
                return ProcessingResult.error(LogStatus.INFO, "Service [" + requestMakerId + "] has no owned configs.");

            if (!ownedConfigs.contains(id))
                return ProcessingResult.error(LogStatus.INFO, "Service [" + requestMakerId + "] has no owned config named [" + id + "].");

            ProcessingResult<Config_Model> configResult = configsRepository.fetchById(id);
            if (!configResult.getSuccess())
                return ProcessingResult.error(configResult.getLog());
            
            if (!configResult.getData().getIsActive())
                return ProcessingResult.error(LogStatus.INFO, "Config [" + id + "] is currently inactive.");
            if (!configResult.getData().getOwnServiceId().equals(requestMakerId))
                return ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerId + "] is not owner of [" + id + "] confg.");

            return configResult;
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned config by id", e);
        }
    }

    public ProcessingResult<List<Config_Model>> fetchOwnedList(String requestMakerId, String authHashKey) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult<String> securityResult = 
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            if (serviceResult.getData().getOwnedConfigs().size() == 0)
                return ProcessingResult.success(LogStatus.INFO, "Service [" + requestMakerId + "] has no avaliable configs.");

            List<String> ownedConfigsId = serviceResult.getData().getOwnedConfigs();
            List<Config_Model> ownedConfigs = new ArrayList<>();

            for (int i = 0; i < ownedConfigsId.size(); i++) {
                ProcessingResult<Config_Model> configResult = configsRepository.fetchById(ownedConfigsId.get(i));
                
                if (configResult.getSuccess() && configResult.getData().getIsActive() && configResult.getData().getOwnServiceId().equals(requestMakerId))
                    ownedConfigs.add(configResult.getData());
            }
            
            return ProcessingResult.success(LogStatus.INFO, "Owned configs list fetched successfully.", ownedConfigs);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned configs list", e);
        }
    }
}
