package io.github.dp3510.infra_plane.repositories.interfaces;
// java
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;

public interface ServiceReports_RepositoryInt {
    // READ
    public ProcessingResult<Boolean> checkExistanceById(String id);
    public ProcessingResult<ServiceReport_Model> fetchById(String id);
    // WRITE
    public ProcessingResult<String> place(ServiceReport_Model serviceReport);
    public ProcessingResult<String> replaceById(ServiceReport_Model serviceReport);
    // DELETE
    public ProcessingResult<String> removeById(String id);
}
