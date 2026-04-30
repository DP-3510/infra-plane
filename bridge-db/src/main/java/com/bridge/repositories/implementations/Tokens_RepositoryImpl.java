package com.bridge.repositories.implementations;

import com.bridge.configs.modules.MongoConfig;
import com.bridge.configs.AppConfig;
import com.bridge.models.token.AllowedEndPoints_Model;
import com.bridge.models.token.Token_Model;
import org.bson.Document;

import org.springframework.stereotype.Repository;
import com.bridge.repositories.interfaces.Tokens_RepositoryInt;
import com.mongodb.client.MongoCollection;

import static com.mongodb.client.model.Filters.eq;
import com.bridge.tools.Parse;

import java.util.*;

@Repository
public class Tokens_RepositoryImpl implements Tokens_RepositoryInt {
    // VARIABLES
    private static MongoCollection<Document> COLLECTION;

    // CONSTRUCTORS
    public Tokens_RepositoryImpl(MongoConfig.MongoCollectionFactory factory) {
        this.COLLECTION = factory.getCollection(AppConfig.INFRASTRUCTURE_DATA_BASE, AppConfig.TOKENS_COLLECTION_NAME);
    }
    
    // READ
    @Override
    public boolean exist(String clearTokenId) {
        if (clearTokenId == null || clearTokenId.length() == 0) return false;
        return findById(clearTokenId).isPresent();
    }

    @Override
    public Optional<Token_Model> findById(String tokenHash) {
        if (tokenHash == null || tokenHash.length() == 0) return Optional.empty();
        
        Document tokenDocument = COLLECTION.find(eq("_id", tokenHash)).first();
        if(tokenDocument == null) return Optional.empty();

        Token_Model token = new Token_Model();

        token.setTokenId(tokenDocument.getString("_id"));
        token.setOwnService(tokenDocument.getString("OWN-SERVICE"));
        token.setIsActive(tokenDocument.getBoolean("IS-ACTIVE"));
        
        Map<String, AllowedEndPoints_Model> allowedEndPointsMap = new HashMap<>();
        Document allowedServicesDocument = tokenDocument.get("ALLOWED-SERVICES", Document.class);
        
        if (allowedServicesDocument != null) {
            List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());
            for (int i = 0; i < allowedServiceKeys.size(); i++) {
                AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(i), Document.class);
                
                allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("ALLOWED-END-POINTS", String.class));
                allowedEndPointsMap.put(allowedServiceKeys.get(i), allowedEndPoints);
            }   
        }

        token.setAllowedServices(allowedEndPointsMap);
        
        return Optional.of(token);
    }

    @Override
    public List<Token_Model> findAll() {
        List<Document> tokensDocument = COLLECTION.find().into(new ArrayList<>());
        if (tokensDocument != null && !tokensDocument.isEmpty()) return new ArrayList<>();

        List<Token_Model> tokens = new ArrayList<>();

        if (tokensDocument == null) return tokens;

        for (int i = 0; i < tokensDocument.size(); i++) {
            Document tokenDocument = tokensDocument.get(i);
            Token_Model token = new Token_Model();

            token.setTokenId(tokenDocument.getString("_id"));
            token.setOwnService(tokenDocument.getString("OWN-SERVICE"));
            token.setIsActive(tokenDocument.getBoolean("IS-ACTIVE"));
            
            Map<String, AllowedEndPoints_Model> allowedServicesMap = new HashMap();
            Document allowedServicesDocument = tokenDocument.get("ALLOWED-SERVICES", Document.class);
            
            if (allowedServicesDocument != null) {
                List<String> allowedServiceKeys = new ArrayList<>(allowedServicesDocument.keySet());
                for (int j = 0; j < allowedServiceKeys.size(); j++) {
                    AllowedEndPoints_Model allowedEndPoints = new AllowedEndPoints_Model();
                    Document allowedServiceInner = allowedServicesDocument.get(allowedServiceKeys.get(j), Document.class);

                    allowedEndPoints.setAllowedEndPoints(allowedServiceInner.getList("ALLOWED-END-POINTS", String.class));
                    allowedServicesMap.put(allowedServiceKeys.get(j), allowedEndPoints);
                }
            }

            token.setAllowedServices(allowedServicesMap);
            tokens.add(token);
        }


        return tokens;
    }

    // WRITE
    /*
    @Override 
    public void save(Token_Model newToken) {
        if (newToken == null) return;
        if (newToken.getTokenId() == null || newToken.getTokenId().length() == 0) return; 
        if (exist(newToken.getTokenId())) return;

        String hashTokenId = Parse.toSha256(newToken.getTokenId());
        Document tokenDocument = new Document();

        tokenDocument.append("_id", hashTokenId);
        tokenDocument.append("OWN-SERVICE", newToken.getOwnService());
        tokenDocument.append("IS-ACTIVE", newToken.getIsActive());
        
        Document allowedServicesDocument = new Document();
        
        Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = newToken.getAllowedServices();
        List<String> allowedServiceKeys = new ArrayList<>(allowedServicesToEndPointsMap.keySet());
         
        if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty()) {
            for (int i = 0; i < allowedServiceKeys.size(); i++) {
                Document allowedServiceDocument = new Document();

                allowedServiceDocument.append("ALLOWED-END-POINTS", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
            }
        }
        tokenDocument.append("ALLOWED-SERVICES", allowedServicesDocument);
        
        COLLECTION.insertOne(tokenDocument);
    }

    @Override
    public void update(Token_Model tokenToUpdate) {
        if (tokenToUpdate == null) return;
        if (tokenToUpdate.getTokenId() == null || tokenToUpdate.getTokenId().length() == 0) return; 
        if (!exist(tokenToUpdate.getTokenId())) return;

        String hashTokenId = Parse.toSha256(tokenToUpdate.getTokenId());
        Document tokenDocument = new Document();
        
        tokenDocument.append("_id", hashTokenId);
        tokenDocument.append("OWN-SERVICE", tokenToUpdate.getOwnService());
        tokenDocument.append("IS-ACTIVE", tokenToUpdate.getIsActive());
        
        Document allowedServicesDocument = new Document();
        
        Map<String, AllowedEndPoints_Model> allowedServicesToEndPointsMap = tokenToUpdate.getAllowedServices();
        List<String> allowedServiceKeys = new ArrayList<>(tokenToUpdate.getAllowedServices().keySet());

        if (allowedServiceKeys != null && !allowedServiceKeys.isEmpty() ) {
            for (int i = 0; i < allowedServiceKeys.size(); i++) {
                Document allowedServiceDocument = new Document();

                allowedServiceDocument.append("ALLOWED-END-POINTS", allowedServicesToEndPointsMap.get(allowedServiceKeys.get(i)));
                allowedServicesDocument.append(allowedServiceKeys.get(i), allowedServiceDocument);
            }
        }

        tokenDocument.append("ALLOWED-SERVIVES", allowedServicesDocument);
        
        COLLECTION.replaceOne(eq("_id", hashTokenId), tokenDocument);
    }
    */
    
    // DELETE
    @Override
    public void deleteById(String tokenToDeleteById) {
        COLLECTION.deleteOne(eq("_id", Parse.toSha256(tokenToDeleteById)));
    }
}
