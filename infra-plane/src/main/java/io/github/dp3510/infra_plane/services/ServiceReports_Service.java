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
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.universal.UniversalScanCursor;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;

@Service
public class ServiceReports_Service {
    // VARIABLES
    private final ServiceReports_RepositoryImpl serviceReportsRepository;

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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName(), Permissions_Model.READ))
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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForActionInCollection(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName(), Permissions_Model.READ))
                return serviceReportsRepository.fetchById(id);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report by id", e);
        }

    }

    // WRITE
    public ProcessingResult<String> place(
        String requestMakerId, 
        String authHashKey, 
        ServiceReport_Model serviceReportToPlace
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName(), Permissions_Model.WRITE))
                return serviceReportsRepository.place(serviceReportToPlace);
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report", e);
        }
    }   
    public ProcessingResult<String> replaceById(
        String requestMakerId, 
        String authHashKey, 
        ServiceReport_Model serviceReportToReplace
    ) {
        try {
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName(), Permissions_Model.WRITE))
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
            MongoDBConfig mongoConfig = MongoDBModule.config();
            if (SecurityController.hasPermittionForManagementWrite(requestMakerId, authHashKey, mongoConfig.getInfrastructureDataBaseName(), mongoConfig.getServicesReportsCollectionName(), Permissions_Model.DELETE))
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
            
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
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
                Service_Model service = QuickEntitiesAccess.fetchService(requestMarketId);
                if (service == null)
                    return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");

                List<Report_Model> ownedServiceReports = service.getOwnedServiceReports();
                List<ServiceReport_Model> serviceReports = new ArrayList<>();

                if (ownedServiceReports != null) {
                    for (int i = 0; i < ownedServiceReports.size(); i++) {
                        ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(ownedServiceReports.get(i).getId());

                        if (serviceReport != null) {
                            if (serviceReport.getIsActive() && SecurityController.approveServiceReportOwnerShip(requestMarketId, ownedServiceReports.get(i).getId())) {
                                serviceReports.add(serviceReport);
                            }
                        }
                    }
                }
                return ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available service report list", serviceReports);
            }
            return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned service reports", e);
        }
    }

    // PAGINATED OWNED LIST (audit A3 / step st-23)
    // additive optional ?limit=&cursor= variant of fetchOwnedList; the
    // unpaginated method above is untouched so callers that send neither
    // parameter keep the exact legacy wire shape (a bare JSON array under
    // ProcessingResult.data). Pagination semantics — identical contract
    // to Configs_Service.fetchOwnedListPage:
    //  - limit bounds the OWNED-ID WINDOW scanned per page (a window of
    //    the service's ownedServiceReports id list after the cursor
    //    position), NOT the number of returned items — pages may be
    //    short or even empty while hasMore is still true because the
    //    ownership/isActive filter runs per entry inside the window;
    //  - limit absent -> the window runs to the end of the owned-id
    //    list, nextCursor is always null; limit present must be >= 1;
    //  - cursor absent/blank -> first page; malformed cursor -> clean
    //    error, never an exception;
    //  - nextCursor non-null iff hasMore; disjoint pages cover every
    //    owned-id entry exactly once while the owned list is stable;
    //    a mutated owned list degrades to an honest WARNING.
    public ProcessingResult<OwnedListPage> fetchOwnedListPage(
        String requestMakerId,
        String authHashKey,
        Integer limit,
        String cursor
    ) {
        try {
            if (!SecurityController.isServiceAuthorized(requestMakerId, authHashKey))
                return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");

            if (limit != null && limit < 1)
                return ProcessingResult.error(LogStatus.WARNING, "Variable [limit] must be a positive integer, got [" + limit + "].");

            Service_Model service = QuickEntitiesAccess.fetchService(requestMakerId);
            if (service == null)
                return ProcessingResult.error(LogStatus.SECURITY, "Access denied.");

            List<Report_Model> ownedServiceReports = service.getOwnedServiceReports();
            List<String> ownedReportIds = new ArrayList<>();
            if (ownedServiceReports != null) {
                for (int i = 0; i < ownedServiceReports.size(); i++) {
                    Report_Model reportRef = ownedServiceReports.get(i);
                    ownedReportIds.add(reportRef == null ? null : reportRef.getId());
                }
            }

            ProcessingResult<Integer> startResult = resolveOwnedListStart(ownedReportIds, cursor);
            if (!startResult.getSuccess())
                return ProcessingResult.error(startResult.getLogStatus(), startResult.getMessage());

            int start = startResult.getData();
            int end = ownedReportIds.size();
            if (limit != null)
                end = (int) Math.min((long) ownedReportIds.size(), (long) start + limit.longValue());

            List<ServiceReport_Model> serviceReports = new ArrayList<>();
            if (ownedServiceReports != null) {
                for (int i = start; i < end; i++) {
                    String reportId = ownedReportIds.get(i);
                    // id-less owned entries can never resolve to a report
                    // and must not fail the whole page
                    if (reportId == null || reportId.isEmpty())
                        continue;

                    ServiceReport_Model serviceReport = QuickEntitiesAccess.fetchServiceReport(reportId);

                    if (serviceReport != null) {
                        if (serviceReport.getIsActive() && SecurityController.approveServiceReportOwnerShip(requestMakerId, reportId)) {
                            serviceReports.add(serviceReport);
                        }
                    }
                }
            }

            boolean hasMore = end < ownedReportIds.size();
            String nextCursor = null;
            if (hasMore) {
                ProcessingResult<String> cursorResult = encodeOwnedListCursor(ownedReportIds, start, end);
                if (!cursorResult.getSuccess())
                    return ProcessingResult.error(cursorResult.getLogStatus(), cursorResult.getMessage());
                nextCursor = cursorResult.getData();
            }

            return ProcessingResult.success(LogStatus.INFO, "Successfully fetched owned available service report list page", new OwnedListPage(serviceReports, nextCursor, hasMore));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching owned service reports page", e);
        }
    }

    // CURSOR HELPERS — identical mechanics to Configs_Service: the
    // UniversalScanCursor Base64-url "<long>:<id>" codec is reused with
    // the long slot carrying the owned-id-list INDEX of the last consumed
    // entry (not a timestamp) and the id slot carrying that entry's id
    // for mutation-tolerant revalidation
    private static ProcessingResult<Integer> resolveOwnedListStart(
        List<String> ownedIds,
        String cursor
    ) {
        try {
            if (cursor == null || cursor.isBlank())
                return ProcessingResult.success(LogStatus.INFO, "No owned-list cursor given; starting at the first owned id.", 0);

            ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(cursor);
            if (!decodeResult.getSuccess())
                return ProcessingResult.error(decodeResult.getLogStatus(), decodeResult.getMessage());

            UniversalScanCursor decoded = decodeResult.getData();
            long index = decoded.getLastTimeUs();
            String id = decoded.getLastId();

            if (index >= 0 && index < ownedIds.size() && id.equals(ownedIds.get((int) index)))
                return ProcessingResult.success(LogStatus.INFO, "Owned-list cursor resolved at index [" + index + "].", (int) index + 1);

            int found = ownedIds.indexOf(id);
            if (found >= 0)
                return ProcessingResult.success(LogStatus.INFO, "Owned-list cursor anchor id found at index [" + found + "] after list mutation.", found + 1);

            return ProcessingResult.error(LogStatus.WARNING, "The pagination cursor does not match the current owned list; restart pagination from the first page.");
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving the owned-list cursor.", e);
        }
    }

    private static ProcessingResult<String> encodeOwnedListCursor(
        List<String> ownedIds,
        int windowStart,
        int windowEnd
    ) {
        try {
            int anchor = windowEnd - 1;
            while (anchor >= windowStart) {
                String id = ownedIds.get(anchor);
                if (id != null && !id.isEmpty())
                    break;
                anchor--;
            }

            if (anchor < windowStart)
                return ProcessingResult.error(LogStatus.WARNING, "Cannot continue owned-list pagination: no entry in the consumed window carries an id.");

            return UniversalScanCursor.encode(anchor, ownedIds.get(anchor));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while encoding the owned-list cursor.", e);
        }
    }

    // PAGE ENVELOPE — only used when at least one of ?limit=/?cursor= is
    // present; the unpaginated fetchOwnedList keeps returning the bare
    // List so existing consumers see no wire change
    public static class OwnedListPage {
        // VARIABLES
        private List<ServiceReport_Model> items;
        private String nextCursor;
        private boolean hasMore;

        // CONSTRUCTORS
        public OwnedListPage(
        ) {}

        public OwnedListPage(
            List<ServiceReport_Model> items,
            String nextCursor,
            boolean hasMore
        ) {
            this.items = items;
            this.nextCursor = nextCursor;
            this.hasMore = hasMore;
        }

        // GETTERS & SETTERS
        public List<ServiceReport_Model> getItems() { return this.items; }
        public void setItems(List<ServiceReport_Model> items) { this.items = items; }

        public String getNextCursor() { return this.nextCursor; }
        public void setNextCursor(String nextCursor) { this.nextCursor = nextCursor; }

        public boolean getHasMore() { return this.hasMore; }
        public void setHasMore(boolean hasMore) { this.hasMore = hasMore; }
    }

    public ProcessingResult<String> replaceContentOfOwnedById(
        String requestMakerId, 
        String authHashKey, 
        String id, 
        Map<String, Object> content
    ) {
        try {
            if (SecurityController.hasAccessForServiceReport(requestMakerId, authHashKey, id, Permissions_Model.WRITE)) {
                // the instance returned by QuickEntitiesAccess.fetchServiceReport
                // is the LIVE cached model shared by every thread — mutating it
                // before the write is a data race and poisons the cache when the
                // persistence fails, so the repository is asked for a fresh copy
                // (ServiceReports_RepositoryImpl.fetchById builds a new model
                // from the Document) and only that copy is mutated (F1)
                ProcessingResult<ServiceReport_Model> fetchResult = serviceReportsRepository.fetchById(id);
                if (!fetchResult.getSuccess())
                    return ProcessingResult.error(fetchResult.getLogStatus(), fetchResult.getMessage());
                if (fetchResult.getData() == null)
                    return ProcessingResult.error(LogStatus.WARNING, "Service report by id [" + id + "] doesn`t exist.");

                ServiceReport_Model serviceReportToReplace = fetchResult.getData();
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
