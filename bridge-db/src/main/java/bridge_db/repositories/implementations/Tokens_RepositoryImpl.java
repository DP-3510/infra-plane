package bridge_db.repositories.implementations;
// java
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
// spring
import org.bson.Document;
import org.springframework.stereotype.Repository;
import bridge_db.repositories.interfaces.Tokens_RepositoryInt;
import com.mongodb.client.MongoCollection;
import static com.mongodb.client.model.Filters.eq;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.additional_modules.setters.MongoDB_Setter;
import bridge_db.models.token.AllowedEndPoints_Model;
import bridge_db.models.token.Token_Model;

@Repository
public class Tokens_RepositoryImpl implements Tokens_RepositoryInt {
    // VARIABLES
    private static MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Tokens_RepositoryImpl(MongoDB_Setter.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(MongoDB_Confgurations.INFRASTRUCTURE_DATA_BASE_NAME, MongoDB_Confgurations.TOKENS_COLLECTION_NAME).getData();
    }
    
    // READ
    @Override
    public ProcessingResult<Boolean> checkExistanceById(String id) {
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
    public ProcessingResult<Token_Model> fetchById(String id) {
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

            System.out.println("tokenDocuments to string: " + tokenDocuments.toString());
            System.out.println("tokenDocuments size: " + tokenDocuments.size());
            List<Token_Model> tokens = new ArrayList<>();

            for (int i = 0; i < tokenDocuments.size(); i++) {
                Document tokenDocument = tokenDocuments.get(i);
                Token_Model token = new Token_Model();

                token.setId(tokenDocument.getString("_id"));
                token.setIsActive(tokenDocument.getBoolean("isActive"));
                token.setOwners(tokenDocument.getList("owners", String.class));
            
                Map<String, AllowedEndPoints_Model> allowedServicesMap = new HashMap();
                System.out.println("debugging point 1");
                Document allowedServicesDocument = tokenDocument.get("allowedServices", Document.class);

                if (allowedServicesDocument != null) {
                    System.out.println("debugging point 2");
                    List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());
                    System.out.println("debugging point 3");
                    System.out.println(allowedServiceKeys.toString());

                    if (allowedServiceKeys != null && allowedServiceKeys.size() != 0) {
                        System.out.println("debugging point 4");
                        for (int j = 0; j < allowedServiceKeys.size(); j++) {
                            System.out.println("debugging point 5");
                            AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                            System.out.println("debugging point 6");
                            Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(j), Document.class);
                            System.out.println("debugging point 7");
                            allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("allowedEndPoints", String.class));
                            System.out.println("debugging point 8");
                            allowedServicesMap.put(allowedServiceKeys.get(j), allowedEndPoints);
                            System.out.println("debugging point 8");
                        }
                    }
                }
                System.out.println("debugging point 9");
                token.setAllowedServices(allowedServicesMap);
                System.out.println("debugging point 10");
                tokens.add(token);
                System.out.println("debugging point 11");
            }

            System.out.println("debugging point 12");
            return ProcessingResult.success(LogStatus.INFO, "All tokens fetched successfully.", tokens);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all tokens", e);
        }
    }

    // WRITE    
    @Override 
    public ProcessingResult<String> place(Token_Model tokenToPlace) {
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
            return ProcessingResult.success(LogStatus.INFO, "New token placed successfully");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing token", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(Token_Model tokenToReplace) {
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
            return ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing token by id", e);
        }
    }
    
    // DELETE
    @Override
    public ProcessingResult<String> removeById(String id) {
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
