package com.bridge.repositories.interfaces;

import com.bridge.dto.Universal_DTO;
import com.bridge.models.config.Config_Model;
import java.util.List;

public interface Configs_RepositoryInt {
    // READ
    public Universal_DTO<Boolean> exist(String id);
    public Universal_DTO<Config_Model> findById(String id);
    public Universal_DTO<List<Config_Model>> findAll();
    // WRITE
    public Universal_DTO<String> save(Config_Model config);
    public Universal_DTO<String> update(Config_Model config);

    // DELETE
    public Universal_DTO<String> deleteById(String id);

}
