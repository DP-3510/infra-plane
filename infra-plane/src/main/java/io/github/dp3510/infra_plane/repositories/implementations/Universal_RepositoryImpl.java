package io.github.dp3510.infra_plane.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.ReplaceOneModel;
import com.mongodb.client.model.WriteModel;
import com.mongodb.client.result.DeleteResult;

import org.bson.Document;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.in;

import org.springframework.stereotype.Repository;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.InfraPlanePerformanceConfigurations;
import io.github.dp3510.infra_plane.additional_modules.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.repositories.interfaces.Universal_RepositoryInt;
import io.github.dp3510.infra_plane.tools.BatchingSupport;

@Repository
public class Universal_RepositoryImpl implements Universal_RepositoryInt{
    
    // VARIABLES
    private final MongoDBSetter.MongoCollectionFactory FACTORY;
    private volatile InfraPlanePerformanceConfigurations performanceConfig;
    
    // CONSTRUCTORS
    public Universal_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        this.FACTORY = factory;
    }
    
    // GET
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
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
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess())
                return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");
            
            HashMap<String, Boolean> data = new HashMap<>();

            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                data.put(id, false);
            }

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());

                for (int j = 0; j < chunkDocuments.size(); j++) {
                    Document document = chunkDocuments.get(j);

                    String id = document.getString("_id");
                    data.put(id, true);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "All required data existance by id checked successfully.", data);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while checking many data existance by id [" + ids.toString() + "], in collecton [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }
    

    @Override
    public ProcessingResult<Document> fetchById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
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
    public ProcessingResult<List<Document>> fetchManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            List<Document> documents = new ArrayList<>();

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                List<Document> chunkDocuments = collectionResult.getData().find(in("_id", chunkIds)).into(new ArrayList<>());
                documents.addAll(chunkDocuments);
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully fetched many data by id", documents);
        }      
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<List<Document>> fetchAll(String dataBaseName, String collectionName) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());
            
            List<Document> dataDocuments = collectionResult.getData().find().into(new ArrayList<>());
            if (dataDocuments.isEmpty()) return ProcessingResult.error(LogStatus.INFO, "No data found.");

            return ProcessingResult.success(LogStatus.INFO, "All data fetched successfully.", dataDocuments);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while fetching all data from collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(String dataBaseName, String collectionName, Document bodyDocument) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
    
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place is empty.");
            
            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to place doesn`t contain [_id] param.");
            
            if (collectionResult.getData().find(eq("_id", id)).first() !=  null)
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
    public ProcessingResult<String> placeMany(
        String dataBaseName,
        String collectionName,
        List<Document> bodies
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (bodies == null || bodies.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable bodies is null or empty");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(bodies.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    operations.add(new InsertOneModel<Document>(chunkBodies.get(j)));
                }

                collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(false));
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully placed many data.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while placing many data in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        String dataBaseName, 
        String collectionName, 
        Document bodyDocument
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) 
                return ProcessingResult.error(collectionResult.getLog());
            
            if (bodyDocument == null || bodyDocument.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR,"BodyDocument to replace is empty.");

            String id = bodyDocument.getString("_id");
            if (id == null || id.isEmpty()) 
                return ProcessingResult.error(LogStatus.ERROR, "BodyDocument to replace doesn`t contain [_id] param.");
            
            collectionResult.getData().replaceOne(eq("_id", id), bodyDocument);
            return ProcessingResult.success(LogStatus.INFO, "Data replaced by id successfully.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while replacing data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override 
    public ProcessingResult<String> replaceManyById(
        String dataBaseName,
        String collectionName,
        List<Document> bodies
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (bodies == null || bodies.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable bodies is null or empty.");

            for (int i = 0; i < bodies.size(); i++) {
                String id = bodies.get(i).getString("_id");
                if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Element [" + i + "], doesn`t have [_id] in it`s body.");
            }

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(bodies.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<Document> chunkBodies = bodies.subList(range[0], range[1]);

                List<WriteModel<Document>> operations = new ArrayList<>();

                for (int j = 0; j < chunkBodies.size(); j++) {
                    String id = chunkBodies.get(j).getString("_id");

                    operations.add(new ReplaceOneModel<Document>(eq("_id", id), chunkBodies.get(j)));
                }

                collectionResult.getData().bulkWrite(operations, new BulkWriteOptions().ordered(false));
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully replaced many data by id.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while replacing many data by id, in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult<String> removeById(
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (id == null || id.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");

            collectionResult.getData().deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Data removed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while removing data by id [" + id + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    @Override
    public ProcessingResult<String> removeManyById(
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) { 
        try {
            ProcessingResult<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
            if (!collectionResult.getSuccess()) return ProcessingResult.error(collectionResult.getLog());

            if (ids == null || ids.isEmpty()) return ProcessingResult.error(LogStatus.ERROR, "Variable ids is null or empty.");

            int batchSize = performanceConfig().getUniversalBatchSize();
            ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
            if (!rangesResult.getSuccess())
                return ProcessingResult.error(rangesResult.getLog());

            long deletedCount = 0;

            for (int i = 0; i < rangesResult.getData().size(); i++) {
                int[] range = rangesResult.getData().get(i);
                List<String> chunkIds = ids.subList(range[0], range[1]);

                DeleteResult result = collectionResult.getData().deleteMany(in("_id", chunkIds));
                deletedCount += result.getDeletedCount();
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully removed many data by id, [" + deletedCount + "].");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, 
                "Exception while removing many data by id [" + ids.toString() + "], in collection [" + collectionName + "], in database [" + dataBaseName + "]", e);
        }
    }

    // OTHER
    // resolves the infra-plane-performance-config module once and caches it;
    // resolve() is never called per request because ModuleManager.getAdditionalModules
    // logs on every call
    private InfraPlanePerformanceConfigurations performanceConfig(
    ) {
        try {
            if (this.performanceConfig == null)
                this.performanceConfig = InfraPlanePerformanceConfigurations.resolve();

            return this.performanceConfig;
        }
        catch (Exception e) {
            return new InfraPlanePerformanceConfigurations();
        }
    }
}
