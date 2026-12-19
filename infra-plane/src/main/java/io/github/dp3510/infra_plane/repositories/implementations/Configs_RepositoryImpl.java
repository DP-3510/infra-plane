package io.github.dp3510.infra_plane.repositories.implementations;
// java
// mvn
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;
import static com.mongodb.client.model.Filters.eq;

import io.github.dp3510.core.core.ModuleManager;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

@Repository
public class Configs_RepositoryImpl implements Configs_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;

    // CONSTRUCTORS
    @SuppressWarnings("this-escape")
    public Configs_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
        if (!ModuleManager.addModule(Configs_RepositoryInt.class, this))
            ProcessingResult.error(LogStatus.ERROR, "Failed to register CONFIGS_REPOSITORY typed module.");
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            if (collectionResult.getData().find(eq("_id", id)).first() == null)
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
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document configDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (configDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");

            Config_Model config = new Config_Model();

            config.setId(configDocument.getString("_id"));
            config.setIsActive(configDocument.getBoolean("isActive"));

            config.setOwners(configDocument.getList("owners", String.class));
            config.setContent(configDocument.get("content", Document.class));

            return ProcessingResult.success(LogStatus.INFO, "Config fethced successfully.", config);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id [" + id + "]", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        Config_Model configToPlace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (configToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [configToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = configToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            if (collectionResult.getData().find(eq("_id", configToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToPlace.getId() + "] alredy exist.");

            Document configDocument = new Document();

            configDocument.append("_id", configToPlace.getId());
            configDocument.append("isActive", configToPlace.getIsActive());

            configDocument.append("owners", configToPlace.getOwners());
            configDocument.append("content", configToPlace.getContent());

            collectionResult.getData().insertOne(configDocument);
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
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (configToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [configToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = configToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            if (collectionResult.getData().find(eq("_id", configToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToReplace.getId() + "] doesn`t exist.");

            Document configDocument = new Document();

            configDocument.append("_id", configToReplace.getId());
            configDocument.append("isActive", configToReplace.getIsActive());

            configDocument.append("owners", configToReplace.getOwners());
            configDocument.append("content", configToReplace.getContent());

            collectionResult.getData().replaceOne(eq("_id", configToReplace.getId()), configDocument);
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
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            if (collectionResult.getData().find(eq("_id", id)).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");

            collectionResult.getData().deleteOne(eq("_id", id));
            SavedConfigs.delete(id);

            return ProcessingResult.success(LogStatus.INFO, "Config removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id [" + id + "]", e);
        }
    }

    // OTHER
    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            if (MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME == null || MongoDBModule.CONFIGS_COLLECTION_NAME == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME, MongoDBModule.CONFIGS_COLLECTION_NAME);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving config collection", e);
        }
    }
}
