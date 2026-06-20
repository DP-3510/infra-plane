package bridge_db.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
// spring
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;
import static com.mongodb.client.model.Filters.eq;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.additional_modules.setters.MongoDB_Setter;
import bridge_db.models.config.Config_Model;
import bridge_db.repositories.interfaces.Configs_RepositoryInt;

@Repository
public class Configs_RepositoryImpl implements Configs_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Configs_RepositoryImpl(MongoDB_Setter.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(MongoDB_Confgurations.INFRASTRUCTURE_DB_NAME, MongoDB_Confgurations.CONFIGS_COLLECTION_NAME).getData();
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(String id) {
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
    public ProcessingResult<Config_Model> fetchById(String id) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
    
            Document configDocument = COLLECTION.find(eq("_id", id)).first();
            if (configDocument == null) 
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");
    
            Config_Model config = new Config_Model();
    
            config.setConfigId(configDocument.getString("_id"));
            config.setOwnServiceId(configDocument.getString("ownServiceId"));
            config.setIsActive(configDocument.getBoolean("isActive"));
            config.setConfigData(configDocument.get("configData", Map.class));
    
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
            List<Document> documents = COLLECTION.find().into(new ArrayList<>());

            for (int i = 0; i < documents.size(); i++) {
                Config_Model config = new Config_Model();

                config.setConfigId(documents.get(i).getString("_id"));
                config.setOwnServiceId(documents.get(i).getString("ownSerdviceId"));
                config.setIsActive(documents.get(i).getBoolean("isActive"));
                config.setConfigData(documents.get(i).get("configData", Map.class));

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
    public ProcessingResult<String> place(Config_Model configToPlace) {
        try {
            if (configToPlace == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [newConfig] is null.");
            
            if (COLLECTION.find(eq("_id", configToPlace.getConfigId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + configToPlace.getConfigId() + "] alredy exist.");
    
            Document document = new Document("_id", configToPlace.getConfigId())
                    .append("ownServiceId", configToPlace.getOwnServiceId())
                    .append("isActive", configToPlace.getIsActive())
                    .append("configData", configToPlace.getConfigData());
            
            COLLECTION.insertOne(document);
            return ProcessingResult.success(LogStatus.INFO, "New config placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing config", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(Config_Model configToReaplace) {
        try {
            if (COLLECTION.find(eq("_id", configToReaplace.getConfigId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToReaplace.getConfigId() + "] doesn`t exist.");
    
            Document document = new Document("_id", configToReaplace.getConfigId())
                    .append("ownServiceId", configToReaplace.getOwnServiceId())
                    .append("isActive", configToReaplace.getIsActive())
                    .append("configData", configToReaplace.getConfigData());
    
            COLLECTION.replaceOne(eq("_id", configToReaplace.getConfigId()), document);
            return ProcessingResult.success(LogStatus.INFO, "Config replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing config by id", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult<String> removeById(String id) {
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
