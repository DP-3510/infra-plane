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
    public Universal_DTO<String> pasteData(String dataBase, String collection, Universal_DTO data);
    public Universal_DTO<String> updateData(String dataBase, String collection, Universal_DTO data);

    // DELETE
    public Universal_DTO<String> deleteData(String dataBase, String collection, String id);
}
