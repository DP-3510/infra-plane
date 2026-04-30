package com.bridge.models.token;

import java.util.ArrayList;
import java.util.List;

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
    
}
