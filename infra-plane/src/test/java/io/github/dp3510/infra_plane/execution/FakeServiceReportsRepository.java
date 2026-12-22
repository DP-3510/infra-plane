package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;

// in-memory ServiceReports_RepositoryInt for saved-entities adapter
// tests — fetchById resolves ids present in the backing map
public class FakeServiceReportsRepository implements ServiceReports_RepositoryInt {

    // VARIABLES
    private final Map<String, ServiceReport_Model> serviceReports = new HashMap<>();

    // CONSTRUCTORS
    public FakeServiceReportsRepository(

    ) {
    }

    // SERVICEREPORTS_REPOSITORY_INT
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            return ProcessingResult.success(LogStatus.INFO, "Checked service report existence [" + id + "].", this.serviceReports.containsKey(id));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service report existence.", e);
        }
    }

    @Override
    public ProcessingResult<ServiceReport_Model> fetchById(
        String id
    ) {
        try {
            ServiceReport_Model serviceReport = this.serviceReports.get(id);

            if (serviceReport == null)
                return ProcessingResult.error(LogStatus.WARNING, "Report [" + id + "] does not exist.");

            return ProcessingResult.success(LogStatus.INFO, "Report [" + id + "] fetched.", serviceReport);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service report.", e);
        }
    }

    @Override
    public ProcessingResult<List<ServiceReport_Model>> fetchByIds(
        List<String> ids
    ) {
        try {
            List<ServiceReport_Model> found = new ArrayList<>();

            if (ids != null) {
                for (String id : ids) {
                    ServiceReport_Model serviceReport = this.serviceReports.get(id);

                    if (serviceReport != null)
                        found.add(serviceReport);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Service reports fetched by ids.", found);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service reports by ids.", e);
        }
    }

    @Override
    public ProcessingResult<String> place(
        ServiceReport_Model serviceReport
    ) {
        try {
            if (serviceReport == null || serviceReport.getId() == null)
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

            this.serviceReports.put(serviceReport.getId(), serviceReport);
            return ProcessingResult.success(LogStatus.INFO, "Service report placed.", serviceReport.getId());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service report.", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        ServiceReport_Model serviceReport
    ) {
        return place(serviceReport);
    }

    @Override
    public ProcessingResult<String> removeById(
        String id
    ) {
        try {
            this.serviceReports.remove(id);
            return ProcessingResult.success(LogStatus.INFO, "Service report removed.", id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service report.", e);
        }
    }

    // TOOLS
    public void putServiceReport(
        String id
    ) {
        ServiceReport_Model serviceReport = new ServiceReport_Model();
        serviceReport.setId(id);
        this.serviceReports.put(id, serviceReport);
    }
}
