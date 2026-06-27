package bridge_db.controllers;
// java
import java.util.Map;
// spring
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
import core.tools.debugging.ProcessingResult;
import core.tools.Parse_Tools;
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.models.service_report.ServiceReport_Model;
import bridge_db.services.ServiceReports_Service;

@RestController
@RequestMapping(EndPoints_Configurations.ROOT_ENDPOINT + EndPoints_Configurations.SERVICE_REPORTS_ROOT_END_POINT)
public class ServiceReports_Controller {
    // VARIABLES
    private ServiceReports_Service serviceReportsService;
    
    // CONSTRUCTORS
    public ServiceReports_Controller(ServiceReports_Service serviceReportsService) {
        this.serviceReportsService = serviceReportsService;
    }

    // READ
    @GetMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_EXIST_BY_ID)
    public ProcessingResult<Boolean> checkExistanceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.checkExistanceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }
    
    @GetMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_GET_BY_ID)
    public ProcessingResult<ServiceReport_Model> fetchById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }

    // WRITE
    @PostMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_PLACE)
    public ProcessingResult place(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToPlace
    ) {
        return serviceReportsService.place(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), serviceReportToPlace);
    }
    
    @PutMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_REPLACE_BY_ID)
    public ProcessingResult<ServiceReport_Model> replaceById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody ServiceReport_Model serviceReportToReplace
    ) {
        return serviceReportsService.replaceById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), serviceReportToReplace);
    }
    
    // DELETE
    @DeleteMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_REMOVE_BY_ID)
    public ProcessingResult<ServiceReport_Model> removeById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.fetchById(requestMakerId, Parse_Tools.toSha256(authClearKey).getData(), id);
    }
    
    // OTHER
    @GetMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_GET_OWNED_BY_ID)
    public ProcessingResult<ServiceReport_Model> fetchOwnedById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestParam("id") String id
    ) {
        return serviceReportsService.fetchOwnedById(requestMakerId, authClearKey, id);
    }

    @PutMapping(EndPoints_Configurations.SERVICE_REPORTS_END_POINT_REPLACE_CONTENT_BY_ID)
    public ProcessingResult replaceOwnedContentById(@RequestHeader("Request-Maker-Id") String requestMakerId,
        @RequestHeader("Auth-Clear-Key") String authClearKey,
        @RequestBody Map<String, Object> content
    ) {
        return serviceReportsService.replaceContentOfOwnedById(requestMakerId, authClearKey, requestMakerId, content);
    }
}
