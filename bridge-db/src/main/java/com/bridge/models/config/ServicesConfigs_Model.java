package com.bridge.models.config;

import java.util.HashMap;
import java.util.Map;

public class ServicesConfigs_Model {
    // VARIABLES
    private String configId;
    private String serviceId;
    private boolean isActive;
    private Map<String, Object> configData;

    // CONSTRUCTORS
    public ServicesConfigs_Model() {};

    public ServicesConfigs_Model(String configId, String serviceId) {
        this.configId = configId;
        this.serviceId = serviceId;
        this.isActive = false;
        this.configData = new HashMap<>();
    }

    public ServicesConfigs_Model(String configId, String serviceId, boolean isActive,
                                 Map<String, Object> configData) {
        this.configId = configId;
        this.serviceId = serviceId;
        this.isActive = isActive;
        this.configData = configData;
    }

    // CONFIG ID
    public String getConfigId() { return this.configId; }
    public void setConfigId(String id) { this.configId = id; }

    // SERVICE ID
    public String getServiceId() { return this.serviceId; }
    public void setServiceId(String serviceId) { this.serviceId = serviceId; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // CONFIG DATA
    public Map<String, Object> getConfigData() { return this.configData; }
    public void setConfigData(Map<String, Object> configData) { this.configData = configData; }
}
