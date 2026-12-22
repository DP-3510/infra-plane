package io.github.dp3510.infra_plane.services;
// java
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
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
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;

@Service
public class Universal_Service {
    // VARIABLES
    private final Universal_RepositoryImpl universalRepository;
    // st-13 (S6): namespace input guard bound — dataBaseName/
    // collectionName reach client.getDatabase(db).getCollection(name)
    // with only a null-check downstream; names longer than this are
    // rejected as clearly-illegal before any repository/Mongo work
    private static final int MAX_NAMESPACE_NAME_LENGTH = 120;
    // st-18b (S1/D12 extension): the credential-hash field stripped from
    // universal Document responses when the resolved namespace is the
    // configured services collection — same field Service_Model.
    // sanitizedCopy() removes on the model-typed path (st-18)
    private static final String AUTH_HASH_KEY_FIELD = "authHashKey";
    // lazily resolved request-cap knobs; mirrors the
    // Universal_RepositoryImpl contract — resolve() once, cache, and
    // resetPerformanceConfig() drops the reference on [$ rb-modules]
    private volatile InfraPlanePerformanceModule performanceConfig;
    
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<Boolean> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.checkExistanceById(dataBaseName, collectionName, id);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<HashMap<String, Boolean>> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<HashMap<String, Boolean>> idsCapViolation = idsCapViolation(ids);
                if (idsCapViolation != null) return idsCapViolation;

                return universalRepository.checkExistanceManyById(dataBaseName, collectionName, ids);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<Document> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                // st-18b: services-collection documents lose authHashKey
                // on a response copy before reaching the caller
                return sanitizeDocumentResponse(
                    universalRepository.fetchById(dataBaseName, collectionName, id),
                    dataBaseName, collectionName);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<List<Document>> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<List<Document>> idsCapViolation = idsCapViolation(ids);
                if (idsCapViolation != null) return idsCapViolation;

                return sanitizeDocumentListResponse(
                    universalRepository.fetchManyById(dataBaseName, collectionName, ids),
                    dataBaseName, collectionName);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<TimeRangeIdsPage> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.fetchIdsByTimeRange(dataBaseName, collectionName, request);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<TimeRangeDocumentsPage> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return sanitizeDocumentsPageResponse(
                    universalRepository.fetchDocsByTimeRange(dataBaseName, collectionName, request),
                    dataBaseName, collectionName);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching documents by time range", e);
        }
    }

    // st-22 (A1): countDocuments equivalent of the time-range scan —
    // the IDENTICAL READ-permission gate and namespace guard as
    // fetchIdsByTimeRange/fetchDocsByTimeRange; the payload is a bare
    // Long so no Document redaction applies
    public ProcessingResult<Long> countByTimeRange(
        String requestMakerId,
        String authHashKey,
        String dataBaseName,
        String collectionName,
        TimeRangeScanRequest request
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<Long> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.countByTimeRange(dataBaseName, collectionName, request);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while counting data by time range", e);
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.place(dataBaseName, collectionName, document);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<String> documentsCapViolation = documentsCapViolation(documents);
                if (documentsCapViolation != null) return documentsCapViolation;

                return universalRepository.placeMany(dataBaseName, collectionName, documents);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.replaceById(dataBaseName, collectionName, document);
            }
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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<String> documentsCapViolation = documentsCapViolation(documents);
                if (documentsCapViolation != null) return documentsCapViolation;

                return universalRepository.replaceManyById(dataBaseName, collectionName, documents);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.upsertById(dataBaseName, collectionName, document);
            }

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

            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<Long> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<Long> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.incrementField(dataBaseName, collectionName, request.getId(), request.getField(), request.getDelta());
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.removeById(dataBaseName, collectionName, id);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<String> idsCapViolation = idsCapViolation(ids);
                if (idsCapViolation != null) return idsCapViolation;

                return universalRepository.removeManyById(dataBaseName, collectionName, ids);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.placeBinaryArtifact(dataBaseName, collectionName, artifactId, contentType, sha256, metadataJson, overwrite, contentLength, content);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<BinaryArtifactDownload> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.fetchBinaryArtifact(dataBaseName, collectionName, artifactId);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<Document> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return sanitizeDocumentResponse(
                    universalRepository.fetchBinaryArtifactMetadata(dataBaseName, collectionName, artifactId),
                    dataBaseName, collectionName);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ)) {
                ProcessingResult<Boolean> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.checkBinaryArtifactExistence(dataBaseName, collectionName, artifactId);
            }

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
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                return universalRepository.removeBinaryArtifact(dataBaseName, collectionName, artifactId);
            }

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
            if (SecurityController.hasPermittionToCreateCollection(requestMakerId, authHashKey, dataBaseName, collectionName)) {
                ProcessingResult<String> managementViolation = managementWriteViolation(requestMakerId, dataBaseName, collectionName);
                if (managementViolation != null) return managementViolation;

                ProcessingResult<String> namespaceViolation = namespaceViolation(dataBaseName, collectionName);
                if (namespaceViolation != null) return namespaceViolation;

                ProcessingResult<String> indexSpecsCapViolation = indexSpecsCapViolation(indexSpecs);
                if (indexSpecsCapViolation != null) return indexSpecsCapViolation;

                return universalRepository.createCollection(dataBaseName, collectionName, indexSpecs);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch(Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while creating collection", e);
        }
    }

    // OTHER
    // drops the cached InfraPlanePerformanceModule so the next access
    // re-resolves the instance registered by the latest rebuild; same
    // contract as Universal_RepositoryImpl.resetPerformanceConfig — the
    // [$ rb-modules] overlay resets the live bean through
    // InfraPlaneBuildModulesCommand.invalidatePerformanceCaches
    public void resetPerformanceConfig(
    ) {
        this.performanceConfig = null;
    }

    // st-13 (S6): namespace input guard — dataBaseName/collectionName
    // are client input that reaches client.getDatabase(db)
    // .getCollection(name) with only a null-check downstream (Mongo
    // rejected illegal names server-side -> EXCEPTION). Clearly-illegal
    // names (null/blank, over MAX_NAMESPACE_NAME_LENGTH, containing
    // control characters) are now rejected with a WARNING before any
    // repository or Mongo work; deliberately conservative — Mongo still
    // enforces its own namespace charset rules server-side for anything
    // this guard passes. Returns null when both names are acceptable so
    // callers keep their early-return shape; runs INSIDE the permission
    // gate so a denied caller still gets SECURITY, never the
    // validation WARNING (same precedence contract as the st-12 caps)
    private <T> ProcessingResult<T> namespaceViolation(
        String dataBaseName,
        String collectionName
    ) {
        String violation = namespaceNameViolation(dataBaseName, "dataBaseName");
        if (violation == null)
            violation = namespaceNameViolation(collectionName, "collectionName");

        if (violation == null)
            return null;

        return ProcessingResult.error(LogStatus.WARNING,
            "Request rejected: " + violation + " No Mongo call was made.");
    }

    private static String namespaceNameViolation(
        String name,
        String variableName
    ) {
        if (name == null || name.isBlank())
            return "Variable [" + variableName + "] is null or blank.";

        if (name.length() > MAX_NAMESPACE_NAME_LENGTH)
            return "Variable [" + variableName + "] exceeds the maximum namespace name length of "
                + MAX_NAMESPACE_NAME_LENGTH + " characters.";

        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F)
                return "Variable [" + variableName + "] contains a control character at position " + i + ".";
        }

        return null;
    }

    // st-18b (S1/D12 extension): universal Document-returning endpoints
    // bypass the Service_Model.sanitizedCopy precedent — a caller holding
    // READ on the infra services collection received authHashKey verbatim
    // through fetch-by-id / fetch-many-by-id / fetch-docs-by-time-range
    // (and the binary-metadata Document). When the resolved namespace IS
    // the configured services collection the response Documents are
    // redacted COPY-ON-WRITE: the stored/fetched document is never
    // mutated, only response copies are produced. Every other namespace
    // — and every non-Document payload — passes through untouched.
    // Redaction runs AFTER the repository call, inside the same
    // permission gate, so auth/permission ordering is unchanged.
    private boolean isServicesNamespace(
        String dataBaseName,
        String collectionName
    ) {
        // MongoDBModule.config() is never null (MongoDBModuleState
        // guarantees a non-null config); before the first env load — or
        // after a reset — every field is null and the equals checks
        // below simply fail closed to "not the services collection"
        MongoDBConfig config = MongoDBModule.config();
        String configuredDataBase = config.getInfrastructureDataBaseName();
        String configuredCollection = config.getServicesCollectionName();

        return configuredDataBase != null && configuredCollection != null
            && configuredDataBase.equals(dataBaseName)
            && configuredCollection.equals(collectionName);
    }

    // st-17b (S1/D1 extension): the FOUR management collections —
    // resolved against the same MongoDBModule.config() snapshot the
    // entity services and the st-18b redaction use. A namespace is
    // "management" only when BOTH the database AND the collection name
    // match the configured values, so a same-named collection in a
    // different database is an ordinary namespace. An unloaded/empty
    // config (all fields null) matches nothing — the check fails to
    // "not management" only in the sense that no configured name can
    // equal the request, which is the honest answer before env load
    private boolean isManagementNamespace(
        String dataBaseName,
        String collectionName
    ) {
        MongoDBConfig config = MongoDBModule.config();
        String configuredDataBase = config.getInfrastructureDataBaseName();

        if (configuredDataBase == null || !configuredDataBase.equals(dataBaseName))
            return false;

        return matchesConfiguredCollection(config.getServicesCollectionName(), collectionName)
            || matchesConfiguredCollection(config.getConfigsCollectionName(), collectionName)
            || matchesConfiguredCollection(config.getServicesReportsCollectionName(), collectionName)
            || matchesConfiguredCollection(config.getTokensCollectionName(), collectionName);
    }

    private static boolean matchesConfiguredCollection(
        String configuredName,
        String collectionName
    ) {
        return configuredName != null && configuredName.equals(collectionName);
    }

    // st-17b (S1/D1 extension): universal write endpoints bypass the
    // entity-service endpoints entirely, so a service holding only a
    // collection grant (e.g. WRITE on the services collection) could
    // rewrite management data through /universal/*. When the resolved
    // namespace IS one of the four configured management collections
    // the caller must additionally be listed in
    // INFRA_PLANE_MANAGEMENT_WRITERS — the same fail-closed allowlist
    // st-17 wired into the entity services, re-read per call through
    // ModuleManager.getEnvironment() so [$ env-edit]/[$ rb-modules]
    // refresh is honored without restart. Runs INSIDE the permission
    // gate, BEFORE namespaceViolation and the st-12 caps, so a denied
    // caller still gets SECURITY (never the validation WARNING) — the
    // identical precedence contract the st-12/st-13 guards document.
    // Returns null when the namespace is not a management collection or
    // the caller is allowlisted; non-management namespaces and every
    // READ endpoint are untouched (st-18b owns read redaction). The
    // detailed denial is emitted here exactly like
    // hasPermittionForManagementWrite; the returned result keeps the
    // universal endpoints' standard "Access denied." shape
    private <T> ProcessingResult<T> managementWriteViolation(
        String requestMakerId,
        String dataBaseName,
        String collectionName
    ) {
        if (!isManagementNamespace(dataBaseName, collectionName)) return null;
        if (SecurityController.isServiceInManagementWriters(requestMakerId)) return null;

        ProcessingResult.error(LogStatus.SECURITY,
            "Service [" + requestMakerId + "] is not listed in " + SecurityController.MANAGEMENT_WRITERS_ENV_KEY +
            "; writes to management collection [" + collectionName + "] in data base [" + dataBaseName + "] are denied.");
        return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
    }

    private ProcessingResult<Document> sanitizeDocumentResponse(
        ProcessingResult<Document> result,
        String dataBaseName,
        String collectionName
    ) {
        if (result == null || result.getData() == null
            || !isServicesNamespace(dataBaseName, collectionName))
            return result;

        Document sanitized = redactAuthHashKey(result.getData());
        if (sanitized == result.getData())
            return result;

        return rebuildQuietly(result, sanitized);
    }

    private ProcessingResult<List<Document>> sanitizeDocumentListResponse(
        ProcessingResult<List<Document>> result,
        String dataBaseName,
        String collectionName
    ) {
        if (result == null || result.getData() == null
            || !isServicesNamespace(dataBaseName, collectionName))
            return result;

        List<Document> source = result.getData();
        List<Document> sanitized = null;

        for (int i = 0; i < source.size(); i++) {
            Document redacted = redactAuthHashKey(source.get(i));
            if (redacted != source.get(i)) {
                if (sanitized == null)
                    sanitized = new ArrayList<>(source);
                sanitized.set(i, redacted);
            }
        }

        if (sanitized == null)
            return result;

        return rebuildQuietly(result, sanitized);
    }

    private ProcessingResult<TimeRangeDocumentsPage> sanitizeDocumentsPageResponse(
        ProcessingResult<TimeRangeDocumentsPage> result,
        String dataBaseName,
        String collectionName
    ) {
        if (result == null || result.getData() == null
            || !isServicesNamespace(dataBaseName, collectionName))
            return result;

        TimeRangeDocumentsPage page = result.getData();
        List<Document> source = page.getDocuments();
        if (source == null)
            return result;

        List<Document> sanitized = new ArrayList<>(source.size());
        boolean changed = false;

        for (int i = 0; i < source.size(); i++) {
            Document redacted = redactAuthHashKey(source.get(i));
            changed |= redacted != source.get(i);
            sanitized.add(redacted);
        }

        if (!changed)
            return result;

        // the page is a fresh per-request response DTO — replacing its
        // document list mutates no stored or cached state; the Documents
        // inside were already copy-on-write redacted above
        TimeRangeDocumentsPage sanitizedPage = new TimeRangeDocumentsPage(
            sanitized, page.getNextCursor(), page.getHasMore());

        return rebuildQuietly(result, sanitizedPage);
    }

    // ProcessingResult carries no map/withData seam, so a sanitized
    // payload must be re-wrapped. The repository result already emitted
    // its log line at construction — the quiet (*WithoutOutput) fabrics
    // keep observability identical (one emission per request) while
    // preserving success flag, LogStatus and message. The throwable
    // overload is intentionally unused: no Document-returning path
    // attaches payload data to an error result, so the stackTrace-free
    // rebuild loses nothing
    private <T> ProcessingResult<T> rebuildQuietly(
        ProcessingResult<T> original,
        T sanitizedData
    ) {
        if (Boolean.TRUE.equals(original.getSuccess()))
            return ProcessingResult.successWithoutOutput(
                original.getLogStatus(), original.getMessage(), sanitizedData);

        return ProcessingResult.errorWithoutOutput(
            original.getLogStatus(), original.getMessage(), sanitizedData);
    }

    // recursive copy-on-write redaction: returns the SAME Document
    // instance when nothing needed stripping (zero-allocation miss
    // path), otherwise a new Document sharing every untouched value.
    // authHashKey is removed at ANY depth — top level, inside nested
    // sub-documents and inside array/list elements — so a services
    // document cannot smuggle the key out through a nested shape
    private static Document redactAuthHashKey(
        Document document
    ) {
        if (document == null) return null;

        Document redacted = null;

        for (Map.Entry<String, Object> entry : document.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (AUTH_HASH_KEY_FIELD.equals(key)) {
                if (redacted == null)
                    redacted = new Document(document);
                redacted.remove(key);
                continue;
            }

            Object redactedValue = redactAuthHashKeyValue(value);
            if (redactedValue != value) {
                if (redacted == null)
                    redacted = new Document(document);
                redacted.put(key, redactedValue);
            }
        }

        return redacted == null ? document : redacted;
    }

    private static Object redactAuthHashKeyValue(
        Object value
    ) {
        if (value instanceof Document)
            return redactAuthHashKey((Document) value);

        if (value instanceof List) {
            List<?> list = (List<?>) value;
            List<Object> redacted = null;

            for (int i = 0; i < list.size(); i++) {
                Object element = list.get(i);
                Object redactedElement = redactAuthHashKeyValue(element);
                if (redactedElement != element) {
                    if (redacted == null)
                        redacted = new ArrayList<>(list);
                    redacted.set(i, redactedElement);
                }
            }

            return redacted == null ? value : redacted;
        }

        return value;
    }

    // st-12 (S5/P3): request-size caps enforced at the service boundary —
    // an oversized *-many payload is rejected with a WARNING before any
    // repository or Mongo work; null/empty lists pass through so the
    // repository keeps owning that validation
    private <T> ProcessingResult<T> idsCapViolation(
        List<String> ids
    ) {
        return sizeCapViolation("ids", ids == null ? 0 : ids.size(),
            performanceConfig().getUniversalMaxIdsPerRequest(), "INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST");
    }

    private <T> ProcessingResult<T> documentsCapViolation(
        List<Document> documents
    ) {
        return sizeCapViolation("documents", documents == null ? 0 : documents.size(),
            performanceConfig().getUniversalMaxDocumentsPerRequest(), "INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST");
    }

    private <T> ProcessingResult<T> indexSpecsCapViolation(
        List<Document> indexSpecs
    ) {
        return sizeCapViolation("indexSpecs", indexSpecs == null ? 0 : indexSpecs.size(),
            performanceConfig().getCreateCollectionMaxIndexes(), "INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES");
    }

    private <T> ProcessingResult<T> sizeCapViolation(
        String variableName,
        int size,
        int max,
        String envKey
    ) {
        if (size <= max) return null;

        return ProcessingResult.error(LogStatus.WARNING,
            "Request rejected: [" + variableName + "] size [" + size + "] exceeds the configured cap "
            + envKey + " [" + max + "]; split the request into smaller batches.");
    }

    // resolves the infra-plane performance module once and caches it;
    // resolve() is never called per request because the typed module
    // lookup goes through ModuleManager.getModule — identical contract
    // to Universal_RepositoryImpl.performanceConfig()
    private InfraPlanePerformanceModule performanceConfig(
    ) {
        try {
            if (this.performanceConfig == null)
                this.performanceConfig = InfraPlanePerformanceModule.resolve();

            return this.performanceConfig;
        }
        catch (Exception e) {
            return new InfraPlanePerformanceModule();
        }
    }
}
