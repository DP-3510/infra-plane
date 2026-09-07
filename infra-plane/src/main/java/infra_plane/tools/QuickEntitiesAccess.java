package infra_plane.tools;
// java
// mvn
// core
import core.main.ModuleManager;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Service_Model;
import infra_plane.models.config.Config_Model;
import infra_plane.models.service_report.ServiceReport_Model;
import infra_plane.models.token.Token_Model;
import infra_plane.tools.saved_entities.*;
import infra_plane.repositories.implementations.*;

public class QuickEntitiesAccess {
    
    public static Service_Model fetchService(
        String id
    ) {
        if (SavedServices.contains(id)) return SavedServices.get(id);                            
        
        Services_RepositoryImpl servicesRepository = (Services_RepositoryImpl) ModuleManager.getAdditionalModules("services-repository");
        if (servicesRepository == null) return null;

        ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(id);
        if (!serviceResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Service [" + id + "] doesnt exist.");
            return null;
        }

        SavedServices.add(id, serviceResult.getData());
        return serviceResult.getData();
    }

    public static Config_Model fetchConfig(
        String id
    ) {
        if (SavedConfigs.contains(id)) return SavedConfigs.get(id);
        
        Configs_RepositoryImpl configsRepository = (Configs_RepositoryImpl) ModuleManager.getAdditionalModules("configs-repository");
        if (configsRepository == null) return null;

        ProcessingResult<Config_Model> configResult = configsRepository.fetchById(id);
        if (!configResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Config [" + id + "] doesnt exist.");
            return null;
        }

        SavedConfigs.add(id, configResult.getData());
        return configResult.getData();
    }

    public static ServiceReport_Model fetchServiceReport(
        String id
    ) {
        if (SavedServiceReports.contains(id)) return SavedServiceReports.get(id);                            
        
        ServiceReports_RepositoryImpl serviceReportRepository = (ServiceReports_RepositoryImpl) ModuleManager.getAdditionalModules("service-reports-repository");
        if (serviceReportRepository == null) return null;

        ProcessingResult<ServiceReport_Model> serviceReportResult = serviceReportRepository.fetchById(id);
        if (!serviceReportResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Report [" + id + "] doesnt exist.");
            return null;
        }

        SavedServiceReports.add(id, serviceReportResult.getData());
        return serviceReportResult.getData();
    }

    public static Token_Model fetchToken(
        String id
    ) {
        if (SavedTokens.contains(id)) return SavedTokens.get(id);                            
        
        Tokens_RepositoryImpl tokensRepository = (Tokens_RepositoryImpl) ModuleManager.getAdditionalModules("tokens-repository");
        if (tokensRepository == null) return null;

        ProcessingResult<Token_Model> tokensResult = tokensRepository.fetchById(id);
        if (!tokensResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Token [" + id + "] doesnt exist.");
            return null;
        }

        SavedTokens.add(id, tokensResult.getData());
        return tokensResult.getData();
    }    
}
