package com.bridge.models.token;

import java.util.ArrayList;
import java.util.List;

import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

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
    public Universal_DTO<Boolean> validate() {
        if (allowedEndPoints == null)
            return Universal_DTO.error(LogStatus.ERROR, "Variable [allowedEndPoints] is null.", false);
        
        return Universal_DTO.success(LogStatus.INFO, "Allowed end points is valid.", true);
    }
}
