package com.bridge.repositories.implementations;

import com.bridge.configs.modules.MongoConfig;
import com.bridge.configs.AppConfig;
import com.bridge.models.config.ServicesConfigs_Model;
import com.bridge.repositories.interfaces.ServicesConfigs_RepositoryInt;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;

import static com.mongodb.client.model.Filters.eq;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class ServicesConfigs_RepositoryImpl implements ServicesConfigs_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public ServicesConfigs_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(AppConfig.INFRASTRUCTURE_DATA_BASE, AppConfig.CONFIGS_COLLECTION_NAME);
    }

    // READ
    @Override
    public boolean exist(String id) {
        return COLLECTION.find(eq("_id", id)).first() != null;
    }

    @Override
    public Optional<ServicesConfigs_Model> findById(String configId) {
        Document document = COLLECTION.find(eq("_id", configId)).first();
        if (document == null) return Optional.empty();

        ServicesConfigs_Model config = new ServicesConfigs_Model();

        config.setConfigId(document.getString("_id"));
        config.setServiceId(document.getString("SERVICE-ID"));
        config.setIsActive(document.getBoolean("IS-ACTIVE"));
        config.setConfigData(document.get("CONFIG-DATA", Map.class));

        return Optional.of(config);
    }   

    @Override
    public List<ServicesConfigs_Model> findAll() {
        List<ServicesConfigs_Model> configs = new ArrayList<>();
        List<Document> documents = COLLECTION.find().into(new ArrayList<>());

        for (int i = 0; i < documents.size(); i++) {
            ServicesConfigs_Model config = new ServicesConfigs_Model();

            config.setConfigId(documents.get(i).getString("_id"));
            config.setServiceId(documents.get(i).getString("SERVICE-ID"));
            config.setIsActive(documents.get(i).getBoolean("IS-ACTIVE"));
            config.setConfigData(documents.get(i).get("CONFIG-DATA", Map.class));

            configs.add(config);
        }

        return configs;
    }

    // WRITE
    @Override
    public void save(ServicesConfigs_Model newConfig) {
        if (COLLECTION.find(eq("_id", newConfig.getConfigId())).first() != null) {
           return;
        }

        Document document = new Document("_id", newConfig.getConfigId())
                .append("SERVICE-ID", newConfig.getServiceId())
                .append("IS-ACTIVE", newConfig.getIsActive())
                .append("CONFIG-DATA", newConfig.getConfigData());

        COLLECTION.insertOne(document);
    }

    @Override
    public void update(ServicesConfigs_Model configToUpdate) {
        if (COLLECTION.find(eq("_id", configToUpdate.getConfigId())).first() == null) {
            return;
        }

        Document document = new Document("_id", configToUpdate.getConfigId())
                .append("SERVICE-ID", configToUpdate.getServiceId())
                .append("IS-ACTIVE", configToUpdate.getIsActive())
                .append("CONFIG-DATA", configToUpdate.getConfigData());

        COLLECTION.replaceOne(eq("_id", configToUpdate.getConfigId()), document);
    }

    // DELETE
    @Override
    public void deleteById(String configToDeleteById) {
        COLLECTION.deleteOne(eq("_id", configToDeleteById));
    }
}
