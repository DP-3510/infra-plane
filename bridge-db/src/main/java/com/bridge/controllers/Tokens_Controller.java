package com.bridge.controllers;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.models.token.Token_Model;
import com.bridge.services.Tokens_Service;
import com.bridge.tools.Parse;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(AppConfig.ROOT_ENDPOINT + AppConfig.TOKENS_ROOT_ENDPOINT)
public class Tokens_Controller {
    // VARIABLES
    private final Tokens_Service tokensService;

    // CONSTRUCTORS
    public Tokens_Controller(Tokens_Service tokensService) {
        this.tokensService = tokensService;
    }

    // STATUS
    @GetMapping(AppConfig.TOKENS_ENDPOINT_STATUS)
    public Universal_DTO<String> status() {
        return Universal_DTO.success("[LOG] The collection [" + tokensService.collectionName + "] is up.");
    }

    // READ
    @GetMapping(AppConfig.TOKENS_ENDPOINT_EXIST)
    public Universal_DTO<Boolean> exist(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                        @RequestHeader("id") String id
    ) {
        return tokensService.tokenExist(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), Parse.toSha256(id));
    }

    @GetMapping(AppConfig.TOKENS_ENDPOINT_GET_BY_ID)
    public Universal_DTO<Token_Model> findById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                            @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                            @RequestHeader("id") String id
    ) {
        return tokensService.getTokenById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), Parse.toSha256(id));
    }
    
    // WRITE
    /* 
    @PostMapping(AppConfig.TOKENS_ENDPOINT_CREATE)
    public UniversalResult_DTO<String> save(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                        @RequestBody Token_Model newToken) {
        return tokensService.createToken(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), newToken); 
    }

    @PutMapping(AppConfig.TOKENS_ENDPOINT_UPDATE)
    public UniversalResult_DTO<String> update(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                        @RequestBody Token_Model tokenToUpdate) {
        return tokensService.updateToken(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), tokenToUpdate);
    }
    */

    // DELETE
    @DeleteMapping(AppConfig.TOKENS_ENDPOINT_DELETE_BY_ID)
    public Universal_DTO<String> deleteById(@RequestHeader("Request-Maker-Id") String requestMakerId, 
                                        @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                        @RequestHeader("id") String id
    ) {
        return tokensService.deleteTokenById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), Parse.toSha256(id));
    }

    // OTHER
    @GetMapping(AppConfig.TOKENS_ENDPOINT_APPROVE_ACCESS_TO_END_POINT)
    public Universal_DTO<Boolean> approveAccessToTheEndPoint(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String AUTH_CLEAR_KEY,
                                        @RequestHeader("id") String id,
                                        @RequestParam("endPoint") String endPoint
    ) {
        return tokensService.approveAccessToTheEndPoint(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), Parse.toSha256(id), endPoint);
    }    

}
