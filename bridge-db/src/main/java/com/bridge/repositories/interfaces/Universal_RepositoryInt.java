package com.bridge.repositories.interfaces;

import org.bson.Document;
import java.util.List;
import com.bridge.dto.Universal_DTO;

public interface Universal_RepositoryInt {
    // GET
    public Universal_DTO<Boolean> existData(String dataBase, String collection, String id);
    public Universal_DTO<Document> getData(String dataBase, String collection, String id);
    public Universal_DTO<List<Document>> getAllData(String dataBase, String collection);

    // WRITE
    public Universal_DTO saveData(String dataBase, String collection, Document body);
    public Universal_DTO updateData(String dataBase, String collection, Document body);

    // DELETE
    public Universal_DTO deleteData(String dataBase, String collection, String id);
}
