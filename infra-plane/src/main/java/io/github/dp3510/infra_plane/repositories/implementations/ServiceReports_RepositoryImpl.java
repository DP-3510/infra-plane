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
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;


@Repository
public class ServiceReports_RepositoryImpl implements ServiceReports_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceModule performanceConfig;
    // CONSTRUCTORS
    @SuppressWarnings("this-escape")
    public ServiceReports_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
        if (!ModuleManager.addModule(ServiceReports_RepositoryInt.class, this))
            ProcessingResult.error(LogStatus.ERROR, "Failed to register SERVICE_REPORTS_REPOSITORY typed module.");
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
                return ProcessingResult.error(LogStatus.INFO, "Service report existance checked successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Service report existance checked successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service report existance by id [" + id + "]", e);
        }
    }

    @Override
    public ProcessingResult<ServiceReport_Model> fetchById(
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document serviceReportDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (serviceReportDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service report fethced by id successfully.", toServiceReport(serviceReportDocument));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }
    }

    @Override
    public ProcessingResult<List<ServiceReport_Model>> fetchByIds(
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

            List<ServiceReport_Model> serviceReports = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    serviceReports.add(toServiceReport(chunkDocuments.get(j)));
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Service reports fetched by ids successfully.", serviceReports);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service reports by ids", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        ServiceReport_Model serviceReportToPlace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (serviceReportToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceReportToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            // the unique _id index is the atomic guard — a concurrent
            // place of the same id loses the insert race and surfaces
            // as a duplicate-key error, mapped to WARNING below
            Document serviceReportDocument = new Document("_id", serviceReportToPlace.getId());

            serviceReportDocument.append("_id", serviceReportToPlace.getId());
            serviceReportDocument.append("isActive", serviceReportToPlace.getIsActive());

            serviceReportDocument.append("owners", serviceReportToPlace.getOwners());
            serviceReportDocument.append("content", serviceReportToPlace.getContent());

            collectionResult.getData().insertOne(serviceReportDocument);
            // place keeps write-then-cache by design (remediation C3):
            // Saved*.update only replaces an already-cached entry and
            // silently no-ops for uncached ids — a freshly placed report
            // is repopulated by the next read-through fetch, so the
            // asymmetry is harmless and documented here
            SavedServiceReports.update(serviceReportToPlace.getId(), serviceReportToPlace);

            return ProcessingResult.success(LogStatus.INFO, "New service report placed successfully.");
        }
        catch (DuplicateKeyException e) {
            return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + serviceReportToPlace.getId() + "] alredy exist.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        ServiceReport_Model serviceReportToReplace
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = collection();
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (serviceReportToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceReportToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document serviceReportDocument = new Document("_id", serviceReportToReplace.getId());

            serviceReportDocument.append("_id", serviceReportToReplace.getId());
            serviceReportDocument.append("isActive", serviceReportToReplace.getIsActive());

            serviceReportDocument.append("owners", serviceReportToReplace.getOwners());
            serviceReportDocument.append("content", serviceReportToReplace.getContent());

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
            SavedServiceReports.delete(serviceReportToReplace.getId());

            // replaceOne is the atomic write: a concurrent delete between
            // any pre-check and this call would match 0 documents, so the
            // matched count — not a prior find — decides success
            UpdateResult updateResult = collectionResult.getData().replaceOne(eq("_id", serviceReportToReplace.getId()), serviceReportDocument);

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedServiceReports.delete(serviceReportToReplace.getId());

            if (updateResult.getMatchedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Service report with id [" + serviceReportToReplace.getId() + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service report was replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing by id service report", e);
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
            SavedServiceReports.delete(id);

            // deleteOne is the atomic write: 0 deleted means a concurrent
            // remove already won the race — report WARNING, never a
            // false success
            DeleteResult deleteResult = collectionResult.getData().deleteOne(eq("_id", id));

            // post-commit evict (st-14 fix-r1): idempotent — evicts any
            // entry a read-through fetch re-cached inside the
            // evict→commit window; runs on every non-exception outcome,
            // including the 0-match WARNING path, so a
            // concurrently-removed entity cannot linger in cache either
            SavedServiceReports.delete(id);

            if (deleteResult.getDeletedCount() == 0)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service report removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }

    // OTHER
    // document -> model mapping shared by fetchById and fetchByIds so
    // both read paths produce byte-identical models
    private ServiceReport_Model toServiceReport(
        Document serviceReportDocument
    ) {
        ServiceReport_Model serviceReport = new ServiceReport_Model();

        serviceReport.setId(serviceReportDocument.getString("_id"));
        serviceReport.setIsActive(serviceReportDocument.getBoolean("isActive"));

        serviceReport.setOwners(serviceReportDocument.getList("owners", String.class));
        serviceReport.setContent(serviceReportDocument.get("content", Document.class));

        return serviceReport;
    }

    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            // one volatile state read per call: the (dataBase,
            // collection) pair can never tear across a [$ rb-modules]
            // republish
            MongoDBConfig mongoConfig = MongoDBModule.config();

            if (mongoConfig.getInfrastructureDataBaseName() == null || mongoConfig.getServicesReportsCollectionName() == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving service report collection", e);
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