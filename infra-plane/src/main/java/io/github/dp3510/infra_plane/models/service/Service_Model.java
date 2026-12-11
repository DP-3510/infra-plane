package io.github.dp3510.infra_plane.models.service;
// java
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.security.Sensitive;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Service_Model {
    // VARIABLES
    private String id;
    private boolean isActive;
    @Sensitive
    private String authHashKey;

    private List<String> ownedConfigs;
    private List<Report_Model> ownedServiceReports;
    private List<String> ownedTokens;

    private List<DataBase_Model> dataBases;

    // CONSTRUCTORS
    public Service_Model() {
        this.isActive = false;
    }

    public Service_Model(
        String id,
        String authHashKey,
        boolean isActive,
        List<String> ownedConfigs,
        List<Report_Model> ownedServiceReports,
        List<String> ownedTokens,
        List<DataBase_Model> dataBases
    ) {
        this.id = id;
        this.authHashKey = authHashKey;
        this.isActive = isActive;

        this.ownedConfigs = ownedConfigs;
        this.ownedServiceReports = ownedServiceReports;
        this.ownedTokens = ownedTokens;

        this.dataBases = dataBases;
    }

    // ID
    public String getId() { return this.id; }
    public void setId(String id) { this.id = id; }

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
    public List<Report_Model> getOwnedServiceReports() { return this.ownedServiceReports; }
    public void setOwnedServiceReports(List<Report_Model> ownedServiceReports) { this.ownedServiceReports = ownedServiceReports; }

    // TOKENS
    public List<String> getOwnedTokens() { return this.ownedTokens; }
    public void setOwnedTokens(List<String> ownedTokens) { this.ownedTokens = ownedTokens; }

    // DATABASES
    public List<DataBase_Model> getDataBases() { return this.dataBases; }
    public void setDataBases(List<DataBase_Model> dataBases) { this.dataBases = dataBases; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (id == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [id] is null.", false);
        else if (authHashKey == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [authHashKey] is null.", false);
        else if (ownedConfigs == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownedConfigs] is null.", false);
        else if (ownedServiceReports == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownedServiceReports] is null.", false);
        else if (ownedTokens == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownedTokens] is null.", false);
        else if (dataBases == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [dataBases] is null.", false);
        else
            return ProcessingResult.success(LogStatus.INFO, "Service model [" + id + "] is valid.", true);
    }
}
