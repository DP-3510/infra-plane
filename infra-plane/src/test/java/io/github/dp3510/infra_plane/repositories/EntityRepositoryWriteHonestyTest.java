package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.HashMap;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-08 honest-atomic-write contract of the four entity
// repositories (concurrency-audit F4 / remediation C4): place relies on
// the unique _id index and maps DuplicateKeyException to WARNING instead
// of a find-then-insert TOCTOU; replaceById/removeById report WARNING on
// a 0-match driver result instead of false success; no write path issues
// a find() existence pre-check — all on the stateful WriteTestFakes
// in-memory collection, no live MongoDB required
public class EntityRepositoryWriteHonestyTest {

    private static final String DATA_BASE = "infra-plane-write-honesty-db";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;

    private Configs_RepositoryImpl configsRepository;
    private Services_RepositoryImpl servicesRepository;
    private Tokens_RepositoryImpl tokensRepository;
    private ServiceReports_RepositoryImpl serviceReportsRepository;

    // SETUP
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

        this.configsRepository = new Configs_RepositoryImpl(this.factory);
        this.servicesRepository = new Services_RepositoryImpl(this.factory);
        this.tokensRepository = new Tokens_RepositoryImpl(this.factory);
        this.serviceReportsRepository = new ServiceReports_RepositoryImpl(this.factory);
    }

    // TEARDOWN — the published MongoDBModule state is process-global,
    // so every test restores the captured snapshot; the Saved* caches
    // are emptied so no entity leaks into a sibling test class
    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        SavedConfigs.deleteAll();
        SavedServices.deleteAll();
        SavedTokens.deleteAll();
        SavedServiceReports.deleteAll();
    }

    // TESTS — configs
    @Test
    public void configPlaceHappyPathInsertsWithoutPreCheck(
    ) {
        Config_Model config = configModel("config-1");

        ProcessingResult<String> result = this.configsRepository.place(config);

        assertTrue(result.getSuccess(), "Place must succeed: " + result.getMessage());
        assertNotNull(this.state.get("config-1"), "The document must be stored.");
        assertEquals(0, this.state.countCalls("find"),
            "place must not issue a find() existence pre-check.");
        assertEquals(1, this.state.countCalls("insertOne"));
    }

    @Test
    public void configPlaceDuplicateMapsToWarning(
    ) {
        this.configsRepository.place(configModel("config-dup"));
        ProcessingResult<String> duplicate = this.configsRepository.place(configModel("config-dup"));

        assertFalse(duplicate.getSuccess(), "A duplicate place must not report success.");
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus(),
            "A duplicate place must surface WARNING, got: " + duplicate.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "place must rely on the unique _id index, not a find() pre-check.");
    }

    @Test
    public void configReplaceHappyPathAndMissingWarning(
    ) {
        this.configsRepository.place(configModel("config-rep"));

        Config_Model replacement = configModel("config-rep");
        replacement.setIsActive(true);
        ProcessingResult<String> replaced = this.configsRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "replaceById must not issue a find() existence pre-check.");

        ProcessingResult<String> missing = this.configsRepository.replaceById(configModel("config-absent"));

        assertFalse(missing.getSuccess(), "Replacing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, missing.getLogStatus(),
            "A 0-match replace must surface WARNING, got: " + missing.getMessage());
    }

    @Test
    public void configRemoveHappyPathAndMissingWarning(
    ) {
        this.configsRepository.place(configModel("config-del"));

        ProcessingResult<String> removed = this.configsRepository.removeById("config-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertNull(this.state.get("config-del"), "The document must be deleted.");
        assertEquals(0, this.state.countCalls("find"),
            "removeById must not issue a find() existence pre-check.");

        ProcessingResult<String> missing = this.configsRepository.removeById("config-absent");

        assertFalse(missing.getSuccess(), "Removing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, missing.getLogStatus(),
            "A 0-match remove must surface WARNING, got: " + missing.getMessage());
    }

    // TESTS — service reports
    @Test
    public void serviceReportPlaceDuplicateMapsToWarning(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("report-1"));
        ProcessingResult<String> duplicate = this.serviceReportsRepository.place(serviceReportModel("report-1"));

        assertFalse(duplicate.getSuccess(), "A duplicate place must not report success.");
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus(),
            "A duplicate place must surface WARNING, got: " + duplicate.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "place must rely on the unique _id index, not a find() pre-check.");
    }

    @Test
    public void serviceReportReplaceMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.serviceReportsRepository.replaceById(serviceReportModel("report-absent"));

        assertFalse(result.getSuccess(), "Replacing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match replace must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "replaceById must not issue a find() existence pre-check.");
    }

    @Test
    public void serviceReportRemoveMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.serviceReportsRepository.removeById("report-absent");

        assertFalse(result.getSuccess(), "Removing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match remove must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "removeById must not issue a find() existence pre-check.");
    }

    @Test
    public void serviceReportHappyPathsSucceed(
    ) {
        assertTrue(this.serviceReportsRepository.place(serviceReportModel("report-ok")).getSuccess());
        assertTrue(this.serviceReportsRepository.replaceById(serviceReportModel("report-ok")).getSuccess());

        ProcessingResult<String> removed = this.serviceReportsRepository.removeById("report-ok");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertNull(this.state.get("report-ok"));
    }

    // TESTS — tokens
    @Test
    public void tokenPlaceDuplicateMapsToWarning(
    ) {
        this.tokensRepository.place(tokenModel("token-1"));
        ProcessingResult<String> duplicate = this.tokensRepository.place(tokenModel("token-1"));

        assertFalse(duplicate.getSuccess(), "A duplicate place must not report success.");
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus(),
            "A duplicate place must surface WARNING, got: " + duplicate.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "place must rely on the unique _id index, not a find() pre-check.");
    }

    @Test
    public void tokenReplaceMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.tokensRepository.replaceById(tokenModel("token-absent"));

        assertFalse(result.getSuccess(), "Replacing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match replace must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "replaceById must not issue a find() existence pre-check.");
    }

    @Test
    public void tokenRemoveMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.tokensRepository.removeById("token-absent");

        assertFalse(result.getSuccess(), "Removing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match remove must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "removeById must not issue a find() existence pre-check.");
    }

    @Test
    public void tokenHappyPathsSucceed(
    ) {
        assertTrue(this.tokensRepository.place(tokenModel("token-ok")).getSuccess());
        assertTrue(this.tokensRepository.replaceById(tokenModel("token-ok")).getSuccess());

        ProcessingResult<String> removed = this.tokensRepository.removeById("token-ok");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertNull(this.state.get("token-ok"));
    }

    // TESTS — services
    @Test
    public void servicePlaceDuplicateMapsToWarning(
    ) {
        this.servicesRepository.place(serviceModel("service-1"));
        ProcessingResult<String> duplicate = this.servicesRepository.place(serviceModel("service-1"));

        assertFalse(duplicate.getSuccess(), "A duplicate place must not report success.");
        assertEquals(LogStatus.WARNING, duplicate.getLogStatus(),
            "A duplicate place must surface WARNING, got: " + duplicate.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "place must rely on the unique _id index, not a find() pre-check.");
    }

    @Test
    public void serviceReplaceMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.servicesRepository.replaceById(serviceModel("service-absent"));

        assertFalse(result.getSuccess(), "Replacing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match replace must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "replaceById must not issue a find() existence pre-check.");
    }

    @Test
    public void serviceRemoveMissingMapsToWarning(
    ) {
        ProcessingResult<String> result = this.servicesRepository.removeById("service-absent");

        assertFalse(result.getSuccess(), "Removing an absent id must not report success.");
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A 0-match remove must surface WARNING, got: " + result.getMessage());
        assertEquals(0, this.state.countCalls("find"),
            "removeById must not issue a find() existence pre-check.");
    }

    @Test
    public void serviceHappyPathsSucceed(
    ) {
        assertTrue(this.servicesRepository.place(serviceModel("service-ok")).getSuccess());
        assertTrue(this.servicesRepository.replaceById(serviceModel("service-ok")).getSuccess());

        ProcessingResult<String> removed = this.servicesRepository.removeById("service-ok");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertNull(this.state.get("service-ok"));
    }

    // OTHER — valid model builders (every field validate() requires is
    // non-null; the lists may stay empty)
    private static Config_Model configModel(
        String id
    ) {
        return new Config_Model(id, false,
            new ArrayList<>(), new HashMap<>());
    }

    private static ServiceReport_Model serviceReportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setOwners(new ArrayList<>());
        model.setContent(new HashMap<>());
        return model;
    }

    private static Token_Model tokenModel(
        String id
    ) {
        Token_Model model = new Token_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setOwners(new ArrayList<>());
        model.setAllowedServices(new HashMap<>());
        return model;
    }

    private static Service_Model serviceModel(
        String id
    ) {
        Service_Model model = new Service_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setAuthHashKey("test-auth-hash-key");
        model.setOwnedConfigs(new ArrayList<>());
        model.setOwnedServiceReports(new ArrayList<>());
        model.setOwnedTokens(new ArrayList<>());
        model.setDataBases(new ArrayList<>());
        return model;
    }
}
