package com.bridge.controllers;

import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.models.service.Service_Model;
import com.bridge.services.Services_Service;
import com.bridge.tools.Parse;

import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping(AppConfig.ROOT_ENDPOINT + AppConfig.SERVICES_ROOT_ENDPOINT)
public class Services_Controller {
    // VARIABLES
    private final Services_Service trustedServicesService;

    // CONSTRUCTORS
    public Services_Controller(Services_Service trustedServicesService) {
        this.trustedServicesService = trustedServicesService;
    }

    // STATUS
    @GetMapping(AppConfig.SERVICES_ENDPOINT_STATUS)
    public Universal_DTO<String> status() {
        return Universal_DTO.success("[LOG] The collection [" + trustedServicesService.collectionName + "] is up.");
    }

    // READ
    @GetMapping(AppConfig.SERVICES_ENDPOINT_EXIST)
    public Universal_DTO<Boolean> existById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                            @RequestHeader("Auth-Clear-Key") String authClearKey,
                                            @RequestParam("id") String id
    ) {
        return trustedServicesService.serviceExist(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    @GetMapping(AppConfig.SERVICES_ENDPOINT_GET_BY_ID)
    public Universal_DTO<Service_Model> serviceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                                   @RequestHeader("Auth-Clear-Key") String authClearKey,
                                                   @RequestParam("id") String id
    ) {
        return trustedServicesService.getServiceById(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    // WRITE
    @PostMapping(AppConfig.SERVICES_ENDPOINT_CREATE)
    public Universal_DTO<String> save(@RequestHeader("Request-Maker-Id") String requestMakerId,
                              @RequestHeader("Auth-Clear-Key") String authClearKey,
                              @RequestBody Service_Model serviceToSave
    ) {
        return trustedServicesService.saveService(requestMakerId, Parse.toSha256(authClearKey), serviceToSave);
    }

    @PutMapping(AppConfig.SERVICES_ENDPOINT_UPDATE)
    public Universal_DTO<String> updateById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                              @RequestHeader("Auth-Clear-Key") String authClearKey,
                              @RequestBody Service_Model serviceToUpdate
    ) { 
        return trustedServicesService.updateService(requestMakerId, Parse.toSha256(authClearKey), serviceToUpdate);
    }

    // DELETE
    @DeleteMapping(AppConfig.SERVICES_ENDPOINT_DELETE_BY_ID)
    public Universal_DTO<String> deleteById(@RequestHeader("Request-Maker-Id") String requestMakerId,
                                  @RequestHeader("Auth-Clear-Key") String authClearKey,
                                  @RequestParam("id") String id
    ) {
        return trustedServicesService.deleteById(requestMakerId, Parse.toSha256(authClearKey), id);
    }
}