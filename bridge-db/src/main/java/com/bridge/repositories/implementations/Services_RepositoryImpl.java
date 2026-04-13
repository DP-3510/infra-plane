package com.bridge.repositories.implementations;

import com.bridge.configs.modules.MongoConfig;
import com.bridge.configs.AppConfig;
import com.bridge.models.service.Collection_Model;
import com.bridge.models.service.DataBase_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;
import com.bridge.repositories.interfaces.Services_RepositoryInt;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.springframework.stereotype.Repository;

import static com.mongodb.client.model.Filters.eq;

import java.util.*;

@Repository
public class Services_RepositoryImpl implements Services_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Services_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(AppConfig.INFRASTRUCTURE_DATA_BASE, AppConfig.SERVICES_COLLECTION_NAME);
    }

    // READ
    @Override
    public boolean exist(String id) {
        return findById(id).isPresent();
    }

    @Override
    public Optional<Service_Model> findById(String requestedServiceId) {
        Document serviceDocument = COLLECTION.find(eq("_id", requestedServiceId)).first();
        if(serviceDocument == null) return Optional.empty();

        Service_Model service = new Service_Model();

        service.setId(serviceDocument.getString("_id"));
        service.setAUTH_HASH_KEY(serviceDocument.getString("AUTH_HASH_KEY"));
        service.setIsActive(serviceDocument.getBoolean("IS-ACTIVE", false));

        List<String> configs = serviceDocument.getList("CONFIG-LIST", String.class);
        if (configs != null) service.setConfigsId(configs);

        List<DataBase_Model> dataBases = new ArrayList<>();
        Document dataBaseDocument = serviceDocument.get("DATA-BASE-LIST", Document.class);

        if (dataBaseDocument != null) {
            List<String> dataBaseKeys = new ArrayList<>(dataBaseDocument.keySet());
            for (int i = 0; i < dataBaseKeys.size(); i++) {
                DataBase_Model dataBase = new DataBase_Model();
                String dataBaseName = dataBaseKeys.get(i);
                dataBase.setDataBaseName(dataBaseName);

                Document dataBaseInner = dataBaseDocument.get(dataBaseName, Document.class);
                Document collectionDocument = dataBaseInner.get("COLLECTION-LIST", Document.class);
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
        return Optional.of(service);
    }

    // WRITE
    @Override
    public void save(Service_Model newService) {
        Document newServiceDocument = new Document();

        if (newService.getId() == null || newService.getId().isEmpty()) return;
        newServiceDocument.append("_id", newService.getId());

        if (newService.getAUTH_HASH_KEY() == null || newService.getAUTH_HASH_KEY().isEmpty()) return;
        newServiceDocument.append("AUTH_HASH_KEY", newService.getAUTH_HASH_KEY());

        newServiceDocument.append("IS-ACTIVE", newService.getIsActive());

        List<String> configs = newService.getConfigsId();
        if (configs == null || configs.isEmpty()) newServiceDocument.append("CONFIG-LIST", new ArrayList());
        else newServiceDocument.append("CONFIG-LIST", configs);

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
                Document dataBaseInner = new Document("COLLECTION-LIST", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
        }
        else newServiceDocument.append("DATA-BASE-LIST", new ArrayList<>());
        newServiceDocument.append("DATA-BASE-LIST", dataBasesDocument);
        COLLECTION.insertOne(newServiceDocument);
    }

    @Override
    public void update(Service_Model serviceToUpdate) {
        Document serviceDocument = new Document();

        if (serviceToUpdate.getId() == null || serviceToUpdate.getId().isEmpty()) return;
        serviceDocument.append("_id", serviceToUpdate.getId());

        if (serviceToUpdate.getAUTH_HASH_KEY() == null || serviceToUpdate.getAUTH_HASH_KEY().isEmpty()) return;
        serviceDocument.append("AUTH_HASH_KEY", serviceToUpdate.getAUTH_HASH_KEY());

        serviceDocument.append("IS-ACTIVE", serviceToUpdate.getIsActive());

        if (serviceToUpdate.getConfigsId() != null) {
            serviceDocument.append("CONFIG-LIST", serviceToUpdate.getConfigsId());
        }
        else serviceDocument.append("CONFIG-LIST", new ArrayList<>());

        if (serviceToUpdate.getConfigsId() == null || serviceToUpdate.getConfigsId().isEmpty()) {
            serviceDocument.append("DATA-BASE-LIST", new Document());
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
                Document dataBaseInner = new Document("COLLECTION-LIST", collectionsDocument);
                dataBasesDocument.append(dataBase.getDataBaseName(), dataBaseInner);
            }
            serviceDocument.append("DATA-BASE-LIST", dataBasesDocument);
        }

        COLLECTION.replaceOne(Filters.eq("_id", serviceToUpdate.getId()), serviceDocument);
    }

    // DELETE
    @Override
    public  void deleteById(String serviceToDeleteById) {
        COLLECTION.deleteOne(eq("_id", serviceToDeleteById));
    }
}
