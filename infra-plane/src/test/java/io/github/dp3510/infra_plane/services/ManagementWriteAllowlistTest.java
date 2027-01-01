package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.EnvironmentModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.AllowedEndPoints_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-17 (S1 / decision D1+D2) end to end: the
// INFRA_PLANE_MANAGEMENT_WRITERS allowlist gate wired into the 12
// management write/remove endpoints — place/replace-by-id/remove-by-id
// on /services, /configs, /service-reports and /tokens. A caller holding
// the full collection grants but missing from the allowlist must get a
// SECURITY denial on every endpoint with ZERO repository calls; a
// listed caller keeps the unchanged grant semantics (WRITE for
// place/replace, DELETE for remove) and the writes land. READ paths
// (checkExistanceById) are unaffected by the env key. Each repository
// sits behind a RecordingCollectionFactory scripted with an in-memory
// WriteTestFakes collection — no live MongoDB; the caller service lives
// in the SavedServices cache so QuickEntitiesAccess resolves it without
// a repository
public class ManagementWriteAllowlistTest {

    private static final String WRITER_ID = "svc-allowlisted-writer";
    private static final String OTHER_ID = "svc-not-listed";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory servicesFactory;
    private RepositoryTestFakes.RecordingCollectionFactory configsFactory;
    private RepositoryTestFakes.RecordingCollectionFactory reportsFactory;
    private RepositoryTestFakes.RecordingCollectionFactory tokensFactory;
    private WriteTestFakes.InMemoryCollection servicesStore;
    private WriteTestFakes.InMemoryCollection configsStore;
    private WriteTestFakes.InMemoryCollection reportsStore;
    private WriteTestFakes.InMemoryCollection tokensStore;
    private Services_Service servicesService;
    private Configs_Service configsService;
    private ServiceReports_Service reportsService;
    private Tokens_Service tokensService;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        MongoDBModule.publish(MongoDBModuleState.empty());
        publishMongoConfig();
        clearAllSavedStores();

        SavedServices.add(WRITER_ID, writerService());

        this.servicesStore = WriteTestFakes.inMemoryCollection();
        this.configsStore = WriteTestFakes.inMemoryCollection();
        this.reportsStore = WriteTestFakes.inMemoryCollection();
        this.tokensStore = WriteTestFakes.inMemoryCollection();

        this.servicesFactory = scriptedFactory(this.servicesStore);
        this.configsFactory = scriptedFactory(this.configsStore);
        this.reportsFactory = scriptedFactory(this.reportsStore);
        this.tokensFactory = scriptedFactory(this.tokensStore);

        this.servicesService = new Services_Service(new Services_RepositoryImpl(this.servicesFactory));
        this.configsService = new Configs_Service(new Configs_RepositoryImpl(this.configsFactory));
        this.reportsService = new ServiceReports_Service(new ServiceReports_RepositoryImpl(this.reportsFactory));
        this.tokensService = new Tokens_Service(new Tokens_RepositoryImpl(this.tokensFactory));
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — deny-all default (D1): unset env denies all 12 endpoints
    @Test
    public void unsetAllowlistDeniesEveryManagementWriteEndpoint(
    ) {
        // no INFRA_PLANE_MANAGEMENT_WRITERS in the environment at all —
        // fail closed even though the caller holds WRITE+DELETE grants
        // on all four management collections
        assertManagementWritesDenied(WRITER_ID);
    }

    @Test
    public void emptyAllowlistDeniesEveryManagementWriteEndpoint(
    ) {
        setManagementWriters(" , ,");

        assertManagementWritesDenied(WRITER_ID);
    }

    @Test
    public void nonListedServiceIsDeniedOnEveryManagementWriteEndpoint(
    ) {
        setManagementWriters(OTHER_ID);

        assertManagementWritesDenied(WRITER_ID);
    }

    private void assertManagementWritesDenied(
        String callerId
    ) {
        List<ProcessingResult<String>> results = new ArrayList<>();
        results.add(servicesService.place(callerId, AUTH_HASH, newServiceModel("svc-new-1")));
        results.add(servicesService.replaceById(callerId, AUTH_HASH, newServiceModel("svc-new-2")));
        results.add(servicesService.removeById(callerId, AUTH_HASH, "svc-new-3"));
        results.add(configsService.place(callerId, AUTH_HASH, newConfigModel("cfg-new-1")));
        results.add(configsService.replaceById(callerId, AUTH_HASH, newConfigModel("cfg-new-2")));
        results.add(configsService.removeById(callerId, AUTH_HASH, "cfg-new-3"));
        results.add(reportsService.place(callerId, AUTH_HASH, newReportModel("rep-new-1")));
        results.add(reportsService.replaceById(callerId, AUTH_HASH, newReportModel("rep-new-2")));
        results.add(reportsService.removeById(callerId, AUTH_HASH, "rep-new-3"));
        results.add(tokensService.place(callerId, AUTH_HASH, newTokenModel("tok-new-1")));
        results.add(tokensService.replaceById(callerId, AUTH_HASH, newTokenModel("tok-new-2")));
        results.add(tokensService.removeById(callerId, AUTH_HASH, "tok-new-3"));

        for (ProcessingResult<String> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.SECURITY, result.getLogStatus(),
                "A non-allowlisted management write must fail with SECURITY, got: " + result.getLogStatus());
        }

        assertTrue(this.servicesFactory.getCalls().isEmpty(), "services repository must not be touched");
        assertTrue(this.configsFactory.getCalls().isEmpty(), "configs repository must not be touched");
        assertTrue(this.reportsFactory.getCalls().isEmpty(), "service-reports repository must not be touched");
        assertTrue(this.tokensFactory.getCalls().isEmpty(), "tokens repository must not be touched");
        assertEquals(0, this.servicesStore.size());
        assertEquals(0, this.configsStore.size());
        assertEquals(0, this.reportsStore.size());
        assertEquals(0, this.tokensStore.size());
    }

    // TESTS — allowlisted writer keeps full CRUD on all four collections
    @Test
    public void allowlistedWriterPlacesReplacesAndRemovesOnAllCollections(
    ) {
        setManagementWriters("prefix-" + OTHER_ID + "," + WRITER_ID);

        // services — place/replace/remove round-trip
        assertTrue(servicesService.place(WRITER_ID, AUTH_HASH, newServiceModel("svc-a")).getSuccess());
        assertNotNull(this.servicesStore.get("svc-a"));
        assertTrue(servicesService.replaceById(WRITER_ID, AUTH_HASH, newServiceModel("svc-a")).getSuccess());
        assertTrue(servicesService.removeById(WRITER_ID, AUTH_HASH, "svc-a").getSuccess());
        assertNull(this.servicesStore.get("svc-a"));

        // configs
        assertTrue(configsService.place(WRITER_ID, AUTH_HASH, newConfigModel("cfg-a")).getSuccess());
        assertNotNull(this.configsStore.get("cfg-a"));
        assertTrue(configsService.replaceById(WRITER_ID, AUTH_HASH, newConfigModel("cfg-a")).getSuccess());
        assertTrue(configsService.removeById(WRITER_ID, AUTH_HASH, "cfg-a").getSuccess());
        assertNull(this.configsStore.get("cfg-a"));

        // service reports
        assertTrue(reportsService.place(WRITER_ID, AUTH_HASH, newReportModel("rep-a")).getSuccess());
        assertNotNull(this.reportsStore.get("rep-a"));
        assertTrue(reportsService.replaceById(WRITER_ID, AUTH_HASH, newReportModel("rep-a")).getSuccess());
        assertTrue(reportsService.removeById(WRITER_ID, AUTH_HASH, "rep-a").getSuccess());
        assertNull(this.reportsStore.get("rep-a"));

        // tokens
        assertTrue(tokensService.place(WRITER_ID, AUTH_HASH, newTokenModel("tok-a")).getSuccess());
        assertNotNull(this.tokensStore.get("tok-a"));
        assertTrue(tokensService.replaceById(WRITER_ID, AUTH_HASH, newTokenModel("tok-a")).getSuccess());
        assertTrue(tokensService.removeById(WRITER_ID, AUTH_HASH, "tok-a").getSuccess());
        assertNull(this.tokensStore.get("tok-a"));
    }

    // TESTS — READ paths are unaffected by the allowlist env
    @Test
    public void readEndpointsAreUnaffectedByUnsetAllowlist(
    ) {
        // env unset: checkExistanceById is a READ-gated endpoint — it
        // must keep working for a granted service
        ProcessingResult<Boolean> result =
            configsService.checkExistanceById(WRITER_ID, AUTH_HASH, "cfg-missing");

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertEquals(Boolean.FALSE, result.getData());
    }

    // TESTS — token/authHashKey interplay: the allowlist adds a gate on
    // top of authentication, it never substitutes for it
    @Test
    public void allowlistedWriterWithWrongAuthHashIsDenied(
    ) {
        setManagementWriters(WRITER_ID);

        ProcessingResult<String> result =
            servicesService.place(WRITER_ID, "wrong-hash", newServiceModel("svc-b"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertTrue(this.servicesFactory.getCalls().isEmpty());
    }

    // TESTS — D2 self-modify on /services: an allowlisted writer may
    // replace/remove its own service document; a caller that is NOT
    // allowlisted is denied upstream by the management-write gate (the
    // self-modify leg itself is covered in SecurityControllerManagementWriteTest)
    @Test
    public void allowlistedWriterMayModifyItsOwnServiceDocument(
    ) {
        setManagementWriters(WRITER_ID);

        // seed the writer's own document first (place carries no
        // self-modify restriction)
        assertTrue(servicesService.place(WRITER_ID, AUTH_HASH, selfServiceModel()).getSuccess());
        assertNotNull(this.servicesStore.get(WRITER_ID));

        assertTrue(servicesService.replaceById(WRITER_ID, AUTH_HASH, selfServiceModel()).getSuccess());
        assertTrue(servicesService.removeById(WRITER_ID, AUTH_HASH, WRITER_ID).getSuccess());
        assertNull(this.servicesStore.get(WRITER_ID));
    }

    @Test
    public void nonListedWriterCannotModifyItsOwnServiceDocument(
    ) {
        setManagementWriters(OTHER_ID);

        ProcessingResult<String> replace =
            servicesService.replaceById(WRITER_ID, AUTH_HASH, selfServiceModel());
        ProcessingResult<String> remove =
            servicesService.removeById(WRITER_ID, AUTH_HASH, WRITER_ID);

        assertFalse(replace.getSuccess());
        assertEquals(LogStatus.SECURITY, replace.getLogStatus());
        assertFalse(remove.getSuccess());
        assertEquals(LogStatus.SECURITY, remove.getLogStatus());
        assertTrue(this.servicesFactory.getCalls().isEmpty());
    }

    // TOOLS
    private static RepositoryTestFakes.RecordingCollectionFactory scriptedFactory(
        WriteTestFakes.InMemoryCollection store
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory =
            new RepositoryTestFakes.RecordingCollectionFactory();
        factory.setScriptedResult(WriteTestFakes.collectionResult(store));
        return factory;
    }

    private static void setManagementWriters(
        String csv
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, csv);
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }

    private static void publishMongoConfig(
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, null,
                INFRA_DB, SERVICES_COLLECTION, CONFIGS_COLLECTION,
                REPORTS_COLLECTION, TOKENS_COLLECTION),
            true));
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedServices.deleteAll();
        SavedConfigs.resetPerformanceConfig();
        SavedConfigs.deleteAll();
        SavedServiceReports.resetPerformanceConfig();
        SavedServiceReports.deleteAll();
        SavedTokens.resetPerformanceConfig();
        SavedTokens.deleteAll();
    }

    // the caller: full READ/WRITE/DELETE grants on all four management
    // collections — the allowlist, not the grant, is what gates writes
    private static Service_Model writerService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(WRITER_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());

        List<Permissions_Model> all = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        List<Collection_Model> collections = new ArrayList<>();
        collections.add(new Collection_Model(SERVICES_COLLECTION, all));
        collections.add(new Collection_Model(CONFIGS_COLLECTION, all));
        collections.add(new Collection_Model(REPORTS_COLLECTION, all));
        collections.add(new Collection_Model(TOKENS_COLLECTION, all));
        service.setDataBases(new ArrayList<>(List.of(
            new DataBase_Model(INFRA_DB, collections))));

        return service;
    }

    private static Service_Model newServiceModel(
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

    // the writer's own service document must carry the SAME grants as
    // the cached caller model — place() write-then-caches the placed
    // model into SavedServices, so a grant-less self document would
    // strip the caller's permissions mid-test
    private static Service_Model selfServiceModel(
    ) {
        return writerService();
    }

    private static Config_Model newConfigModel(
        String id
    ) {
        Config_Model model = new Config_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        model.setContent(new HashMap<>());
        return model;
    }

    private static ServiceReport_Model newReportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        model.setContent(new HashMap<>());
        return model;
    }

    private static Token_Model newTokenModel(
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
