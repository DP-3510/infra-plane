package com.bridge.repositories.interfaces;

import com.bridge.models.service.DataBase_Model;

import java.util.Optional;

public interface ServicesDataBase_RepositoryInt {
    // READ
    public boolean exist(String serviceId, String dataBaseId);
    public Optional<DataBase_Model> findById(String serviceId, String dataBaseId);

    // WRITE
    public void save(String serviceId, DataBase_Model dataBaseModel);
    public void update(String serviceId, DataBase_Model dataBaseModel);

    // DELETE
    public void deleteById(String serviceId, String dataBaseId);
}
