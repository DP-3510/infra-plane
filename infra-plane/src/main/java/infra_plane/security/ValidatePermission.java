package infra_plane.security;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.models.service.Collection_Model;
import infra_plane.models.service.DataBase_Model;
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Service_Model;

public class ValidatePermission {

    public static ProcessingResult<Boolean> service(Service_Model requestMakerService, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        if (requestMakerService == null) 
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requestMakerService] is null, can`t proceed.");

        if (requiredPermission == null)
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requiredPermission] is null, can`t proceed.");
        
        if (requiredDataBase == null) 
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requiredDataBase] is null, can`t proceed.");
        
        if (requiredCollection == null)
            return ProcessingResult.error(LogStatus.ERROR, "Variable [requiredCollection] is null, can`t proceed.");

        List<DataBase_Model> dataBases = requestMakerService.getDataBases();
        if (dataBases == null)
            return ProcessingResult.error(LogStatus.ERROR, "Variable [dataBases] is null.");
        
        for (int i = 0; i < dataBases.size(); i++) {
            if (dataBases.get(i).getDataBaseName().equals(requiredDataBase)) {
                List<Collection_Model> collections = new ArrayList<>();
                collections = dataBases.get(i).getCollections();
                for (int j = 0; j < collections.size(); j++) {                    
                    if (collections.get(j).getCollectionName().equals(requiredCollection)) {
                        if (collections.get(j).getPermissions().contains(requiredPermission)) return ProcessingResult.success(true);
                    }
                }
            }

        }
        return ProcessingResult.error(LogStatus.ERROR,  "Failed validate permission.", false);
    }
}
