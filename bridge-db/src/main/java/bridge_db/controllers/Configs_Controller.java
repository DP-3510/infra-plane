package bridge_db.controllers;
// java
import java.util.List;
// spring
import org.springframework.web.bind.annotation.*;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.models.config.Config_Model;
import bridge_db.services.Configs_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_ENDPOINT + EndPoints_Configurations.CONFIGS_ROOT_ENDPOINT)
public class Configs_Controller {
    // VARIABLES
    private final Configs_Service configsService;

    // CONSTRUCTORS
    public Configs_Controller(Configs_Service configsService) {
        this.configsService = configsService;
    }

    // READ
    @GetMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_EXIST)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.checkExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_GET_BY_ID)
    public ProcessingResult<Config_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_GET_ALL)
    public ProcessingResult<List<Config_Model>> fetchAll(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return configsService.fetchAll(requestMakerId, Parse_Tools.toSha256(authClearKey).getData());
    }

    // WRITE
    @PostMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_CREATE)
    public ProcessingResult<String> place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToPlace
    ) {
        return configsService.place(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), configToPlace);
    }

    @PutMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_UPDATE)
    public ProcessingResult<String> replaceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToReplace
    ) {
        return configsService.replaceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), configToReplace);
    }

    // DELETE
    @DeleteMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_DELETE_BY_ID)
    public ProcessingResult<String> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.removeById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    // OTHER
    @GetMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_GET_OWNED_BY_ID)
    public ProcessingResult<Config_Model> fetchOwnedById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.fetchOwnedById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPoints_Configurations.CONFIGS_ENDPOINT_GET_OWNED)
    public ProcessingResult<List<Config_Model>> fetchOwnedList(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return configsService.fetchOwnedList(requestMakerId, Parse_Tools.toSha256(authClearKey).getData());
    }
}
