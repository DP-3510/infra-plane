package infra_plane.repositories.implementations;
// java
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
// mvn
import org.bson.Document;
import org.springframework.stereotype.Repository;
import com.mongodb.client.MongoCollection;
import static com.mongodb.client.model.Filters.eq;

import core.main.ModuleManager;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;
import infra_plane.additional_modules.setters.MongoDBSetter;
import infra_plane.models.token.AllowedEndPoints_Model;
import infra_plane.models.token.Token_Model;
import infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import infra_plane.tools.saved_entities.SavedTokens;


@Repository
public class Tokens_RepositoryImpl implements Tokens_RepositoryInt {
    // VARIABLES
    private static MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Tokens_RepositoryImpl(
        MongoDBSetter.MongoCollectionFactory factory
    ) {
        ModuleManager.addAdditionalModules("tokens-repository", 
        factory.getCollection(MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDBConfgurations.TOKENS_COLLECTION_NAME).getData());
        
        this.COLLECTION = (MongoCollection<Document>) ModuleManager.getAdditionalModules("tokens-repository");
        if (COLLECTION == null) System.out.println("Tokens repository is null.");
    }
    
    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Varaible [id] is null or empty.");

            if (COLLECTION.find(eq("_id", id)).first() == null)
                return ProcessingResult.success(LogStatus.INFO, "Token existance checked by id successfully.", false);
            else
                return ProcessingResult.success(LogStatus.INFO, "Token existance checked by id successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking tokens existance by id", e);
        }
    }

    @Override
    public ProcessingResult<Token_Model> fetchById(
        String id
    ) {
        try {
            if (id == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null.");
            
            Document tokenDocument = COLLECTION.find(eq("_id", id)).first();
            if(tokenDocument == null)
                return ProcessingResult.error(LogStatus.WARNING, "Token with id [" + id + "] doesn`t exist.");
    
            Token_Model token = new Token_Model();
    
            token.setId(tokenDocument.getString("_id"));
            token.setIsActive(tokenDocument.getBoolean("isActive"));
            token.setOwners(tokenDocument.getList("owners", String.class));

            Map<String, AllowedEndPoints_Model> allowedEndPointsMap = new HashMap<>();
            Document allowedServicesDocument = tokenDocument.get("allowedServices", Document.class);
            
            if (allowedServicesDocument != null) {
                List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());
                for (int i = 0; i < allowedServiceKeys.size(); i++) {
                    AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                    Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(i), Document.class);
                    
                    allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("allowedEndPoints", String.class));
                    allowedEndPointsMap.put(allowedServiceKeys.get(i), allowedEndPoints);
                }   
            }
    
            token.setAllowedServices(allowedEndPointsMap);
            
            return ProcessingResult.success(LogStatus.INFO, "Token fetched by id successfully.", token);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching token by id", e);
        }
    }

    @Override
    public ProcessingResult<List<Token_Model>> fetchAll() {
        try {
            List<Document> tokenDocuments = COLLECTION.find().into(new ArrayList<>());
            if (tokenDocuments == null || tokenDocuments.isEmpty())
                return ProcessingResult.error(LogStatus.WARNING, "There is no tokens yet.");

            List<Token_Model> tokens = new ArrayList<>();

            for (int i = 0; i < tokenDocuments.size(); i++) {
                Document tokenDocument = tokenDocuments.get(i);
                Token_Model token = new Token_Model();

                token.setId(tokenDocument.getString("_id"));
                token.setIsActive(tokenDocument.getBoolean("isActive"));
                token.setOwners(tokenDocument.getList("owners", String.class));
            
                Map<String, AllowedEndPoints_Model> allowedServicesMap = new HashMap();
                Document allowedServicesDocument = tokenDocument.get("allowedServices", Document.class);

                if (allowedServicesDocument != null) {
                    List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());

                    if (allowedServiceKeys != null && allowedServiceKeys.size() != 0) {
                        for (int j = 0; j < allowedServiceKeys.size(); j++) {
                            AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                            Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(j), Document.class);
                            
                            allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("allowedEndPoints", String.class));
                            allowedServicesMap.put(allowedServiceKeys.get(j), allowedEndPoints);
                        }
                    }
                }
                token.setAllowedServices(allowedServicesMap);
                tokens.add(token);
            }

            return ProcessingResult.success(LogStatus.INFO, "All tokens fetched successfully.", tokens);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all tokens", e);
        }
    }

    // WRITE    
    @Override 
    public ProcessingResult<String> place(
        Token_Model tokenToPlace
    ) {
        try {
            if (tokenToPlace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [tokenToPlace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = tokenToPlace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }
        
            Document tokenDocument = new Document();

            tokenDocument.append("_id", tokenToPlace.getId());
            tokenDocument.append("isActive", tokenToPlace.getIsActive());
            tokenDocument.append("owners", tokenToPlace.getOwners());

            Document allowedServicesDocument = new Document();

            Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = tokenToPlace.getAllowedServices();
            List<String> allowedServiceKeys = new ArrayList<>(allowedServicesToEndPointsMap.keySet());

            if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty()) {
                for (int i = 0; i < allowedServiceKeys.size(); i++) {
                    Document allowedServiceDocument = new Document();

                    allowedServiceDocument.append("allowedEndPoints", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                    allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
                }
            }
            tokenDocument.append("allowedServices", allowedServicesDocument);

            COLLECTION.insertOne(tokenDocument);
            SavedTokens.update(tokenToPlace.getId(), tokenToPlace);
            return ProcessingResult.success(LogStatus.INFO, "New token placed successfully");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Token_Model tokenToReplace
    ) {
        try {
            if (tokenToReplace == null) return ProcessingResult.error(LogStatus.ERROR, "Variable [tokenToReplace] is null.");
            else {
                ProcessingResult<Boolean> validationResult = tokenToReplace.validate();
                if (!validationResult.getSuccess()) return ProcessingResult.error(validationResult.getLog());
            }

            Document tokenDocument = new Document();

            tokenDocument.append("_id", tokenToReplace.getId());
            tokenDocument.append("isActive", tokenToReplace.getIsActive());
            tokenDocument.append("owners", tokenToReplace.getOwners());        

            Document allowedServicesDocument = new Document();

            Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = tokenToReplace.getAllowedServices();
                List<String> allowedServiceKeys = new ArrayList<>(tokenToReplace.getAllowedServices().keySet());

            if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty() ) {
                for (int i = 0; i < allowedServiceKeys.size(); i++) {
                        Document allowedServiceDocument = new Document();

                    allowedServiceDocument.append("allowedEndPoints", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                    allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
                }
            }
            tokenDocument.append("allowedServices", allowedServicesDocument);

            COLLECTION.replaceOne(eq("_id", tokenToReplace.getId()), tokenDocument);
            SavedTokens.update(tokenToReplace.getId(), tokenToReplace);
            return ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing token by id", e);
        }
    }
    
    // DELETE
    @Override
    public ProcessingResult<String> removeById(
        String id
    ) {
        try {
            if (id == null || id.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");
            
            COLLECTION.deleteOne(eq("_id", id));
            return ProcessingResult.success(LogStatus.INFO, "Token removed by id.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing token by id", e);
        }
    }
}
