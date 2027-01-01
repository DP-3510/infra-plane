package io.github.dp3510.infra_plane.tools;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.tools.saved_entities.*;
import io.github.dp3510.infra_plane.repositories.interfaces.*;

public class QuickEntitiesAccess {

    private static <T> T fetchRequiredModule(
        Class<T> type
    ) {
        ProcessingResult<T> moduleResult = ModuleManager.requireModule(type);
        if (!moduleResult.getSuccess()) {
            // distinct from the "entity does not exist" WARNINGs below:
            // a missing repository module means the spring application
            // context is stopped or never registered the bean, so every
            // fetch collapses to null regardless of the id
            ProcessingResult.error(LogStatus.WARNING, "Repository module [" + type.getSimpleName() + "] is not registered; the spring application context may be stopped.");
            return null;
        }

        return moduleResult.getData();
    }

    public static Service_Model fetchService(
        String id
    ) {
        // atomic cache probe: getIfPresent does contains+get under one
        // monitor acquisition so an eviction sweep cannot slip between
        // the two and produce a transient false miss (concurrency F7/C7)
        Service_Model cachedService = SavedServices.getIfPresent(id);
        if (cachedService != null) return cachedService;

        Services_RepositoryInt servicesRepository = fetchRequiredModule(Services_RepositoryInt.class);
        if (servicesRepository == null) return null;

        ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(id);
        if (!serviceResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Service [" + id + "] does not exist.");
            return null;
        }

        SavedServices.add(id, serviceResult.getData());
        return serviceResult.getData();
    }

    public static Config_Model fetchConfig(
        String id
    ) {
        Config_Model cachedConfig = SavedConfigs.getIfPresent(id);
        if (cachedConfig != null) return cachedConfig;

        Configs_RepositoryInt configsRepository = fetchRequiredModule(Configs_RepositoryInt.class);
        if (configsRepository == null) return null;

        ProcessingResult<Config_Model> configResult = configsRepository.fetchById(id);
        if (!configResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Config [" + id + "] does not exist.");
            return null;
        }

        SavedConfigs.add(id, configResult.getData());
        return configResult.getData();
    }

    public static ServiceReport_Model fetchServiceReport(
        String id
    ) {
        ServiceReport_Model cachedReport = SavedServiceReports.getIfPresent(id);
        if (cachedReport != null) return cachedReport;

        ServiceReports_RepositoryInt serviceReportRepository = fetchRequiredModule(ServiceReports_RepositoryInt.class);
        if (serviceReportRepository == null) return null;

        ProcessingResult<ServiceReport_Model> serviceReportResult = serviceReportRepository.fetchById(id);
        if (!serviceReportResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Report [" + id + "] does not exist.");
            return null;
        }

        SavedServiceReports.add(id, serviceReportResult.getData());
        return serviceReportResult.getData();
    }

    public static Token_Model fetchToken(
        String id
    ) {
        Token_Model cachedToken = SavedTokens.getIfPresent(id);
        if (cachedToken != null) return cachedToken;

        Tokens_RepositoryInt tokensRepository = fetchRequiredModule(Tokens_RepositoryInt.class);
        if (tokensRepository == null) return null;

        ProcessingResult<Token_Model> tokensResult = tokensRepository.fetchById(id);
        if (!tokensResult.getSuccess()) {
            ProcessingResult.error(LogStatus.WARNING, "Token [" + id + "] does not exist.");
            return null;
        }

        SavedTokens.add(id, tokensResult.getData());
        return tokensResult.getData();
    }
}
