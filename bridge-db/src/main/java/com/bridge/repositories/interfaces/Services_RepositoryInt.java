package com.bridge.repositories.interfaces;

import com.bridge.dto.Universal_DTO;
import com.bridge.models.service.Service_Model;


public interface Services_RepositoryInt {
    // READ
    public Universal_DTO<Boolean> exist(String id);
    public Universal_DTO<Service_Model> findById(String id);

    // WRITE
    public Universal_DTO<String> save(Service_Model service);
    public Universal_DTO<String> update(Service_Model service);

    // DELETE
    public Universal_DTO<String> deleteById(String id);

}
