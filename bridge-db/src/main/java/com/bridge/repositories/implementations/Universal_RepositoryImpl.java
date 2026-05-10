package com.bridge.repositories.implementations;

import com.bridge.repositories.interfaces.Universal_RepositoryInt;
import com.mongodb.client.MongoCollection;
import com.bridge.dto.Universal_DTO;
import org.bson.Document;
import com.bridge.configs.modules.MongoConfig;
import static com.mongodb.client.model.Filters.eq;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

@Repository
public class Universal_RepositoryImpl implements Universal_RepositoryInt{
    
    // VARIABLES
    private final MongoConfig.MongoCollectionFactory FACTORY;
    
    // CONSTRUCTORS
    public Universal_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.FACTORY = factory;
    }
    
    // GET
    public Universal_DTO<Boolean> existData(String dataBaseName, String collectionName, String id) {
        Universal_DTO<MongoCollection<Document>> coollectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!coollectionResult.getSuccess()) return Universal_DTO.error(coollectionResult.getLog());

        Document data = coollectionResult.getData().find(eq("_id", id)).first();
        if (data == null) return Universal_DTO.error("[INFO] No data found.");

        return Universal_DTO.success("[INFO] Data found successfully.", true);
    }
    
    public Universal_DTO<Document> getData(String dataBaseName, String collectionName, String id) {
        Universal_DTO<MongoCollection<Document>> coollectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!coollectionResult.getSuccess()) return Universal_DTO.error(coollectionResult.getLog());
        
        if (id == null || id.isEmpty()) return Universal_DTO.error("[INFO] Variable [id] is not set.");

        Document data = coollectionResult.getData().find(eq("_id", id)).first();
        if (data == null) return Universal_DTO.error("[INFO] No data found.");
        
        return Universal_DTO.success("[INFO] Data found successfully.", data);
    }
    
    public Universal_DTO<List<Document>> getAllData(String dataBaseName, String collectionName) {
        Universal_DTO<MongoCollection<Document>> coollectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!coollectionResult.getSuccess()) return Universal_DTO.error(coollectionResult.getLog());
        
        List<Document> data = coollectionResult.getData().find().into(new ArrayList<>());
        if (data == null) return Universal_DTO.error("[INFO] No data found.");

        return Universal_DTO.success("[INFO] Data found successfully.", data);
    }

    // WRITE
    public Universal_DTO<String> saveData(String dataBaseName, String collectionName, Document data) {
        Universal_DTO<MongoCollection<Document>> coollectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!coollectionResult.getSuccess()) return Universal_DTO.error(coollectionResult.getLog());

        if (data == null || data.isEmpty()) return Universal_DTO.error("[INFO] Data object is empty.");
        
        String id = data.getString("_id");
        if (id == null || id.isEmpty()) return Universal_DTO.error("[INFO] Data object doesn`t contain the [_id] param.");

        coollectionResult.getData().insertOne(data);
        return Universal_DTO.success("[INFO] Data saved successfully.");
    }
    
    public Universal_DTO<String> updateData(String dataBaseName, String collectionName, Document data) {
        Universal_DTO<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!collectionResult.getSuccess()) return Universal_DTO.error(collectionResult.getLog());

        String id = data.getString("_id");
        if (id == null || id.isEmpty()) 
            return Universal_DTO.error("[INFO] Data object doesn`t contain the [_id] param.");

        Document dataToReplace = collectionResult.getData().find(eq("_id", id)).first();
        if (dataToReplace.isEmpty()) 
            return Universal_DTO.error("[INFO] Data to replace doesn`t exist by [_id]");
        

        collectionResult.getData().replaceOne(eq("_id", id), data);
        return Universal_DTO.success("[INFO] Data replaced successfully.");
    }

    // DELETE
    public Universal_DTO<String> deleteData(String dataBaseName, String collectionName, String id) {
        Universal_DTO<MongoCollection<Document>> collectionResult = FACTORY.getCollection(dataBaseName, collectionName);
        if (!collectionResult.getSuccess()) return Universal_DTO.error(collectionResult.getLog());

        if (id == null || id.isEmpty()) return Universal_DTO.error("[INFO] Varaible [id] is not set.");

        Document data = collectionResult.getData().find(eq("_id", id)).first();
        if (data == null || data.isEmpty()) return Universal_DTO.error("[INFO] OBject by id [" + id + "] doesn`t exist.");

        collectionResult.getData().deleteOne(eq("_id", id));
        return Universal_DTO.success("[INFO] Data deleted successfully.");
    }
}
