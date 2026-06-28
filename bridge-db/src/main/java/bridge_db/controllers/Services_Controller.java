package bridge_db.controllers;
// java
import java.util.List;
// spring
import org.springframework.web.bind.annotation.*;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.Parse_Tool;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.models.service.Service_Model;
import bridge_db.services.Services_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_END_POINT + EndPoints_Configurations.SERVICES_ROOT_END_POINT)
public class Services_Controller {
    // VARIABLES
    private final Services_Service servicesService;

    // CONSTRUCTORS
    public Services_Controller(Services_Service servicesService) {
        this.servicesService = servicesService;
    }

    // READ
    @GetMapping(EndPoints_Configurations.SERVICES_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.checkExistanceById(requestMakerId, Parse_Tool.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPoints_Configurations.SERVICES_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Service_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.fetchById(requestMakerId, Parse_Tool.toSha256(authClearKey).getData(), id);
    }
    
    @GetMapping(EndPoints_Configurations.SERVICES_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Service_Model>> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return servicesService.fetchAll(requestMakerId, Parse_Tool.toSha256(authClearKey).getData());
    }

    // WRITE
    @PostMapping(EndPoints_Configurations.SERVICES_PLACE_END_POINT)
    public ProcessingResult<String> place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToPlace
    ) {
        return servicesService.place(requestMakerId, Parse_Tool.toSha256(authClearKey).getData(), serviceToPlace);
    }

    @PutMapping(EndPoints_Configurations.SERVICES_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToReplace
    ) { 
        return servicesService.replaceById(requestMakerId, Parse_Tool.toSha256(authClearKey).getData(), serviceToReplace);
    }

    // DELETE
    @DeleteMapping(EndPoints_Configurations.SERVICES_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.removeById(requestMakerId, Parse_Tool.toSha256(authClearKey).getData(), id);
    }
}