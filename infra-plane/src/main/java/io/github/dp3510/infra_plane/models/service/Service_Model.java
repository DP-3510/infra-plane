package io.github.dp3510.infra_plane.models.service;
// java
import java.util.ArrayList;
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

    // SANITIZE — REST boundary copy (st-18 / remediation S1-safe / D12):
    // returns a copy with authHashKey stripped so controller-facing
    // responses never disclose the stored credential hash. The source
    // model is never mutated — the SavedServices-cached instance stays
    // intact for internal security checks (SecurityController.
    // isServiceAuthorized resolves the hash from the cache). List fields
    // are shallow-copied so the response copy cannot mutate the source
    // lists; the copy is a response artifact only and must never be
    // persisted or used for authentication (validate() would fail on
    // the null key by design)
    public Service_Model sanitizedCopy() {
        Service_Model copy = new Service_Model();
        copy.setId(this.id);
        copy.setIsActive(this.isActive);
        copy.setAuthHashKey(null);

        copy.setOwnedConfigs(this.ownedConfigs == null ? null : new ArrayList<>(this.ownedConfigs));
        copy.setOwnedServiceReports(this.ownedServiceReports == null ? null : new ArrayList<>(this.ownedServiceReports));
        copy.setOwnedTokens(this.ownedTokens == null ? null : new ArrayList<>(this.ownedTokens));
        copy.setDataBases(this.dataBases == null ? null : new ArrayList<>(this.dataBases));

        return copy;
    }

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
