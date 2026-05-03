package com.bridge.controllers;

import org.bson.Document;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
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

    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_STATUS)
    public static Universal_DTO<String> status() {
        return Universal_DTO.success("[LOG] Controller of universal mapping is up.");
    }    
    
    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_EXIST)
    public static Universal_DTO<Boolean> exist(@RequestHeader("requestMakerId") String requestMakerId,
                                                @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                                @RequestParam("dataBase") String dataBase,
                                                @RequestParam("collection") String collection,
                                                @RequestParam("id") String id
    ) {
        return universalService.existData(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), dataBase, collection, id);
    }

    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_GET_BY_ID)
    public static Universal_DTO<Document> getById(@RequestHeader("requestMakerId") String requestMakerId,
                                                @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                                @RequestParam("dataBase") String dataBase,
                                                @RequestParam("collection") String collection,
                                                @RequestParam("id") String id
    ) {
        return universalService.getDataById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), dataBase, collection, id);
    }

    @GetMapping(AppConfig.UNIVERSAL_ENDPOINT_GET_ALL)
    public static Universal_DTO<List<Document>> getAll(@RequestHeader("requestMakerId") String requestMakerId,
                                                @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                                @RequestParam("dataBase") String dataBase,
                                                @RequestParam("collection") String collection
    ) {
        return universalService.getAllData(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), dataBase, collection);
    }
}
