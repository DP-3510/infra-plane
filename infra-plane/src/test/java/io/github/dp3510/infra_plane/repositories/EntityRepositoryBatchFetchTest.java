package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-15a batch fetch seam of the four entity repositories
// (performance-audit F5 / remediation P5): fetchByIds(List<String>)
// issues chunked Filters.in("_id", ...) reads sized by
// INFRA_PLANE_UNIVERSAL_BATCH_SIZE — N ids cost ⌈N/batch⌉ find calls
// instead of N sequential find().first() round-trips; ids that resolve
// to no document are simply absent from the result, and a null or empty
// id list is rejected before any Mongo call. All on the stateful
// WriteTestFakes in-memory collection (which decodes the $in filter),
// no live MongoDB required
public class EntityRepositoryBatchFetchTest {

    private static final String DATA_BASE = "infra-plane-batch-fetch-db";
    private static final int BATCH_SIZE = 2;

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
        ModuleManager.resetForTests();
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();

        // a tiny universal batch size keeps the chunked fetch multi-chunk
        // with a handful of ids
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, BATCH_SIZE));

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

    // TEARDOWN — the published MongoDBModule state and the registered
    // performance module are process-global, so both are restored;
    // the Saved* caches are emptied so no entity leaks into a sibling
    // test class
    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        SavedConfigs.deleteAll();
        SavedServices.deleteAll();
        SavedTokens.deleteAll();
        SavedServiceReports.deleteAll();
    }

    // TESTS — configs
    @Test
    public void configFetchByIdsChunksByBatchSize(
    ) {
        seedConfigs("cfg-1", "cfg-2", "cfg-3", "cfg-4", "cfg-5");

        ProcessingResult<List<Config_Model>> result =
            this.configsRepository.fetchByIds(ids("cfg-1", "cfg-2", "cfg-3", "cfg-4", "cfg-5"));

        assertTrue(result.getSuccess(), "fetchByIds must succeed: " + result.getMessage());
        assertEquals(5, result.getData().size());
        assertEquals(3, this.state.countCalls("find"),
            "5 ids / batch 2 -> 3 chunked find calls.");
        assertEquals(idSet(result.getData(), Config_Model::getId),
            Set.of("cfg-1", "cfg-2", "cfg-3", "cfg-4", "cfg-5"));
    }

    @Test
    public void configFetchByIdsSkipsMissingIds(
    ) {
        seedConfigs("cfg-a", "cfg-c");

        ProcessingResult<List<Config_Model>> result =
            this.configsRepository.fetchByIds(ids("cfg-a", "cfg-missing", "cfg-c"));

        assertTrue(result.getSuccess(), "fetchByIds must succeed: " + result.getMessage());
        assertEquals(2, result.getData().size(),
            "The missing id must be absent from the result, not an error.");
        assertEquals(Set.of("cfg-a", "cfg-c"), idSet(result.getData(), Config_Model::getId));
    }

    // TESTS — service reports
    @Test
    public void serviceReportFetchByIdsChunksByBatchSize(
    ) {
        seedServiceReports("rep-1", "rep-2", "rep-3");

        ProcessingResult<List<ServiceReport_Model>> result =
            this.serviceReportsRepository.fetchByIds(ids("rep-1", "rep-2", "rep-3"));

        assertTrue(result.getSuccess(), "fetchByIds must succeed: " + result.getMessage());
        assertEquals(3, result.getData().size());
        assertEquals(2, this.state.countCalls("find"),
            "3 ids / batch 2 -> 2 chunked find calls.");
        assertEquals(Set.of("rep-1", "rep-2", "rep-3"),
            idSet(result.getData(), ServiceReport_Model::getId));
    }

    // TESTS — tokens
    @Test
    public void tokenFetchByIdsChunksAndSkipsMissing(
    ) {
        seedTokens("tok-1", "tok-2", "tok-3", "tok-4");

        ProcessingResult<List<Token_Model>> result =
            this.tokensRepository.fetchByIds(ids("tok-1", "tok-absent", "tok-2", "tok-3", "tok-4"));

        assertTrue(result.getSuccess(), "fetchByIds must succeed: " + result.getMessage());
        assertEquals(4, result.getData().size());
        assertEquals(3, this.state.countCalls("find"),
            "5 ids / batch 2 -> 3 chunked find calls.");
        assertEquals(Set.of("tok-1", "tok-2", "tok-3", "tok-4"),
            idSet(result.getData(), Token_Model::getId));
    }

    // TESTS — services (the deepest document->model mapping — proves the
    // extracted toService path serves both fetchById and fetchByIds)
    @Test
    public void serviceFetchByIdsChunksByBatchSize(
    ) {
        seedServices("svc-1", "svc-2", "svc-3");

        ProcessingResult<List<Service_Model>> result =
            this.servicesRepository.fetchByIds(ids("svc-1", "svc-2", "svc-3"));

        assertTrue(result.getSuccess(), "fetchByIds must succeed: " + result.getMessage());
        assertEquals(3, result.getData().size());
        assertEquals(2, this.state.countCalls("find"),
            "3 ids / batch 2 -> 2 chunked find calls.");
        assertEquals(Set.of("svc-1", "svc-2", "svc-3"),
            idSet(result.getData(), Service_Model::getId));

        // the batch path must produce the same model shape fetchById
        // does — a nested-field regression in toService would surface
        // here as a null/missing member
        Service_Model single = this.servicesRepository.fetchById("svc-1").getData();
        Service_Model batched = result.getData().stream()
            .filter(service -> "svc-1".equals(service.getId())).findFirst().orElse(null);
        assertNotNull(batched);
        assertEquals(single.getAuthHashKey(), batched.getAuthHashKey());
        assertEquals(single.getOwnedConfigs(), batched.getOwnedConfigs());
        assertEquals(single.getOwnedTokens(), batched.getOwnedTokens());
        assertEquals(single.getDataBases(), batched.getDataBases());
    }

    // TESTS — input validation on every seam: a null or empty id list is
    // rejected before any collection find, exactly like the universal
    // fetchManyById contract
    @Test
    public void fetchByIdsRejectsNullAndEmptyOnAllRepos(
    ) {
        assertFetchByIdsRejected(this.configsRepository::fetchByIds);
        assertFetchByIdsRejected(this.servicesRepository::fetchByIds);
        assertFetchByIdsRejected(this.tokensRepository::fetchByIds);
        assertFetchByIdsRejected(this.serviceReportsRepository::fetchByIds);

        assertEquals(0, this.state.countCalls("find"),
            "A rejected id list must never reach Mongo.");
    }

    // TESTS — a single id still takes exactly one chunked find (the
    // batch seam is a strict generalization of fetchById's read shape)
    @Test
    public void fetchByIdsSingleIdIssuesOneFind(
    ) {
        seedConfigs("cfg-solo");

        ProcessingResult<List<Config_Model>> result =
            this.configsRepository.fetchByIds(ids("cfg-solo"));

        assertTrue(result.getSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(1, this.state.countCalls("find"));
    }

    // OTHER — seeding through the real place() path keeps the stored
    // documents byte-identical to what production writes
    private void seedConfigs(
        String... ids
    ) {
        for (String id : ids)
            assertTrue(this.configsRepository.place(configModel(id)).getSuccess());
    }

    private void seedServiceReports(
        String... ids
    ) {
        for (String id : ids)
            assertTrue(this.serviceReportsRepository.place(serviceReportModel(id)).getSuccess());
    }

    private void seedTokens(
        String... ids
    ) {
        for (String id : ids)
            assertTrue(this.tokensRepository.place(tokenModel(id)).getSuccess());
    }

    private void seedServices(
        String... ids
    ) {
        for (String id : ids)
            assertTrue(this.servicesRepository.place(serviceModel(id)).getSuccess());
    }

    private static List<String> ids(
        String... ids
    ) {
        return new ArrayList<>(Arrays.asList(ids));
    }

    private static <T> Set<String> idSet(
        List<T> models,
        java.util.function.Function<T, String> idExtractor
    ) {
        Set<String> ids = new HashSet<>();
        for (T model : models)
            ids.add(idExtractor.apply(model));
        return ids;
    }

    private static void assertFetchByIdsRejected(
        java.util.function.Function<List<String>, ProcessingResult<?>> call
    ) {
        ProcessingResult<?> nullResult = call.apply(null);
        assertFalse(nullResult.getSuccess(), "A null id list must be rejected.");
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<?> emptyResult = call.apply(new ArrayList<>());
        assertFalse(emptyResult.getSuccess(), "An empty id list must be rejected.");
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());
    }

    // OTHER — valid model builders (same shapes as
    // EntityRepositoryWriteHonestyTest)
    private static Config_Model configModel(
        String id
    ) {
        // content is seeded as a Document (a Map) — the in-memory fake
        // stores the placed value verbatim, and the read path casts it
        // back with get("content", Document.class); a plain HashMap
        // would ClassCastException where a real Mongo round-trip would
        // have produced a Document
        return new Config_Model(id, false,
            new ArrayList<>(), new Document());
    }

    private static ServiceReport_Model serviceReportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setOwners(new ArrayList<>());
        model.setContent(new Document());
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
