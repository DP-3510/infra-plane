package infra_plane.security;
// java
import java.util.List;
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Collection_Model;
import infra_plane.models.service.DataBase_Model;
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Report_Model;
import infra_plane.models.service.Service_Model;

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
            if (dataBases.get(i).getDataBaseName().equals(requiredDataBase)) {
                
                List<Collection_Model> collections = dataBases.get(i).getCollections();
                if (collections == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Variable [collections] is null.");
                    return false;
                }

                for (int j = 0; j < collections.size(); j++) {
                    if (collections.get(j).getCollectionName().equals(requiredCollection)) {
                        if (collections.get(j).getPermissions().contains(requiredPermission)) {
                            return true;
                        }
                    }
                }
            }
        }
        ProcessingResult.error(LogStatus.WARNING,  "Failed validate permission,\n" + 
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
        
        for (int i = 0; i < serviceReports.size(); i++) {
            if (serviceReports.get(i).getId().equals(serviceReportId)) {
                System.out.println("\nfound service report [" + serviceReports.get(i).getId() + "]");
                System.out.println("required permission [" + requiredPermission.toString() + "]");
                System.out.println("owning permissions [" + serviceReports.get(i).getPermissions().toString() + "]");
                System.out.println("boolean result [" + serviceReports.get(i).getPermissions().contains(requiredPermission) + "].");

                return serviceReports.get(i).getPermissions().contains(requiredPermission);
            }
        }
        return false;
    }

}
