package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-03 service half of POST /universal/create-collection:
// the endpoint is gated by SecurityController.hasPermittionToCreateCollection
// — service authorization PLUS the INFRA_PLANE_ADMIN_DATABASES env
// allowlist (Q-IP-2 resolution) — because the target collection does not
// exist yet and no per-collection ACL grant could match it. Denials
// surface as SECURITY "Access denied." and never reach the repository;
// authorized calls delegate verbatim into Universal_RepositoryImpl over
// the RecordingCollectionFactory fake — no live MongoDB
public class UniversalServiceCreateCollectionTest {

    private static final String SERVICE_ID = "svc-create-collection";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "provisioning-db";
    private static final String COLLECTION = "model_artifacts";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(SERVICE_ID, serviceModel());
    }

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — allowlist denials: unset env, unlisted database, and
    // hash-mismatched callers all surface SECURITY and the factory is
    // never asked to create anything
    @Test
    public void createCollectionDeniedWhenAllowlistIsUnset(
    ) {
        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertSecurityDenial(result);
        assertNoCreateCall();
    }

    @Test
    public void createCollectionDeniedWhenAllowlistVarIsEmpty(
    ) {
        setAllowlist(" , ,");

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertSecurityDenial(result);
        assertNoCreateCall();
    }

    @Test
    public void createCollectionDeniedWhenDatabaseNotListed(
    ) {
        setAllowlist("other-db,another-db.other-collection");

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertSecurityDenial(result);
        assertNoCreateCall();
    }

    @Test
    public void createCollectionDeniedOnAuthHashMismatch(
    ) {
        setAllowlist(DATA_BASE);

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, "wrong-hash", DATA_BASE, COLLECTION, null);

        assertSecurityDenial(result);
        assertNoCreateCall();
    }

    @Test
    public void createCollectionDeniedForUnregisteredService(
    ) {
        setAllowlist(DATA_BASE);

        ProcessingResult<String> result = service.createCollection(
            "svc-never-seeded", AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertSecurityDenial(result);
        assertNoCreateCall();
    }

    // TESTS — allowlist matching: a bare database entry covers every
    // collection inside it; a "db.collection" entry covers exactly that
    // namespace; "*" covers everything
    @Test
    public void createCollectionAllowedForListedDatabaseEntry(
    ) {
        setAllowlist("other-db, " + DATA_BASE + " ,third-db");

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertTrue(result.getSuccess(), "Listed database must allow creation: " + result.getMessage());
        assertTrue(this.factory.getCalls().contains("create:" + DATA_BASE + "." + COLLECTION),
            "The authorized call must reach the factory createCollection.");
    }

    @Test
    public void createCollectionIdempotentReCreateReturnsSuccess(
    ) {
        setAllowlist(DATA_BASE);

        ProcessingResult<String> first = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);
        ProcessingResult<String> second = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertTrue(first.getSuccess());
        assertTrue(second.getSuccess(), "Re-creating an existing collection must stay successful (idempotent).");
        assertEquals(2, this.factory.getCalls().stream()
            .filter(call -> call.equals("create:" + DATA_BASE + "." + COLLECTION)).count(),
            "Both calls must reach the factory — idempotency lives server-side.");
    }

    @Test
    public void createCollectionNamespaceEntryAllowsExactCollectionOnly(
    ) {
        setAllowlist(DATA_BASE + "." + COLLECTION);

        ProcessingResult<String> allowed = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);
        assertTrue(allowed.getSuccess(), "The exact db.collection entry must allow its namespace.");

        ProcessingResult<String> denied = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, "other_collection", null);
        assertSecurityDenial(denied);
    }

    @Test
    public void createCollectionWildcardEntryAllowsAnyNamespace(
    ) {
        setAllowlist("*");

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null);

        assertTrue(result.getSuccess());
    }

    // TESTS — the service is a pure gate: repository validation failures
    // propagate unchanged (never re-wrapped as SECURITY)
    @Test
    public void repositoryValidationErrorPropagatesThroughTheService(
    ) {
        setAllowlist(DATA_BASE);

        List<Document> invalidSpecs = new ArrayList<>();
        invalidSpecs.add(new Document("keys", "not-a-document"));

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, invalidSpecs);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus(),
            "Repository validation errors must pass through the service gate unchanged.");
    }

    // TESTS — index specs flow through verbatim to the repository layer
    @Test
    public void authorizedCallForwardsIndexSpecsToTheRepository(
    ) {
        setAllowlist(DATA_BASE);

        List<Document> specs = new ArrayList<>();
        specs.add(new Document("keys", new Document("createdAt", 1))
            .append("name", "createdAt_1")
            .append("unique", true));

        ProcessingResult<String> result = service.createCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, specs);

        assertTrue(result.getSuccess());
        assertEquals(1, this.factory.getCreatedIndexModels().size(),
            "The parsed IndexModel must reach the factory.");
    }

    // TOOLS
    private void setAllowlist(
        String value
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put(SecurityController.ADMIN_DATABASES_ENV_KEY, value);
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }

    private static void assertSecurityDenial(
        ProcessingResult<?> result
    ) {
        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "Expected a SECURITY denial, got: " + result.getLogStatus());
        assertTrue(result.getMessage() != null && result.getMessage().contains("Access denied."),
            "Expected the standard access-denied message, got: " + result.getMessage());
    }

    private void assertNoCreateCall(
    ) {
        assertTrue(this.factory.getCalls().stream().noneMatch(call -> call.startsWith("create:")),
            "A denied create-collection call must never reach the factory.");
    }

    private static Service_Model serviceModel(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        // the create-collection gate never consults collection grants —
        // the target does not exist yet — but a realistic service document
        // still declares its regular namespaces
        Collection_Model granted = new Collection_Model("existing_collection",
            new ArrayList<>(Arrays.asList(Permissions_Model.READ, Permissions_Model.WRITE)));
        DataBase_Model dataBase = new DataBase_Model("existing-db",
            new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }
}
