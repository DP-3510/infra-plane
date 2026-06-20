package bridge_db.models.config;
// java
import java.util.HashMap;
import java.util.Map;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Config_Model {
    // VARIABLES
    private String configId;
    private String ownServiceId;
    private boolean isActive;
    private Map<String, Object> configData;

    // CONSTRUCTORS
    public Config_Model() {};

    public Config_Model(String configId, String ownServiceId) {
        this.configId = configId;
        this.ownServiceId = ownServiceId;
        this.isActive = false;
        this.configData = new HashMap<>();
    }

    public Config_Model(String configId, String ownServiceId, boolean isActive,
                                 Map<String, Object> configData) {
        this.configId = configId;
        this.ownServiceId = ownServiceId;
        this.isActive = isActive;
        this.configData = configData;
    }

    // CONFIG ID
    public String getConfigId() { return this.configId; }
    public void setConfigId(String id) { this.configId = id; }

    // SERVICE ID
    public String getOwnServiceId() { return this.ownServiceId; }
    public void setOwnServiceId(String ownServiceId) { this.ownServiceId = ownServiceId; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // CONFIG DATA
    public Map<String, Object> getConfigData() { return this.configData; }
    public void setConfigData(Map<String, Object> configData) { this.configData = configData; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (configId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [configId] is null.", false);
        else if (ownServiceId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [ownServiceId] is null.", false);
        else if (configData == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [configData] is null.", false);
        else
            return ProcessingResult.success(LogStatus.INFO, "Config [" + configId + "] is valid.", true);
    }
}
