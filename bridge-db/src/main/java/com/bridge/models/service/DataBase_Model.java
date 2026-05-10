package com.bridge.models.service;

import java.util.List;

import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

public class DataBase_Model {
    // VARIABLES
    private String dataBaseName;
    private List<Collection_Model> collections;

    // DATABASES
    public String getDataBaseName() { return this.dataBaseName; }
    public void setDataBaseName(String dataBaseName) { this.dataBaseName = dataBaseName; }

    // COLLECTIONS
    public List<Collection_Model> getCollections() { return this.collections; }
    public void setCollections(List<Collection_Model> collections) { this.collections = collections; }

    // OTHER
    public Universal_DTO<Boolean> validate() {
        if (dataBaseName == null)
            return Universal_DTO.error(LogStatus.WARNING, "Variable [dataBaseName] is null.", false);
        else if (collections == null)
            return Universal_DTO.error(LogStatus.INFO, "Variable [collections] is null.", false);    
        else
            return Universal_DTO.success(LogStatus.INFO, "Data base [" + dataBaseName + "] is valid.", true);
    }
}
