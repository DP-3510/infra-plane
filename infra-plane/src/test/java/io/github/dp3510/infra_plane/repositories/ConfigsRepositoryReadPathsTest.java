package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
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
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the Configs_RepositoryImpl READ surface (st-35): the write
// honesty/ordering contract is pinned by EntityRepositoryWriteHonestyTest
// and EntityRepositoryCacheOrderingTest, the fetchByIds batch seam by
// EntityRepositoryBatchFetchTest, and the lazy-resolution/factory-error
// legs by LazyCollectionResolutionTest — this file closes the remaining
// read-path gaps: checkExistanceById presence/absence/argument
// rejection and fetchById happy/missing/argument rejection round-trips
// through the WriteTestFakes in-memory collection
public class ConfigsRepositoryReadPathsTest {

    private static final String DATA_BASE = "infra-plane-configs-read-db";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;
    private Configs_RepositoryImpl repository;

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

        this.repository = new Configs_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        SavedConfigs.deleteAll();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReturnsTrueForAStoredConfig(
    ) {
        assertTrue(this.repository.place(configModel("cfg-present")).getSuccess());

        ProcessingResult<Boolean> result = this.repository.checkExistanceById("cfg-present");

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());
    }

    @Test
    public void checkExistanceByIdReturnsFalseForAnAbsentConfig(
    ) {
        ProcessingResult<Boolean> result = this.repository.checkExistanceById("cfg-absent");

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
        Config_Model placed = configModel("cfg-fetch");
        placed.getOwners().add("owner-1");
        assertTrue(this.repository.place(placed).getSuccess());

        ProcessingResult<Config_Model> result = this.repository.fetchById("cfg-fetch");

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("cfg-fetch", result.getData().getId());
        assertEquals(Boolean.TRUE, result.getData().getIsActive());
        assertEquals(List.of("owner-1"), result.getData().getOwners());
    }

    @Test
    public void fetchByIdSurfacesWarningWhenTheConfigDoesNotExist(
    ) {
        ProcessingResult<Config_Model> result = this.repository.fetchById("cfg-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdRejectsNullAndEmptyIdWithError(
    ) {
        ProcessingResult<Config_Model> nullResult = this.repository.fetchById(null);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<Config_Model> emptyResult = this.repository.fetchById("");
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());
    }

    @Test
    public void readPathsPropagateAFailedCollectionResolution(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [configs] does not exist."));

        ProcessingResult<Boolean> exist = this.repository.checkExistanceById("cfg-x");
        assertFalse(exist.getSuccess());
        assertTrue(exist.getMessage().contains("configs"),
            "The factory failure log must reach the caller: " + exist.getMessage());

        ProcessingResult<Config_Model> fetch = this.repository.fetchById("cfg-x");
        assertFalse(fetch.getSuccess());
        assertTrue(fetch.getMessage().contains("configs"));
    }

    // TESTS — write-path validation rejections are ERROR/WARNING, never
    // exceptions, and issue no driver call
    @Test
    public void placeRejectsAnInvalidModelBeforeAnyWrite(
    ) {
        Config_Model invalid = new Config_Model();
        invalid.setId(null);

        ProcessingResult<String> result = this.repository.place(invalid);

        assertFalse(result.getSuccess());
        assertEquals(0, this.state.countCalls("insertOne"));
    }

    // TOOLS
    private static Config_Model configModel(
        String id
    ) {
        Config_Model model = new Config_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        model.setContent(new Document("marker", "value"));
        return model;
    }
}
