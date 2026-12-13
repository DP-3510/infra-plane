package io.github.dp3510.infra_plane.controllers;
// java
import java.util.List;
// mvn
import org.springframework.web.bind.annotation.*;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.services.Services_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT + EndPointConfigurations.SERVICES_ROOT_END_POINT)
public class Services_Controller {
    // VARIABLES
    private final Services_Service servicesService;

    // CONSTRUCTORS
    public Services_Controller(Services_Service servicesService) {
        this.servicesService = servicesService;
    }

    // READ
    @GetMapping(EndPointConfigurations.SERVICES_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.checkExistanceById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointConfigurations.SERVICES_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Service_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.fetchById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointConfigurations.SERVICES_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Service_Model>> fetchAll(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.fetchAll(requestMakerId, authHashResult.getData());
    }

    // WRITE
    @PostMapping(EndPointConfigurations.SERVICES_PLACE_END_POINT)
    public ProcessingResult<String> place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToPlace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.place(requestMakerId, authHashResult.getData(), serviceToPlace);
    }

    @PutMapping(EndPointConfigurations.SERVICES_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Service_Model serviceToReplace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.replaceById(requestMakerId, authHashResult.getData(), serviceToReplace);
    }

    // DELETE
    @DeleteMapping(EndPointConfigurations.SERVICES_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return servicesService.removeById(requestMakerId, authHashResult.getData(), id);
    }
}