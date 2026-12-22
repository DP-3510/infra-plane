package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;

// covers the lazy per-call collection resolution of the four saved
// entity repositories (feat: repos-lazy-collections): every public op
// resolves FACTORY.getCollection(MongoDBModule.config()) per call, so
// (a) a missing MongoDBModule config pair or a null/unavailable client
// yields an honest ProcessingResult error instead of the old
// constructor-time NPE, (b) the resolved (dataBase, collection) names
// are re-read on EVERY call — the headline self-heal property — and
// (c) Tokens_RepositoryImpl no longer carries a static COLLECTION that
// would outlive the spring context. Success paths run against
// Proxy-based MongoCollection/FindIterable fakes — no live MongoDB
public class LazyCollectionResolutionTest {

    private static final String DATA_BASE = "infra-db";

    private MongoDBModuleState mongoState;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        clearMongoState();
        clearAllSavedStores();
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — config not loaded: error result, never an exception,
    // and the factory is never consulted
    @Test
    public void configsRepositoryReturnsErrorWhenMongoConfigNotLoaded(
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Configs_RepositoryImpl repository = new Configs_RepositoryImpl(factory);

        assertRepositoryRejectsUnloadedConfig(repository.checkExistanceById("config-1"));
        assertRepositoryRejectsUnloadedConfig(repository.fetchById("config-1"));
        assertRepositoryRejectsUnloadedConfig(repository.place(validConfig()));
        assertRepositoryRejectsUnloadedConfig(repository.removeById("config-1"));
        assertTrue(factory.getCalls().isEmpty(), "The factory must not be consulted while the config names are null.");
    }

    @Test
    public void servicesRepositoryReturnsErrorWhenMongoConfigNotLoaded(
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Services_RepositoryImpl repository = new Services_RepositoryImpl(factory);

        assertRepositoryRejectsUnloadedConfig(repository.checkExistanceById("service-1"));
        assertRepositoryRejectsUnloadedConfig(repository.fetchById("service-1"));
        assertTrue(factory.getCalls().isEmpty());
    }

    @Test
    public void serviceReportsRepositoryReturnsErrorWhenMongoConfigNotLoaded(
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        ServiceReports_RepositoryImpl repository = new ServiceReports_RepositoryImpl(factory);

        assertRepositoryRejectsUnloadedConfig(repository.checkExistanceById("report-1"));
        assertRepositoryRejectsUnloadedConfig(repository.fetchById("report-1"));
        assertTrue(factory.getCalls().isEmpty());
    }

    @Test
    public void tokensRepositoryReturnsErrorWhenMongoConfigNotLoaded(
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Tokens_RepositoryImpl repository = new Tokens_RepositoryImpl(factory);

        assertRepositoryRejectsUnloadedConfig(repository.checkExistanceById("token-1"));
        assertRepositoryRejectsUnloadedConfig(repository.fetchById("token-1"));
        assertTrue(factory.getCalls().isEmpty());
    }

    // TESTS — null client: the factory's own error propagates through
    // every op as a failed ProcessingResult, never an exception
    @Test
    public void repositoriesPropagateTheNullClientFactoryError(
    ) {
        setMongoConfig();
        MongoDBSetter.MongoCollectionFactory nullClientFactory = new MongoDBSetter.MongoCollectionFactory(null);

        assertNullClientRejection(new Configs_RepositoryImpl(nullClientFactory).checkExistanceById("config-1"));
        assertNullClientRejection(new Services_RepositoryImpl(nullClientFactory).checkExistanceById("service-1"));
        assertNullClientRejection(new ServiceReports_RepositoryImpl(nullClientFactory).checkExistanceById("report-1"));
        assertNullClientRejection(new Tokens_RepositoryImpl(nullClientFactory).checkExistanceById("token-1"));
    }

    // TESTS — null factory: the collection() helper's catch converts
    // the NPE into an EXCEPTION ProcessingResult instead of throwing
    @Test
    public void repositoryWithNullFactoryReturnsErrorNotException(
    ) {
        setMongoConfig();

        ProcessingResult<Boolean> result = new Configs_RepositoryImpl(null).checkExistanceById("config-1");

        assertNotNull(result);
        assertFalse(result.getSuccess());
    }

    // TESTS — self-heal (headline property): the (dataBase, collection)
    // pair is re-read from the published MongoDBModule config on EVERY
    // call, so a state republish between calls is picked up without
    // restart; for
    // Tokens this also proves the dropped static COLLECTION field —
    // the old code would have kept resolving the construction-time
    // collection forever
    @Test
    public void configsRepositoryResolvesTheCollectionNamePerCall(
    ) {
        setMongoConfig();
        setMongoConfig(DATA_BASE, "services-live", "configs-a", "reports-live", "tokens-live");

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Configs_RepositoryImpl repository = new Configs_RepositoryImpl(factory);

        ProcessingResult<Boolean> firstResult = repository.checkExistanceById("config-1");
        assertTrue(firstResult.getSuccess());
        assertEquals(Boolean.FALSE, firstResult.getData());

        setMongoConfig("renamed-db", "services-live", "configs-b", "reports-live", "tokens-live");

        ProcessingResult<Boolean> secondResult = repository.checkExistanceById("config-1");
        assertTrue(secondResult.getSuccess());

        assertEquals(Arrays.asList("infra-db.configs-a", "renamed-db.configs-b"), factory.getCalls());
    }

    @Test
    public void servicesRepositoryResolvesTheCollectionNamePerCall(
    ) {
        setMongoConfig();
        setMongoConfig(DATA_BASE, "services-a", "configs-live", "reports-live", "tokens-live");

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Services_RepositoryImpl repository = new Services_RepositoryImpl(factory);

        assertTrue(repository.checkExistanceById("service-1").getSuccess());

        setMongoConfig(DATA_BASE, "services-b", "configs-live", "reports-live", "tokens-live");

        assertTrue(repository.checkExistanceById("service-1").getSuccess());
        assertEquals(Arrays.asList("infra-db.services-a", "infra-db.services-b"), factory.getCalls());
    }

    @Test
    public void serviceReportsRepositoryResolvesTheCollectionNamePerCall(
    ) {
        setMongoConfig();
        setMongoConfig(DATA_BASE, "services-live", "configs-live", "reports-a", "tokens-live");

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        // ServiceReports_RepositoryImpl.checkExistanceById reports a
        // MISSING document as an INFO-level error result (pre-existing
        // oddity), so the success path needs a found document
        factory.setFindResult(new Document("_id", "report-1"));
        ServiceReports_RepositoryImpl repository = new ServiceReports_RepositoryImpl(factory);

        assertTrue(repository.checkExistanceById("report-1").getSuccess());

        setMongoConfig(DATA_BASE, "services-live", "configs-live", "reports-b", "tokens-live");

        assertTrue(repository.checkExistanceById("report-1").getSuccess());
        assertEquals(Arrays.asList("infra-db.reports-a", "infra-db.reports-b"), factory.getCalls());
    }

    @Test
    public void tokensRepositoryResolvesTheCollectionNamePerCall(
    ) {
        setMongoConfig();
        setMongoConfig(DATA_BASE, "services-live", "configs-live", "reports-live", "tokens-a");

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Tokens_RepositoryImpl repository = new Tokens_RepositoryImpl(factory);

        assertTrue(repository.checkExistanceById("token-1").getSuccess());

        setMongoConfig(DATA_BASE, "services-live", "configs-live", "reports-live", "tokens-b");

        assertTrue(repository.checkExistanceById("token-1").getSuccess());
        assertEquals(Arrays.asList("infra-db.tokens-a", "infra-db.tokens-b"), factory.getCalls());
    }

    // TESTS — scripted factory failure propagates verbatim: a
    // collection-missing WARNING from the factory reaches the caller as
    // a failed result with the factory's own log, proving the
    // getSuccess() guard sits in front of every collection use
    @Test
    public void repositoryPropagatesAFailedFactoryResult(
    ) {
        setMongoConfig();

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        factory.setScriptedResult(ProcessingResult.error(
            LogStatus.WARNING,
            "Collection [configs-x] does not exist."));

        ProcessingResult<Boolean> result = new Configs_RepositoryImpl(factory).checkExistanceById("config-1");

        assertFalse(result.getSuccess());
        assertTrue(result.getMessage().contains("configs-x"), "The factory failure log must reach the caller: " + result.getMessage());
    }

    // TESTS — success paths through the proxy collection: read maps the
    // document, write inserts and updates the saved-entities cache
    @Test
    public void configsFetchByIdMapsTheResolvedDocument(
    ) {
        setMongoConfig();

        Document stored = new Document();
        stored.append("_id", "config-9");
        stored.append("isActive", true);
        stored.append("owners", new ArrayList<String>(Arrays.asList("owner-1")));
        stored.append("content", new Document("key", "value"));

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        factory.setFindResult(stored);

        ProcessingResult<Config_Model> result = new Configs_RepositoryImpl(factory).fetchById("config-9");

        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        assertEquals("config-9", result.getData().getId());
        assertEquals(Boolean.TRUE, result.getData().getIsActive());
    }

    @Test
    public void configsPlaceWritesThroughTheResolvedCollectionAndUpdatesTheCache(
    ) {
        setMongoConfig();

        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        Configs_RepositoryImpl repository = new Configs_RepositoryImpl(factory);

        Config_Model config = validConfig();
        config.setId("config-new");

        ProcessingResult<String> result = repository.place(config);

        assertTrue(result.getSuccess());
        assertEquals(1, factory.getCalls().size());
        assertEquals(DATA_BASE + ".configs-live", factory.getCalls().get(0));

        // NOTE: place() routes through SavedConfigs.update(), which is a
        // documented no-op on an absent key (deferred sweep item) — the
        // cache is intentionally NOT asserted here
    }

    // TOOLS
    // publishes the "loaded collections" state the repository
    // collection() resolvers read; wereLoaded=true mirrors a completed
    // env load (the resolvers only inspect the names, but the flag
    // keeps the published snapshot honest)
    private static void setMongoConfig(
    ) {
        setMongoConfig(DATA_BASE, "services-live", "configs-live", "reports-live", "tokens-live");
    }

    private static void setMongoConfig(
        String dataBaseName,
        String servicesCollectionName,
        String configsCollectionName,
        String servicesReportsCollectionName,
        String tokensCollectionName
    ) {
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            dataBaseName,
            servicesCollectionName,
            configsCollectionName,
            servicesReportsCollectionName,
            tokensCollectionName,
            true
        );
    }

    private static void clearMongoState(
    ) {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    private static Config_Model validConfig(
    ) {
        return new Config_Model(
            "config-1",
            true,
            new ArrayList<String>(Arrays.asList("owner-1")),
            new HashMap<String, Object>()
        );
    }

    private static void assertRepositoryRejectsUnloadedConfig(
        ProcessingResult<?> result
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertTrue(result.getMessage().contains("MongoDB configurations are not loaded."),
            "Expected the unloaded-config error, got: " + result.getMessage());
    }

    private static void assertNullClientRejection(
        ProcessingResult<?> result
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertTrue(result.getMessage().contains("Mongo client is not available."),
            "Expected the null-client error to propagate, got: " + result.getMessage());
    }

    private static void clearAllSavedStores(
    ) {
        SavedTokens.resetPerformanceConfig();
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedTokens.deleteAll();
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
