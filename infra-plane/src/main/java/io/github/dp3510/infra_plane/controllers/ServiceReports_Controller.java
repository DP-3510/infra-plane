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
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.services.ServiceReports_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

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
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.checkExistanceById(requestMakerId, authHashResult.getData(), id);
    }
    
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> fetchById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.fetchById(requestMakerId, authHashResult.getData(), id);
    }
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_ALL_END_POINT)
    public ProcessingResult<List<ServiceReport_Model>> fetchAll(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.fetchAll(requestMakerId, authHashResult.getData());
    }
    // WRITE
    @PostMapping(EndPointConfigurations.SERVICE_REPORTS_PLACE_END_POINT)
    public ProcessingResult place(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToPlace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.place(requestMakerId, authHashResult.getData(), serviceReportToPlace);
    }
    
    @PutMapping(EndPointConfigurations.SERVICE_REPORTS_REPLACE_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> replaceById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToReplace
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.replaceById(requestMakerId, authHashResult.getData(), serviceReportToReplace);
    }
    
    // DELETE
    @DeleteMapping(EndPointConfigurations.SERVICE_REPORTS_REMOVE_BY_ID_END_POINT)
    public ProcessingResult<String> removeById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.removeById(requestMakerId, authHashResult.getData(), id);
    }
    
    // OTHER
    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_OWNED_BY_ID_END_POINT)
    public ProcessingResult<ServiceReport_Model> fetchOwnedById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.fetchOwnedById(requestMakerId, authHashResult.getData(), id);
    }

    @GetMapping(EndPointConfigurations.SERVICE_REPORTS_FETCH_OWNED_LIST_END_POINT)
    public ProcessingResult<List<ServiceReport_Model>> fetchOwnedList(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.fetchOwnedList(requestMakerId, authHashResult.getData());
    }

    @PutMapping(EndPointConfigurations.SERVICE_REPORTS_REPLACE_CONTENT_BY_ID_END_POINT)
    public ProcessingResult replaceOwnedContentById(
        @RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id,
        @RequestBody Map<String, Object> content
    ) {
        ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
        if (!authHashResult.getSuccess())
            return ProcessingResult.error(authHashResult.getLog());

        return serviceReportsService.replaceContentOfOwnedById(requestMakerId, authHashResult.getData(), id, content);
    }
}
