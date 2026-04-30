package com.bridge.models.token;

import java.util.HashMap;
import java.util.Map;

public class Token_Model {
    // VARIABLES
    private String tokenId; // HASH
    private String ownService;
    private boolean isActive;
    private Map<String, AllowedEndPoints_Model> allowedServicesMap;

    // CONSTRUCTORS
    public Token_Model() {
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, String ownService) {
        this.tokenId = tokenId;
        this.ownService = ownService;
        this.allowedServicesMap = new HashMap<>();
    }

    public Token_Model(String tokenId, String ownService, Map<String, AllowedEndPoints_Model> allowedEndPoints) {
        this.tokenId = tokenId;
        this.ownService = ownService;
        this.allowedServicesMap = allowedEndPoints;
    }

    // TOKEN ID
    public String getTokenId() { return this.tokenId; }
    public void setTokenId(String tokenId) { this.tokenId = tokenId; }

    // OWN SERVICE
    public String getOwnService() { return this.ownService; }
    public void setOwnService(String ownService) { this.ownService = ownService; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // ALLOWED SERVICES
    public Map<String, AllowedEndPoints_Model> getAllowedServices() { return this.allowedServicesMap; }
    public void setAllowedServices(Map<String, AllowedEndPoints_Model> allowedServicesMap) { this.allowedServicesMap = allowedServicesMap; }
}
