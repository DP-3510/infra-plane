package io.github.dp3510.infra_plane.security;
// java
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;

public class ValidateAction {

    public static boolean serviceToCollection(
        Service_Model requestMakerService, 
        Permissions_Model requiredPermission, 
        String requiredDataBase, 
        String requiredCollection
    ) {
        if (requestMakerService == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [requestMakerService] is null, can`t proceed.");
            return false;
        }

        if (requiredPermission == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [requiredPermission] is null, can`t proceed.");
            return false;
        }            
        
        if (requiredDataBase == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [requiredDataBase] is null, can`t proceed.");
            return false;
        }
        
        if (requiredCollection == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [requiredCollection] is null, can`t proceed.");
            return false;
        }

        List<DataBase_Model> dataBases = requestMakerService.getDataBases();
        if (dataBases == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [dataBases] is null.");
            return false;
        }
        
        for (int i = 0; i < dataBases.size(); i++) {
            // malformed cached models deny cleanly — null list elements
            // or null names must never NPE into an EXCEPTION path;
            // requiredDataBase/requiredCollection are non-null here so
            // the flipped equals() is safe
            DataBase_Model dataBase = dataBases.get(i);
            String dataBaseName = dataBase == null ? null : dataBase.getDataBaseName();
            if (requiredDataBase.equals(dataBaseName)) {

                List<Collection_Model> collections = dataBase.getCollections();
                if (collections == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Variable [collections] is null.");
                    return false;
                }

                for (int j = 0; j < collections.size(); j++) {
                    Collection_Model collection = collections.get(j);
                    String collectionName = collection == null ? null : collection.getCollectionName();
                    if (requiredCollection.equals(collectionName)) {
                        List<Permissions_Model> permissions = collection.getPermissions();
                        if (permissions != null && permissions.contains(requiredPermission)) {
                            return true;
                        }
                    }
                }
            }
        }
        ProcessingResult.error(LogStatus.SECURITY,  "Failed validate permission,\n" + 
        "\t\t\t\t\t\tservice             [" + requestMakerService.getId() + "], \n" +
        "\t\t\t\t\t\trequired database   [" + requiredDataBase + "],\n" +
        "\t\t\t\t\t\trequired collection [" + requiredCollection + "],\n" + 
        "\t\t\t\t\t\trequired permission [" + requiredPermission + "] \n");        
        return false;
    }

    public static boolean serviceToServiceReport(
        Service_Model service,
        String serviceReportId,
        Permissions_Model requiredPermission
    ) {
        if (service == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [service] is null, can`t proceed.");
            return false;
        }            

        if (serviceReportId == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportId] is null, can`t proceed.");
            return false;
        }

        if (requiredPermission == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [requiredPermission] is null, can`t proceed.");
            return false;
        }

        List<Report_Model> serviceReports = service.getOwnedServiceReports();
        if (serviceReports == null) {
            ProcessingResult.error(LogStatus.ERROR, "Variable [ownedServiceReports] is null.");
            return false;
        }

        for (int i = 0; i < serviceReports.size(); i++) {
            Report_Model serviceReport = serviceReports.get(i);
            if (serviceReport != null && serviceReportId.equals(serviceReport.getId())) {
                List<Permissions_Model> permissions = serviceReport.getPermissions();
                boolean permitted = permissions != null && permissions.contains(requiredPermission);
                if (!permitted) {
                    logServiceReportDenial(service, serviceReportId, requiredPermission);
                }
                return permitted;
            }
        }
        logServiceReportDenial(service, serviceReportId, requiredPermission);
        return false;
    }

    private static void logServiceReportDenial(
        Service_Model service,
        String serviceReportId,
        Permissions_Model requiredPermission
    ) {
        ProcessingResult.error(LogStatus.SECURITY,  "Failed validate permission,\n" +
        "\t\t\t\t\t\t\tservice             [" + service.getId() + "], \n" +
        "\t\t\t\t\t\t\trequired report     [" + serviceReportId + "],\n" +
        "\t\t\t\t\t\t\trequired permission [" + requiredPermission + "] \n");
    }

}
