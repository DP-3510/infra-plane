package com.bridge.repositories.implementations;

import com.bridge.configs.modules.MongoConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.configs.AppConfig;
import com.bridge.models.service.Collection_Model;
import com.bridge.models.service.DataBase_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;
import com.bridge.repositories.interfaces.Services_RepositoryInt;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.stereotype.Repository;

import static com.mongodb.client.model.Filters.eq;
import java.util.ArrayList;
import java.util.List;

@Repository
public class Services_RepositoryImpl implements Services_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Services_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(AppConfig.INFRASTRUCTURE_DATA_BASE, AppConfig.SERVICES_COLLECTION_NAME).getData();
    
    }

    // READ
    @Override
    public Universal_DTO<Boolean> exist(String id) {
        Universal_DTO<Service_Model> serviceResult = findById(id);
        return Universal_DTO.success(LogStatus.INFO, "Service existance has been checked successfully.", serviceResult.getSuccess());
    }

    @Override
    public Universal_DTO<Service_Model> findById(String id) {
        if (id == null)
            return Universal_DTO.error(LogStatus.WARNING, "Variable [requestedServiceId] is null.");

        Document serviceDocument = COLLECTION.find(eq("_id", id)).first();
        if(serviceDocument == null)
            return Universal_DTO.error(LogStatus.WARNING, "Service with id [" + id + "] doesn`t exist.");

        Service_Model service = new Service_Model();

        service.setId(serviceDocument.getString("_id"));
        service.setAuthHashKey(serviceDocument.getString("authHashKey"));
        service.setIsActive(serviceDocument.getBoolean("isActive", false));

        List<String> configs = serviceDocument.getList("ownedConfigs", String.class);
        if (configs != null) service.setOwnedConfigs(configs);

        List<DataBase_Model> dataBases = new ArrayList<>();
        Document dataBaseDocument = serviceDocument.get("dataBaseList", Document.class);

        if (dataBaseDocument != null) {
            List<String> dataBaseKeys = new ArrayList<>(dataBaseDocument.keySet());
            for (int i = 0; i < dataBaseKeys.size(); i++) {
                DataBase_Model dataBase = new DataBase_Model();
                String dataBaseName = dataBaseKeys.get(i);
                dataBase.setDataBaseName(dataBaseName);

                Document dataBaseInner = dataBaseDocument.get(dataBaseName, Document.class);
                Document collectionDocument = dataBaseInner.get("collectionList", Document.class);
                List<Collection_Model> collections = new ArrayList<>();

                if (collectionDocument != null) {
                    List<String> collectionKeys = new ArrayList<>(collectionDocument.keySet());
                    for (int j = 0; j < collectionKeys.size(); j++) {
                        String collectionName = collectionKeys.get(j);
                        Collection_Model collection = new Collection_Model();
                        collection.setCollectionName(collectionName);

                        List<String> permissionStrings = collectionDocument.getList(collectionName, String.class);
                        List<Permissions_Model> permissions = new ArrayList<>();
                        if (permissionStrings != null) {
                            for (int k = 0; k < permissionStrings.size(); k++) {
                                permissions.add(Permissions_Model.valueOf(permissionStrings.get(k)));
                            }
                        }
                        collection.setPermissions(permissions);
                        collections.add(collection);
                    }
                }
                dataBase.setCollections(collections);
                dataBases.add(dataBase);
            }

        }
        service.setDataBases(dataBases);
        return Universal_DTO.success(LogStatus.INFO, "Service has beed found successfully.", service);
    }

    // WRITE
    @Override
    public Universal_DTO<String> save(Service_Model newService) {
        if (newService == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [newService] is null.");
        
        Document newServiceDocument = new Document();

        if (newService.getId() == null || newService.getId().isEmpty()) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [newService] is null or empty");

        newServiceDocument.append("_id", newService.getId());

        if (newService.getAuthHashKey() == null || newService.getAuthHashKey().isEmpty()) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [authHashKey] is null or empty.");
        
        newServiceDocument.append("authHashKey", newService.getAuthHashKey());
        newServiceDocument.append("isActive", newService.getIsActive());

        List<String> configs = newService.getOwnedConfigs();
        if (configs == null || configs.isEmpty()) newServiceDocument.append("ownedConfigs", new ArrayList());
        else newServiceDocument.append("ownedConfigs", configs);

        Document dataBasesDocument = new Document();
        List<DataBase_Model> dataBases = newService.getDataBases();

        if (dataBases != null && !dataBases.isEmpty()) {
            for (int i = 0; i < dataBases.size(); i++) {
                DataBase_Model dataBase = dataBases.get(i);

                if (dataBase.getDataBaseName() == null || dataBase.getDataBaseName().isEmpty()) continue;
                Document collectionsDocument = new Document();

                if (dataBase.getCollections() == null || dataBase.getCollections().isEmpty()) continue;
                List<Collection_Model> collections = dataBase.getCollections();

                for (int j = 0; j < collections.size(); j++) {
                    Collection_Model collection = collections.get(j);

                    if (collection.getCollectionName() == null || collection.getCollectionName().isEmpty()) continue;
                    List<String> permissionsString = new ArrayList<>();

                    if (collection.getPermissions() != null && !collection.getPermissions().isEmpty()) {
                        for (int k = 0; k < collection.getPermissions().size(); k++) {
                            permissionsString.add(collection.getPermissions().get(k).toString());
                        }
                    }
                    collectionsDocument.append(collection.getCollectionName(), permissionsString);
                }
                Document dataBaseInner = new Document("collectionList", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
        }
        else newServiceDocument.append("dataBaseList", new ArrayList<>());
        newServiceDocument.append("dataBaseList", dataBasesDocument);
        
        COLLECTION.insertOne(newServiceDocument);
        return Universal_DTO.success(LogStatus.INFO, "Service has been saved successfully.");
    }

    @Override
    public Universal_DTO<String> update(Service_Model serviceToUpdate) {
        if (serviceToUpdate == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [serviceToUpdate] is null.");
        
        Document serviceDocument = new Document();

        if (serviceToUpdate.getId() == null || serviceToUpdate.getId().isEmpty())
            return Universal_DTO.error(LogStatus.WARNING, "Variable [id] is null or empty.");
        serviceDocument.append("_id", serviceToUpdate.getId());

        if (serviceToUpdate.getAuthHashKey() == null || serviceToUpdate.getAuthHashKey().isEmpty())
            return Universal_DTO.error(LogStatus.WARNING, "Variable [authHashKey] is null or empty.");

        serviceDocument.append("authHashKey", serviceToUpdate.getAuthHashKey());
        serviceDocument.append("isActive", serviceToUpdate.getIsActive());

        if (serviceToUpdate.getOwnedConfigs() != null) {
            serviceDocument.append("ownedConfigs", serviceToUpdate.getOwnedConfigs());
        }
        else serviceDocument.append("ownedConfigs", new ArrayList<>());

        if (serviceToUpdate.getOwnedConfigs() == null || serviceToUpdate.getOwnedConfigs().isEmpty()) {
            serviceDocument.append("dataBaseList", new Document());
        }
        else {
            Document dataBasesDocument = new Document();
            List<DataBase_Model> dataBases = serviceToUpdate.getDataBases();

            for (int i = 0; i < dataBases.size(); i++) {
                DataBase_Model dataBase = dataBases.get(i);

                if (dataBase.getDataBaseName() == null || dataBase.getDataBaseName().isEmpty()) continue;
                Document collectionsDocument = new Document();

                if (dataBase.getCollections() == null || dataBase.getCollections().isEmpty()) continue;
                List<Collection_Model> collections = dataBase.getCollections();

                for (int j = 0; j < collections.size(); j++) {
                    Collection_Model collection = collections.get(j);

                    if (collection.getCollectionName() == null || collection.getCollectionName().isEmpty()) continue;
                    List<String> permissionsString = new ArrayList<>();

                    if (collection.getPermissions() != null && !collection.getPermissions().isEmpty()) {
                        for (int k = 0; k < collection.getPermissions().size(); k++) {
                            permissionsString.add(collection.getPermissions().get(k).toString());
                        }
                        collectionsDocument.append(collection.getCollectionName(), permissionsString);
                    }
                    else collectionsDocument.append(collection.getCollectionName(), new ArrayList<>());
                }
                Document dataBaseInner = new Document("collectionList", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
            serviceDocument.append("dataBaseList", dataBasesDocument);
        }

        COLLECTION.replaceOne(eq("_id", serviceToUpdate.getId()), serviceDocument);
        return Universal_DTO.success(LogStatus.INFO, "Service has been updated by id successfully.");
    }

    // DELETE
    @Override
    public Universal_DTO<String> deleteById(String id) {
        if (id == null) 
            return Universal_DTO.error(LogStatus.WARNING, "Variable [id] is null.");
        
        COLLECTION.deleteOne(eq("_id", id));
        return Universal_DTO.success(LogStatus.INFO, "Service has been deleted by id successfully."); 
    }
}
