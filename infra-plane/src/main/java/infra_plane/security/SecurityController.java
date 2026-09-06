package infra_plane.security;
// java
// mvn
// core
// own
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Service_Model;
import infra_plane.models.service_report.ServiceReport_Model;
import infra_plane.models.token.Token_Model;
import infra_plane.tools.saved_entities.*;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import infra_plane.models.config.Config_Model;
import infra_plane.tools.QuickEntitiesAccess;

public class SecurityController {

    public static boolean approveConfigOwnerShip(
        String serviceId, 
        String configId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        Config_Model config = QuickEntitiesAccess.fetchConfig(configId);
        
        if (service == null || config == null) return false;
        if (!service.getOwnedConfigs().contains(configId) || !config.getOwners().contains(serviceId)) return false;
        
        return true;
    }

    public static boolean approveServiceReportOwnerShip(
        String serviceId, 
        String serviceReportId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(serviceReportId);
        
        if (service == null || serviceReport == null) return false;
        if (!service.getOwnedServiceReports().contains(serviceReportId) || !serviceReport.getOwners().contains(serviceId)) return false;
        
        return true;
    }

    public static boolean approveTokenOwnerShip(
        String serviceId, 
        String tokenId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        Token_Model token = QuickEntitiesAccess.fetchToken(tokenId);

        if (service == null || token == null) return false;
        if (!service.getOwnedTokens().contains(tokenId) || !token.getOwners().contains(serviceId)) return false;

        return true;
    }

    public static boolean isServiceAuthorized(
        String id, 
        String authHashKey
    ) {
        if (authHashKey == null) {
            ProcessingResult.error(LogStatus.WARNING, "Auth hash key of service [" + id + "] is null.");
            return false;
        }

        Service_Model service = QuickEntitiesAccess.fetchService(id);
        if (service == null) {
            ProcessingResult.error(LogStatus.WARNING, "Service [" + id + "] doesn`t exist.");
            return false;
        }

        if (!service.getIsActive()) {
            ProcessingResult.error(LogStatus.WARNING, "Service [" + id + "] is currently signed as innactive.");
            return false;
        }
        if (!service.getAuthHashKey().equals(authHashKey)) {
            ProcessingResult.error(LogStatus.WARNING, "Failed matching auth hash keys, service [" + id + "].");
            return false;
        }

        return true;
    } 

    public static boolean hasPermittionForActionInCollection(
        String id,
        String authHashKey, 
        String dataBase, 
        String collection, 
        Permissions_Model requiredPermission
    ) {
        if (!isServiceAuthorized(id, authHashKey)) return false;
        return ValidateAction.service(SavedServices.get(id), requiredPermission, dataBase, collection);
    }

    public static boolean hasAccessForConfig(
        String serviceId,
        String authHashKey,
        String configId
    ) {
        if (!isServiceAuthorized(serviceId, authHashKey)) return false;
        if (!approveConfigOwnerShip(serviceId, configId)) return false;

        Config_Model config = QuickEntitiesAccess.fetchConfig(configId);
        if (!config.getIsActive()) return false;
        
        return true;
    }

    public static boolean hasAccessForServiceReport(
        String serviceId,
        String authHashKey,
        String serviceReportId
    ) {
        if (!isServiceAuthorized(serviceId, authHashKey)) return false;
        if (!approveServiceReportOwnerShip(serviceId, serviceReportId)) return false;

        ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(serviceReportId);
        if (!serviceReport.getIsActive()) return false;
        
        return true;
    }

    public static boolean isAuthorizedTokenUsage(
        String requestMakerId,
        String authHashKey,
        String requestedEndPoint,
        String tokenOwnerId,
        String tokenId
    ) {
        if (!isServiceAuthorized(requestMakerId, authHashKey)) return false;
        if (!approveTokenOwnerShip(tokenOwnerId, tokenId)) return false; 

        Token_Model token = QuickEntitiesAccess.fetchToken(tokenId);
        if (!token.getIsActive()) return false;
        if (!token.getAllowedServices().containsKey(requestMakerId)) return false;
        if (!token.getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(requestedEndPoint)) return false;

        return true;
    }

}
