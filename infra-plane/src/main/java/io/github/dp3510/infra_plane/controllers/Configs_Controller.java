package io.github.dp3510.infra_plane.controllers;
// java
import java.util.List;
// mvn
import org.springframework.web.bind.annotation.*;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.services.Configs_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointModule.ROOT_END_POINT + EndPointModule.CONFIGS_ROOT_END_POINT)
public class Configs_Controller {
    // VARIABLES
    private final Configs_Service configsService;

    // CONSTRUCTORS
    public Configs_Controller(Configs_Service configsService) {
        this.configsService = configsService;
    }

    // READ
    @GetMapping(EndPointModule.CONFIGS_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.checkExistanceById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointModule.CONFIGS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Config_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.fetchById(requestMakerId, authHashResult.getData(), id);
    }

    // WRITE
    @PostMapping(EndPointModule.CONFIGS_PLACE_END_POINT)
    public ProcessingResult<String> place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToPlace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.place(requestMakerId, authHashResult.getData(), configToPlace);
    }

    @PutMapping(EndPointModule.CONFIGS_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToReplace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.replaceById(requestMakerId, authHashResult.getData(), configToReplace);
    }

    // DELETE
    @DeleteMapping(EndPointModule.CONFIGS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.removeById(requestMakerId, authHashResult.getData(), id);
    }

    // OTHER
    @GetMapping(EndPointModule.CONFIGS_FETCH_OWNED_BY_ID_END_POINT)
    public ProcessingResult<Config_Model> fetchOwnedById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return configsService.fetchOwnedById(requestMakerId, authHashResult.getData(), id);
    }

    // BC contract: with neither ?limit= nor ?cursor= the response data
    // stays a bare List<Config_Model> exactly as before; when at least
    // one pagination parameter is present the data becomes an
    // OwnedListPage envelope {items, nextCursor, hasMore} — see
    // Configs_Service.fetchOwnedListPage for the page semantics
    @GetMapping(EndPointModule.CONFIGS_FETCH_OWNED_END_POINT)
    public ProcessingResult<?> fetchOwnedList(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam(value = "limit", required = false) Integer limit,
        @RequestParam(value = "cursor", required = false) String cursor
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        if (limit == null && (cursor == null || cursor.isBlank()))
            return configsService.fetchOwnedList(requestMakerId, authHashResult.getData());

        return configsService.fetchOwnedListPage(requestMakerId, authHashResult.getData(), limit, cursor);
    }
}
