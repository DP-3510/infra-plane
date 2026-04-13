package com.bridge.models.service;

import java.util.List;

public class Service_Model {
    // VARIABLES
    private String serviceId;
    private String AUTH_HASH_KEY;
    private boolean isActive;
    private List<String> configsId;
    private List<DataBase_Model> dataBases;

    // CONSTRUCTORS
    public Service_Model() {
        this.isActive = false;
    }

    public Service_Model(String serviceId, String AUTH_HASH_KEY, boolean isActive,
                         List<String> configsId, List<DataBase_Model> dataBases) {
        this.serviceId = serviceId;
        this.AUTH_HASH_KEY = AUTH_HASH_KEY;
        this.isActive = isActive;

        this.configsId = configsId;
        this.dataBases = dataBases;
    }

    // ID
    public String getId() { return this.serviceId; }
    public void setId(String serviceId) { this.serviceId = serviceId; }

    // KEY
    public String getAUTH_HASH_KEY() { return this.AUTH_HASH_KEY; }
    public void setAUTH_HASH_KEY(String AUTH_HASH_KEY) { this.AUTH_HASH_KEY = AUTH_HASH_KEY; }

    // ACTIVE
    public boolean getIsActive() { return this.isActive; }
    public void setIsActive(boolean isActive) { this.isActive = isActive; }

    // CONFIGS
    public List<String> getConfigsId() { return this.configsId; }
    public void setConfigsId(List<String> configsId) { this.configsId = configsId; }

    // DATABASES
    public List<DataBase_Model> getDataBases() { return this.dataBases; }
    public void setDataBases(List<DataBase_Model> dataBases) { this.dataBases = dataBases; }
}
