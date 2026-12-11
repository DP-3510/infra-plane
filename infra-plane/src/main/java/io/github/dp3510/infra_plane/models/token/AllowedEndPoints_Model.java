package io.github.dp3510.infra_plane.models.token;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class AllowedEndPoints_Model {
    // VARIABLES
    private List<String> allowedEndPoints;

    // CONSTRUCTORS
    public AllowedEndPoints_Model() { this.allowedEndPoints = new ArrayList<>(); }

    public AllowedEndPoints_Model(List<String> allowedEndPoints) {
        this.allowedEndPoints = allowedEndPoints;
    }

    // ALLOWED ENDPOINTS
    public List<String> getAllowedEndPoints() { return this.allowedEndPoints; }
    public void setAllowedEndPoints(List<String> allowedEndPoints) { this.allowedEndPoints = allowedEndPoints; }
    
    // OTHER
    public ProcessingResult<Boolean> validate() {
        if (allowedEndPoints == null)
            return ProcessingResult.error(LogStatus.WARNING, "Variable [allowedEndPoints] is null.", false);
        
        return ProcessingResult.success(LogStatus.INFO, "Allowed end points is valid.", true);
    }
}
