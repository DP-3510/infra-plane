package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
import io.github.dp3510.infra_plane.models.service.*;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

@Repository
public class Services_RepositoryImpl implements Services_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;

    // CONSTRUCTORS
    @SuppressWarnings("this-escape")
    public Services_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
        if (!ModuleManager.addModule(Services_RepositoryInt.class, this))
            ProcessingResult.error(LogStatus.ERROR, "Failed to register SERVICES_REPOSITORY typed module.");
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
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.") ;

            if (collectionResult.getData().find(eq("_id", id)).first() == null)
                return ProcessingResult.success(LogStatus.INFO, "Service existance checked by id successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Service existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service existance", e);
        }
    }

    @Override
    public ProcessingResult<Service_Model> fetchById(
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [requestedServiceId] is null.");

            Document serviceDocument = collectionResult.getData().find(eq("_id", id)).first();
            if(serviceDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service fetched by id successfully.", toService(serviceDocument));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service by id", e);
        }
    }

    @Override
    public ProcessingResult<List<Service_Model>> fetchByIds(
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

            List<Service_Model> services = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    services.add(toService(chunkDocuments.get(j)));
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Services fetched by ids successfully.", services);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching services by ids", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        Service_Model serviceToPlace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (serviceToPlace == null) return ProcessingResult.error(LogStatus.WARNING, "Variable [serviceToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document newServiceDocument = new Document();

            newServiceDocument.append("_id", serviceToPlace.getId());
            newServiceDocument.append("isActive", serviceToPlace.getIsActive());
            newServiceDocument.append("authHashKey", serviceToPlace.getAuthHashKey());

            // configs
            List<String> configs = serviceToPlace.getOwnedConfigs();
            if (configs == null || configs.isEmpty()) newServiceDocument.append("ownedConfigs", new ArrayList<String>());
            else newServiceDocument.append("ownedConfigs", configs);

            // services reports
            List<Report_Model> serviceReports = serviceToPlace.getOwnedServiceReports();
            Document serviceReportsDocument = new Document();

            if (serviceReports != null) {

                for (int i = 0; i < serviceReports.size(); i++) {
                    List<Permissions_Model> permissions = serviceReports.get(i).getPermissions();
                    List<String> stringPermissions = new ArrayList<>();

                    for (int j = 0; j < permissions.size(); j++) {
                        stringPermissions.add(permissions.get(j).toString());
                    }
                    serviceReportsDocument.append(serviceReports.get(i).getId(), stringPermissions);
                }
            }
            newServiceDocument.append("ownedServiceReports", serviceReportsDocument);

            // tokens
            List<String> tokens = serviceToPlace.getOwnedTokens();
            if (tokens == null || tokens.isEmpty()) newServiceDocument.append("ownedTokens", new ArrayList<String>());
            else newServiceDocument.append("ownedTokens", tokens);

            Document dataBasesDocument = new Document();
            List<DataBase_Model> dataBases = serviceToPlace.getDataBases();

            for (int i = 0; i < dataBases.size(); i++) {
                DataBase_Model dataBase = dataBases.get(i);

                if (dataBase.getDataBaseName() == null || dataBase.getDataBaseName().isEmpty()) continue;
                Document collectionsDocument = new Document();

                if (dataBase.getCollections() == null || dataBase.getCollections().isEmpty()) continue;
                List<Collection_Model> collections = dataBase.getCollections();

                for (int j = 0; j < collections.size(); j++) {
                    Collection_Model collection = collections.get(j);

                    if (collection.getCollectionName() == null || collection.getCollectionName().isEmpty()) continue;
                    List<String> permissionsString = new ArrayList<>();

                    if (collection.getPermissions() != null && !collection.getPermissions().isEmpty()) {
                        for (int k = 0; k < collection.getPermissions().size(); k++) {
                            permissionsString.add(collection.getPermissions().get(k).toString());
                        }
                    }
                    collectionsDocument.append(collection.getCollectionName(), permissionsString);
                }
                Document dataBaseInner = new Document("collectionList", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
            newServiceDocument.append("dataBaseList", dataBasesDocument);

            // the unique _id index is the atomic guard — a concurrent
            // place of the same id loses the insert race and surfaces
            // as a duplicate-key error, mapped to WARNING below
            collectionResult.getData().insertOne(newServiceDocument);
            // place keeps write-then-cache by design (remediation C3):
            // Saved*.update only replaces an already-cached entry and
            // silently no-ops for uncached ids — a freshly placed entity
            // is repopulated by the next read-through fetch, so the
            // asymmetry is harmless and documented here
            SavedServices.update(serviceToPlace.getId(), serviceToPlace);

            return ProcessingResult.success(LogStatus.INFO, "Service placed successfully.");
        }
        catch (DuplicateKeyException e) {
            return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + serviceToPlace.getId() + "] already exists.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Service_Model serviceToReplace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (serviceToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document serviceDocument = new Document();

            serviceDocument.append("_id", serviceToReplace.getId());
            serviceDocument.append("isActive", serviceToReplace.getIsActive());
            serviceDocument.append("authHashKey", serviceToReplace.getAuthHashKey());
            // configs
            serviceDocument.append("ownedConfigs", serviceToReplace.getOwnedConfigs());

            // service reports
            Document serviceReportsDocument = new Document();
            List<Report_Model> serviceReports = serviceToReplace.getOwnedServiceReports();

            for (int i = 0; i < serviceReports.size(); i++) {

                List<Permissions_Model> permisssions = serviceReports.get(i).getPermissions();
                List<String> stringPermisssions = new ArrayList<>();

                for (int j = 0; j < permisssions.size(); j++) {
                    stringPermisssions.add(permisssions.get(j).toString());
                }
                serviceReportsDocument.append(serviceReports.get(i).getId(), stringPermisssions);
            }
            serviceDocument.append("ownedServiceReports", serviceReportsDocument);

            // tokens
            serviceDocument.append("ownedTokens", serviceToReplace.getOwnedTokens());

            // databases
            serviceDocument.append("dataBaseList", new Document());

            Document dataBasesDocument = new Document();
            List<DataBase_Model> dataBases = serviceToReplace.getDataBases();

            for (int i = 0; i < dataBases.size(); i++) {
                DataBase_Model dataBase = dataBases.get(i);

                if (dataBase.getDataBaseName() == null || dataBase.getDataBaseName().isEmpty()) continue;
                Document collectionsDocument = new Document();

                if (dataBase.getCollections() == null || dataBase.getCollections().isEmpty()) continue;
                List<Collection_Model> collections = dataBase.getCollections();

                for (int j = 0; j < collections.size(); j++) {
                    Collection_Model collection = collections.get(j);

                    if (collection.getCollectionName() == null || collection.getCollectionName().isEmpty()) continue;
                    List<String> permissionsString = new ArrayList<>();

                    if (collection.getPermissions() != null && !collection.getPermissions().isEmpty()) {
                        for (int k = 0; k < collection.getPermissions().size(); k++) {
                            permissionsString.add(collection.getPermissions().get(k).toString());
                        }
                        collectionsDocument.append(collection.getCollectionName(), permissionsString);
                    }
                    else collectionsDocument.append(collection.getCollectionName(), new ArrayList<>());
                }
                Document dataBaseInner = new Document("collectionList", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
            serviceDocument.append("dataBaseList", dataBasesDocument);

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
            SavedServices.delete(serviceToReplace.getId());

            // replaceOne is the atomic write: a concurrent delete between
            // any pre-check and this call would match 0 documents, so the
            // matched count — not a prior find — decides success
            UpdateResult updateResult = collectionResult.getData().replaceOne(eq("_id", serviceToReplace.getId()), serviceDocument);

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedServices.delete(serviceToReplace.getId());

            if (updateResult.getMatchedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + serviceToReplace.getId() + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service by id", e);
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

            if (id == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null.");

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
            SavedServices.delete(id);

            // deleteOne is the atomic write: 0 deleted means a concurrent
            // remove already won the race — report WARNING, never a
            // false success
            DeleteResult deleteResult = collectionResult.getData().deleteOne(eq("_id", id));

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedServices.delete(id);

            if (deleteResult.getDeletedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Service by id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service by id", e);
        }
    }

    // OTHER
    // document -> model mapping shared by fetchById and fetchByIds so
    // both read paths produce byte-identical models
    private Service_Model toService(
        Document serviceDocument
    ) {
        Service_Model service = new Service_Model();

        service.setId(serviceDocument.getString("_id"));
        service.setIsActive(serviceDocument.getBoolean("isActive", false));
        service.setAuthHashKey(serviceDocument.getString("authHashKey"));

        // configs
        List<String> configs = serviceDocument.getList("ownedConfigs", String.class);
        if (configs != null) service.setOwnedConfigs(configs);

        // service reports
        Document serviceReportsDocument = serviceDocument.get("ownedServiceReports", Document.class);
        if (serviceReportsDocument != null) {
            List<String> serviceReportsKeys = new ArrayList<>(serviceReportsDocument.keySet());
            List<Report_Model> serviceReports = new ArrayList<>();

            for (int i = 0; i < serviceReportsKeys.size(); i++) {

                List<String> stringPermissions = serviceReportsDocument.getList(serviceReportsKeys.get(i), String.class);
                List<Permissions_Model> permissions = new ArrayList<>();

                for (int j = 0; j < stringPermissions.size(); j++) {
                    permissions.add(Permissions_Model.valueOf(stringPermissions.get(j)));
                }
                serviceReports.add(new Report_Model(serviceReportsKeys.get(i), permissions));
            }
            if (serviceReports != null) service.setOwnedServiceReports(serviceReports);
        }

        // tokens
        List<String> tokens = serviceDocument.getList("ownedTokens", String.class);
        if (tokens != null) service.setOwnedTokens(tokens);

        // databases
        List<DataBase_Model> dataBases = new ArrayList<>();
        Document dataBaseDocument = serviceDocument.get("dataBaseList", Document.class);

        if (dataBaseDocument != null) {
            List<String> dataBaseKeys = new ArrayList<>(dataBaseDocument.keySet());
            for (int i = 0; i < dataBaseKeys.size(); i++) {
                DataBase_Model dataBase = new DataBase_Model();
                String dataBaseName = dataBaseKeys.get(i);
                dataBase.setDataBaseName(dataBaseName);

                Document dataBaseInner = dataBaseDocument.get(dataBaseName, Document.class);
                Document collectionDocument = dataBaseInner.get("collectionList", Document.class);
                List<Collection_Model> collections = new ArrayList<>();

                if (collectionDocument != null) {
                    List<String> collectionKeys = new ArrayList<>(collectionDocument.keySet());
                    for (int j = 0; j < collectionKeys.size(); j++) {
                        String collectionName = collectionKeys.get(j);
                        Collection_Model collection = new Collection_Model();
                        collection.setCollectionName(collectionName);

                        List<String> permissionStrings = collectionDocument.getList(collectionName, String.class);
                        List<Permissions_Model> permissions = new ArrayList<>();
                        if (permissionStrings != null) {
                            for (int k = 0; k < permissionStrings.size(); k++) {
                                permissions.add(Permissions_Model.valueOf(permissionStrings.get(k)));
                            }
                        }
                        collection.setPermissions(permissions);
                        collections.add(collection);
                    }
                }
                dataBase.setCollections(collections);
                dataBases.add(dataBase);
            }

        }
        service.setDataBases(dataBases);
        return service;
    }

    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            // one volatile state read per call: the (dataBase,
            // collection) pair can never tear across a [$ rb-modules]
            // republish
            MongoDBConfig mongoConfig = MongoDBModule.config();

            if (mongoConfig.getInfrastructureDataBaseName() == null || mongoConfig.getServicesCollectionName() == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesCollectionName());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving service collection", e);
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
