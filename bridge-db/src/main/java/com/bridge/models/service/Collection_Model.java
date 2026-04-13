package com.bridge.models.service;

import java.util.List;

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
}
