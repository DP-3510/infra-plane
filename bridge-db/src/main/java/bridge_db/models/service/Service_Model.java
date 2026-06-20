package bridge_db.models.service;
// java
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Service_Model {
    // VARIABLES
    private String serviceId;
    private String authHashKey;
    private boolean isActive;
    private List<String> ownedConfigs;
    private List<DataBase_Model> dataBases;

    // CONSTRUCTORS
    public Service_Model() {
        this.isActive = false;
    }

    public Service_Model(String serviceId, String authHashKey, boolean isActive,
                         List<String> ownedConfigs, List<DataBase_Model> dataBases) {
        this.serviceId = serviceId;
        this.authHashKey = authHashKey;
        this.isActive = isActive;

        this.ownedConfigs = ownedConfigs;
        this.dataBases = dataBases;
    }

    // ID
    public String getId() { return this.serviceId; }
    public void setId(String serviceId) { this.serviceId = serviceId; }

    // KEY
    public String getAuthHashKey() { return this.authHashKey; }
    public void setAuthHashKey(String authHashKey) { this.authHashKey = authHashKey; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // CONFIGS
    public List<String> getOwnedConfigs() { return this.ownedConfigs; }
    public void setOwnedConfigs(List<String> ownedConfigs) { this.ownedConfigs = ownedConfigs; }

    // DATABASES
    public List<DataBase_Model> getDataBases() { return this.dataBases; }
    public void setDataBases(List<DataBase_Model> dataBases) { this.dataBases = dataBases; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (serviceId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [id] is null.", false);
        else if (authHashKey == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [authHashKey] is null.", false);
        else if (ownedConfigs == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownedConfigs] is null.", false);
        else if (dataBases == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [dataBases] is null.", false);
        else
            return ProcessingResult.error(LogStatus.INFO, "Service model [" + serviceId + "] is valid.", true);
    }
}
