package com.bridge.repositories.implementations;

import com.bridge.configs.modules.MongoConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.configs.AppConfig;
import com.bridge.models.config.Config_Model;
import com.bridge.repositories.interfaces.Configs_RepositoryInt;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;

import static com.mongodb.client.model.Filters.eq;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class Configs_RepositoryImpl implements Configs_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Configs_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(AppConfig.INFRASTRUCTURE_DATA_BASE, AppConfig.CONFIGS_COLLECTION_NAME).getData();
    }

    // READ
    @Override
    public Universal_DTO<Boolean> exist(String id) {
        Universal_DTO<Config_Model> configResult = findById(id); 
        return Universal_DTO.success(LogStatus.INFO, "Config existance checked successfully.", configResult.getSuccess());
    }

    @Override
    public Universal_DTO<Config_Model> findById(String id) {
        if (id == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [id] is null.");

        Document document = COLLECTION.find(eq("_id", id)).first();
        if (document == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");

        Config_Model config = new Config_Model();

        config.setConfigId(document.getString("_id"));
        config.setOwnServiceId(document.getString("ownServiceId"));
        config.setIsActive(document.getBoolean("isActive"));
        config.setConfigData(document.get("configData", Map.class));

        return Universal_DTO.success(LogStatus.INFO, "Config has been found successfully.", config);
    }   

    @Override
    public Universal_DTO<List<Config_Model>> findAll() {
        List<Config_Model> configs = new ArrayList<>();
        List<Document> documents = COLLECTION.find().into(new ArrayList<>());

        for (int i = 0; i < documents.size(); i++) {
            Config_Model config = new Config_Model();

            config.setConfigId(documents.get(i).getString("_id"));
            config.setOwnServiceId(documents.get(i).getString("ownSerdviceId"));
            config.setIsActive(documents.get(i).getBoolean("isActive"));
            config.setConfigData(documents.get(i).get("configData", Map.class));

            configs.add(config);
        }

        return Universal_DTO.success(LogStatus.INFO, "All configs has beed found successfully.", configs);
    }

    // WRITE
    @Override
    public Universal_DTO<String> save(Config_Model newConfig) {
        if (newConfig == null)
            return Universal_DTO.error(LogStatus.WARNING, "Variable [newConfig] is null.");

        if (exist(newConfig.getConfigId()).getData())
            return Universal_DTO.error(LogStatus.WARNING, "Config by id [" + newConfig.getConfigId() + "] alredy exist.");

        Document document = new Document("_id", newConfig.getConfigId())
                .append("ownServiceId", newConfig.getOwnServiceId())
                .append("isActive", newConfig.getIsActive())
                .append("configData", newConfig.getConfigData());
        
        COLLECTION.insertOne(document);
        return Universal_DTO.success(LogStatus.INFO, "New config has been saved successfully.");
    }

    @Override
    public Universal_DTO<String> update(Config_Model configToUpdate) {
        if (!exist(configToUpdate.getConfigId()).getData())
            return Universal_DTO.error(LogStatus.WARNING, "Config with id [" + configToUpdate.getConfigId() + "] doesn`t exist.");

        Document document = new Document("_id", configToUpdate.getConfigId())
                .append("ownServiceId", configToUpdate.getOwnServiceId())
                .append("isActive", configToUpdate.getIsActive())
                .append("configData", configToUpdate.getConfigData());

        COLLECTION.replaceOne(eq("_id", configToUpdate.getConfigId()), document);
        return Universal_DTO.success(LogStatus.INFO, "Config by id [" + configToUpdate.getConfigId() + "] has been updated successfully.");
    }

    // DELETE
    @Override
    public Universal_DTO<String> deleteById(String id) {
        if (id == null || id.isEmpty())
            return Universal_DTO.error(LogStatus.WARNING, "Variable [id] is null or empty.s");

        if (exist(id).getData())
            return Universal_DTO.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");
        
        COLLECTION.deleteOne(eq("_id", id));
        return Universal_DTO.success(LogStatus.INFO, "Config has been successfully deleted by id successfully.");
    }
}
