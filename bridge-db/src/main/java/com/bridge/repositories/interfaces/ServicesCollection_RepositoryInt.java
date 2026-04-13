package com.bridge.repositories.interfaces;

import com.bridge.models.service.Collection_Model;
import java.util.Optional;

public interface ServicesCollection_RepositoryInt {
    // READ
    public boolean exist(String serviceId, String dataBaseId, String collectionId);
    public Optional<Collection_Model> findById(String serviceId, String dataBaseId, String collectionId);

    // WRITE
    public void save(String serviceId, String DataBase_Model, Collection_Model collectionModel);
    public void update(String serviceId, String DataBase_Model, Collection_Model collectionModel);

    // DELETE
    public void deleteById(String serviceId, String dataBaseId, String collectionId);
}
