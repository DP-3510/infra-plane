package com.bridge.controllers;

import org.bson.Document;
import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.services.Universal_Service;
import com.bridge.tools.Parse;

@RestController
@RequestMapping(AppConfig.ROOT_ENDPOINT + AppConfig.UNIVERSAL_ROOT_ENDPOINT)
public class Universal_Controller { // TEMPORALLY NO SECURE LAYERS
    // VARIABLES
    private static Universal_Service universalService;

    public Universal_Controller(Universal_Service universalService) {
        this.universalService = universalService;
    }
    
    // STATUS
    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_STATUS)
    public static Universal_DTO<String> status() {
        return Universal_DTO.success("[LOG] Controller of universal mapping is up.");
    }    
    
    // READ
    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_EXIST)
    public static Universal_DTO<Boolean> exist(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                                @RequestHeader("Auth-Clear-Key") String authClearKey,
                                                @RequestParam("dataBaseName") String dataBaseName,
                                                @RequestParam("collectionName") String collectionName,
                                                @RequestParam("id") String id
    ) {
        return universalService.existData(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName, id);
    }

    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_GET_BY_ID)
    public static Universal_DTO<Document> getById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                                @RequestHeader("Auth-Clear-Key") String authClearKey,
                                                @RequestParam("dataBaseName") String dataBaseName,
                                                @RequestParam("collectionName") String collectionName,
                                                @RequestParam("id") String id
    ) {
        return universalService.getDataById(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName, id);
    }

    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_GET_ALL)
    public static Universal_DTO<List<Document>> getAll(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                                @RequestHeader("Auth-Clear-Key") String authClearKey,
                                                @RequestParam("dataBaseName") String dataBaseName,
                                                @RequestParam("collectionName") String collectionName
    ) {
        return universalService.getAllData(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName);
    }

    // WRITE
    @PostMapping(AppConfig.UNIVERSAL_ENDPOINT_ADD_DATA)
    public static Universal_DTO<String> saveData(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String authClearKey,
                                        @RequestParam("dataBaseName") String dataBaseName,
                                        @RequestParam("collectionName") String collectionName,
                                        @RequestBody Document data
    ) {
        return universalService.saveData(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName, data);
    }

    @PostMapping(AppConfig.UNIVERSAL_ENDPOINT_UPDATE_DATA)
    public static Universal_DTO<String> updateData(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String authClearKey,
                                        @RequestParam("dataBaseName") String dataBaseName,
                                        @RequestParam("collectionName") String collectionName,
                                        @RequestBody Document data
    ) {
        return universalService.updateData(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName, data);
    }
    // DELETE
    @DeleteMapping(AppConfig.UNIVERSAL_ENDPOINT_DELETE_BY_ID)
    public static Universal_DTO<String> deleteDataById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                        @RequestHeader("Auth-Clear-Key") String authClearKey,
                                        @RequestParam("dataBaseName") String dataBaseName,
                                        @RequestParam("collectionName") String collectionName,
                                        @RequestParam("id") String id) {
        
        return universalService.deleteDataById(requestMakerId, Parse.toSha256(authClearKey), dataBaseName, collectionName, id);
    }

}
