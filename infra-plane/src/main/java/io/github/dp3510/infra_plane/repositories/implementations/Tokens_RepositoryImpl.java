package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
// mvn
import org.bson.Document;
import org.springframework.stereotype.Repository;
import com.mongodb.DuplicateKeyException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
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
import io.github.dp3510.infra_plane.models.token.AllowedEndPoints_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;


@Repository
public class Tokens_RepositoryImpl implements Tokens_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;

    // CONSTRUCTORS
    @SuppressWarnings("this-escape")
    public Tokens_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
        if (!ModuleManager.addModule(Tokens_RepositoryInt.class, this))
            ProcessingResult.error(LogStatus.ERROR, "Failed to register TOKENS_REPOSITORY typed module.");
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
                return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");

            if (collectionResult.getData().find(eq("_id", id)).first() == null)
                return ProcessingResult.success(LogStatus.INFO, "Token existance checked by id successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Token existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking tokens existance by id", e);
        }
    }

    @Override
    public ProcessingResult<Token_Model> fetchById(
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null.");

            Document tokenDocument = collectionResult.getData().find(eq("_id", id)).first();
            if(tokenDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Token with id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Token fetched by id successfully.", toToken(tokenDocument));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token by id", e);
        }
    }

    @Override
    public ProcessingResult<List<Token_Model>> fetchByIds(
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

            List<Token_Model> tokens = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    tokens.add(toToken(chunkDocuments.get(j)));
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Tokens fetched by ids successfully.", tokens);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching tokens by ids", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        Token_Model tokenToPlace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (tokenToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [tokenToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = tokenToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document tokenDocument = new Document();

            tokenDocument.append("_id", tokenToPlace.getId());
            tokenDocument.append("isActive", tokenToPlace.getIsActive());
            tokenDocument.append("owners", tokenToPlace.getOwners());

            Document allowedServicesDocument = new Document();

            Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = tokenToPlace.getAllowedServices();
            List<String> allowedServiceKeys = new ArrayList<>(allowedServicesToEndPointsMap.keySet());

            if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty()) {
                for (int i = 0; i < allowedServiceKeys.size(); i++) {
                    Document allowedServiceDocument = new Document();

                    allowedServiceDocument.append("allowedEndPoints", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                    allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
                }
            }
            tokenDocument.append("allowedServices", allowedServicesDocument);

            // the unique _id index is the atomic guard — a concurrent
            // place of the same id loses the insert race and surfaces
            // as a duplicate-key error, mapped to WARNING below
            collectionResult.getData().insertOne(tokenDocument);
            // place keeps write-then-cache by design (remediation C3):
            // Saved*.update only replaces an already-cached entry and
            // silently no-ops for uncached ids — a freshly placed token
            // is repopulated by the next read-through fetch, so the
            // asymmetry is harmless and documented here
            SavedTokens.update(tokenToPlace.getId(), tokenToPlace);

            return ProcessingResult.success(LogStatus.INFO, "New token placed successfully");
        }
        catch (DuplicateKeyException e) {
            return ProcessingResult.error(LogStatus.WARNING, "Token with id [" + tokenToPlace.getId() + "] already exists.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Token_Model tokenToReplace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (tokenToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [tokenToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = tokenToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document tokenDocument = new Document();

            tokenDocument.append("_id", tokenToReplace.getId());
            tokenDocument.append("isActive", tokenToReplace.getIsActive());
            tokenDocument.append("owners", tokenToReplace.getOwners());

            Document allowedServicesDocument = new Document();

            Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = tokenToReplace.getAllowedServices();
                List<String> allowedServiceKeys = new ArrayList<>(tokenToReplace.getAllowedServices().keySet());

            if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty() ) {
                for (int i = 0; i < allowedServiceKeys.size(); i++) {
                        Document allowedServiceDocument = new Document();

                    allowedServiceDocument.append("allowedEndPoints", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                    allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
                }
            }
            tokenDocument.append("allowedServices", allowedServicesDocument);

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
            SavedTokens.delete(tokenToReplace.getId());

            // replaceOne is the atomic write: a concurrent delete between
            // any pre-check and this call would match 0 documents, so the
            // matched count — not a prior find — decides success
            UpdateResult updateResult = collectionResult.getData().replaceOne(eq("_id", tokenToReplace.getId()), tokenDocument);

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedTokens.delete(tokenToReplace.getId());

            if (updateResult.getMatchedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Token with id [" + tokenToReplace.getId() + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Token replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing token by id", e);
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
            SavedTokens.delete(id);

            // deleteOne is the atomic write: 0 deleted means a concurrent
            // remove already won the race — report WARNING, never a
            // false success
            DeleteResult deleteResult = collectionResult.getData().deleteOne(eq("_id", id));

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedTokens.delete(id);

            if (deleteResult.getDeletedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Token by id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Token removed by id.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing token by id", e);
        }
    }

    // OTHER
    // document -> model mapping shared by fetchById and fetchByIds so
    // both read paths produce byte-identical models
    private Token_Model toToken(
        Document tokenDocument
    ) {
        Token_Model token = new Token_Model();

        token.setId(tokenDocument.getString("_id"));
        token.setIsActive(tokenDocument.getBoolean("isActive"));
        token.setOwners(tokenDocument.getList("owners", String.class));

        Map<String, AllowedEndPoints_Model> allowedEndPointsMap = new HashMap<>();
        Document allowedServicesDocument = tokenDocument.get("allowedServices", Document.class);

        if (allowedServicesDocument != null) {
            List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());
            for (int i = 0; i < allowedServiceKeys.size(); i++) {
                AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(i), Document.class);

                allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("allowedEndPoints", String.class));
                allowedEndPointsMap.put(allowedServiceKeys.get(i), allowedEndPoints);
            }
        }

        token.setAllowedServices(allowedEndPointsMap);

        return token;
    }

    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            // one volatile state read per call: the (dataBase,
            // collection) pair can never tear across a [$ rb-modules]
            // republish
            MongoDBConfig mongoConfig = MongoDBModule.config();

            if (mongoConfig.getInfrastructureDataBaseName() == null || mongoConfig.getTokensCollectionName() == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getTokensCollectionName());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving token collection", e);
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
