package bridge_db.controllers;
// java
// spring
import org.springframework.web.bind.annotation.*;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.models.service.Service_Model;
import bridge_db.services.Services_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_ENDPOINT + EndPoints_Configurations.SERVICES_ROOT_ENDPOINT)
public class Services_Controller {
    // VARIABLES
    private final Services_Service servicesService;

    // CONSTRUCTORS
    public Services_Controller(Services_Service servicesService) {
        this.servicesService = servicesService;
    }

    // READ
    @GetMapping(EndPoints_Configurations.SERVICES_ENDPOINT_EXIST)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.checkExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPoints_Configurations.SERVICES_ENDPOINT_GET_BY_ID)
    public ProcessingResult<Service_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    // WRITE
    @PostMapping(EndPoints_Configurations.SERVICES_ENDPOINT_CREATE)
    public ProcessingResult<String> place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToPlace
    ) {
        return servicesService.place(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), serviceToPlace);
    }

    @PutMapping(EndPoints_Configurations.SERVICES_ENDPOINT_UPDATE)
    public ProcessingResult<String> replaceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToReplace
    ) { 
        return servicesService.replaceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), serviceToReplace);
    }

    // DELETE
    @DeleteMapping(EndPoints_Configurations.SERVICES_ENDPOINT_DELETE_BY_ID)
    public ProcessingResult<String> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return servicesService.removeById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }
}