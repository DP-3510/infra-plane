package io.github.dp3510.infra_plane.controllers;
// java
import java.util.List;
// mvn
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.services.Tokens_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT + EndPointConfigurations.TOKENS_ROOT_ENDPOINT)
public class Tokens_Controller {
    // VARIABLES
    private final Tokens_Service tokensService;

    // CONSTRUCTORS
    public Tokens_Controller(Tokens_Service tokensService) {
        this.tokensService = tokensService;
    }
    
    // READ
    @GetMapping(EndPointConfigurations.TOKENS_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.checkExistanceById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointConfigurations.TOKENS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Token_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.fetchById(requestMakerId, authHashResult.getData(), id);
    }
    @GetMapping(EndPointConfigurations.TOKENS_FETCH_ALL_END_POINT)
    public ProcessingResult<List<Token_Model>> fetchAll(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.fetchAll(requestMakerId, authHashResult.getData());
    }
    // WRITE
    @PostMapping(EndPointConfigurations.TOKENS_PLACE_END_POINT)
    public ProcessingResult<String> place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model newToken
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.place(requestMakerId, authHashResult.getData(), newToken);
    }

    @PutMapping(EndPointConfigurations.TOKENS_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model tokenToUpdate
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.replaceById(requestMakerId, authHashResult.getData(), tokenToUpdate);
    }
    
    // DELETE
    @DeleteMapping(EndPointConfigurations.TOKENS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.removeById(requestMakerId, authHashResult.getData(), id);
    }

    // OTHER
    @GetMapping(EndPointConfigurations.TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT)
    public ProcessingResult<Boolean> approveAccessToEndPoint(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Owner") String tokenOwner,
        @RequestHeader("Id") String id,
        @RequestParam("endPoint") String endPoint
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        ProcessingResult<String> idHashResult = AuthHashSupport.hashHeaderValue(id, "id");
        if (!idHashResult.getSuccess())
            return ProcessingResult.error(idHashResult.getLog());

        return tokensService.approveAccessToEndPoint(requestMakerId, authHashResult.getData(), endPoint, tokenOwner, idHashResult.getData());
    }
}
