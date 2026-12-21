package io.github.dp3510.infra_plane.security;
// java
import java.util.List;
import java.util.ArrayList;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

public class SecurityController {

    // CREATE-COLLECTION ALLOWLIST (Proposal B / Q-IP-2 resolution)
    // POST /universal/create-collection cannot reuse
    // hasPermittionForActionInCollection: the target collection does not
    // exist yet, so no Service_Model grant could ever match it. Instead
    // the endpoint is gated by the INFRA_PLANE_ADMIN_DATABASES env
    // allowlist — a comma-separated list where "*" permits every
    // namespace, a bare "dbName" entry permits every collection inside
    // that database, and a "dbName.collectionName" entry permits exactly
    // that one collection. Unset, empty, or unmatched denies — the
    // endpoint fails closed. Read per call through
    // ModuleManager.getEnvironment() so a [$ env-edit]/[$ rb-modules]
    // environment refresh is honored without a restart
    public static final String ADMIN_DATABASES_ENV_KEY = "INFRA_PLANE_ADMIN_DATABASES";

    public static boolean hasPermittionToCreateCollection(
        String id,
        String authHashKey,
        String dataBase,
        String collection
    ) {
        if (!isServiceAuthorized(id, authHashKey)) return false;
        if (!isNamespaceAllowedForCreation(dataBase, collection)) {
            ProcessingResult.error(LogStatus.SECURITY,
                "Service [" + id + "] is not allowed to create collection [" + collection +
                "] in data base [" + dataBase + "] by " + ADMIN_DATABASES_ENV_KEY + ".");
            return false;
        }
        return true;
    }

    private static boolean isNamespaceAllowedForCreation(
        String dataBase,
        String collection
    ) {
        try {
            LxEnvironmentInt environment = ModuleManager.getEnvironment();
            if (environment == null) return false;
            if (dataBase == null || dataBase.isEmpty() || collection == null || collection.isEmpty())
                return false;

            String rawAllowlist = environment.get(ADMIN_DATABASES_ENV_KEY);
            if (rawAllowlist == null || rawAllowlist.isBlank()) return false;

            String namespace = dataBase + "." + collection;

            for (String entry : rawAllowlist.split(",")) {
                String trimmed = entry.trim();
                if (trimmed.isEmpty()) continue;
                if ("*".equals(trimmed) || trimmed.equals(dataBase) || trimmed.equals(namespace))
                    return true;
            }

            return false;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION,
                "Exception while evaluating " + ADMIN_DATABASES_ENV_KEY + " for collection creation.", e);
            return false;
        }
    }

    public static boolean approveConfigOwnerShip(
        String serviceId,
        String configId
    ) {
        Service_Model service = QuickEntitiesAccess.fetchService(serviceId);
        Config_Model config = QuickEntitiesAccess.fetchConfig(configId);

        if (service == null || config == null) return false;
        if (!service.getOwnedConfigs().contains(configId) || !config.getOwners().contains(serviceId)) {
            ProcessingResult.error(LogStatus.SECURITY, "Failed approve config ownership,\n" +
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

        if (service == null || serviceReport == null) return false;

        List<Report_Model> ownedServiceReports = service.getOwnedServiceReports();
        if (ownedServiceReports == null) return false;

        List<String> ownedServiceReportsId = new ArrayList<>();

        for (int i = 0; i < ownedServiceReports.size(); i++) {
            ownedServiceReportsId.add(ownedServiceReports.get(i).getId());
        }

        if (!ownedServiceReportsId.contains(serviceReportId) || !serviceReport.getOwners().contains(serviceId)) {
            ProcessingResult.error(LogStatus.SECURITY, "Failed approve service report ownership,\n" +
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
            ProcessingResult.error(LogStatus.SECURITY, "Failed approve token ownership,\n" +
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
            ProcessingResult.error(LogStatus.SECURITY, "Auth hash key of service [" + id + "] is null.");
            return false;
        }

        Service_Model service = QuickEntitiesAccess.fetchService(id);
        if (service == null) return false;

        if (!service.getIsActive()) {
            ProcessingResult.error(LogStatus.SECURITY, "Service [" + id + "] is currently signed as innactive.");
            return false;
        }
        if (service.getAuthHashKey() == null || service.getAuthHashKey().isEmpty()) {
            ProcessingResult.error(LogStatus.SECURITY, "Auth hash key of service [" + id + "] is not set.");
            return false;
        }

        ProcessingResult<Boolean> compareResult = AuthHashSupport.compareAuthHashes(service.getAuthHashKey(), authHashKey);
        if (!compareResult.getSuccess() || !Boolean.TRUE.equals(compareResult.getData())) {
            ProcessingResult.error(LogStatus.SECURITY, "Failed matching auth hash keys, service [" + id + "].");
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
            ProcessingResult.error(LogStatus.SECURITY, "Config [" + configId + "], is signed as innactive,\n" +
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
            ProcessingResult.error(LogStatus.SECURITY, "Report [" + serviceReportId + "], is signed as innactive,\n" +
                "\t\t\t\t\t\tservice owner [" + serviceId + "]."
            );
            return false;
        }
        if (!ValidateAction.serviceToServiceReport(QuickEntitiesAccess.fetchService(serviceId), serviceReportId, requiredPermission)) {
            ProcessingResult.error(LogStatus.SECURITY, "Service [" + serviceId + "],\n" +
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
            ProcessingResult.error(LogStatus.SECURITY, "Token [" + tokenId + "], is signed as innactive\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n" +
                "\t\t\t\t\t\trequest maker [" + requestMakerId + "],\n" +
                "\t\t\t\t\t\trequested end point [" + requestedEndPoint + "]."
            );
            return false;
        }
        if (!token.getAllowedServices().containsKey(requestMakerId)) {
            ProcessingResult.error(LogStatus.SECURITY, "Requested service [" + requestMakerId + "],\n" +
                "\t\t\t\t\t\tdoesnt present in token [" + tokenId + "],\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n" +
                "\t\t\t\t\t\trequested end point [" + requestedEndPoint + "]."
            );
            return false;
        }
        if (!token.getAllowedServices().get(requestMakerId).getAllowedEndPoints().contains(requestedEndPoint)) {
            ProcessingResult.error(LogStatus.SECURITY, "End point [" + requestedEndPoint + "],\n" +
                "\t\t\t\t\t\tis not present in token [" + tokenId + "],\n" +
                "\t\t\t\t\t\ttoken owner [" + tokenOwnerId + "],\n"+
                "\t\t\t\t\t\trequest maker [" + requestMakerId + "]."
            );
            return false;
        }
        return true;
    }
}
