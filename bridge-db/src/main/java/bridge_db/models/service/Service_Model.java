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
    private boolean isActive;
    private String authHashKey;
    
    private List<String> ownedConfigs;
    private List<String> ownedServiceReports;

    private List<DataBase_Model> dataBases;

    // CONSTRUCTORS
    public Service_Model() {
        this.isActive = false;
    }

    public Service_Model(String serviceId, String authHashKey, boolean isActive,
                         List<String> ownedConfigs, List<String> ownedServiceReports, List<DataBase_Model> dataBases) {
        this.serviceId = serviceId;
        this.authHashKey = authHashKey;
        this.isActive = isActive;

        this.ownedConfigs = ownedConfigs;
        this.ownedServiceReports = ownedServiceReports;

        this.dataBases = dataBases;
    }

    // ID
    public String getId() { return this.serviceId; }
    public void setId(String serviceId) { this.serviceId = serviceId; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // KEY
    public String getAuthHashKey() { return this.authHashKey; }
    public void setAuthHashKey(String authHashKey) { this.authHashKey = authHashKey; }

    // CONFIGS
    public List<String> getOwnedConfigs() { return this.ownedConfigs; }
    public void setOwnedConfigs(List<String> ownedConfigs) { this.ownedConfigs = ownedConfigs; }

    // SERVICE REPORTS
    public List<String> getOwnedServiceReports() { return this.ownedServiceReports; }
    public void setOwnedServiceReports(List<String> ownedServiceReports) { this.ownedServiceReports = ownedServiceReports; }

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
        else if (ownedServiceReports == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownedServiceReports] is null.", false);        
        else if (dataBases == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [dataBases] is null.", false);
        else
            return ProcessingResult.error(LogStatus.INFO, "Service model [" + serviceId + "] is valid.", true);
    }
}
