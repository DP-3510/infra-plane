package bridge_db.models.token;
// java
import java.util.HashMap;
import java.util.Map;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Token_Model {
    // VARIABLES
    private String tokenId; // HASH
    private String ownServiceId;
    private boolean isActive;
    private Map<String, AllowedEndPoints_Model> allowedServicesMap;

    // CONSTRUCTORS
    public Token_Model() {
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, String ownService) {
        this.tokenId = tokenId;
        this.ownServiceId = ownService;
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, String ownService, Map<String, AllowedEndPoints_Model> allowedEndPoints) {
        this.tokenId = tokenId;
        this.ownServiceId = ownService;
        this.allowedServicesMap = allowedEndPoints;
    }

    // TOKEN ID
    public String getTokenId() { return this.tokenId; }
    public void setTokenId(String tokenId) { this.tokenId = tokenId; }

    // OWN SERVICE
    public String getOwnServiceId() { return this.ownServiceId; }
    public void setOwnServiceId(String ownServiceId) { this.ownServiceId = ownServiceId; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // ALLOWED SERVICES
    public Map<String, AllowedEndPoints_Model> getAllowedServices() { return this.allowedServicesMap; }
    public void setAllowedServices(Map<String, AllowedEndPoints_Model> allowedServicesMap) { this.allowedServicesMap = allowedServicesMap; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (tokenId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [tokenId] is null.", false);
        else if (ownServiceId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Varaible [ownServiceId] is null.", false);
        else if (allowedServicesMap == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [allowedServicesMap] is null.", true);
        else
            return ProcessingResult.success(LogStatus.INFO, "Token [" + tokenId + "] is valid.", true);
    }
}
