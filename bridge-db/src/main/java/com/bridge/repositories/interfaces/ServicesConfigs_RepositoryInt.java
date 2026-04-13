package com.bridge.repositories.interfaces;

import com.bridge.models.config.ServicesConfigs_Model;

import java.util.List;
import java.util.Optional;

public interface ServicesConfigs_RepositoryInt {
    // READ
    public boolean exist(String id);
    public Optional<ServicesConfigs_Model> findById(String id);
    public List<ServicesConfigs_Model> findAll();

    // WRITE
    public void save(ServicesConfigs_Model config);
    public void update(ServicesConfigs_Model config);

    // DELETE
    public void deleteById(String id);

}
