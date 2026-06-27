package bridge_db.models.config;
// java
import java.util.HashMap;
import java.util.Map;
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class Config_Model {
    // VARIABLES
    private String configId;
    private boolean isActive;

    private List<String> owners;
    private Map<String, Object> content;

    // CONSTRUCTORS
    public Config_Model() {};

    public Config_Model(String configId, List<String> owners) {
        this.configId = configId;
        this.isActive = false;
        this.owners = owners;        
        this.content = new HashMap<>();
    }

    public Config_Model(String configId, boolean isActive, List<String> owners,
                                 Map<String, Object> content) {
        this.configId = configId;
        this.isActive = isActive;
        this.owners = owners;
        this.content = content;
    }

    // CONFIG ID
    public String getConfigId() { return this.configId; }
    public void setConfigId(String id) { this.configId = id; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // OWNERS
    public List<String> getOwners() { return this.owners; }
    public void setOwners(List<String> owners) { this.owners = owners; }

    // CONTENT
    public Map<String, Object> getContent() { return this.content; }
    public void setContent(Map<String, Object> content) { this.content = content; }

    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (configId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [configId] is null.", false);
        else if (owners == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [owners] is null.", false);
        else if (content == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [content] is null.", false);
        else
            return ProcessingResult.success(LogStatus.INFO, "Config [" + configId + "] is valid.", true);
    }
}
