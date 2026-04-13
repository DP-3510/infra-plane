package com.bridge.models.service;

import java.util.List;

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
}
