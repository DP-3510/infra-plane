package io.github.dp3510.infra_plane.controllers;
// java
import java.util.List;
import java.util.HashMap;
// mvn
import org.bson.Document;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeIdsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.services.Universal_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointModule.ROOT_END_POINT + EndPointModule.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller { // TEMPORALLY NO SECURE LAYERS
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

}