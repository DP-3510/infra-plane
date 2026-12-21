package io.github.dp3510.infra_plane.services;
// java
import java.io.InputStream;
import java.util.List;
import java.util.HashMap;
// mvn
import org.springframework.stereotype.Service;
import org.bson.Document;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.models.service.*;
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
import io.github.dp3510.infra_plane.models.universal.IncrementFieldRequest;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;

@Service
public class Universal_Service {
    // VARIABLES
    private final Universal_RepositoryImpl universalRepository;
    
    // CONSTRUCTORS
    public Universal_Service(
        Universal_RepositoryImpl universalRepository
    ) {
        this.universalRepository = universalRepository;
    }

    // READ
    public ProcessingResult<Boolean> chekExistanceById(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.checkExistanceById(dataBaseName, collectionName, id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking data existance by id", e);
        } 
    }   
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName,
        String collectionName,
        List<String> ids
    ) {
        try {            
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.checkExistanceManyById(dataBaseName, collectionName, ids);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking many data existance by id", e);
        }
    }

    public ProcessingResult<Document> fetchById(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName, 
        String collectionName, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))                
                return universalRepository.fetchById(dataBaseName, collectionName, id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching data by id", e);
        }
    }

    public ProcessingResult<List<Document>> fetchManyById(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName, 
        String collectionName,
        List<String> ids
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.fetchManyById(dataBaseName, collectionName, ids);
        
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching many data by id", e);
        }
    }

    public ProcessingResult<TimeRangeIdsPage> fetchIdsByTimeRange(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.fetchIdsByTimeRange(dataBaseName, collectionName, request);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching ids by time range", e);
        }
    }

    public ProcessingResult<TimeRangeDocumentsPage> fetchDocsByTimeRange(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.fetchDocsByTimeRange(dataBaseName, collectionName, request);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching documents by time range", e);
        }
    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        Document document
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.place(dataBaseName, collectionName, document);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing data", e);
        }
    }

    public ProcessingResult<String> placeMany(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName, 
        String collectionName, 
        List<Document> documents
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.placeMany(dataBaseName, collectionName, documents);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing many data", e);
        }
    }
    

    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName, 
        String collectionName, 
        Document document
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                
                return universalRepository.replaceById(dataBaseName, collectionName, document);
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing data by id", e);
        }
    }

    public ProcessingResult<String> replaceManyById(
        String requestMakerId, 
        String authHashKey,
        String dataBaseName, 
        String collectionName, 
        List<Document> documents
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.replaceManyById(dataBaseName, collectionName, documents);
                
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing many data by id", e);
        }
    }

    // ATOMIC WRITES (Proposal C) — same per-collection WRITE ACL as
    // place/replace: upsertById replaces-or-inserts the whole document in
    // one round trip; incrementField applies an atomic server-side $inc
    // and returns the new value
    public ProcessingResult<String> upsertById(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        Document document
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.upsertById(dataBaseName, collectionName, document);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while upserting data by id", e);
        }
    }

    public ProcessingResult<Long> incrementField(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        IncrementFieldRequest request
    ) {
        try {
            if (request == null)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [request] is null.");

            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.incrementField(dataBaseName, collectionName, request.getId(), request.getField(), request.getDelta());

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while incrementing field", e);
        }
    }


    // DELETE
    public ProcessingResult<String> removeById(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE))
                return universalRepository.removeById(dataBaseName, collectionName, id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing data by id", e);
        }
    }

    public ProcessingResult<String> removeManyById(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName, 
        List<String> ids
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE))
                return universalRepository.removeManyById(dataBaseName, collectionName, ids);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing data by id", e);
        }
    }

    // BINARY — GridFS artifacts; same per-collection ACL model as the
    // document endpoints (WRITE for place, READ for fetch/metadata/
    // exist, DELETE for remove)
    public ProcessingResult<String> placeBinaryArtifact(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String artifactId,
        String contentType,
        String sha256,
        String metadataJson,
        boolean overwrite,
        Long contentLength,
        InputStream content
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return universalRepository.placeBinaryArtifact(dataBaseName, collectionName, artifactId, contentType, sha256, metadataJson, overwrite, contentLength, content);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing binary artifact", e);
        }
    }

    public ProcessingResult<BinaryArtifactDownload> fetchBinaryArtifact(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.fetchBinaryArtifact(dataBaseName, collectionName, artifactId);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching binary artifact", e);
        }
    }

    public ProcessingResult<Document> fetchBinaryArtifactMetadata(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.fetchBinaryArtifactMetadata(dataBaseName, collectionName, artifactId);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching binary artifact metadata", e);
        }
    }

    public ProcessingResult<Boolean> checkBinaryArtifactExistence(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return universalRepository.checkBinaryArtifactExistence(dataBaseName, collectionName, artifactId);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking binary artifact existance", e);
        }
    }

    public ProcessingResult<String> removeBinaryArtifact(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        String artifactId
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE))
                return universalRepository.removeBinaryArtifact(dataBaseName, collectionName, artifactId);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing binary artifact", e);
        }
    }

    // COLLECTION PROVISIONING — deliberately NOT gated by
    // hasPermittionForActionInCollection: the target collection does not
    // exist yet, so no Service_Model grant could match it. The gate is
    // SecurityController.hasPermittionToCreateCollection — service
    // authorization PLUS the INFRA_PLANE_ADMIN_DATABASES env allowlist
    // (Q-IP-2 resolution: env allowlist, no new Permissions_Model value)
    public ProcessingResult<String> createCollection(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        List<Document> indexSpecs
    ) {
        try {
            if (SecurityController.hasPermittionToCreateCollection(requestMakerId, authHashKey, dataBaseName, collectionName))
                return universalRepository.createCollection(dataBaseName, collectionName, indexSpecs);

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while creating collection", e);
        }
    }
}
