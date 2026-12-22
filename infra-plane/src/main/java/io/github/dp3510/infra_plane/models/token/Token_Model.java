package io.github.dp3510.infra_plane.models.token;
// java
import java.util.HashMap;
import java.util.Map;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.security.Sensitive;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Token_Model {
    // VARIABLES
    // RAW _id (st-19 / decision D5): the token id is stored and looked
    // up un-hashed — the SDK transmits it in clear, so it is an
    // identifier, not a credential; @Sensitive is kept for log scrubbing
    @Sensitive
    private String id;
    private boolean isActive;

    private List<String> owners;
    private Map<String, AllowedEndPoints_Model> allowedServicesMap;

    // CONSTRUCTORS
    public Token_Model() {
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String id, List<String> owners) {
        this.id = id;

        this.owners = owners;
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String id, boolean isActive , List<String> owners, Map<String, AllowedEndPoints_Model> allowedEndPoints) {
        this.id = id;
        this.isActive = isActive;

        this.owners = owners;
        this.allowedServicesMap = allowedEndPoints;
    }

    // TOKEN ID
    public String getId() { return this.id; }
    public void setId(String id) { this.id = id; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // OWN SERVICE
    public List<String> getOwners() { return this.owners; }
    public void setOwners(List<String> owners) { this.owners = owners; }

    // ALLOWED SERVICES
    public Map<String, AllowedEndPoints_Model> getAllowedServices() { return this.allowedServicesMap; }
    public void setAllowedServices(Map<String, AllowedEndPoints_Model> allowedServicesMap) { this.allowedServicesMap = allowedServicesMap; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (id == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [id] is null.", false);
        else if (owners == null)
            return ProcessingResult.error(LogStatus.WARNING, "Varaible [owners] is null.", false);
        else if (allowedServicesMap == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [allowedServicesMap] is null.", true);
        else
            return ProcessingResult.success(LogStatus.INFO, "Token [" + id + "] is valid.", true);
    }
}