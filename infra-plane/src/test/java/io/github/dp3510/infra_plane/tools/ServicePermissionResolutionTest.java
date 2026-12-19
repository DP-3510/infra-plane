package io.github.dp3510.infra_plane.tools;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.services.Configs_Service;
import io.github.dp3510.infra_plane.services.ServiceReports_Service;
import io.github.dp3510.infra_plane.services.Services_Service;
import io.github.dp3510.infra_plane.services.Tokens_Service;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.MongoStaticsSnapshot;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBStatics;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBStatics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the services half of the lazy-resolution change: the four
// saved-entity services no longer bake dataBaseName/collectionName
// into public final fields at construction — every permission check
// reads the MongoDBModule statics inline, so (a) a service authorized
// for collection [coll-x] is allowed only while the statics still
// name [coll-x] (renaming the static between calls flips the same
// call from delegated success to SECURITY denial — the per-call
// resolution proof), and (b) null statics fail closed through
// ValidateAction's null guards. The authorized Service_Model lives in
// the SavedServices RAM cache so QuickEntitiesAccess resolves it
// without any repository; the repository beans are real impls over a
// recording factory whose proxy collection lets the delegated call
// succeed
public class ServicePermissionResolutionTest {

    private static final String SERVICE_ID = "svc-permission";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "infra-db";
    private static final String GRANTED_COLLECTION = "coll-x";
    private static final String OTHER_COLLECTION = "coll-y";

    private MongoStaticsSnapshot mongoStatics;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoStatics = captureMongoDBStatics();
        clearMongoStatics();
        clearAllSavedStores();

        SavedServices.add(SERVICE_ID, authorizedService());
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBStatics(this.mongoStatics);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — per-call statics resolution on every service
    @Test
    public void tokensServiceReadsTheCollectionNamePerCall(
    ) {
        Tokens_Service service = new Tokens_Service(new Tokens_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));

        setCollectionStatics(GRANTED_COLLECTION);
        ProcessingResult<Boolean> allowed = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "token-1");
        assertTrue(allowed.getSuccess(), "The granted collection must delegate to the repository.");

        setCollectionStatics(OTHER_COLLECTION);
        ProcessingResult<Boolean> denied = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "token-1");
        assertSecurityDenial(denied);
    }

    @Test
    public void configsServiceReadsTheCollectionNamePerCall(
    ) {
        Configs_Service service = new Configs_Service(new Configs_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));

        setCollectionStatics(GRANTED_COLLECTION);
        ProcessingResult<Boolean> allowed = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "config-1");
        assertTrue(allowed.getSuccess());

        setCollectionStatics(OTHER_COLLECTION);
        ProcessingResult<Boolean> denied = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "config-1");
        assertSecurityDenial(denied);
    }

    @Test
    public void servicesServiceReadsTheCollectionNamePerCall(
    ) {
        Services_Service service = new Services_Service(new Services_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));

        setCollectionStatics(GRANTED_COLLECTION);
        ProcessingResult<Boolean> allowed = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "service-1");
        assertTrue(allowed.getSuccess());

        setCollectionStatics(OTHER_COLLECTION);
        ProcessingResult<Boolean> denied = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "service-1");
        assertSecurityDenial(denied);
    }

    @Test
    public void serviceReportsServiceReadsTheCollectionNamePerCall(
    ) {
        ServiceReports_Service service = new ServiceReports_Service(new ServiceReports_RepositoryImpl(reportRepositoryWithFoundDocument()));

        setCollectionStatics(GRANTED_COLLECTION);
        ProcessingResult<Boolean> allowed = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "report-1");
        assertTrue(allowed.getSuccess());

        setCollectionStatics(OTHER_COLLECTION);
        ProcessingResult<Boolean> denied = service.checkExistanceById(SERVICE_ID, AUTH_HASH, "report-1");
        assertSecurityDenial(denied);
    }

    // TESTS — null statics fail closed on every service (the old
    // baked-in fields would have carried a stale non-null value)
    @Test
    public void servicesDenyWhenTheMongoStaticsAreNotLoaded(
    ) {
        Tokens_Service tokensService = new Tokens_Service(new Tokens_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));
        Configs_Service configsService = new Configs_Service(new Configs_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));
        Services_Service servicesService = new Services_Service(new Services_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));
        ServiceReports_Service reportsService = new ServiceReports_Service(new ServiceReports_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory()));

        assertSecurityDenial(tokensService.checkExistanceById(SERVICE_ID, AUTH_HASH, "token-1"));
        assertSecurityDenial(configsService.checkExistanceById(SERVICE_ID, AUTH_HASH, "config-1"));
        assertSecurityDenial(servicesService.checkExistanceById(SERVICE_ID, AUTH_HASH, "service-1"));
        assertSecurityDenial(reportsService.checkExistanceById(SERVICE_ID, AUTH_HASH, "report-1"));
    }

    // TOOLS
    private static Service_Model authorizedService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> allPermissions = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        Collection_Model granted = new Collection_Model(GRANTED_COLLECTION, allPermissions);
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }

    private static void setCollectionStatics(
        String collectionName
    ) {
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = DATA_BASE;
        MongoDBModule.SERVICES_COLLECTION_NAME = collectionName;
        MongoDBModule.CONFIGS_COLLECTION_NAME = collectionName;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = collectionName;
        MongoDBModule.TOKENS_COLLECTION_NAME = collectionName;
    }

    private static void clearMongoStatics(
    ) {
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
        MongoDBModule.WERE_LOADED = false;
    }

    // ServiceReports_RepositoryImpl.checkExistanceById reports a
    // missing document as an INFO-level error result (pre-existing
    // oddity), so the delegated success path needs a found document
    private static RepositoryTestFakes.RecordingCollectionFactory reportRepositoryWithFoundDocument(
    ) {
        RepositoryTestFakes.RecordingCollectionFactory factory = new RepositoryTestFakes.RecordingCollectionFactory();
        factory.setFindResult(new Document("_id", "report-1"));
        return factory;
    }

    private static void assertSecurityDenial(
        ProcessingResult<?> result
    ) {
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "Expected a SECURITY denial, got: " + result.getLogStatus());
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
