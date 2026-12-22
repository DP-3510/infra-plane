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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.token.AllowedEndPoints_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers Tokens_Service deny+happy semantics per public method
// (st-35): checkExistanceById/fetchById are READ-gated,
// place/replaceById/removeById go through hasPermittionForManagementWrite
// (st-17 INFRA_PLANE_MANAGEMENT_WRITERS allowlist), and
// approveAccessToEndPoint exercises isAuthorizedTokenUsage end to end —
// the st-19 raw-_id convention means the tokenId argument is used
// verbatim (the service-level null/empty ERROR guard is covered here and
// again through the controller in TokensControllerTransportTest). The
// repository runs on a WriteTestFakes in-memory collection; the caller
// and token-owner services plus the approve-path token live in the
// SavedServices/SavedTokens caches
public class TokensServiceCrudTest {

    private static final String CALLER_ID = "svc-tokens-caller";
    private static final String OTHER_ID = "svc-tokens-other";
    private static final String TOKEN_ID = "tok-service-test";
    private static final String END_POINT = "/infra-plane/services/fetch-by-id";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory tokensFactory;
    private WriteTestFakes.InMemoryCollection tokensStore;
    private Tokens_Service service;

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

        this.tokensStore = WriteTestFakes.inMemoryCollection();
        this.tokensFactory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.tokensFactory.setScriptedResult(WriteTestFakes.collectionResult(this.tokensStore));

        this.service = new Tokens_Service(new Tokens_RepositoryImpl(this.tokensFactory));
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
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newTokenModel(TOKEN_ID)).getSuccess());

        ProcessingResult<Boolean> present = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, TOKEN_ID);
        assertTrue(present.getSuccess());
        assertEquals(Boolean.TRUE, present.getData());

        ProcessingResult<Boolean> absent = this.service.checkExistanceById(CALLER_ID, AUTH_HASH, "tok-absent");
        assertTrue(absent.getSuccess());
        assertEquals(Boolean.FALSE, absent.getData());
    }

    @Test
    public void checkExistanceByIdDeniesWrongAuthHashWithoutTouchingRepository(
    ) {
        ProcessingResult<Boolean> result = this.service.checkExistanceById(CALLER_ID, OTHER_HASH, TOKEN_ID);

        assertSecurityDenial(result);
        assertTrue(this.tokensFactory.getCalls().isEmpty());
    }

    // TESTS — fetchById
    @Test
    public void fetchByIdReturnsTheStoredToken(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newTokenModel(TOKEN_ID)).getSuccess());

        ProcessingResult<Token_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, TOKEN_ID);

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(TOKEN_ID, result.getData().getId());
    }

    @Test
    public void fetchByIdSurfacesRepositoryWarningOnMissingId(
    ) {
        ProcessingResult<Token_Model> result = this.service.fetchById(CALLER_ID, AUTH_HASH, "tok-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void fetchByIdDeniesUnauthorizedCallerWithSecurityStatus(
    ) {
        ProcessingResult<Token_Model> result = this.service.fetchById(CALLER_ID, OTHER_HASH, TOKEN_ID);

        assertSecurityDenial(result);
    }

    // TESTS — management writes
    @Test
    public void placeHappyPathStoresTheDocumentForAnAllowlistedWriter(
    ) {
        ProcessingResult<String> result = this.service.place(CALLER_ID, AUTH_HASH, newTokenModel("tok-new"));

        assertTrue(result.getSuccess(), "place must succeed: " + result.getMessage());
        assertNotNull(this.tokensStore.get("tok-new"));
    }

    @Test
    public void placeDeniesAGrantedButNotAllowlistedService(
    ) {
        ProcessingResult<String> result = this.service.place(OTHER_ID, AUTH_HASH, newTokenModel("tok-denied"));

        assertSecurityDenial(result);
        assertNull(this.tokensStore.get("tok-denied"));
        assertTrue(this.tokensFactory.getCalls().isEmpty());
    }

    @Test
    public void replaceByIdReplacesAnExistingToken(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newTokenModel(TOKEN_ID)).getSuccess());

        Token_Model replacement = newTokenModel(TOKEN_ID);
        replacement.setIsActive(false);
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, replacement);

        assertTrue(result.getSuccess(), "replaceById must succeed: " + result.getMessage());
        assertNotNull(this.tokensStore.get(TOKEN_ID));
    }

    @Test
    public void replaceByIdSurfacesWarningOnMissingToken(
    ) {
        ProcessingResult<String> result = this.service.replaceById(CALLER_ID, AUTH_HASH, newTokenModel("tok-ghost"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void removeByIdDeletesAnExistingToken(
    ) {
        assertTrue(this.service.place(CALLER_ID, AUTH_HASH, newTokenModel(TOKEN_ID)).getSuccess());

        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, TOKEN_ID);

        assertTrue(result.getSuccess(), "removeById must succeed: " + result.getMessage());
        assertNull(this.tokensStore.get(TOKEN_ID));
    }

    @Test
    public void removeByIdSurfacesWarningOnMissingToken(
    ) {
        ProcessingResult<String> result = this.service.removeById(CALLER_ID, AUTH_HASH, "tok-ghost");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
    }

    @Test
    public void managementWritesDenyAServiceWithWrongAuthHash(
    ) {
        ProcessingResult<String> place = this.service.place(CALLER_ID, OTHER_HASH, newTokenModel("tok-x"));
        ProcessingResult<String> replace = this.service.replaceById(CALLER_ID, OTHER_HASH, newTokenModel(TOKEN_ID));
        ProcessingResult<String> remove = this.service.removeById(CALLER_ID, OTHER_HASH, TOKEN_ID);

        assertSecurityDenial(place);
        assertSecurityDenial(replace);
        assertSecurityDenial(remove);
        assertEquals(0, this.tokensStore.size());
    }

    // TESTS — approveAccessToEndPoint (st-19 raw _id + isAuthorizedTokenUsage)
    @Test
    public void approveAccessToEndPointApprovesForAnAuthorizedTokenUsage(
    ) {
        seedApprovePath();

        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, END_POINT, CALLER_ID, TOKEN_ID);

        assertTrue(result.getSuccess(), "approve must succeed: " + result.getMessage());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertEquals(Boolean.TRUE, result.getData());
    }

    @Test
    public void approveAccessToEndPointRejectsNullAndEmptyTokenIdWithError(
    ) {
        ProcessingResult<Boolean> nullResult = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, END_POINT, CALLER_ID, null);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<Boolean> emptyResult = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, END_POINT, CALLER_ID, "");
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());
    }

    @Test
    public void approveAccessToEndPointDeniesWrongAuthHashWithSecurityStatus(
    ) {
        seedApprovePath();

        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            CALLER_ID, OTHER_HASH, END_POINT, CALLER_ID, TOKEN_ID);

        assertSecurityDenial(result);
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void approveAccessToEndPointDeniesAnUnknownTokenId(
    ) {
        // the caller is authorized but the raw id resolves to nothing —
        // the st-19 convention stores tokens under their raw _id
        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, END_POINT, CALLER_ID, "tok-does-not-exist");

        assertSecurityDenial(result);
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void approveAccessToEndPointDeniesAnInactiveToken(
    ) {
        seedApprovePath();
        Token_Model token = SavedTokens.getIfPresent(TOKEN_ID);
        token.setIsActive(false);

        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, END_POINT, CALLER_ID, TOKEN_ID);

        assertSecurityDenial(result);
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void approveAccessToEndPointDeniesAnEndpointOutsideTheAllowlist(
    ) {
        seedApprovePath();

        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            CALLER_ID, AUTH_HASH, "/infra-plane/universal/place", CALLER_ID, TOKEN_ID);

        assertSecurityDenial(result);
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void approveAccessToEndPointDeniesATokenOwnedByAnotherService(
    ) {
        seedApprovePath();
        // OTHER_ID does not own TOKEN_ID — approveTokenOwnerShip fails
        ProcessingResult<Boolean> result = this.service.approveAccessToEndPoint(
            OTHER_ID, AUTH_HASH, END_POINT, OTHER_ID, TOKEN_ID);

        assertSecurityDenial(result);
        assertEquals(Boolean.FALSE, result.getData());
    }

    // TOOLS
    // seeds the approve-path fixture: the caller owns TOKEN_ID and the
    // cached token allows CALLER_ID -> END_POINT — satisfies every leg
    // of isAuthorizedTokenUsage
    private void seedApprovePath(
    ) {
        SavedServices.getIfPresent(CALLER_ID).setOwnedTokens(new ArrayList<>(List.of(TOKEN_ID)));

        Token_Model token = new Token_Model();
        token.setId(TOKEN_ID);
        token.setIsActive(true);
        token.setOwners(new ArrayList<>(List.of(CALLER_ID)));

        Map<String, AllowedEndPoints_Model> allowedServices = new HashMap<>();
        allowedServices.put(CALLER_ID,
            new AllowedEndPoints_Model(new ArrayList<>(List.of(END_POINT))));
        token.setAllowedServices(allowedServices);

        SavedTokens.add(TOKEN_ID, token);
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
        SavedTokens.resetPerformanceConfig();
        SavedTokens.deleteAll();
    }
}
