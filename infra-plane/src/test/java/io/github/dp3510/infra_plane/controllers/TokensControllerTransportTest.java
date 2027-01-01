package io.github.dp3510.infra_plane.controllers;
// java
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
// core
import io.github.dp3510.core.core.ModuleManager;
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
import io.github.dp3510.infra_plane.services.Tokens_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-19 (S4 / decision D5): the token surface is normalized to the
// RAW _id convention with @RequestParam id transport —
//   * approve-access-to-end-point no longer SHA-256-hashes the Id header:
//     the SDK already sends the clear token id, so the value reaches
//     isAuthorizedTokenUsage unchanged and the lookup key is the raw _id
//   * the three CRUD id endpoints (exist/fetch/remove-by-id) bind id as a
//     @RequestParam instead of an "id" header
//   * null/empty ids are rejected with ERROR before any lookup
// The controller is instantiated over the REAL Tokens_Service +
// Tokens_RepositoryImpl + WriteTestFakes in-memory collection chain (no
// mocking framework in this module — the approved plan's fallback). The
// caller Service_Model lives in the SavedServices cache so
// QuickEntitiesAccess resolves it without a services repository; the
// approve-path token lives in SavedTokens under its RAW id — if the
// controller still hashed the Id header the lookup would miss and the
// approval would be denied, so a successful approve proves the raw
// transport end to end
public class TokensControllerTransportTest {

    private static final String SERVICE_ID = "svc-token-transport";
    private static final String CLEAR_KEY = "token-transport-clear-key";
    private static final String DATA_BASE = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";
    private static final String TOKEN_ID = "tok-clear-raw-id";
    private static final String END_POINT = "/infra-plane/services/fetch-by-id";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory tokensFactory;
    private WriteTestFakes.InMemoryCollection tokensStore;
    private Tokens_RepositoryImpl tokensRepository;
    private Tokens_Service tokensService;
    private Tokens_Controller controller;
    private String authHash;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            DATA_BASE, SERVICES_COLLECTION, CONFIGS_COLLECTION,
            REPORTS_COLLECTION, TOKENS_COLLECTION,
            true);
        clearAllSavedStores();

        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(CLEAR_KEY);
        assertTrue(hashResult.getSuccess(), "The test clear key must hash: " + hashResult.getMessage());
        this.authHash = hashResult.getData();

        // the caller: owns TOKEN_ID, grants itself READ on the tokens
        // collection (fetch/exist) — approve additionally needs the
        // service active + auth-hash match + token ownership
        SavedServices.add(SERVICE_ID, callerService());

        this.tokensStore = WriteTestFakes.inMemoryCollection();
        this.tokensFactory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.tokensFactory.setScriptedResult(WriteTestFakes.collectionResult(this.tokensStore));

        this.tokensRepository = new Tokens_RepositoryImpl(this.tokensFactory);
        this.tokensService = new Tokens_Service(this.tokensRepository);
        this.controller = new Tokens_Controller(this.tokensService);
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — approve path: raw _id, no server-side hashing (D5)
    @Test
    public void approveAccessToEndPointApprovesWithRawTokenId(
    ) {
        // token cached ONLY under its raw _id — a server-side hash of the
        // Id header would look up sha256(TOKEN_ID) and miss
        SavedTokens.add(TOKEN_ID, approveableToken());

        ProcessingResult<Boolean> result = this.controller.approveAccessToEndPoint(
            SERVICE_ID, CLEAR_KEY, SERVICE_ID, TOKEN_ID, END_POINT);

        assertTrue(result.getSuccess(), "Raw-id approve must succeed: " + result.getMessage());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertEquals(Boolean.TRUE, result.getData());
    }

    @Test
    public void approveAccessToEndPointDeniesHashedTokenId(
    ) {
        SavedTokens.add(TOKEN_ID, approveableToken());

        // passing the SHA-256 of the raw id must NOT resolve the token —
        // the stored _id convention is raw, so this is just an unknown id
        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(TOKEN_ID);
        assertTrue(hashResult.getSuccess());

        ProcessingResult<Boolean> result = this.controller.approveAccessToEndPoint(
            SERVICE_ID, CLEAR_KEY, SERVICE_ID, hashResult.getData(), END_POINT);

        assertFalse(result.getSuccess(), "A hashed id must not approve: " + result.getMessage());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void approveAccessToEndPointRejectsNullOrEmptyId(
    ) {
        ProcessingResult<Boolean> nullResult = this.controller.approveAccessToEndPoint(
            SERVICE_ID, CLEAR_KEY, SERVICE_ID, null, END_POINT);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<Boolean> emptyResult = this.controller.approveAccessToEndPoint(
            SERVICE_ID, CLEAR_KEY, SERVICE_ID, "", END_POINT);
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());

        // the service guard covers non-controller callers too
        ProcessingResult<Boolean> serviceNull = this.tokensService.approveAccessToEndPoint(
            SERVICE_ID, this.authHash, END_POINT, SERVICE_ID, null);
        assertFalse(serviceNull.getSuccess());
        assertEquals(LogStatus.ERROR, serviceNull.getLogStatus());

        ProcessingResult<Boolean> serviceEmpty = this.tokensService.approveAccessToEndPoint(
            SERVICE_ID, this.authHash, END_POINT, SERVICE_ID, "");
        assertFalse(serviceEmpty.getSuccess());
        assertEquals(LogStatus.ERROR, serviceEmpty.getLogStatus());
    }

    @Test
    public void approveAccessToEndPointDeniesWhenTokenAbsent(
    ) {
        // no token seeded anywhere — raw id resolves to nothing
        ProcessingResult<Boolean> result = this.controller.approveAccessToEndPoint(
            SERVICE_ID, CLEAR_KEY, SERVICE_ID, "tok-does-not-exist", END_POINT);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertEquals(Boolean.FALSE, result.getData());
    }

    // TESTS — CRUD read transport + raw _id repository lookups
    @Test
    public void fetchByIdReturnsTokenStoredUnderRawId(
    ) {
        // seed through the real repository place() path (the service
        // place() would need the st-17 management-writers env) so the
        // stored _id is the raw model id — byte-identical to what
        // production writes
        assertTrue(this.tokensRepository.place(storedTokenModel()).getSuccess());

        ProcessingResult<Token_Model> result = this.controller.fetchById(
            SERVICE_ID, CLEAR_KEY, TOKEN_ID);

        assertTrue(result.getSuccess(), "fetchById must succeed: " + result.getMessage());
        assertNotNull(result.getData());
        assertEquals(TOKEN_ID, result.getData().getId());
    }

    @Test
    public void checkExistanceByIdUsesRawId(
    ) {
        assertTrue(this.tokensRepository.place(storedTokenModel()).getSuccess());

        ProcessingResult<Boolean> existing = this.controller.checkExistanceById(
            SERVICE_ID, CLEAR_KEY, TOKEN_ID);
        assertTrue(existing.getSuccess());
        assertEquals(Boolean.TRUE, existing.getData());

        ProcessingResult<Boolean> missing = this.controller.checkExistanceById(
            SERVICE_ID, CLEAR_KEY, "tok-missing");
        assertTrue(missing.getSuccess());
        assertEquals(Boolean.FALSE, missing.getData());
    }

    @Test
    public void crudEndpointsBindIdAsRequestParamNotHeader(
    ) throws Exception {
        // the three CRUD id endpoints must take id from @RequestParam —
        // the "id" header transport is gone (SDK does not call token CRUD,
        // verified in the S4 contract analysis)
        for (String methodName : new String[] {"checkExistanceById", "fetchById", "removeById"}) {
            Method method = Tokens_Controller.class.getDeclaredMethod(methodName,
                String.class, String.class, String.class);

            boolean hasIdParam = false;
            boolean hasIdHeader = false;
            for (java.lang.reflect.Parameter parameter : method.getParameters()) {
                RequestParam requestParam = parameter.getAnnotation(RequestParam.class);
                if (requestParam != null && "id".equals(requestParam.value()))
                    hasIdParam = true;

                RequestHeader requestHeader = parameter.getAnnotation(RequestHeader.class);
                if (requestHeader != null && "id".equalsIgnoreCase(requestHeader.value()))
                    hasIdHeader = true;
            }

            assertTrue(hasIdParam, methodName + " must bind @RequestParam(\"id\")");
            assertFalse(hasIdHeader, methodName + " must not bind an \"id\" header");
        }

        // approve keeps the SDK wire contract: Token-Owner + Id HEADERS,
        // endPoint as @RequestParam — only the server-side hashing changed
        Method approve = Tokens_Controller.class.getDeclaredMethod("approveAccessToEndPoint",
            String.class, String.class, String.class, String.class, String.class);

        boolean hasIdHeader = false;
        boolean hasTokenOwnerHeader = false;
        boolean hasEndPointParam = false;
        for (java.lang.reflect.Parameter parameter : approve.getParameters()) {
            RequestHeader requestHeader = parameter.getAnnotation(RequestHeader.class);
            if (requestHeader != null) {
                if ("Id".equals(requestHeader.value())) hasIdHeader = true;
                if ("Token-Owner".equals(requestHeader.value())) hasTokenOwnerHeader = true;
            }
            RequestParam requestParam = parameter.getAnnotation(RequestParam.class);
            if (requestParam != null && "endPoint".equals(requestParam.value()))
                hasEndPointParam = true;
        }

        assertTrue(hasIdHeader, "approve must keep the \"Id\" header (SDK wire format)");
        assertTrue(hasTokenOwnerHeader, "approve must keep the \"Token-Owner\" header");
        assertTrue(hasEndPointParam, "approve must keep @RequestParam(\"endPoint\")");
    }

    // TOOLS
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

    // the caller: owns TOKEN_ID, active, auth hash = sha256(CLEAR_KEY),
    // READ grant on the tokens collection — enough for the read endpoints
    // and for isServiceAuthorized inside the approve path
    private Service_Model callerService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(this.authHash);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>(List.of(TOKEN_ID)));

        service.setDataBases(new ArrayList<>(List.of(
            new DataBase_Model(DATA_BASE, new ArrayList<>(List.of(
                new Collection_Model(TOKENS_COLLECTION, new ArrayList<>(List.of(
                    Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE)))))))));

        return service;
    }

    // approve-path token: active, owned by SERVICE_ID, and allowing
    // SERVICE_ID -> END_POINT — satisfies every leg of
    // isAuthorizedTokenUsage once the raw id resolves
    private static Token_Model approveableToken(
    ) {
        Token_Model token = new Token_Model();
        token.setId(TOKEN_ID);
        token.setIsActive(true);
        token.setOwners(new ArrayList<>(List.of(SERVICE_ID)));

        Map<String, AllowedEndPoints_Model> allowedServices = new HashMap<>();
        allowedServices.put(SERVICE_ID,
            new AllowedEndPoints_Model(new ArrayList<>(List.of(END_POINT))));
        token.setAllowedServices(allowedServices);

        return token;
    }

    // repository-seeded token: empty allowedServices keeps the place()
    // document shape identical to what the in-memory fake round-trips
    private static Token_Model storedTokenModel(
    ) {
        Token_Model token = new Token_Model();
        token.setId(TOKEN_ID);
        token.setIsActive(true);
        token.setOwners(new ArrayList<>(List.of(SERVICE_ID)));
        token.setAllowedServices(new HashMap<>());
        return token;
    }
}
