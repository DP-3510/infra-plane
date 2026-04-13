package com.bridge.repositories.interfaces;

import com.bridge.models.service.Service_Model;
import java.util.Optional;

public interface Services_RepositoryInt {
    // READ
    public boolean exist(String id);
    public Optional<Service_Model> findById(String id);

    // WRITE
    public void save(Service_Model service);
    public void update(Service_Model service);

    // DELETE
    public void deleteById(String id);

}
