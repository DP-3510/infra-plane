package infra_plane.security;
import java.util.ArrayList;
// java
import java.util.List;
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Report_Model;
import infra_plane.models.service.Service_Model;
import infra_plane.models.service_report.ServiceReport_Model;
import infra_plane.models.token.Token_Model;
import infra_plane.tools.saved_entities.*;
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
        if (!service.getOwnedConfigs().contains(configId) || !config.getOwners().contains(serviceId)) {
            ProcessingResult.error(LogStatus.WARNING, "Failed approve config ownership,\n" + 
            "\t\t\t\t\t\tservice owner [" + serviceId + "], config [" + configId + "].");
            return false;
        }
        
        return true;
    }

    public static boolean approveServiceReportOwnerShip(
        String serviceId, 
        String serviceReportId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(serviceReportId);
        
        List<Report_Model> ownedServiceReports = service.getOwnedServiceReports();
        List<String> ownedServiceReportsId = new ArrayList<>();
        
        for (int i = 0; i < ownedServiceReports.size(); i++) {
            ownedServiceReportsId.add(ownedServiceReports.get(i).getId());
        }

        System.out.println("\nowned service reports ids [" + ownedServiceReportsId.toString() + "]");
        System.out.println("required service report id [" + serviceReportId + "]");
        System.out.println("request maker id [" + serviceId + "].\n");
        

        if (service == null || serviceReport == null) return false;
        if (!ownedServiceReportsId.contains(serviceReportId) || !serviceReport.getOwners().contains(serviceId)) {
            ProcessingResult.error(LogStatus.WARNING, "Failed approve service report ownership,\n" + 
            "\t\t\t\t\t\trequest maker [" + serviceId + "],\n" + 
            "\t\t\t\t\t\treport [" + serviceReportId + "],\n" +
            "\t\t\t\t\t\treport owners [" + serviceReport.getOwners().toString() + "].");
            return false;
        }
        
        return true;
    }

    public static boolean approveTokenOwnerShip(
        String serviceId, 
        String tokenId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        Token_Model token = QuickEntitiesAccess.fetchToken(tokenId);

        if (service == null || token == null) return false;
        if (!service.getOwnedTokens().contains(tokenId) || !token.getOwners().contains(serviceId)) {
            ProcessingResult.error(LogStatus.WARNING, "Failed approve token ownership,\n" + 
                "\t\t\t\t\t\tservice owner [" + serviceId + "],\n" + 
                "\t\t\t\t\t\ttoken [" + tokenId + "]."
            );
            return false;
        }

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
        if (service == null) return false;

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
        return ValidateAction.serviceToCollection(QuickEntitiesAccess.fetchService(id), requiredPermission, dataBase, collection);
    }

    public static boolean hasAccessForConfig(
        String serviceId,
        String authHashKey,
        String configId
    ) {
        if (!isServiceAuthorized(serviceId, authHashKey)) return false;
        if (!approveConfigOwnerShip(serviceId, configId)) return false;

        Config_Model config = QuickEntitiesAccess.fetchConfig(configId);
        if (!config.getIsActive()) {
            ProcessingResult.error(LogStatus.WARNING, "Config [" + configId + "], is signed as innactive,\n" + 
                "\t\t\t\t\t\tservice owner [" + serviceId + "]."
            );
            return false;
        }        
        return true;
    }

    public static boolean hasAccessForServiceReport(
        String serviceId,
        String authHashKey,
        String serviceReportId,
        Permissions_Model requiredPermission
    ) {
        if (!isServiceAuthorized(serviceId, authHashKey)) return false;
        if (!approveServiceReportOwnerShip(serviceId, serviceReportId)) return false;
        
        ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(serviceReportId);
        if (!serviceReport.getIsActive()) {
            ProcessingResult.error(LogStatus.WARNING, "Report [" + serviceReportId + "], is signed as innactive,\n" + 
                "\t\t\t\t\t\tservice owner [" + serviceId + "]."
            );
            return false;
        }        
        if (ValidateAction.serviceToServiceReport(QuickEntitiesAccess.fetchService(serviceId), serviceReportId, requiredPermission)) {
            ProcessingResult.error(LogStatus.WARNING, "Service [" + serviceId + "],\n" +
                "\t\t\t\t\t\tdoes not have permission [" + requiredPermission.toString() + "],\n" +
                "\t\t\t\t\t\tfor service report [" + serviceReportId + "]."
            );
            return false;
        }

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
        if (!token.getIsActive()) {
            ProcessingResult.error(LogStatus.WARNING, "Token [" + tokenId + "], is signed as innactive\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n" +
                "\t\t\t\t\t\trequest maker [" + requestMakerId + "],\n" +
                "\t\t\t\t\t\trequested end point [" + requestedEndPoint + "]."
            );
            return false;
        }
        if (!token.getAllowedServices().containsKey(requestMakerId)) {
            ProcessingResult.error(LogStatus.WARNING, "Requested service [" + requestMakerId + "],\n" +
                "\t\t\t\t\t\tdoesnt present in token [" + tokenId + "],\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n" +
                "\t\t\t\t\t\trequested end point [" + requestedEndPoint + "]."
            );
            return false;
        }
        if (!token.getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(requestedEndPoint)) {
            ProcessingResult.error(LogStatus.WARNING, "End point [" + requestedEndPoint + "],\n" + 
                "\t\t\t\t\t\tis not present in token [" + tokenId + "],\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n"+
                "\t\t\t\t\t\trequest maker [" + requestMakerId + "]."
            );
            return false;
        }

        return true;
    }

}
