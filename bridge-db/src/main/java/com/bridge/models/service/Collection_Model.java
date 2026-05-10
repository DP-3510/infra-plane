package com.bridge.models.service;

import java.util.List;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

public class Collection_Model {
    // VARIABLES
    private String collectionName;
    private List<Permissions_Model> permissions;

    // COLLECTION NAME
    public String getCollectionName() { return this.collectionName; }
    public void setCollectionName(String collectionName) { this.collectionName = collectionName; }

    // PERMISSIONS
    public List<Permissions_Model> getPermissions() { return this.permissions; }
    public void setPermissions(List<Permissions_Model> permissions) { this.permissions = permissions; }

    // OTHER
    public Universal_DTO<Boolean> validate() {
        if (collectionName == null)
            return Universal_DTO.error(LogStatus.ERROR, "Variable [collectionName] is null.", false);
        else if (permissions == null)
            return Universal_DTO.error(LogStatus.ERROR, "Varaible [permissions] is null.", false);
        else
            return Universal_DTO.success(LogStatus.INFO, "Collection [" + collectionName + "] is valid.", true);
    }
}
