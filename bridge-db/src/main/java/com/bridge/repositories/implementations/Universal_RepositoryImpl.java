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
    public Universal_DTO<Boolean> existData(String dataBase, String collection, String id) {
        MongoCollection<Document> COLLECTION = FACTORY.getCollection(dataBase, collection);
        Document data = COLLECTION.find(eq("_id", id)).first();

        if (data == null) return Universal_DTO.error("[EXCEPTION] No data found.");

        return Universal_DTO.success("[LOG] Data found successfully.", true);
    }
    
    public Universal_DTO<Document> getData(String dataBase, String collection, String id) {
        MongoCollection<Document> COLLECTION = FACTORY.getCollection(dataBase, collection);
        Document data = COLLECTION.find(eq("_id", id)).first();

        if (data == null) return Universal_DTO.error("[EXCEPTION] No data found.");
        
        return Universal_DTO.success("[LOG] Data found successfully.", data);
    }
    
    public Universal_DTO<List<Document>> getAllData(String dataBase, String collection) {
        MongoCollection<Document> COLLECTION = FACTORY.getCollection(dataBase, collection);
        List<Document> data = COLLECTION.find().into(new ArrayList<>());

        if (data == null) return Universal_DTO.error("[EXCEPTION] No data found.", new ArrayList<Document>());

        return Universal_DTO.success("[LOG] All data found successfully.", data);
    }

    // WRITE
    public Universal_DTO<String> pasteData(String dataBase, String collection, Universal_DTO data) {
        return null;
    }
    
    public Universal_DTO<String> updateData(String dataBase, String collection, Universal_DTO data) {
        return null;
    }

    // DELETE
    public Universal_DTO<String> deleteData(String dataBase, String collection, String id) {
        return null;
    }
}
