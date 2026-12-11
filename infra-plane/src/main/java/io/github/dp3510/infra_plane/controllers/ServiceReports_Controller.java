package io.github.dp3510.infra_plane.controllers;
// java
import java.util.Map;
import java.util.List;
// mvn
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.Parse;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.services.ServiceReports_Service;

@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT + EndPointConfigurations.SERVICE_REPORTS_ROOT_END_POINT)
public class ServiceReports_Controller {
    // VARIABLES
    private ServiceReports_Service serviceReportsService;
    
    // CONSTRUCTORS
    public ServiceReports_Controller(ServiceReports_Service serviceReportsService) {
        this.serviceReportsService = serviceReportsService;
    }

    // READ
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_EXIST_BY_ID_END_POINT)
    public ProcessingResult<Boolean> checkExistanceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.checkExistanceById(requestMakerId, Parse.toSha256(authClearKey).getData(), id);
    }
    
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.fetchById(requestMakerId, Parse.toSha256(authClearKey).getData(), id);
    }
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_ALL_END_POINT)
    public ProcessingResult<List<ServiceReport_Model>> fetchAll(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return serviceReportsService.fetchAll(requestMakerId, Parse.toSha256(authClearKey).getData());
    }

    // WRITE
    @PostMapping(EndPointConfigurations.SERVICE_REPORTS_PLACE_END_POINT)
    public ProcessingResult place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToPlace
    ) {
        return serviceReportsService.place(requestMakerId, Parse.toSha256(authClearKey).getData(), serviceReportToPlace);
    }
    
    @PutMapping(EndPointConfigurations.SERVICE_REPORTS_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToReplace
    ) {
        return serviceReportsService.replaceById(requestMakerId, Parse.toSha256(authClearKey).getData(), serviceReportToReplace);
    }
    
    // DELETE
    @DeleteMapping(EndPointConfigurations.SERVICE_REPORTS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.removeById(requestMakerId, Parse.toSha256(authClearKey).getData(), id);
    }
    
    // OTHER
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_OWNED_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> fetchOwnedById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.fetchOwnedById(requestMakerId, Parse.toSha256(authClearKey).getData(), id);
    }

    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_OWNED_LIST_END_POINT)
    public ProcessingResult<List<ServiceReport_Model>> fetchOwnedList(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        return serviceReportsService.fetchOwnedList(requestMakerId, Parse.toSha256(authClearKey).getData());
    }

    @PutMapping(EndPointConfigurations.SERVICE_REPORTS_REPLACE_CONTENT_BY_ID_END_POINT)
    public ProcessingResult replaceOwnedContentById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id,
        @RequestBody Map<String, Object> content
    ) {
        return serviceReportsService.replaceContentOfOwnedById(requestMakerId, Parse.toSha256(authClearKey).getData(), id, content);
    }
}
