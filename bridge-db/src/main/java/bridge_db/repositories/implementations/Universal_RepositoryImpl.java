package bridge_db.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
// spring
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import static com.mongodb.client.model.Filters.eq;
import org.springframework.stereotype.Repository;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import bridge_db.additional_modules.setters.MongoDB_Setter;
import bridge_db.repositories.interfaces.Universal_RepositoryInt;

@Repository
public class Universal_RepositoryImpl implements Universal_RepositoryInt{
    
    // VARIABLES
    private final MongoDB_Setter.MongoCollectionFactory FACTORY;
    
    // CONSTRUCTORS
    public Universal_RepositoryImpl(MongoDB_Setter.MongoCollectionFactory factory) {
        this.FACTORY = factory; 
    }
    
    // GET
    @Override
    public ProcessingResult<Boolean> checkExistanceById(String dataBaseName, String collectionName, String id) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document dataDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (dataDocument == null) return ProcessingResult.error(LogStatus.INFO,"Data existance checked by id successfully.", false);

            return ProcessingResult.success(LogStatus.INFO, "Data existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while checking data existance by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    
    @Override
    public ProcessingResult<Document> fetchById(String dataBaseName, String collectionName, String id) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());
            
            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

            Document dataDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (dataDocument == null) return ProcessingResult.error(LogStatus.INFO, "No data found.");
            
            return ProcessingResult.success(LogStatus.INFO, "Data fetched successfully.", dataDocument);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching data by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    
    @Override
    public ProcessingResult<List<Document>> fetchAll(String dataBaseName, String collectionName) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());
            
            List<Document> dataDocuments = collectionResult.getData().find().into(new ArrayList<>());
            if (dataDocuments == null) return ProcessingResult.error(LogStatus.INFO, "No data found.");

            return ProcessingResult.success(LogStatus.INFO, "All data fetched successfully.", dataDocuments);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching all data from collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult place(String dataBaseName, String collectionName, Document bodyDocument) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
    
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place is empty.");
            
            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place doesn`t contain [_id] param.");
            
            if (collectionResult.getData().find(eq("id", id)).first() !=  null)
                return ProcessingResult.error(LogStatus.WARNING, "Data to place by id [" + id + "] already exist.");

            collectionResult.getData().insertOne(bodyDocument);
            return ProcessingResult.success(LogStatus.INFO,"Data placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while placing data in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    
    @Override
    public ProcessingResult replaceById(String dataBaseName, String collectionName, Document bodyDocument) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
            
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to replace is empty.");

            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR, "BodyDocument to replace doesn`t contain [_id] param.");
            
            if (collectionResult.getData().find(eq("id", id)).first() == null) 
                return ProcessingResult.error(LogStatus.WARNING, "Data to replace by id [" + id + "] doesn`t exist.");
            
            collectionResult.getData().replaceOne(eq("_id", id), bodyDocument);
            return ProcessingResult.success(LogStatus.INFO, "Data replaced successfully.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while replacing data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult removeById(String dataBaseName, String collectionName, String id) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");

            Document dataDocument = collectionResult.getData().find(eq("_id", id)).first();
            if (dataDocument == null || dataDocument.isEmpty()) return ProcessingResult.error(LogStatus.WARNING, "Data to delete by id [" + id + "] doesn`t exist.");

            collectionResult.getData().deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Data removed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception whule removing data by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
}
