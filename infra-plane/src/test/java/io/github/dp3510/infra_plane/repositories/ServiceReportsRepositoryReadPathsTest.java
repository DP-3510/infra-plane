package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ServiceReports_RepositoryImpl READ surface (st-35): write
// honesty/ordering, the fetchByIds batch seam and lazy resolution are
// pinned by EntityRepositoryWriteHonestyTest /
// EntityRepositoryCacheOrderingTest / EntityRepositoryBatchFetchTest /
// LazyCollectionResolutionTest — this file closes the remaining gaps:
// checkExistanceById presence/absence/argument rejection and fetchById
// happy/missing/argument rejection round-trips through the
// WriteTestFakes in-memory collection
public class ServiceReportsRepositoryReadPathsTest {

    private static final String DATA_BASE = "infra-plane-reports-read-db";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;
    private ServiceReports_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            DATA_BASE, "services", "configs", "service-reports", "tokens",
            true);

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));

        this.repository = new ServiceReports_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        SavedServiceReports.deleteAll();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReturnsTrueForAStoredReport(
    ) {
        assertTrue(this.repository.place(reportModel("rep-present")).getSuccess());

        ProcessingResult<Boolean> result = this.repository.checkExistanceById("rep-present");

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());
    }

    // landed asymmetry (pinned, not endorsed): unlike the other three
    // entity repositories, ServiceReports_RepositoryImpl.
    // checkExistanceById answers an absent id with
    // ProcessingResult.error(INFO, ..., false) — a FAILED result whose
    // data is false — where configs/services/tokens return
    // success(INFO, ..., false)
    @Test
    public void checkExistanceByIdReportsAnAbsentReportAsFailedResultWithFalseData(
    ) {
        ProcessingResult<Boolean> result = this.repository.checkExistanceById("rep-absent");

        assertFalse(result.getSuccess(),
            "The reports repository surfaces an absent id as a failed result (landed asymmetry).");
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void checkExistanceByIdRejectsNullAndEmptyIdWithError(
    ) {
        ProcessingResult<Boolean> nullResult = this.repository.checkExistanceById(null);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<Boolean> emptyResult = this.repository.checkExistanceById("");
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());
    }

    // TESTS — fetchById
    @Test
    public void fetchByIdMapsTheStoredDocumentToTheModel(
    ) {
        ServiceReport_Model placed = reportModel("rep-fetch");
        placed.getOwners().add("owner-1");
        assertTrue(this.repository.place(placed).getSuccess());

        ProcessingResult<ServiceReport_Model> result = this.repository.fetchById("rep-fetch");

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("rep-fetch", result.getData().getId());
        assertEquals(Boolean.TRUE, result.getData().getIsActive());
        assertEquals(List.of("owner-1"), result.getData().getOwners());
    }

    @Test
    public void fetchByIdSurfacesWarningWhenTheReportDoesNotExist(
    ) {
        ProcessingResult<ServiceReport_Model> result = this.repository.fetchById("rep-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdRejectsNullAndEmptyIdWithError(
    ) {
        ProcessingResult<ServiceReport_Model> nullResult = this.repository.fetchById(null);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<ServiceReport_Model> emptyResult = this.repository.fetchById("");
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());
    }

    @Test
    public void readPathsPropagateAFailedCollectionResolution(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [service-reports] does not exist."));

        ProcessingResult<Boolean> exist = this.repository.checkExistanceById("rep-x");
        assertFalse(exist.getSuccess());
        assertTrue(exist.getMessage().contains("service-reports"));

        ProcessingResult<ServiceReport_Model> fetch = this.repository.fetchById("rep-x");
        assertFalse(fetch.getSuccess());
        assertTrue(fetch.getMessage().contains("service-reports"));
    }

    // TOOLS
    private static ServiceReport_Model reportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        // content must be a Document: fetchById decodes it via
        // Document.get("content", Document.class)
        model.setContent(new Document("marker", "value"));
        return model;
    }
}
