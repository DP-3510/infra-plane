package bridge_db.models.service_report;
// java
import java.util.Map;
import java.util.List;
// spring
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own

public class ServiceReport_Model {
    // VARIABLES
    private String serviceReportId;
    private boolean isActive;

    private List<String> owners;
    private Map<String, Object> content;
    
    //CONSTRUCTORS
    public ServiceReport_Model() {}

    public ServiceReport_Model(String serviceReportId, boolean isActive, List<String> owners, Map<String, Object> content) {
        this.serviceReportId = serviceReportId;
        this.isActive = isActive;
        
        this.owners = owners;
        this.content = content;
    }

    // SERVICE REPORT ID
    public String getServiceReportId() { return this.serviceReportId; }
    public void setServiceReportId(String serviceReportId) { this.serviceReportId = serviceReportId; }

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
        if (serviceReportId == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [serviceReportId] is null.", false); 
        if (owners == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [owners] is null.", false); 
        if (content == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [content] is null.", false); 
        else
            return ProcessingResult.success(LogStatus.INFO, "Service report [" + serviceReportId + "] is valid.", true);
    }
}