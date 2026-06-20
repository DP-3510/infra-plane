package bridge_db.models.service;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Collection_Model {
    // VARIABLES
    private String collectionName;
    private List<Permissions_Model> permissions;

    // COLLECTION NAME
    public String getCollectionName() { return this.collectionName; }
    public void setCollectionName(String collectionName) { this.collectionName = collectionName; }

    // PERMISSIONS
    public List<Permissions_Model> getPermissions() { return this.permissions; }
    public void setPermissions(List<Permissions_Model> permissions) { this.permissions = permissions; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (collectionName == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [collectionName] is null.", false);
        else if (permissions == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [permissions] is null.", false);
        else
            return ProcessingResult.success(LogStatus.INFO, "Collection [" + collectionName + "] is valid.", true);
    }
}
