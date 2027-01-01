package io.github.dp3510.infra_plane.controllers;
// java
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.HashMap;
// mvn
import org.bson.Document;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import jakarta.servlet.http.HttpServletRequest;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.universal.BinaryArtifactDownload;
import io.github.dp3510.infra_plane.models.universal.CreateCollectionRequest;
import io.github.dp3510.infra_plane.models.universal.IncrementFieldRequest;
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointModule.ROOT_END_POINT + EndPointModule.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller {
    // VARIABLES
    private final Universal_Service universalService;

    public Universal_Controller(Universal_Service universalService) {
        this.universalService = universalService;
    }

    // READ
    @PostMapping(EndPointModule.UNIVERSAL_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> chekExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.chekExistanceById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointModule.UNIVERSAL_EXIST_MANY_BY_ID_END_POINT)
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.checkExistanceManyById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, ids);
    }


    @PostMapping(EndPointModule.UNIVERSAL_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Document> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.fetchById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointModule.UNIVERSAL_FETCH_MANY_BY_ID_END_POINT)
    public ProcessingResult<List<Document>> fetchManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.fetchManyById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, ids);
    }
    @PostMapping(EndPointModule.UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT)
    public ProcessingResult<TimeRangeIdsPage> fetchIdsByTimeRange(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody TimeRangeScanRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.fetchIdsByTimeRange(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, request);
    }
    @PostMapping(EndPointModule.UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT)
    public ProcessingResult<TimeRangeDocumentsPage> fetchDocsByTimeRange(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody TimeRangeScanRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.fetchDocsByTimeRange(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, request);
    }
    // st-22 (A1): countDocuments over the same time-range filter — same
    // READ gate as the scans, same TimeRangeScanRequest body; the count
    // covers the whole [fromInclusive, toExclusive) window (limit/cursor
    // do not apply)
    @PostMapping(EndPointModule.UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT)
    public ProcessingResult<Long> countByTimeRange(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody TimeRangeScanRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.countByTimeRange(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, request);
    }

    // WRITE
    @PostMapping(EndPointModule.UNIVERSAL_PLACE_END_POINT)
    public ProcessingResult<String> place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document document
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.place(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, document);
    }
    @PostMapping(EndPointModule.UNIVERSAL_PLACE_MANY_END_POINT)
    public ProcessingResult<String> placeMany(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<Document> documents
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.placeMany(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, documents);
    }

    @PutMapping(EndPointModule.UNIVERSAL_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document document
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.replaceById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, document);
    }
    @PutMapping(EndPointModule.UNIVERSAL_REPLACE_MANY_BY_ID_END_POINT)
    public ProcessingResult<String> replaceManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<Document> documents
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.replaceManyById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, documents);
    }

    // ATOMIC WRITES (Proposal C) — single-round-trip variants that fix
    // the exist→place/replace and read-modify-write TOCTOU races:
    // upsert-by-id is replaceOne({_id}, doc, upsert=true) on the full
    // Document body (must contain _id); increment-field is an atomic
    // server-side $inc via findOneAndUpdate(upsert, AFTER) returning the
    // new value as Long
    @PostMapping(EndPointModule.UNIVERSAL_UPSERT_BY_ID_END_POINT)
    public ProcessingResult<String> upsertById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document document
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.upsertById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, document);
    }

    @PostMapping(EndPointModule.UNIVERSAL_INCREMENT_FIELD_END_POINT)
    public ProcessingResult<Long> incrementField(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody IncrementFieldRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.incrementField(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, request);
    }

    // COLLECTION PROVISIONING — idempotent create-collection (Proposal B);
    // gated by the INFRA_PLANE_ADMIN_DATABASES env allowlist instead of
    // the per-collection ACL because the target namespace does not exist
    // yet; optional {"indexes": [...]} body per CreateCollectionRequest
    @PostMapping(EndPointModule.UNIVERSAL_CREATE_COLLECTION_END_POINT)
    public ProcessingResult<String> createCollection(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody(required = false) CreateCollectionRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        List<Document> indexSpecs = request != null ? request.getIndexes() : null;

        return universalService.createCollection(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, indexSpecs);
    }

    // DELETE
    @PostMapping(EndPointModule.UNIVERSAL_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.removeById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointModule.UNIVERSAL_REMOVE_MANY_BY_ID_END_POINT)
    public ProcessingResult<String> removeManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.removeManyById(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, ids);
    }

    // BINARY — GridFS artifacts (Proposal A). place-binary streams the
    // raw octet-stream request body into GridFS; fetch-binary is the ONE
    // deliberate GET exception to the all-POST universal convention —
    // 200 streams application/octet-stream, every failure returns a
    // non-2xx JSON ProcessingResult-shaped error body. No Range support
    // in v1
    @PostMapping(EndPointModule.UNIVERSAL_PLACE_BINARY_END_POINT)
    public ProcessingResult<String> placeBinary(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String artifactId,
        @RequestParam(value = "contentType", required = false) String contentType,
        @RequestParam(value = "sha256", required = false) String sha256,
        @RequestParam(value = "metadata", required = false) String metadata,
        @RequestParam(value = "overwrite", defaultValue = "false") boolean overwrite,
        HttpServletRequest request
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        try {
            InputStream content = request.getInputStream();
            long contentLength = request.getContentLengthLong();

            return universalService.placeBinaryArtifact(
                requestMakerId, authHashResult.getData(), dataBaseName, collectionName,
                artifactId, contentType, sha256, metadata, overwrite,
                contentLength >= 0 ? contentLength : null, content);
        }
        catch (IOException e) {
            return ProcessingResult.error(ProcessingResult.LogStatus.EXCEPTION,
                "Exception while reading the binary upload body for artifact [" + artifactId + "].", e);
        }
    }

    @GetMapping(EndPointModule.UNIVERSAL_FETCH_BINARY_END_POINT)
    public ResponseEntity<Object> fetchBinary(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String artifactId
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return binaryErrorResponse(ProcessingResult.error(authHashResult.getLog()));

        ProcessingResult<BinaryArtifactDownload> result = universalService.fetchBinaryArtifact(
            requestMakerId, authHashResult.getData(), dataBaseName, collectionName, artifactId);

        if (!result.getSuccess())
            return binaryErrorResponse(result);

        BinaryArtifactDownload download = result.getData();
        StreamingResponseBody body = outputStream -> {
            try (InputStream content = download.getContent()) {
                content.transferTo(outputStream);
            }
            catch (IOException | RuntimeException e) {
                // mid-stream failure honesty (GridFS C9/F6): a
                // concurrent remove/overwrite can kill the GridFS chunk
                // cursor AFTER the 200 headers are committed, so the
                // truncated body cannot be recalled — the failure must
                // be loud instead of silent. ProcessingResult.error
                // with EXCEPTION IS the logging call in this codebase
                // (the constructor emits the event through
                // LogOutputModule); the exception is then rethrown so
                // the container aborts the response instead of
                // reporting a clean end-of-stream to the client
                ProcessingResult.error(ProcessingResult.LogStatus.EXCEPTION,
                    "Exception while streaming binary artifact [" + download.getArtifactId() + "] to the client.", e);
                throw e;
            }
        };

        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .contentLength(download.getContentLength())
            .body(body);
    }

    @PostMapping(EndPointModule.UNIVERSAL_FETCH_BINARY_METADATA_END_POINT)
    public ProcessingResult<Document> fetchBinaryMetadata(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String artifactId
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.fetchBinaryArtifactMetadata(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, artifactId);
    }

    @PostMapping(EndPointModule.UNIVERSAL_EXIST_BINARY_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkBinaryExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String artifactId
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.checkBinaryArtifactExistence(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, artifactId);
    }

    @PostMapping(EndPointModule.UNIVERSAL_REMOVE_BINARY_END_POINT)
    public ProcessingResult<String> removeBinary(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String artifactId
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return universalService.removeBinaryArtifact(requestMakerId, authHashResult.getData(), dataBaseName, collectionName, artifactId);
    }

    // maps a failed fetch-binary ProcessingResult to the pinned non-2xx
    // contract: the body stays the ProcessingResult JSON envelope, the
    // status reflects the failure class — SECURITY→403, WARNING (artifact
    // not found / namespace missing)→404, ERROR (bad input)→400,
    // EXCEPTION→500
    private ResponseEntity<Object> binaryErrorResponse(
        ProcessingResult<?> result
    ) {
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        ProcessingResult.LogStatus logStatus = result.getLogStatus();

        if (logStatus == ProcessingResult.LogStatus.SECURITY)
            status = HttpStatus.FORBIDDEN;
        else if (logStatus == ProcessingResult.LogStatus.WARNING)
            status = HttpStatus.NOT_FOUND;
        else if (logStatus == ProcessingResult.LogStatus.ERROR)
            status = HttpStatus.BAD_REQUEST;

        return ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_JSON)
            .body(result);
    }

}