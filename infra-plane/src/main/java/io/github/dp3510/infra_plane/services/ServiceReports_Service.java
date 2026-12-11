package io.github.dp3510.infra_plane.services;
// java
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
// mvn
import org.springframework.stereotype.Service;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// owns
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

@Service
public class ServiceReports_Service {
    // VARIABLES
    private final ServiceReports_RepositoryImpl serviceReportsRepository;
    
    public final String dataBaseName = MongoDBConfgurations.INFRASTRUCTURE_DATA_BASE_NAME;
    public final String collectionName = MongoDBConfgurations.SERVICES_REPORTS_COLLECTION_NAME;
    
    // CONSTRUCTORS
    public ServiceReports_Service(
        ServiceReports_RepositoryImpl serviceReportsRepository
    ) {
        this.serviceReportsRepository = serviceReportsRepository;
    }

    // READ
    public ProcessingResult<Boolean> checkExistanceById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return serviceReportsRepository.checkExistanceById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service report existance by id", e);
        }
    }

    public ProcessingResult<ServiceReport_Model> fetchById(
        String requestMakerId, 
        String authHashKey,
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return serviceReportsRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }

    }

    public ProcessingResult<List<ServiceReport_Model>> fetchAll(
        String requestMakerId, 
        String authHashKey
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.READ))
                return serviceReportsRepository.fetchAll();
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching all service reports", e);
        }

    }
    
    // WRITE
    public ProcessingResult place(
        String requestMakerId, 
        String authHashKey, 
        ServiceReport_Model serviceReportToPlace
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return serviceReportsRepository.place(serviceReportToPlace);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report", e);
        }
    }   
    public ProcessingResult replaceById(
        String requestMakerId, 
        String authHashKey, 
        ServiceReport_Model serviceReportToReplace
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.WRITE))
                return serviceReportsRepository.replaceById(serviceReportToReplace);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing service report by id", e);    
        }
    }

    // DELETE
    public ProcessingResult<String> removeById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, Permissions_Model.DELETE))
                return serviceReportsRepository.removeById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report by id", e);
        }
    }
    
    // OTHER
    public ProcessingResult<ServiceReport_Model> fetchOwnedById(
        String requestMakerId, 
        String authHashKey, 
        String id
    ) {
        try {
            if (SecurityController.hasAccessForServiceReport(requestMakerId, authHashKey, id, Permissions_Model.READ))
                return serviceReportsRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.WARNING, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned service report by id", e);
        }
    }

    public ProcessingResult<List<ServiceReport_Model>> fetchOwnedList(
        String requestMarketId, 
        String authHashKey
    ) {
        try {
            if (SecurityController.isServiceAuthorized(requestMarketId, authHashKey)) {
                List<Report_Model> ownedServiceReports = QuickEntitiesAccess.fetchService(requestMarketId).getOwnedServiceReports();
                List<ServiceReport_Model> serviceReports = new ArrayList<>();

                for (int i = 0; i < ownedServiceReports.size(); i++) {
                    ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(ownedServiceReports.get(i).getId());
                    
                    if (serviceReport != null) {
                        if (serviceReport.getIsActive() && SecurityController.approveServiceReportOwnerShip(requestMarketId, ownedServiceReports.get(i).getId())) {
                            serviceReports.add(serviceReport);
                        }
                    }
                }
            }
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned service reports", e);
        }
    }

    public ProcessingResult replaceContentOfOwnedById(
        String requestMakerId, 
        String authHashKey, 
        String id, 
        Map<String, Object> content
    ) {
        try {
            if (SecurityController.hasAccessForServiceReport(requestMakerId, authHashKey, id, Permissions_Model.WRITE)) {
                ServiceReport_Model serviceReportToReplace = QuickEntitiesAccess.fetchServiceReport(id);
                serviceReportToReplace.setContent(content);
                return serviceReportsRepository.replaceById(serviceReportToReplace);
            }

            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while replacing content of service report by id", e);
        }

    }
}
