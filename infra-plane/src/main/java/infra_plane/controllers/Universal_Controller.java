package infra_plane.controllers;
// java
import java.util.List;
// mvn
import org.bson.Document;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.Parse;
// own
import infra_plane.additional_modules.configs.EndPointConfigurations;
import infra_plane.services.Universal_Service;

@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT + EndPointConfigurations.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller { // TEMPORALLY NO SECURE LAYERS
    // VARIABLES
    private final Universal_Service universalService;

    public Universal_Controller(Universal_Service universalService) {
        this.universalService = universalService;
    }

    // READ
    @GetMapping(EndPointConfigurations.UNIVERSAL_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> chekExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.chekExistanceById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }

    @GetMapping(EndPointConfigurations.UNIVERSAL_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Document> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.fetchById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }

    @GetMapping(EndPointConfigurations.UNIVERSAL_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Document>> fetchAll(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName
    ) {
        return universalService.fetchAll(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName);
    }

    // WRITE
    @PostMapping(EndPointConfigurations.UNIVERSAL_PLACE_END_POINT)
    public ProcessingResult<String> place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document body
    ) {
        return universalService.place(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, body);
    }

    @PutMapping(EndPointConfigurations.UNIVERSAL_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> updateData(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document body
    ) {
        return universalService.replaceById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, body);
    }
    
    // DELETE
    @DeleteMapping(EndPointConfigurations.UNIVERSAL_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> deleteDataById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.removeById(requestMakerId, Parse.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }
}