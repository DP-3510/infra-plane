package io.github.dp3510.infra_plane.controllers;
// java
import java.util.List;
import java.util.HashMap;
// mvn
import org.bson.Document;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.Parse;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.services.Universal_Service;

@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT + EndPointConfigurations.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller { // TEMPORALLY NO SECURE LAYERS
    // VARIABLES
    private final Universal_Service universalService;

    public Universal_Controller(Universal_Service universalService) {
        this.universalService = universalService;
    }

    // READ
    @PostMapping(EndPointConfigurations.UNIVERSAL_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> chekExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        return universalService.chekExistanceById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointConfigurations.UNIVERSAL_EXIST_MANY_BY_ID_END_POINT)
    public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        return universalService.checkExistanceManyById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, ids); 
    }


    @PostMapping(EndPointConfigurations.UNIVERSAL_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Document> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        return universalService.fetchById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointConfigurations.UNIVERSAL_FETCH_MANY_BY_ID_END_POINT)
    public ProcessingResult<List<Document>> fetchManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        return universalService.fetchManyById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, ids);
    } 

    @GetMapping(EndPointConfigurations.UNIVERSAL_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Document>> fetchAll(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName
    ) {
        return universalService.fetchAll(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName);
    }

    // WRITE
    @PostMapping(EndPointConfigurations.UNIVERSAL_PLACE_END_POINT)
    public ProcessingResult<String> place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document document
    ) {
        return universalService.place(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, document);
    }
    @PostMapping(EndPointConfigurations.UNIVERSAL_PLACE_MANY_END_POINT)
    public ProcessingResult<String> placeMany(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<Document> documents
    ) {
        return universalService.placeMany(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, documents);
    }

    @PutMapping(EndPointConfigurations.UNIVERSAL_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document document
    ) {
        return universalService.replaceById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, document);
    }
    @PutMapping(EndPointConfigurations.UNIVERSAL_REPLACE_MANY_BY_ID_END_POINT)
    public ProcessingResult<String> replaceManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<Document> documents
    ) {
        return universalService.replaceManyById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, documents);
    }

    // DELETE
    @PostMapping(EndPointConfigurations.UNIVERSAL_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody String id
    ) {
        return universalService.removeById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }
    @PostMapping(EndPointConfigurations.UNIVERSAL_REMOVE_MANY_BY_ID_END_POINT)
    public ProcessingResult<String> removeManyById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody List<String> ids
    ) {
        return universalService.removeManyById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, ids);
    }

}