package bridge_db.controllers;

// java
import java.util.List;
// spring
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
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.services.Universal_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_END_POINT + EndPoints_Configurations.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller { // TEMPORALLY NO SECURE LAYERS
    // VARIABLES
    private final Universal_Service universalService;

    public Universal_Controller(Universal_Service universalService) {
        this.universalService = universalService;
    }

    // READ
    @GetMapping(EndPoints_Configurations.UNIVERSAL_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> chekExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.chekExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }

    @GetMapping(EndPoints_Configurations.UNIVERSAL_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Document> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }

    @GetMapping(EndPoints_Configurations.UNIVERSAL_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Document>> fetchAll(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName
    ) {
        return universalService.fetchAll(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName);
    }

    // WRITE
    @PostMapping(EndPoints_Configurations.UNIVERSAL_PLACE_END_POINT)
    public ProcessingResult<String> place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document body
    ) {
        return universalService.place(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName, body);
    }

    @PutMapping(EndPoints_Configurations.UNIVERSAL_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> updateData(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestBody Document body
    ) {
        return universalService.replaceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName, body);
    }
    
    // DELETE
    @DeleteMapping(EndPoints_Configurations.UNIVERSAL_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> deleteDataById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("dataBaseName") String dataBaseName,
        @RequestParam("collectionName") String collectionName,
        @RequestParam("id") String id
    ) {
        return universalService.removeById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), dataBaseName, collectionName, id);
    }
}