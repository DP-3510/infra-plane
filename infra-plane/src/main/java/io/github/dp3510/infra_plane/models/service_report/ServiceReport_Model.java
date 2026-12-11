package io.github.dp3510.infra_plane.models.service_report;
// java
import java.util.Map;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class ServiceReport_Model {
    // VARIABLES
    private String id;
    private boolean isActive;

    private List<String> owners;
    private Map<String, Object> content;
    
    //CONSTRUCTORS
    public ServiceReport_Model() {}

    public ServiceReport_Model(String id, boolean isActive, List<String> owners, Map<String, Object> content) {
        this.id = id;
        this.isActive = isActive;
        
        this.owners = owners;
        this.content = content;
    }

    // SERVICE REPORT ID
    public String getId() { return this.id; }
    public void setId(String id) { this.id = id; }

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
        if (id == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [id] is null.", false); 
        if (owners == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [owners] is null.", false); 
        if (content == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [content] is null.", false); 
        else
            return ProcessingResult.success(LogStatus.INFO, "Service report [" + id + "] is valid.", true);
    }
}