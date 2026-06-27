package bridge_db.models.token;
// java
import java.util.HashMap;
import java.util.Map;
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Token_Model {
    // VARIABLES
    private String tokenId; // HASH
    private boolean isActive;

    private List<String> owners;
    private Map<String, AllowedEndPoints_Model> allowedServicesMap;

    // CONSTRUCTORS
    public Token_Model() {
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, List<String> owners) {
        this.tokenId = tokenId;
        this.owners = owners;
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, List<String> owners, Map<String, AllowedEndPoints_Model> allowedEndPoints) {
        this.tokenId = tokenId;
        this.owners = owners;
        this.allowedServicesMap = allowedEndPoints;
    }

    // TOKEN ID
    public String getTokenId() { return this.tokenId; }
    public void setTokenId(String tokenId) { this.tokenId = tokenId; }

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
        if (tokenId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [tokenId] is null.", false);
        else if (owners == null)
            return ProcessingResult.error(LogStatus.WARNING, "Varaible [owners] is null.", false);
        else if (allowedServicesMap == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [allowedServicesMap] is null.", true);
        else
            return ProcessingResult.success(LogStatus.INFO, "Token [" + tokenId + "] is valid.", true);
    }
}