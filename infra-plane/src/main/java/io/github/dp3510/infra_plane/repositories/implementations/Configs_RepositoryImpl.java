package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import com.mongodb.DuplicateKeyException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.springframework.stereotype.Repository;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.in;

import io.github.dp3510.core.core.ModuleManager;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

@Repository
public class Configs_RepositoryImpl implements Configs_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;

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

            return ProcessingResult.success(LogStatus.INFO, "Config fethced successfully.", toConfig(configDocument));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching config by id [" + id + "]", e);
        }
    }

    @Override
    public ProcessingResult<List<Config_Model>> fetchByIds(
        List<String> ids
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");

            // chunked Filters.in("_id", ...) reads (st-15a, P5/F5): the
            // id list is split by INFRA_PLANE_UNIVERSAL_BATCH_SIZE so a
            // reload of up to 10k ids costs ⌈N/batch⌉ round-trips instead
            // of N sequential find().first() calls; ids with no document
            // are simply absent from the result — the caller decides how
            // to count them
            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            List<Config_Model> configs = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    configs.add(toConfig(chunkDocuments.get(j)));
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Configs fetched by ids successfully.", configs);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching configs by ids", e);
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

            // the unique _id index is the atomic guard — a concurrent
            // place of the same id loses the insert race and surfaces
            // as a duplicate-key error, mapped to WARNING below
            Document configDocument = new Document();

            configDocument.append("_id", configToPlace.getId());
            configDocument.append("isActive", configToPlace.getIsActive());

            configDocument.append("owners", configToPlace.getOwners());
            configDocument.append("content", configToPlace.getContent());

            collectionResult.getData().insertOne(configDocument);
            // place keeps write-then-cache by design (remediation C3):
            // Saved*.update only replaces an already-cached entry and
            // silently no-ops for uncached ids — a freshly placed config
            // is repopulated by the next read-through fetch, so the
            // asymmetry is harmless and documented here
            SavedConfigs.update(configToPlace.getId(), configToPlace);

            return ProcessingResult.success(LogStatus.INFO, "New config placed successfully.");
        }
        catch (DuplicateKeyException e) {
            return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToPlace.getId() + "] alredy exist.");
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

            Document configDocument = new Document();

            configDocument.append("_id", configToReplace.getId());
            configDocument.append("isActive", configToReplace.getIsActive());

            configDocument.append("owners", configToReplace.getOwners());
            configDocument.append("content", configToReplace.getContent());

            // evict-before-write (concurrency-audit F3 / remediation C3,
            // st-14): the Saved* entry is dropped BEFORE the Mongo op;
            // the post-commit evict below closes the read-through
            // re-warm hole — a QuickEntitiesAccess.fetch* inside the
            // evict→commit gap can re-cache the pre-write document via
            // Saved*.add, and only the second delete guarantees committed
            // state is served. Residual: a fetch straddling the
            // post-commit evict can still cache pre-commit data — same
            // class as the F14 check-then-act TOCTOU, documented in
            // remediation-design S7
            SavedConfigs.delete(configToReplace.getId());

            // replaceOne is the atomic write: a concurrent delete between
            // any pre-check and this call would match 0 documents, so the
            // matched count — not a prior find — decides success
            UpdateResult updateResult = collectionResult.getData().replaceOne(eq("_id", configToReplace.getId()), configDocument);

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedConfigs.delete(configToReplace.getId());

            if (updateResult.getMatchedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Config with id [" + configToReplace.getId() + "] doesn`t exist.");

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

            // evict-before-write (concurrency-audit F3 / remediation C3,
            // st-14): the Saved* entry is dropped BEFORE the Mongo op;
            // the post-commit evict below closes the read-through
            // re-warm hole — a QuickEntitiesAccess.fetch* inside the
            // evict→commit gap can re-cache the pre-write document via
            // Saved*.add, and only the second delete guarantees committed
            // state is served. Residual: a fetch straddling the
            // post-commit evict can still cache pre-commit data — same
            // class as the F14 check-then-act TOCTOU, documented in
            // remediation-design S7
            SavedConfigs.delete(id);

            // deleteOne is the atomic write: 0 deleted means a concurrent
            // remove already won the race — report WARNING, never a
            // false success
            DeleteResult deleteResult = collectionResult.getData().deleteOne(eq("_id", id));

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedConfigs.delete(id);

            if (deleteResult.getDeletedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Config by id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Config removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing config by id [" + id + "]", e);
        }
    }

    // OTHER
    // document -> model mapping shared by fetchById and fetchByIds so
    // both read paths produce byte-identical models
    private Config_Model toConfig(
        Document configDocument
    ) {
        Config_Model config = new Config_Model();

        config.setId(configDocument.getString("_id"));
        config.setIsActive(configDocument.getBoolean("isActive"));

        config.setOwners(configDocument.getList("owners", String.class));
        config.setContent(configDocument.get("content", Document.class));

        return config;
    }

    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            // one volatile state read per call: the (dataBase,
            // collection) pair can never tear across a [$ rb-modules]
            // republish
            MongoDBConfig mongoConfig = MongoDBModule.config();

            if (mongoConfig.getInfrastructureDataBaseName() == null || mongoConfig.getConfigsCollectionName() == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getConfigsCollectionName());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving config collection", e);
        }
    }

    // drops the cached InfraPlanePerformanceModule so the next call
    // re-resolves the instance registered by the latest rebuild; invoked
    // by the [$ rb-modules] overlay on the live bean
    public void resetPerformanceConfig() {
        this.performanceConfig = null;
    }

    // resolves the infra-plane performance module once and caches it;
    // resolve() is never called per request because the typed module
    // lookup goes through ModuleManager.getModule
    private InfraPlanePerformanceModule performanceConfig(
    ) {
        try {
            if (this.performanceConfig == null)
                this.performanceConfig = InfraPlanePerformanceModule.resolve();

            return this.performanceConfig;
        }
        catch (Exception e) {
            return new InfraPlanePerformanceModule();
        }
    }
}
