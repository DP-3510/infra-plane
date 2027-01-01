package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the Tokens_RepositoryImpl READ surface (st-35): write
// honesty/ordering, the fetchByIds batch seam and lazy resolution are
// pinned by EntityRepositoryWriteHonestyTest /
// EntityRepositoryCacheOrderingTest / EntityRepositoryBatchFetchTest /
// LazyCollectionResolutionTest — this file closes the remaining gaps:
// checkExistanceById presence/absence/argument rejection and fetchById
// happy/missing/argument rejection on the raw-_id convention (st-19).
// NOTE the landed asymmetry shared with Services_RepositoryImpl:
// fetchById guards only id == null — an empty id falls through to the
// find and surfaces the missing-document WARNING
public class TokensRepositoryReadPathsTest {

    private static final String DATA_BASE = "infra-plane-tokens-read-db";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;
    private Tokens_RepositoryImpl repository;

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

        this.repository = new Tokens_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        SavedTokens.deleteAll();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReturnsTrueForAStoredToken(
    ) {
        assertTrue(this.repository.place(tokenModel("tok-present")).getSuccess());

        ProcessingResult<Boolean> result = this.repository.checkExistanceById("tok-present");

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());
    }

    @Test
    public void checkExistanceByIdReturnsFalseForAnAbsentToken(
    ) {
        ProcessingResult<Boolean> result = this.repository.checkExistanceById("tok-absent");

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

    // TESTS — fetchById (raw _id — st-19)
    @Test
    public void fetchByIdMapsTheStoredDocumentToTheModelUnderTheRawId(
    ) {
        assertTrue(this.repository.place(tokenModel("tok-raw-id")).getSuccess());

        ProcessingResult<Token_Model> result = this.repository.fetchById("tok-raw-id");

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("tok-raw-id", result.getData().getId());
        assertEquals(Boolean.TRUE, result.getData().getIsActive());
    }

    @Test
    public void fetchByIdSurfacesWarningWhenTheTokenDoesNotExist(
    ) {
        ProcessingResult<Token_Model> result = this.repository.fetchById("tok-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdRejectsNullIdWithError(
    ) {
        ProcessingResult<Token_Model> result = this.repository.fetchById(null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
    }

    // landed asymmetry (pinned, not endorsed): fetchById guards only
    // id == null — an empty id reaches the find, misses, and surfaces
    // the missing-document WARNING instead of the argument ERROR the
    // configs/service-reports repositories return
    @Test
    public void fetchByIdTreatsAnEmptyIdAsAMissingDocument(
    ) {
        ProcessingResult<Token_Model> result = this.repository.fetchById("");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void readPathsPropagateAFailedCollectionResolution(
    ) {
        this.factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING, "Collection [tokens] does not exist."));

        ProcessingResult<Boolean> exist = this.repository.checkExistanceById("tok-x");
        assertFalse(exist.getSuccess());
        assertTrue(exist.getMessage().contains("tokens"));

        ProcessingResult<Token_Model> fetch = this.repository.fetchById("tok-x");
        assertFalse(fetch.getSuccess());
        assertTrue(fetch.getMessage().contains("tokens"));
    }

    // TOOLS
    private static Token_Model tokenModel(
        String id
    ) {
        Token_Model model = new Token_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        model.setAllowedServices(new HashMap<>());
        return model;
    }
}
