package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers Services_Service deny+happy semantics per public method
// (st-35): checkExistanceById/fetchById are READ-gated, place/
// replaceById/removeById go through hasPermittionForManagementWrite
// (st-17 INFRA_PLANE_MANAGEMENT_WRITERS allowlist) PLUS the D2
// self-modify guard on replace/remove — an allowlisted writer may touch
// its own service document, a non-self target is unrestricted by the
// self-modify leg, and a granted-but-unlisted caller is denied upstream.
// The st-18 sanitizedCopy contract on fetchById is covered separately by
// ServicesServiceSanitizeTest; this file asserts the authorization and
// repository round-trip legs. The repository runs on a WriteTestFakes
// in-memory collection; caller services live in the SavedServices cache
public class ServicesServiceCrudTest {

    private static final String CALLER_ID = "svc-services-caller";
    private static final String OTHER_ID = "svc-services-other";
    private static final String TARGET_ID = "svc-services-target";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory servicesFactory;
    private WriteTestFakes.InMemoryCollection servicesStore;
    private Services_RepositoryImpl servicesRepository;
    private Services_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            INFRA_DB, SERVICES_COLLECTION, CONFIGS_COLLECTION,
            REPORTS_COLLECTION, TOKENS_COLLECTION,
            true);
        ModuleManager.setEnvironment(EnvironmentModule.of(java.util.Map.of(
            SecurityController.MANAGEMENT_WRITERS_ENV_KEY, CALLER_ID)));
        clearAllSavedStores();

        SavedServices.add(CALLER_ID, grantedService(CALLER_ID));
        SavedServices.add(OTHER_ID, grantedService(OTHER_ID));

        this.servicesStore = WriteTestFakes.inMemoryCollection();
        this.servicesFactory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.servicesFactory.setScriptedResult(WriteTestFakes.collectionResult(this.servicesStore));

        this.servicesRepository = new Services_RepositoryImpl(this.servicesFactory);
        this.service = new Services_Service(this.servicesRepository);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — checkExistanceById
    @Test
    public void checkExistanceByIdReportsPresenceAndAbsence(
    ) {
        assertTrue(this.servicesRepository.place(serviceModel(TARGET_ID)).getSuccess());

        ProcessingResult<Boolean> present = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, TARGET_ID);
        assertTrue(present.getSuccess());
        assertEquals(Boolean.TRUE, present.getData());

        ProcessingResult<Boolean> absent = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, "svc-absent");
        assertTrue(absent.getSuccess());
        assertEquals(Boolean.FALSE, absent.getData());
    }

    @Test
    public void checkExistanceByIdDeniesWrongAuthHashWithoutTouchingRepository(
    ) {
        ProcessingResult<Boolean> result = this.service.checkExistanceById(CALLER_ID, OTHER_HASH, TARGET_ID);

        assertSecurityDenial(result);
        assertTrue(this.servicesFactory.getCalls().isEmpty());
    }

    // TESTS — fetchById
    @Test
    public void fetchByIdReturnsTheStoredService(
    ) {
        assertTrue(this.servicesRepository.place(serviceModel(TARGET_ID)).getSuccess());

        ProcessingResult<Service_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, TARGET_ID);

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(TARGET_ID, result.getData().getId());
        // st-18: the REST surface never returns the credential hash —
        // the full sanitize contract is pinned by ServicesServiceSanitizeTest
        assertNull(result.getData().getAuthHashKey());
    }

    @Test
    public void fetchByIdSurfacesRepositoryWarningOnMissingId(
    ) {
        ProcessingResult<Service_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, "svc-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdDeniesUnauthorizedCallerWithSecurityStatus(
    ) {
        ProcessingResult<Service_Model> result = this.service.fetchById(CALLER_ID, OTHER_HASH, TARGET_ID);

        assertSecurityDenial(result);
    }

    // TESTS — place
    @Test
    public void placeHappyPathStoresTheDocumentForAnAllowlistedWriter(
    ) {
        ProcessingResult<String> result = this.service.place(CALLER_ID, AUTH_HASH, serviceModel("svc-new"));

        assertTrue(result.getSuccess(), "place must succeed: " + result.getMessage());
        assertNotNull(this.servicesStore.get("svc-new"));
    }

    @Test
    public void placeDeniesAGrantedButNotAllowlistedService(
    ) {
        ProcessingResult<String> result = this.service.place(OTHER_ID, AUTH_HASH, serviceModel("svc-denied"));

        assertSecurityDenial(result);
        assertNull(this.servicesStore.get("svc-denied"));
        assertTrue(this.servicesFactory.getCalls().isEmpty(),
            "A denied place must not reach the repository.");
    }

    // TESTS — replaceById + the D2 self-modify guard
    @Test
    public void replaceByIdReplacesANonSelfTarget(
    ) {
        assertTrue(this.servicesRepository.place(serviceModel(TARGET_ID)).getSuccess());

        Service_Model replacement = serviceModel(TARGET_ID);
        replacement.setIsActive(false);
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, replacement);

        assertTrue(result.getSuccess(), "replaceById must succeed: " + result.getMessage());
        assertNotNull(this.servicesStore.get(TARGET_ID));
    }

    @Test
    public void replaceByIdSurfacesWarningOnMissingService(
    ) {
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, serviceModel("svc-ghost"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void allowlistedWriterMayReplaceAndRemoveItsOwnServiceDocument(
    ) {
        // D2: the self-modify leg permits an allowlisted writer to touch
        // its own service document. The seeded document must carry the
        // caller's grants: repository.place write-then-caches via
        // SavedServices.update, and replace/remove evict the cache — a
        // grant-less self document would strip the caller's permissions
        // mid-test (same constraint as ManagementWriteAllowlistTest)
        assertTrue(this.servicesRepository.place(grantedService(CALLER_ID)).getSuccess());

        assertTrue(this.service.replaceById(CALLER_ID, AUTH_HASH, grantedService(CALLER_ID)).getSuccess());
        assertTrue(this.service.removeById(CALLER_ID, AUTH_HASH, CALLER_ID).getSuccess());
        assertNull(this.servicesStore.get(CALLER_ID));
    }

    @Test
    public void nonAllowlistedServiceCannotSelfModifyEvenWithGrants(
    ) {
        // OTHER_ID is fully granted on the services collection but absent
        // from the allowlist — the management-write gate denies before
        // the self-modify leg is even reached
        ProcessingResult<String> replace = this.service.replaceById(OTHER_ID, AUTH_HASH, serviceModel(OTHER_ID));
        ProcessingResult<String> remove = this.service.removeById(OTHER_ID, AUTH_HASH, OTHER_ID);

        assertSecurityDenial(replace);
        assertSecurityDenial(remove);
    }

    // TESTS — removeById
    @Test
    public void removeByIdDeletesAnExistingService(
    ) {
        assertTrue(this.servicesRepository.place(serviceModel(TARGET_ID)).getSuccess());

        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, TARGET_ID);

        assertTrue(result.getSuccess(), "removeById must succeed: " + result.getMessage());
        assertNull(this.servicesStore.get(TARGET_ID));
    }

    @Test
    public void removeByIdSurfacesWarningOnMissingService(
    ) {
        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, "svc-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void managementWritesDenyAServiceWithWrongAuthHash(
    ) {
        ProcessingResult<String> place = this.service.place(CALLER_ID, OTHER_HASH, serviceModel("svc-x"));
        ProcessingResult<String> replace = this.service.replaceById(CALLER_ID, OTHER_HASH, serviceModel(TARGET_ID));
        ProcessingResult<String> remove = this.service.removeById(CALLER_ID, OTHER_HASH, TARGET_ID);

        assertSecurityDenial(place);
        assertSecurityDenial(replace);
        assertSecurityDenial(remove);
        assertEquals(0, this.servicesStore.size());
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

    private static Service_Model grantedService(
        String id
    ) {
        Service_Model service = serviceModel(id);

        List<Permissions_Model> all = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        service.setDataBases(new ArrayList<>(List.of(
            new DataBase_Model(INFRA_DB, new ArrayList<>(List.of(
                new Collection_Model(SERVICES_COLLECTION, all),
                new Collection_Model(CONFIGS_COLLECTION, all),
                new Collection_Model(REPORTS_COLLECTION, all),
                new Collection_Model(TOKENS_COLLECTION, all)))))));

        return service;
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
        SavedServices.resetPerformanceConfig();
        SavedServices.deleteAll();
    }
}
