package bridge_db.repositories.implementations;
// java
import java.util.ArrayList;
import java.util.List;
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
import bridge_db.additional_modules.setters.MongoDB_Setter;
import bridge_db.models.service.Collection_Model;
import bridge_db.models.service.DataBase_Model;
import bridge_db.models.service.Permissions_Model;
import bridge_db.models.service.Service_Model;
import bridge_db.repositories.interfaces.Services_RepositoryInt;

@Repository
public class Services_RepositoryImpl implements Services_RepositoryInt {
    // VARIABLES
    private final MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Services_RepositoryImpl(MongoDB_Setter.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(MongoDB_Confgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDB_Confgurations.SERVICES_COLLECTION_NAME).getData();
    }

    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(String id) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.") ;

            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.success(LogStatus.INFO, "Service existance checked by id successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Service existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service existance", e);
        }
    }

    @Override
    public ProcessingResult<Service_Model> fetchById(String id) {
        try {
            if (id == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [requestedServiceId] is null.");
    
            Document serviceDocument = COLLECTION.find(eq("_id", id)).first();
            if(serviceDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + id + "] doesn`t exist.");
    
            Service_Model service = new Service_Model();
    
            service.setId(serviceDocument.getString("_id"));
            service.setIsActive(serviceDocument.getBoolean("isActive", false));
            service.setAuthHashKey(serviceDocument.getString("authHashKey"));        
    
            List<String> configs = serviceDocument.getList("ownedConfigs", String.class);
            if (configs != null) service.setOwnedConfigs(configs);

            List<String> serviceReports = serviceDocument.getList("ownedServiceReports", String.class);
            if (configs != null) service.setOwnedServiceReports(serviceReports);
        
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
            return ProcessingResult.success(LogStatus.INFO, "Service fetched by id successfully.", service);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service by id", e);
        }
    }

    // WRITE
    @Override
    public ProcessingResult<String> place(Service_Model serviceToPlace) {
        try {
            if (serviceToPlace == null) 
                return ProcessingResult.error(LogStatus.WARNING, "Variable [newService] is null.");
            
            Document newServiceDocument = new Document();

            if (serviceToPlace.getId() == null || serviceToPlace.getId().isEmpty()) 
                return ProcessingResult.error(LogStatus.WARNING, "Variable [newService] is null or empty");
            
            if (COLLECTION.find(eq("_id", serviceToPlace.getId())).first() != null)
                return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + serviceToPlace.getId() + "] alredy exist.");

            newServiceDocument.append("_id", serviceToPlace.getId());
    
            if (serviceToPlace.getAuthHashKey() == null || serviceToPlace.getAuthHashKey().isEmpty()) 
                return ProcessingResult.error(LogStatus.WARNING, "Variable [authHashKey] is null or empty.");
            
            newServiceDocument.append("isActive", serviceToPlace.getIsActive());
            newServiceDocument.append("authHashKey", serviceToPlace.getAuthHashKey());            

            List<String> configs = serviceToPlace.getOwnedConfigs();
            if (configs == null || configs.isEmpty()) newServiceDocument.append("ownedConfigs", new ArrayList());
            else newServiceDocument.append("ownedConfigs", configs);
            
            List<String> serviceReports = serviceToPlace.getOwnedServiceReports();
            if (serviceReports == null || serviceReports.isEmpty()) newServiceDocument.append("ownedServiceReports", new ArrayList());
            else newServiceDocument.append("ownedServiceReports", serviceReports);

            Document dataBasesDocument = new Document();
            List<DataBase_Model> dataBases = serviceToPlace.getDataBases();
    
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
            return ProcessingResult.success(LogStatus.INFO, "Service placed successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(Service_Model serviceToReplace) {
        try {
            if (serviceToReplace == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [serviceToUpdate] is null.");
            
            Document serviceDocument = new Document();
    
            if (serviceToReplace.getId() == null || serviceToReplace.getId().isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
            if (COLLECTION.find(eq("_id", serviceToReplace.getId())).first() == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service with id [" + serviceToReplace.getId() + "] doesn`t exist.");

            serviceDocument.append("_id", serviceToReplace.getId());

            if (serviceToReplace.getAuthHashKey() == null || serviceToReplace.getAuthHashKey().isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [authHashKey] is null or empty.");
    
            serviceDocument.append("isActive", serviceToReplace.getIsActive());
            serviceDocument.append("authHashKey", serviceToReplace.getAuthHashKey());            
    
            if (serviceToReplace.getOwnedConfigs() != null) {
                serviceDocument.append("ownedConfigs", serviceToReplace.getOwnedConfigs());
            }
            else serviceDocument.append("ownedConfigs", new ArrayList<>());
            
            if (serviceToReplace.getOwnedServiceReports() != null) {
                serviceDocument.append("ownedServiceReports", serviceToReplace.getOwnedServiceReports());
            }
            else serviceDocument.append("ownedServiceReports", new ArrayList<>());
            

            if (serviceToReplace.getDataBases() == null || serviceToReplace.getDataBases().isEmpty()) {
                serviceDocument.append("dataBaseList", new Document());
            }
            else {
                Document dataBasesDocument = new Document();
                List<DataBase_Model> dataBases = serviceToReplace.getDataBases();
    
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
    
            COLLECTION.replaceOne(eq("_id", serviceToReplace.getId()), serviceDocument);
            return ProcessingResult.success(LogStatus.INFO, "Service replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service by id", e);
        }
    }

    // DELETE
    @Override
    public ProcessingResult<String> removeById(String id) {
        try {
            if (id == null) 
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null.");
            
            COLLECTION.deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Service removed by id successfully."); 
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service by id", e);
        }
    }
}
