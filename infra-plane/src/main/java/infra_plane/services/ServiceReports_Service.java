package infra_plane.services;
// java
import java.util.Map;
import java.util.List;
// mvn
import org.springframework.stereotype.Service;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// owns
import infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import infra_plane.repositories.implementations.Services_RepositoryImpl;
import infra_plane.security.VerifyAccess;
import infra_plane.models.service.Permissions_Model;
import infra_plane.models.service.Service_Model;
import infra_plane.models.service_report.ServiceReport_Model;
import infra_plane.additional_modules.configs.MongoDBConfgurations;

@Service
public class ServiceReports_Service {
    // VARIABLES
    private final ServiceReports_RepositoryImpl serviceReportsRepository;
    private final Services_RepositoryImpl servicesRepository;

    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME;
    
    // CONSTRUCTORS
    public ServiceReports_Service(ServiceReports_RepositoryImpl serviceReportsRepository, Services_RepositoryImpl servicesRepository) {
        this.serviceReportsRepository = serviceReportsRepository;
        this.servicesRepository = servicesRepository;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);

            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return serviceReportsRepository.checkExistanceById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service report existance by id", e);
        }
    }

    public ProcessingResult<ServiceReport_Model> fetchById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult =
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);

            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog()); 
            
            return serviceReportsRepository.fetchById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }

    }

    public ProcessingResult<List<ServiceReport_Model>> fetchAll(String requestMakerId, String authHashKey) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult =
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.READ, dataBaseName, collectionName);

            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog()); 
            
            return serviceReportsRepository.fetchAll();
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all service reports", e);
        }

    }
    
    // WRITE
    public ProcessingResult place(String requestMakerId, String authHashKey, ServiceReport_Model serviceReportToPlace) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());
            
            return serviceReportsRepository.place(serviceReportToPlace);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report", e);
        }
    }   
    public ProcessingResult replaceById(String requestMakerId, String authHashKey, ServiceReport_Model serviceReportToReplace) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.WRITE, dataBaseName, collectionName);
            
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return serviceReportsRepository.replaceById(serviceReportToReplace);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service report by id", e);    
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = 
            VerifyAccess.withPermission(serviceResult.getData(), authHashKey, Permissions_Model.DELETE, dataBaseName, collectionName);

            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            return serviceReportsRepository.removeById(id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<ServiceReport_Model> fetchOwnedById(String requestMakerId, String authHashKey, String id) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult =
            VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);

            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            if (!serviceResult.getData().getOwnedServiceReports().contains(id))
                return ProcessingResult.error(LogStatus.WARNING, "Service report [" + id + "] is not signed as property of [" + requestMakerId + "].");

            ProcessingResult<ServiceReport_Model> serviceReportResult = serviceReportsRepository.fetchById(id);
            if (serviceReportResult.getSuccess()) {
                ServiceReport_Model serviceReport = serviceReportResult.getData();

                if (!serviceReport.getIsActive())
                    return ProcessingResult.error(LogStatus.WARNING, "Service report [" + id + "] is signed as innactive.");
                
                if (!serviceReport.getOwners().contains(requestMakerId))
                    return ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerId + "] is not signed as owner of [" + id + "] service report.");
                
            }

            return ProcessingResult.error(LogStatus.WARNING, "Requested service report [" + id + "], doesn`t exist.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned service report by id", e);
        }
    }

    public ProcessingResult replaceContentOfOwnedById(String requestMakerId, String authHashKey, String id, Map<String, Object> content) {
        try {
            ProcessingResult<Service_Model> serviceResult = servicesRepository.fetchById(requestMakerId);
            ProcessingResult securityResult = VerifyAccess.withOutPermission(serviceResult.getData(), authHashKey);
            
            if (!securityResult.getSuccess())
                return ProcessingResult.error(securityResult.getLog());

            if (!serviceResult.getData().getOwnedServiceReports().contains(id))
                return ProcessingResult.error(LogStatus.WARNING, "Service report [" + id + "] is not signed as property of [" + requestMakerId + "] service.");
            
            ProcessingResult<ServiceReport_Model> serviceReportResult = serviceReportsRepository.fetchById(id);
            
            if (!serviceReportResult.getSuccess())
                return ProcessingResult.error(serviceReportResult.getLog());

            if (!serviceReportResult.getData().getIsActive())
                return ProcessingResult.error(LogStatus.WARNING, "Service report [" + id + "] is signed as innactive.");
            
            if (!serviceReportResult.getData().getOwners().contains(requestMakerId))
                return ProcessingResult.error(LogStatus.WARNING, "Service [" + requestMakerId + "] is not signed as owner of [" + id + "] service report.");

            ServiceReport_Model serviceReportToReplace = serviceReportResult.getData();
            serviceReportToReplace.setContent(content);

            return serviceReportsRepository.replaceById(serviceReportToReplace);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing content of service report by id", e);
        }

    }
}
