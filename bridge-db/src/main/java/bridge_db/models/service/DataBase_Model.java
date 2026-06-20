package bridge_db.models.service;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class DataBase_Model {
    // VARIABLES
    private String dataBaseName;
    private List<Collection_Model> collections;

    // DATABASES
    public String getDataBaseName() { return this.dataBaseName; }
    public void setDataBaseName(String dataBaseName) { this.dataBaseName = dataBaseName; }

    // COLLECTIONS
    public List<Collection_Model> getCollections() { return this.collections; }
    public void setCollections(List<Collection_Model> collections) { this.collections = collections; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (dataBaseName == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [dataBaseName] is null.", false);
        else if (collections == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [collections] is null.", false);    
        else
            return ProcessingResult.success(LogStatus.INFO, "Data base [" + dataBaseName + "] is valid.", true);
    }
}
