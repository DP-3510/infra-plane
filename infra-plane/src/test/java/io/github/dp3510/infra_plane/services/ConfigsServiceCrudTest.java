package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
// mvn
import org.bson.Document;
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
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers Configs_Service deny+happy semantics per public method
// (st-35): the READ-gated methods (checkExistanceById, fetchById) go
// through hasPermittionForActionInCollection, the management writes
// (place/replaceById/removeById) through hasPermittionForManagementWrite
// — st-17's INFRA_PLANE_MANAGEMENT_WRITERS allowlist — and the owned
// paths (fetchOwnedById/fetchOwnedList) through the ownership helpers.
// The repository runs on a WriteTestFakes in-memory collection so write
// happy paths land real documents; the caller and a fully-granted but
// NON-allowlisted second service live in the SavedServices cache
public class ConfigsServiceCrudTest {

    private static final String CALLER_ID = "svc-configs-caller";
    private static final String OTHER_ID = "svc-configs-other";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory configsFactory;
    private WriteTestFakes.InMemoryCollection configsStore;
    private Configs_Service service;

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
        ModuleManager.setEnvironment(EnvironmentModule.of(Map.of(
            SecurityController.MANAGEMENT_WRITERS_ENV_KEY, CALLER_ID)));
        clearAllSavedStores();

        SavedServices.add(CALLER_ID, grantedService(CALLER_ID));
        SavedServices.add(OTHER_ID, grantedService(OTHER_ID));

        this.configsStore = WriteTestFakes.inMemoryCollection();
        this.configsFactory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.configsFactory.setScriptedResult(WriteTestFakes.collectionResult(this.configsStore));

        this.service = new Configs_Service(new Configs_RepositoryImpl(this.configsFactory));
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
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newConfigModel("cfg-exists")).getSuccess());

        ProcessingResult<Boolean> present = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, "cfg-exists");
        assertTrue(present.getSuccess());
        assertEquals(Boolean.TRUE, present.getData());

        ProcessingResult<Boolean> absent = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, "cfg-absent");
        assertTrue(absent.getSuccess());
        assertEquals(Boolean.FALSE, absent.getData());
    }

    @Test
    public void checkExistanceByIdDeniesWrongAuthHashWithoutTouchingRepository(
    ) {
        ProcessingResult<Boolean> result = this.service.checkExistanceById(CALLER_ID, OTHER_HASH, "cfg-x");

        assertSecurityDenial(result);
        assertTrue(this.configsFactory.getCalls().isEmpty(), "A denied read must not reach the repository.");
    }

    // TESTS — fetchById
    @Test
    public void fetchByIdReturnsTheStoredConfig(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newConfigModel("cfg-fetch")).getSuccess());

        ProcessingResult<Config_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, "cfg-fetch");

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("cfg-fetch", result.getData().getId());
    }

    @Test
    public void fetchByIdSurfacesRepositoryWarningOnMissingId(
    ) {
        ProcessingResult<Config_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, "cfg-missing");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdDeniesUnauthorizedCallerWithSecurityStatus(
    ) {
        ProcessingResult<Config_Model> result = this.service.fetchById(CALLER_ID, OTHER_HASH, "cfg-x");

        assertSecurityDenial(result);
    }

    // TESTS — management writes: allowlist gate + repository round-trip
    @Test
    public void placeHappyPathStoresTheDocumentForAnAllowlistedWriter(
    ) {
        ProcessingResult<String> result = this.service.place(CALLER_ID, AUTH_HASH, newConfigModel("cfg-new"));

        assertTrue(result.getSuccess(), "place must succeed: " + result.getMessage());
        assertNotNull(this.configsStore.get("cfg-new"));
    }

    @Test
    public void placeDeniesAGrantedButNotAllowlistedService(
    ) {
        // OTHER_ID holds the same READ/WRITE/DELETE grants but is absent
        // from INFRA_PLANE_MANAGEMENT_WRITERS — st-17's additional gate
        ProcessingResult<String> result = this.service.place(OTHER_ID, AUTH_HASH, newConfigModel("cfg-denied"));

        assertSecurityDenial(result);
        assertNull(this.configsStore.get("cfg-denied"));
    }

    @Test
    public void replaceByIdReplacesAnExistingConfig(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newConfigModel("cfg-rep")).getSuccess());

        Config_Model replacement = newConfigModel("cfg-rep");
        replacement.setIsActive(false);
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, replacement);

        assertTrue(result.getSuccess(), "replaceById must succeed: " + result.getMessage());
        Document stored = this.configsStore.get("cfg-rep");
        assertNotNull(stored);
        assertEquals(false, stored.getBoolean("isActive"));
    }

    @Test
    public void replaceByIdSurfacesWarningOnMissingConfig(
    ) {
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, newConfigModel("cfg-ghost"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void removeByIdDeletesAnExistingConfig(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newConfigModel("cfg-del")).getSuccess());

        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, "cfg-del");

        assertTrue(result.getSuccess(), "removeById must succeed: " + result.getMessage());
        assertNull(this.configsStore.get("cfg-del"));
    }

    @Test
    public void removeByIdSurfacesWarningOnMissingConfig(
    ) {
        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, "cfg-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void managementWritesDenyAServiceWithWrongAuthHash(
    ) {
        ProcessingResult<String> place = this.service.place(CALLER_ID, OTHER_HASH, newConfigModel("cfg-x"));
        ProcessingResult<String> replace = this.service.replaceById(CALLER_ID, OTHER_HASH, newConfigModel("cfg-x"));
        ProcessingResult<String> remove = this.service.removeById(CALLER_ID, OTHER_HASH, "cfg-x");

        assertSecurityDenial(place);
        assertSecurityDenial(replace);
        assertSecurityDenial(remove);
        assertTrue(this.configsStore.size() == 0);
    }

    // TESTS — owned paths
    @Test
    public void fetchOwnedByIdReturnsTheConfigForTheOwningService(
    ) {
        Config_Model owned = newConfigModel("cfg-owned");
        owned.setOwners(new ArrayList<>(List.of(CALLER_ID)));
        SavedConfigs.add("cfg-owned", owned);
        Service_Model caller = SavedServices.getIfPresent(CALLER_ID);
        caller.setOwnedConfigs(new ArrayList<>(List.of("cfg-owned")));

        // the repository must resolve the document too — seed the store
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, owned).getSuccess());

        ProcessingResult<Config_Model> result = this.service.fetchOwnedById(CALLER_ID, AUTH_HASH, "cfg-owned");

        assertTrue(result.getSuccess(), "fetchOwnedById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals("cfg-owned", result.getData().getId());
    }

    @Test
    public void fetchOwnedByIdDeniesAConfigTheServiceDoesNotOwn(
    ) {
        SavedConfigs.add("cfg-foreign", newConfigModel("cfg-foreign"));

        ProcessingResult<Config_Model> result = this.service.fetchOwnedById(CALLER_ID, AUTH_HASH, "cfg-foreign");

        assertSecurityDenial(result);
    }

    @Test
    public void fetchOwnedListReturnsOnlyOwnedActiveConfigs(
    ) {
        Service_Model caller = SavedServices.getIfPresent(CALLER_ID);
        caller.setOwnedConfigs(new ArrayList<>(List.of("cfg-ok", "cfg-inactive", "cfg-foreign")));

        Config_Model ok = newConfigModel("cfg-ok");
        ok.setOwners(new ArrayList<>(List.of(CALLER_ID)));
        SavedConfigs.add("cfg-ok", ok);

        Config_Model inactive = newConfigModel("cfg-inactive");
        inactive.setIsActive(false);
        inactive.setOwners(new ArrayList<>(List.of(CALLER_ID)));
        SavedConfigs.add("cfg-inactive", inactive);

        Config_Model foreign = newConfigModel("cfg-foreign");
        foreign.setOwners(new ArrayList<>(List.of(OTHER_ID)));
        SavedConfigs.add("cfg-foreign", foreign);

        ProcessingResult<List<Config_Model>> result = this.service.fetchOwnedList(CALLER_ID, AUTH_HASH);

        assertTrue(result.getSuccess(), "fetchOwnedList must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(1, result.getData().size());
        assertEquals("cfg-ok", result.getData().get(0).getId());
    }

    @Test
    public void fetchOwnedListDeniesWrongAuthHashWithSecurityStatus(
    ) {
        ProcessingResult<List<Config_Model>> result = this.service.fetchOwnedList(CALLER_ID, OTHER_HASH);

        assertSecurityDenial(result);
    }

    // TOOLS
    private static Config_Model newConfigModel(
        String id
    ) {
        Config_Model model = new Config_Model();
        model.setId(id);
        model.setIsActive(true);
        model.setOwners(new ArrayList<>());
        // content must be a Document: fetchById decodes it via
        // Document.get("content", Document.class) on the read-through path
        model.setContent(new Document("marker", "value"));
        return model;
    }

    private static Service_Model grantedService(
        String id
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());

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
        SavedConfigs.resetPerformanceConfig();
        SavedConfigs.deleteAll();
    }
}
