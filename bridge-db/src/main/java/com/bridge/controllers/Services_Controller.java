package com.bridge.controllers;

import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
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
    public UniversalResult_DTO<String> status() {
        return UniversalResult_DTO.success("[LOG] The collection [" + trustedServicesService.collectionName + "] is up.");
    }

    // READ
    @GetMapping(AppConfig.SERVICES_ENDPOINT_EXIST)
    public UniversalResult_DTO<Boolean> serviceExist(@RequestHeader("requestMakerId") String requestMakerId,
                                            @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                            @RequestParam("requestedServiceId") String requestedServiceId) {
        return trustedServicesService.serviceExist(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), requestedServiceId);
    }

    @GetMapping(AppConfig.SERVICES_ENDPOINT_GET_BY_ID)
    public UniversalResult_DTO<Service_Model> serviceFindById(@RequestHeader("requestMakerId") String requestMakerId,
                                                   @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                                   @RequestParam("requestedServiceId") String requestedServiceId) {
        return trustedServicesService.getServiceById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), requestedServiceId);
    }

    // WRITE
    @PostMapping(AppConfig.SERVICES_ENDPOINT_CREATE)
    public UniversalResult_DTO<String> serviceCreate(@RequestHeader("requestMakerId") String requestMakerId,
                              @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                              @RequestBody Service_Model newService) {
        return trustedServicesService.createService(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), newService);
    }

    @PutMapping(AppConfig.SERVICES_ENDPOINT_UPDATE)
    public UniversalResult_DTO<String> serviceUpdate(@RequestHeader("requestMakerId") String requestMakerId,
                              @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                              @RequestBody Service_Model serviceToUpdate) { 
        return trustedServicesService.updateService(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), serviceToUpdate);
    }

    // DELETE
    @DeleteMapping(AppConfig.SERVICES_ENDPOINT_DELETE_BY_ID)
    public UniversalResult_DTO<String> serviceDeleteById(@RequestHeader("requestMakerId") String requestMakerId,
                                  @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                  @RequestParam("serviceToDeleteById") String serviceToDeleteById) {
        return trustedServicesService.deleteById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), serviceToDeleteById);
    }
}