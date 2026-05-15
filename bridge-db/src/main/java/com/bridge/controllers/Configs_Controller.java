package com.bridge.controllers;


import com.bridge.configs.AppConfig;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.models.config.Config_Model;
import com.bridge.services.Configs_Service;
import com.bridge.tools.Parse;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(AppConfig.ROOT_ENDPOINT + AppConfig.CONFIGS_ROOT_ENDPOINT)
public class Configs_Controller {
    // VARIABLES
    private final Configs_Service configsService;

    // CONSTRUCTORS
    public Configs_Controller(Configs_Service configsService) {
        this.configsService = configsService;
    }

    // STATUS
    @GetMapping(AppConfig.CONFIGS_ENDPOINT_STATUS)
    public Universal_DTO<String> status() {
        return Universal_DTO.success(LogStatus.INFO, "The collection [" + configsService.collectionName + "] is up.");
    }

    // READ
    @GetMapping(AppConfig.CONFIGS_ENDPOINT_EXIST)
    public Universal_DTO<Boolean> existById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.configExist(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_BY_ID)
    public Universal_DTO<Config_Model> configFindById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.getConfigById(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_ALL)
    public Universal_DTO<List<Config_Model>> configs(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return configsService.getAllConfigs(requestMakerId, Parse.toSha256(authClearKey));
    }

    // WRITE
    @PostMapping(AppConfig.CONFIGS_ENDPOINT_CREATE)
    public Universal_DTO<String> createConfig(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToSave
    ) {
        return configsService.createConfig(requestMakerId, Parse.toSha256(authClearKey), configToSave);
    }

    @PutMapping(AppConfig.CONFIGS_ENDPOINT_UPDATE)
    public Universal_DTO<String> updateConfig(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Config_Model configToUpdate
    ) {
        return configsService.updateConfig(requestMakerId, Parse.toSha256(authClearKey), configToUpdate);
    }

    // DELETE
    @DeleteMapping(AppConfig.CONFIGS_ENDPOINT_DELETE_BY_ID)
    public Universal_DTO<String> configDeleteById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.deleteConfigById(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    // OTHER
    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_OWNED_BY_ID)
    public Universal_DTO<Config_Model> ownedConfigById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return configsService.getOwnedConfigById(requestMakerId, Parse.toSha256(authClearKey), id);
    }

    @GetMapping(AppConfig.CONFIGS_ENDPOINT_GET_OWNED)
    public Universal_DTO<List<Config_Model>> ownedConfigs(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return configsService.getOwnedConfigs(requestMakerId, Parse.toSha256(authClearKey));
    }
}
