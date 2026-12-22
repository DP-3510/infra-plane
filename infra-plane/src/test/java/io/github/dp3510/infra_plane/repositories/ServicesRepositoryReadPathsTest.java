package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the Services_RepositoryImpl READ surface (st-35): write
// honesty/ordering, the fetchByIds batch seam and lazy resolution are
// pinned by EntityRepositoryWriteHonestyTest /
// EntityRepositoryCacheOrderingTest / EntityRepositoryBatchFetchTest /
// LazyCollectionResolutionTest — this file closes the remaining gaps:
// checkExistanceById presence/absence/argument rejection and fetchById
// happy/missing/argument rejection. NOTE the landed asymmetry: unlike
// the other three repositories, Services_RepositoryImpl.fetchById
// guards only id == null (an empty id falls through to the find and
// surfaces the missing-document WARNING) — the tests pin that exact
// behavior
public class ServicesRepositoryReadPathsTest {

    private static final String DATA_BASE = "infra-plane-services-read-db";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;
    private Services_RepositoryImpl repository;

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

        this.repository = new Services_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        SavedServices.deleteAll();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReturnsTrueForAStoredService(
    ) {
        assertTrue(this.repository.place(serviceModel("svc-present")).getSuccess());

        ProcessingResult<Boolean> result = this.repository.checkExistanceById("svc-present");

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());
    }

    @Test
    public void checkExistanceByIdReturnsFalseForAnAbsentService(
    ) {
        ProcessingResult<Boolean> result = this.repository.checkExistanceById("svc-absent");

        assertTrue(result.getSuccess());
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
        assertTrue(this.repository.place(serviceModel("svc-fetch")).getSuccess());

        ProcessingResult<Service_Model> result = this.repository.fetchById("svc-fetch");

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("svc-fetch", result.getData().getId());
        assertEquals(Boolean.TRUE, result.getData().getIsActive());
        assertEquals(AUTH_HASH, result.getData().getAuthHashKey());
    }

    @Test
    public void fetchByIdSurfacesWarningWhenTheServiceDoesNotExist(
    ) {
        ProcessingResult<Service_Model> result = this.repository.fetchById("svc-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdRejectsNullIdWithError(
    ) {
        ProcessingResult<Service_Model> result = this.repository.fetchById(null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    // landed asymmetry (pinned, not endorsed): fetchById guards only
    // id == null — an empty id reaches the find, misses, and surfaces
    // the missing-document WARNING instead of the argument ERROR the
    // other repositories return
    @Test
    public void fetchByIdTreatsAnEmptyIdAsAMissingDocument(
    ) {
        ProcessingResult<Service_Model> result = this.repository.fetchById("");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void readPathsPropagateAFailedCollectionResolution(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [services] does not exist."));

        ProcessingResult<Boolean> exist = this.repository.checkExistanceById("svc-x");
        assertFalse(exist.getSuccess());
        assertTrue(exist.getMessage().contains("services"));

        ProcessingResult<Service_Model> fetch = this.repository.fetchById("svc-x");
        assertFalse(fetch.getSuccess());
        assertTrue(fetch.getMessage().contains("services"));
    }

    // TOOLS
    private static Service_Model serviceModel(
        String id
    ) {
        Service_Model model = new Service_Model();
        model.setId(id);
        model.setAuthHashKey(AUTH_HASH);
        model.setIsActive(true);
        model.setOwnedConfigs(new ArrayList<>());
        model.setOwnedServiceReports(new ArrayList<>());
        model.setOwnedTokens(new ArrayList<>());
        model.setDataBases(new ArrayList<>());
        return model;
    }
}
