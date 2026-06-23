package bridge_db.controllers;
// java
// spring
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping(EndPoints_Configurations.ROOT_ENDPOINT + EndPoints_Configurations.TOKENS_ROOT_ENDPOINT)
public class Tokens_Controller {
    // VARIABLES
    private final Tokens_Service tokensService;

    // CONSTRUCTORS
    public Tokens_Controller(Tokens_Service tokensService) {
        this.tokensService = tokensService;
    }
    
    // READ
    @GetMapping(EndPoints_Configurations.TOKENS_ENDPOINT_EXIST)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.checkExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }

    @GetMapping(EndPoints_Configurations.TOKENS_ENDPOINT_GET_BY_ID)
    public ProcessingResult<Token_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }
    
    // WRITE
    /* 
    @PostMapping(EndPoints_Configurations.TOKENS_ENDPOINT_CREATE)
    public UniversalResult_DTO<String> save(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model newToken
    ) {
        return tokensService.createToken(requestMakerId, Parse_Tools.toSha256(authClearKey), newToken); 
    }

    @PutMapping(EndPoints_Configurations.TOKENS_ENDPOINT_UPDATE)
    public UniversalResult_DTO<String> update(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Token_Model tokenToUpdate
    ) {
        return tokensService.updateToken(requestMakerId, Parse_Tools.toSha256(authClearKey), tokenToUpdate);
    }
    */

    // DELETE
    @DeleteMapping(EndPoints_Configurations.TOKENS_ENDPOINT_DELETE_BY_ID)
    public ProcessingResult<String> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId, 
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Id") String tokenId
    ) {
        return tokensService.removeById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), Parse_Tools.toSha256(tokenId).getData());
    }

    // OTHER
    @GetMapping(EndPoints_Configurations.TOKENS_ENDPOINT_APPROVE_ACCESS_TO_END_POINT)
    public ProcessingResult<Boolean> approveAccessToEndPoint(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestHeader("Token-Owner") String tokenOwner,
        @RequestHeader("Token-Id") String tokenId,
        @RequestParam("endPoint") String endPoint
    ) {
        return tokensService.approveAccessToEndPoint(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), tokenOwner, Parse_Tools.toSha256(tokenId).getData(), endPoint);
    }    
}
