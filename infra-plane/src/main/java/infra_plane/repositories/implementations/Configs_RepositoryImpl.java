package infra_plane.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
// mvn
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;
import static com.mongodb.client.model.Filters.eq;

import core.main.ModuleManager;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;
import infra_plane.additional_modules.setters.MongoDBSetter;
import infra_plane.models.config.Config_Model;
import infra_plane.repositories.interfaces.Configs_RepositoryInt;
import infra_plane.tools.saved_entities.SavedConfigs;

@Repository
public class Configs_RepositoryImpl implements Configs_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Configs_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        ModuleManager.addAdditionalModules("configs-repository", 
        factory.getCollection(MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDBConfgurations.CONFIGS_COLLECTION_NAME).getData());
        
        this.COLLECTION = (MongoCollection<Document>) ModuleManager.getAdditionalModules("configs-repository");
        if (COLLECTION == null) System.out.println("Configs repository is null.");
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.success(LogStatus.INFO, "Config existance checked by id successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Config existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking config existance by id [" + id + "]", e);
        }
    }

    @Override
    public ProcessingResult<Config_Model> fetchById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
    
            Document configDocument = COLLECTION.find(eq("_id", id)).first();
            if (configDocument == null) 
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");
    
            Config_Model config = new Config_Model();
    
            config.setId(configDocument.getString("_id"));
            config.setIsActive(configDocument.getBoolean("isActive"));
            
            config.setOwners(configDocument.getList("owners", String.class));
            config.setContent(configDocument.get("content", Map.class));
            
            return ProcessingResult.success(LogStatus.INFO, "Config fethced successfully.", config);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id [" + id + "]", e);
        }
    }   

    @Override
    public ProcessingResult<List<Config_Model>> fetchAll() {
        try {
            List<Config_Model> configs = new ArrayList<>();
            List<Document> configDocuments = COLLECTION.find().into(new ArrayList<>());

            for (int i = 0; i < configDocuments.size(); i++) {
                Config_Model config = new Config_Model();

                config.setId(configDocuments.get(i).getString("_id"));
                config.setIsActive(configDocuments.get(i).getBoolean("isActive"));
                
                config.setOwners(configDocuments.get(i).getList("owners", String.class));
                config.setContent(configDocuments.get(i).get("content", Map.class));

                configs.add(config);
            }

            return ProcessingResult.success(LogStatus.INFO, "All configs fetched successfully.", configs);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all configs", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        Config_Model configToPlace
    ) {
        try {
            if (configToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [configToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = configToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }
            
            if (COLLECTION.find(eq("_id", configToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToPlace.getId() + "] alredy exist.");
    
            Document configDocument = new Document();
            
            configDocument.append("_id", configToPlace.getId());
            configDocument.append("isActive", configToPlace.getIsActive());

            configDocument.append("owners", configToPlace.getOwners());
            configDocument.append("content", configToPlace.getContent());
            
            COLLECTION.insertOne(configDocument);
            SavedConfigs.update(configToPlace.getId(), configToPlace);
            return ProcessingResult.success(LogStatus.INFO, "New config placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Config_Model configToReplace
    ) {
        try {
            if (configToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [configToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = configToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }            

            if (COLLECTION.find(eq("_id", configToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToReplace.getId() + "] doesn`t exist.");
    
            Document configDocument = new Document();
            
            configDocument.append("_id", configToReplace.getId());
            configDocument.append("isActive", configToReplace.getIsActive());
            
            configDocument.append("owners", configToReplace.getOwners());
            configDocument.append("content", configToReplace.getContent());
    
            COLLECTION.replaceOne(eq("_id", configToReplace.getId()), configDocument);
            SavedConfigs.update(configToReplace.getId(), configToReplace);
            return ProcessingResult.success(LogStatus.INFO, "Config replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing config by id", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult<String> removeById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
    
            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");
            
            COLLECTION.deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Config removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id [" + id + "]", e);
        }
    }
}
