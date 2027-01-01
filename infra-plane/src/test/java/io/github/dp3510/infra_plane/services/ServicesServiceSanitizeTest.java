package io.github.dp3510.infra_plane.services;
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
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-18 (S1-safe / D12): Services_Service.fetchById — the only
// REST surface returning a full Service_Model — must strip authHashKey
// from the response on a COPY while the SavedServices-cached model
// keeps the credential hash for internal security checks
// (SecurityController.isServiceAuthorized). The caller service lives in
// the SavedServices RAM cache so QuickEntitiesAccess resolves it
// without a repository; the services repository is a real impl over a
// recording factory whose proxy collection yields a scripted Document
public class ServicesServiceSanitizeTest {

    private static final String CALLER_ID = "svc-caller";
    private static final String TARGET_ID = "svc-target";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String TARGET_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String DATA_BASE = "infra-db";
    private static final String SERVICES_COLLECTION = "services";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Services_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        clearMongoState();
        clearAllSavedStores();

        publishMongoConfig();
        SavedServices.add(CALLER_ID, authorizedCaller());

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.service = new Services_Service(new Services_RepositoryImpl(this.factory));
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — fetchById sanitization
    @Test
    public void fetchByIdReturnsSanitizedModelWhileCacheKeepsTheAuthHash(
    ) {
        this.factory.setFindResult(serviceDocument(TARGET_ID, TARGET_HASH));

        ProcessingResult<Service_Model> result = service.fetchById(CALLER_ID, AUTH_HASH, TARGET_ID);

        assertTrue(result.getSuccess(), "The authorized fetch-by-id must succeed, got: " + result.getLogStatus());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertNotNull(result.getData());

        Service_Model response = result.getData();
        assertEquals(TARGET_ID, response.getId());
        assertTrue(response.getIsActive());
        assertNull(response.getAuthHashKey(),
            "fetch-by-id must never return authHashKey to REST callers");
        assertNotNull(response.getOwnedConfigs());
        assertEquals(List.of("cfg-1"), response.getOwnedConfigs());

        // the cached caller model is untouched — the credential hash
        // survives for internal security checks
        Service_Model cached = SavedServices.getIfPresent(CALLER_ID);
        assertNotNull(cached);
        assertEquals(AUTH_HASH, cached.getAuthHashKey(),
            "The sanitize copy must not mutate the SavedServices-cached model");

        // the auth path is unaffected: the same credentials still
        // authorize after the sanitized fetch
        assertTrue(SecurityController.isServiceAuthorized(CALLER_ID, AUTH_HASH),
            "isServiceAuthorized must keep working off the cached full model");
    }

    @Test
    public void fetchByIdSanitizesWithoutTouchingTheRepositoryDocumentSource(
    ) {
        this.factory.setFindResult(serviceDocument(TARGET_ID, TARGET_HASH));

        ProcessingResult<Service_Model> first = service.fetchById(CALLER_ID, AUTH_HASH, TARGET_ID);
        ProcessingResult<Service_Model> second = service.fetchById(CALLER_ID, AUTH_HASH, TARGET_ID);

        assertTrue(first.getSuccess());
        assertTrue(second.getSuccess());
        assertNull(first.getData().getAuthHashKey());
        assertNull(second.getData().getAuthHashKey());
        assertNotSame(first.getData(), second.getData(),
            "Each fetch must return its own sanitized copy");
    }

    // TESTS — unchanged denial / pass-through semantics
    @Test
    public void fetchByIdStillDeniesUnauthorizedCallersWithSecurityStatus(
    ) {
        this.factory.setFindResult(serviceDocument(TARGET_ID, TARGET_HASH));

        ProcessingResult<Service_Model> result = service.fetchById(CALLER_ID, "wrong-hash", TARGET_ID);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertNull(result.getData());
        assertEquals(0, this.factory.getFindCalls().size(),
            "A denied call must never reach the repository");
    }

    @Test
    public void fetchByIdPropagatesTheRepositoryErrorUnchanged(
    ) {
        // no findResult scripted -> the proxy collection's first() yields
        // null -> the repository reports a WARNING "doesn't exist" error
        ProcessingResult<Service_Model> result = service.fetchById(CALLER_ID, AUTH_HASH, TARGET_ID);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
        assertNull(result.getData());
    }

    // TESTS — Service_Model.sanitizedCopy contract
    @Test
    public void sanitizedCopyStripsTheKeyAndCopiesTheFields(
    ) {
        Service_Model source = fullModel();

        Service_Model copy = source.sanitizedCopy();

        assertNull(copy.getAuthHashKey());
        assertEquals(source.getId(), copy.getId());
        assertEquals(source.getIsActive(), copy.getIsActive());
        assertEquals(source.getOwnedConfigs(), copy.getOwnedConfigs());
        assertEquals(source.getOwnedServiceReports(), copy.getOwnedServiceReports());
        assertEquals(source.getOwnedTokens(), copy.getOwnedTokens());
        assertEquals(source.getDataBases(), copy.getDataBases());
        assertEquals(AUTH_HASH, source.getAuthHashKey(),
            "sanitizedCopy must never mutate the source model");

        // the list fields are defensive copies — mutating the response
        // copy cannot reach into the source model's lists
        copy.getOwnedConfigs().clear();
        assertEquals(1, source.getOwnedConfigs().size());
    }

    // TOOLS
    private static Service_Model authorizedCaller(
    ) {
        Service_Model service = new Service_Model();
        service.setId(CALLER_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> allPermissions = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        Collection_Model granted = new Collection_Model(SERVICES_COLLECTION, allPermissions);
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }

    private static Service_Model fullModel(
    ) {
        Service_Model model = new Service_Model();
        model.setId(TARGET_ID);
        model.setAuthHashKey(AUTH_HASH);
        model.setIsActive(true);
        model.setOwnedConfigs(new ArrayList<>(List.of("cfg-1")));
        model.setOwnedServiceReports(new ArrayList<>(List.of(new Report_Model("rep-1", new ArrayList<>()))));
        model.setOwnedTokens(new ArrayList<>(List.of("tok-1")));
        model.setDataBases(new ArrayList<>());
        return model;
    }

    // the Document shape Services_RepositoryImpl.fetchById parses:
    // _id / isActive / authHashKey / ownedConfigs / ownedServiceReports /
    // ownedTokens / dataBaseList
    private static Document serviceDocument(
        String id,
        String authHashKey
    ) {
        return new Document()
            .append("_id", id)
            .append("isActive", true)
            .append("authHashKey", authHashKey)
            .append("ownedConfigs", List.of("cfg-1"))
            .append("ownedServiceReports", new Document("rep-1", List.of("READ")))
            .append("ownedTokens", List.of("tok-1"))
            .append("dataBaseList", new Document(DATA_BASE,
                new Document("collectionList",
                    new Document(SERVICES_COLLECTION, List.of("READ")))));
    }

    private static void publishMongoConfig(
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, null,
                DATA_BASE, SERVICES_COLLECTION, SERVICES_COLLECTION,
                SERVICES_COLLECTION, SERVICES_COLLECTION),
            true));
    }

    private static void clearMongoState(
    ) {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedServices.deleteAll();
    }
}
