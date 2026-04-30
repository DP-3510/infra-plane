package com.bridge.controllers;


import com.bridge.configs.AppConfig;
import com.bridge.dto.UniversalResult_DTO;
import com.bridge.models.config.ServicesConfigs_Model;
import com.bridge.services.ServicesConfigs_Service;
import com.bridge.tools.Parse;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(AppConfig.ROOT_ENDPOINT + AppConfig.CONFIGS_ROOT_ENDPOINT)
public class ServicesConfigs_Controller {
    // VARIABLES
    private final ServicesConfigs_Service serviceConfigsService;

    // CONSTRUCTORS
    public ServicesConfigs_Controller(ServicesConfigs_Service serviceConfigsService) {
        this.serviceConfigsService = serviceConfigsService;
    }

    // STATUS
    @GetMapping(AppConfig.CONFIGS_ENDPOINT_STATUS)
    public UniversalResult_DTO<String> status() {
        return UniversalResult_DTO.success("[LOG] The collection [" + serviceConfigsService.collectionName + "] is up.");
    }

    // READ
    @GetMapping(AppConfig.CONFIGS_ENDPOINT_EXIST)
    public UniversalResult_DTO<Boolean> configExist(@RequestHeader("requestMakerId") String requestMakerId,
                               @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                               @RequestParam("requestedConfigId") String requestedConfigId) {
        return serviceConfigsService.configExist(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), requestedConfigId);
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_BY_ID)
    public UniversalResult_DTO<ServicesConfigs_Model> configFindById(@RequestHeader("requestMakerId") String requestMakerId,
                                              @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                              @RequestParam("requestedConfigId") String requestedConfigId) {
        return serviceConfigsService.getConfigById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), requestedConfigId);
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_ALL)
    public UniversalResult_DTO<List<ServicesConfigs_Model>> configs(@RequestHeader("requestMakerId") String requestMakerId,
                                               @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY) {
        return serviceConfigsService.getAllConfigs(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY));
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_OWNED)
    public UniversalResult_DTO<List<ServicesConfigs_Model>> ownedConfigs(@RequestHeader("requestMakerId") String requestMakerId,
                                                                         @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY) {
        return serviceConfigsService.getOwnedConfigs(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY));
    }

    // WRITE
    @PostMapping(AppConfig.CONFIGS_ENDPOINT_CREATE)
    public UniversalResult_DTO<String> createConfig(@RequestHeader("requestMakerId") String requestMakerId,
                             @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                             @RequestBody ServicesConfigs_Model newConfig) {
        return serviceConfigsService.createConfig(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), newConfig);
    }

    @PutMapping(AppConfig.CONFIGS_ENDPOINT_UPDATE)
    public UniversalResult_DTO<String> updateConfig(@RequestHeader("requestMakerId") String requestMakerId,
                             @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                             @RequestBody ServicesConfigs_Model configToUpdate) {
        return serviceConfigsService.updateConfig(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), configToUpdate);
    }

    // DELETE
    @DeleteMapping(AppConfig.CONFIGS_ENDPOINT_DELETE_BY_ID)
    public UniversalResult_DTO<String> configDeleteById(@RequestHeader("requestMakerId") String requestMakerId,
                                 @RequestHeader("AUTH_CLEAR_KEY") String AUTH_CLEAR_KEY,
                                 @RequestParam("configId") String configToDeleteById) {
        return serviceConfigsService.deleteConfigById(requestMakerId, Parse.toSha256(AUTH_CLEAR_KEY), configToDeleteById);
    }
}
