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
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;


@Repository
public class ServiceReports_RepositoryImpl implements ServiceReports_RepositoryInt {
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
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

            ServiceReport_Model serviceReport = new ServiceReport_Model();

            serviceReport.setId(serviceReportDocument.getString("_id"));
            serviceReport.setIsActive(serviceReportDocument.getBoolean("isActive"));

            serviceReport.setOwners(serviceReportDocument.getList("owners", String.class));
            serviceReport.setContent(serviceReportDocument.get("content", Document.class));

            return ProcessingResult.success(LogStatus.INFO, "Service report fethced by id successfully.", serviceReport);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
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

            if (collectionResult.getData().find(eq("_id", serviceReportToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + serviceReportToPlace.getId() + "] alredy exist.");

            Document serviceReportDocument = new Document("_id", serviceReportToPlace.getId());

            serviceReportDocument.append("_id", serviceReportToPlace.getId());
            serviceReportDocument.append("isActive", serviceReportToPlace.getIsActive());

            serviceReportDocument.append("owners", serviceReportToPlace.getOwners());
            serviceReportDocument.append("content", serviceReportToPlace.getContent());

            collectionResult.getData().insertOne(serviceReportDocument);
            SavedServiceReports.update(serviceReportToPlace.getId(), serviceReportToPlace);

            return ProcessingResult.success(LogStatus.INFO, "New service report placed successfully.");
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

            if (collectionResult.getData().find(eq("_id", serviceReportToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report with id [" + serviceReportToReplace.getId() + "] doesn`t exist.");

            Document serviceReportDocument = new Document("_id", serviceReportToReplace.getId());

            serviceReportDocument.append("_id", serviceReportToReplace.getId());
            serviceReportDocument.append("isActive", serviceReportToReplace.getIsActive());

            serviceReportDocument.append("owners", serviceReportToReplace.getOwners());
            serviceReportDocument.append("content", serviceReportToReplace.getContent());

            collectionResult.getData().replaceOne(eq("_id", serviceReportToReplace.getId()), serviceReportDocument);
            SavedServiceReports.update(serviceReportToReplace.getId(), serviceReportToReplace);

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
            if (collectionResult.getData().find(eq("_id", id)).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");

            collectionResult.getData().deleteOne(eq("_id", id));
            SavedServiceReports.delete(id);

            return ProcessingResult.success(LogStatus.INFO, "Service report removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }

    // OTHER
    private ProcessingResult<MongoCollection<Document>> collection(
    ) {
        try {
            if (MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME == null || MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME == null)
                return ProcessingResult.error(LogStatus.ERROR, "MongoDB configurations are not loaded.");

            return FACTORY.getCollection(MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME, MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving service report collection", e);
        }
    }
}