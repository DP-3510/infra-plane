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
import infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import infra_plane.tools.saved_entities.SavedServiceReports;
import infra_plane.additional_modules.setters.MongoDBSetter;
import infra_plane.models.service_report.ServiceReport_Model;


@Repository
public class ServiceReports_RepositoryImpl implements ServiceReports_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;
    // CONSTRUCTORS
    public ServiceReports_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        ModuleManager.addAdditionalModules("service-reports-repository",
        factory.getCollection(MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME).getData());
        
        this.COLLECTION = (MongoCollection<Document>) ModuleManager.getAdditionalModules("service-reports-repository");
        if (COLLECTION == null) System.out.println("Services reports repository is null.");
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");
            
            if (COLLECTION.find(eq("_id", id)).first() == null)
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
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
            
            Document serviceReportDocument = COLLECTION.find(eq("_id", id)).first();
            if (serviceReportDocument == null) 
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");
    
            ServiceReport_Model serviceReport = new ServiceReport_Model();
    
            serviceReport.setId(serviceReportDocument.getString("_id"));
            serviceReport.setIsActive(serviceReportDocument.getBoolean("isActive"));
            
            serviceReport.setOwners(serviceReportDocument.getList("owners", String.class));
            serviceReport.setContent(serviceReportDocument.get("content", Map.class));            

            return ProcessingResult.success(LogStatus.INFO, "Service report fethced by id successfully.", serviceReport);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }
    }

    @Override
    public ProcessingResult<List<ServiceReport_Model>> fetchAll() {
        try {
            List<Document> serviceReportDocuments = COLLECTION.find().into(new ArrayList<>());
            if (serviceReportDocuments == null) 
                return ProcessingResult.error(LogStatus.WARNING, "No service reports found.");
            
            List<ServiceReport_Model> serviceReports = new ArrayList<>();

            for (int i = 0; i < serviceReportDocuments.size(); i++) {
                Document serviceReportDocument = serviceReportDocuments.get(i);

                ServiceReport_Model serviceReport = new ServiceReport_Model();
    
                serviceReport.setId(serviceReportDocument.getString("_id"));
                serviceReport.setIsActive(serviceReportDocument.getBoolean("isActive"));
                
                serviceReport.setOwners(serviceReportDocument.getList("owners", String.class));
                serviceReport.setContent(serviceReportDocument.get("content", Map.class));

                serviceReports.add(serviceReport);
            }

            return ProcessingResult.success(LogStatus.INFO, "All service reports fethced successfully.", serviceReports);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all service reports", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(
        ServiceReport_Model serviceReportToPlace
    ) {
        try {
            if (serviceReportToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceReportToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }
            
            if (COLLECTION.find(eq("_id", serviceReportToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + serviceReportToPlace.getId() + "] alredy exist.");
            
            Document serviceReportDocument = new Document("_id", serviceReportToPlace.getId());
            
            serviceReportDocument.append("_id", serviceReportToPlace.getId());
            serviceReportDocument.append("isActive", serviceReportToPlace.getIsActive());
            
            serviceReportDocument.append("owners", serviceReportToPlace.getOwners());
            serviceReportDocument.append("content", serviceReportToPlace.getContent());

            COLLECTION.insertOne(serviceReportDocument);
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
            if (serviceReportToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = serviceReportToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            if (COLLECTION.find(eq("_id", serviceReportToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report with id [" + serviceReportToReplace.getId() + "] doesn`t exist.");

            Document serviceReportDocument = new Document("_id", serviceReportToReplace.getId());
            
            serviceReportDocument.append("_id", serviceReportToReplace.getId());
            serviceReportDocument.append("isActive", serviceReportToReplace.getIsActive());
            
            serviceReportDocument.append("owners", serviceReportToReplace.getOwners());
            serviceReportDocument.append("content", serviceReportToReplace.getContent());

            COLLECTION.replaceOne(eq("_id", serviceReportToReplace.getId()), serviceReportDocument);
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
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");
            else
                COLLECTION.deleteOne(eq("_id", id));

            return ProcessingResult.success(LogStatus.INFO, "Service report removed by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }
}