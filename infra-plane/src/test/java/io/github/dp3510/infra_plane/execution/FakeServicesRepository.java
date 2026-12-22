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
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;

// in-memory Services_RepositoryInt for saved-entities adapter tests —
// fetchById resolves ids present in the backing map
public class FakeServicesRepository implements Services_RepositoryInt {

    // VARIABLES
    private final Map<String, Service_Model> services = new HashMap<>();

    // CONSTRUCTORS
    public FakeServicesRepository(

    ) {
    }

    // SERVICES_REPOSITORY_INT
    @Override
    public ProcessingResult<Boolean> checkExistanceById(
        String id
    ) {
        try {
            return ProcessingResult.success(LogStatus.INFO, "Checked service existence [" + id + "].", this.services.containsKey(id));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking service existence.", e);
        }
    }

    @Override
    public ProcessingResult<Service_Model> fetchById(
        String id
    ) {
        try {
            Service_Model service = this.services.get(id);

            if (service == null)
                return ProcessingResult.error(LogStatus.WARNING, "Service [" + id + "] does not exist.");

            return ProcessingResult.success(LogStatus.INFO, "Service [" + id + "] fetched.", service);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching service.", e);
        }
    }

    @Override
    public ProcessingResult<List<Service_Model>> fetchByIds(
        List<String> ids
    ) {
        try {
            List<Service_Model> found = new ArrayList<>();

            if (ids != null) {
                for (String id : ids) {
                    Service_Model service = this.services.get(id);

                    if (service != null)
                        found.add(service);
                }
            }

            return ProcessingResult.success(LogStatus.INFO, "Services fetched by ids.", found);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching services by ids.", e);
        }
    }

    @Override
    public ProcessingResult<String> place(
        Service_Model service
    ) {
        try {
            if (service == null || service.getId() == null)
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

            this.services.put(service.getId(), service);
            return ProcessingResult.success(LogStatus.INFO, "Service placed.", service.getId());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while placing service.", e);
        }
    }

    @Override
    public ProcessingResult<String> replaceById(
        Service_Model service
    ) {
        return place(service);
    }

    @Override
    public ProcessingResult<String> removeById(
        String id
    ) {
        try {
            this.services.remove(id);
            return ProcessingResult.success(LogStatus.INFO, "Service removed.", id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while removing service.", e);
        }
    }

    // TOOLS
    public void putService(
        String id
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        this.services.put(id, service);
    }
}
