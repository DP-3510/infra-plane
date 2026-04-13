package com.bridge.models.token;

import java.util.ArrayList;
import java.util.List;

public class AllowedServices_Model {
    private String serviceId;
    private List<String> allowedEndPoints;

    public AllowedServices_Model(String serviceId) {
        this.serviceId = serviceId;
        allowedEndPoints = new ArrayList<>();
    }

    public AllowedServices_Model(String serviceId, List<String> allowedEndPoints) {
        this.serviceId = serviceId;
        this.allowedEndPoints = allowedEndPoints;
    }

    // SERVICE ID
    public String getServiceId() { return this.serviceId; }
    public void setServiceId(String serviceId) { this.serviceId = serviceId; }

    // ALLOWED ENDPOINTS
    public List<String> getAllowedEndPoints() { return this.allowedEndPoints; }
    public void setAllowedEndPoints(List<String> allowedEndPoints) { this.allowedEndPoints = allowedEndPoints; }
}
