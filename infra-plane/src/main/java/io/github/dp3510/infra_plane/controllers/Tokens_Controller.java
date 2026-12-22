package io.github.dp3510.infra_plane.controllers;
// java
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
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.services.Tokens_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

@RestController
@RequestMapping(EndPointModule.ROOT_END_POINT + EndPointModule.TOKENS_ROOT_ENDPOINT)
public class Tokens_Controller {
    // VARIABLES
    private final Tokens_Service tokensService;

    // CONSTRUCTORS
    public Tokens_Controller(Tokens_Service tokensService) {
        this.tokensService = tokensService;
    }
    
    // READ
    @GetMapping(EndPointModule.TOKENS_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.checkExistanceById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointModule.TOKENS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Token_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.fetchById(requestMakerId, authHashResult.getData(), id);
    }
    // WRITE
    @PostMapping(EndPointModule.TOKENS_PLACE_END_POINT)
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

    @PutMapping(EndPointModule.TOKENS_REPLACE_BY_ID_END_POINT)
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
    @DeleteMapping(EndPointModule.TOKENS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return tokensService.removeById(requestMakerId, authHashResult.getData(), id);
    }

    // OTHER
    @GetMapping(EndPointModule.TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT)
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

        // st-19 / decision D5: the SDK sends the CLEAR token id in the
        // Id header and token documents are stored under the raw _id —
        // the server must NOT hash it before lookup (the previous
        // SHA-256 of the header was the token id asymmetry bug). Only
        // presence is validated here; the service guards again.
        if (id == null || id.isEmpty())
            return ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null or empty.");

        return tokensService.approveAccessToEndPoint(requestMakerId, authHashResult.getData(), endPoint, tokenOwner, id);
    }
}
