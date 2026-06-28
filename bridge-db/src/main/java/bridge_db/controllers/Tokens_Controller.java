package bridge_db.controllers;
// java
// spring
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
import core.tools.debugging.ProcessingResult;
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.models.token.Token_Model;
import bridge_db.services.Tokens_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_END_POINT + EndPoints_Configurations.TOKENS_ROOT_ENDPOINT)
public class Tokens_Controller {
    // VARIABLES
    private final Tokens_Service tokensService;

    // CONSTRUCTORS
    public Tokens_Controller(Tokens_Service tokensService) {
        this.tokensService = tokensService;
    }
    
    // READ
    @GetMapping(EndPoints_Configurations.TOKENS_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.checkExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }

    @GetMapping(EndPoints_Configurations.TOKENS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<Token_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }
    
    // WRITE
    @PostMapping(EndPoints_Configurations.TOKENS_PLACE_END_POINT)
    public ProcessingResult<String> save(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model newToken
    ) {
        return tokensService.place(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), newToken); 
    }

    @PutMapping(EndPoints_Configurations.TOKENS_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<String> update(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model tokenToUpdate
    ) {
        return tokensService.replaceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), tokenToUpdate);
    }
    
    // DELETE
    @DeleteMapping(EndPoints_Configurations.TOKENS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId, 
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.removeById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }

    // OTHER
    @GetMapping(EndPoints_Configurations.TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT)
    public ProcessingResult<Boolean> approveAccessToEndPoint(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Owner") String tokenOwner,
        @RequestHeader("Token-Id") String tokenId,
        @RequestParam("endPoint") String endPoint
    ) {
        return tokensService.approveAccessToEndPoint(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), tokenOwner, Parse_Tools.toSha256(tokenId).getData(), endPoint);
    }    
}
