package bridge_db.repositories.implementations;
// java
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
import bridge_db.repositories.interfaces.ServiceReports_RepositoryInt;
import bridge_db.additional_modules.setters.MongoDB_Setter;
import bridge_db.models.service_report.ServiceReport_Model;


@Repository
public class ServiceReports_RepositoryImpl implements ServiceReports_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;
    // CONSTRUCTORS
    public ServiceReports_RepositoryImpl(MongoDB_Setter.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(MongoDB_Confgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDB_Confgurations.SERVICES_REPORTS_COLLECTION_NAME).getData();
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(String id) {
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
    public ProcessingResult<ServiceReport_Model> fetchById(String id) {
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

            return ProcessingResult.success(LogStatus.INFO, "Config fethced successfully.", serviceReport);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }
    }
    // WRITE
    public ProcessingResult<String> place(ServiceReport_Model serviceReportToPlace) {
        try {
            if (serviceReportToPlace == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReport] is null.");
            
            if (COLLECTION.find(eq("_id", serviceReportToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + serviceReportToPlace.getId() + "] alredy exist.");
            
            Document serviceReportDocument = new Document("_id", serviceReportToPlace.getId());
            
            serviceReportDocument.append("_id", serviceReportToPlace.getId());
            serviceReportDocument.append("isActive", serviceReportToPlace.getIsActive());
            
            serviceReportDocument.append("owners", serviceReportToPlace.getOwners());
            serviceReportDocument.append("content", serviceReportToPlace.getContent());

            COLLECTION.insertOne(serviceReportDocument);
            return ProcessingResult.success(LogStatus.INFO, "New service report placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report by id", e);
        }
    }
    public ProcessingResult<String> replaceById(ServiceReport_Model serviceReportToReplace) {
        try {
            if (serviceReportToReplace == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceReportToReplace] is null.");

            if (COLLECTION.find(eq("_id", serviceReportToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report with id [" + serviceReportToReplace.getId() + "] doesn`t exist.");

            Document serviceReportDocument = new Document("_id", serviceReportToReplace.getId());
            
            serviceReportDocument.append("_id", serviceReportToReplace.getId());
            serviceReportDocument.append("isActive", serviceReportToReplace.getIsActive());
            
            serviceReportDocument.append("owners", serviceReportToReplace.getOwners());
            serviceReportDocument.append("content", serviceReportToReplace.getContent());

            COLLECTION.replaceOne(eq("_id", serviceReportToReplace.getId()), serviceReportDocument);
            return ProcessingResult.success(LogStatus.INFO, "Service report was replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing by id service report", e);
        }
    }
    // DELETE
    public ProcessingResult<String> removeById(String id) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");
            else
                COLLECTION.deleteOne(eq("_id", id));

            return ProcessingResult.success(LogStatus.INFO, "Service report deleted successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }
}