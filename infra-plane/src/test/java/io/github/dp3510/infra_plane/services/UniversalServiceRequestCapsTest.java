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
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-12 (S5/P3) request-size caps on the universal *-many
// endpoints: ids lists (check-existance-many-by-id, fetch-many-by-id,
// remove-many-by-id) are capped by INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST,
// document lists (place-many, replace-many-by-id) by
// INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST, and create-collection
// index specs by INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES. An
// oversized request must surface a WARNING ProcessingResult BEFORE the
// repository is invoked — proven by the CountingRepository fake whose
// per-method counters stay at zero — while an at-cap request and a
// null/empty list (repository-owned validation) still delegate. Caps
// resolve through the registered InfraPlanePerformanceModule, so the
// test publishes a module with tiny caps; the authorized Service_Model
// lives in the SavedServices RAM cache — no live MongoDB
public class UniversalServiceRequestCapsTest {

    private static final String SERVICE_ID = "svc-request-caps";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "capped-db";
    private static final String COLLECTION = "capped_collection";
    private static final int MAX_IDS = 3;
    private static final int MAX_DOCUMENTS = 2;
    private static final int MAX_INDEXES = 2;

    private CountingRepository repository;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        // tiny caps through the terminal ctor so every audit-hardening
        // knob is explicit; the three request caps are the knobs under
        // test, the rest mirror production defaults
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000, 536870912L,
                300000L, 4096, 1000L, MAX_IDS, MAX_DOCUMENTS, MAX_INDEXES, 1024, null));

        this.repository = new CountingRepository();
        this.service = new Universal_Service(this.repository);

        SavedServices.add(SERVICE_ID, serviceModel());

        // create-collection is gated by the env allowlist, not by a
        // collection grant — "*" authorizes every namespace for this test
        Map<String, String> variables = new HashMap<>();
        variables.put(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — ids cap: at-cap requests reach the repository on all
    // three ids endpoints; cap+1 is a WARNING rejected before the repo
    @Test
    public void idsAtCapReachesTheRepository(
    ) {
        List<String> ids = ids("a", "b", "c");

        assertTrue(service.checkExistanceManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids).getSuccess());
        assertTrue(service.fetchManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids).getSuccess());
        assertTrue(service.removeManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids).getSuccess());

        assertEquals(1, this.repository.existManyCalls);
        assertEquals(1, this.repository.fetchManyCalls);
        assertEquals(1, this.repository.removeManyCalls);
    }

    @Test
    public void idsOverCapRejectedBeforeTheRepository(
    ) {
        List<String> ids = ids("a", "b", "c", "d");

        ProcessingResult<HashMap<String, Boolean>> exist =
            service.checkExistanceManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids);
        ProcessingResult<List<Document>> fetch =
            service.fetchManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids);
        ProcessingResult<String> remove =
            service.removeManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, ids);

        for (ProcessingResult<?> result : List.of(exist, fetch, remove)) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus(),
                "An oversized ids request must be a WARNING, got: " + result.getLogStatus());
            assertTrue(result.getMessage() != null
                && result.getMessage().contains("INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST"),
                "The rejection must name the governing env knob, got: " + result.getMessage());
        }

        assertEquals(0, this.repository.existManyCalls, "check-existance-many-by-id must not reach the repository.");
        assertEquals(0, this.repository.fetchManyCalls, "fetch-many-by-id must not reach the repository.");
        assertEquals(0, this.repository.removeManyCalls, "remove-many-by-id must not reach the repository.");
    }

    // TESTS — documents cap on place-many / replace-many-by-id
    @Test
    public void documentsAtCapReachesTheRepository(
    ) {
        List<Document> documents = documents("d1", "d2");

        assertTrue(service.placeMany(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, documents).getSuccess());
        assertTrue(service.replaceManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, documents).getSuccess());

        assertEquals(1, this.repository.placeManyCalls);
        assertEquals(1, this.repository.replaceManyCalls);
    }

    @Test
    public void documentsOverCapRejectedBeforeTheRepository(
    ) {
        List<Document> documents = documents("d1", "d2", "d3");

        ProcessingResult<String> place =
            service.placeMany(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, documents);
        ProcessingResult<String> replace =
            service.replaceManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, documents);

        for (ProcessingResult<?> result : List.of(place, replace)) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus());
            assertTrue(result.getMessage() != null
                && result.getMessage().contains("INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST"),
                "The rejection must name the governing env knob, got: " + result.getMessage());
        }

        assertEquals(0, this.repository.placeManyCalls);
        assertEquals(0, this.repository.replaceManyCalls);
    }

    // TESTS — create-collection index-spec cap
    @Test
    public void indexSpecsAtCapReachesTheRepository(
    ) {
        List<Document> specs = indexSpecs(2);

        assertTrue(service.createCollection(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, specs).getSuccess());
        assertEquals(1, this.repository.createCollectionCalls);
    }

    @Test
    public void indexSpecsOverCapRejectedBeforeTheRepository(
    ) {
        List<Document> specs = indexSpecs(3);

        ProcessingResult<String> result =
            service.createCollection(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, specs);

        assertNotNull(result);
        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
        assertTrue(result.getMessage() != null
            && result.getMessage().contains("INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES"),
            "The rejection must name the governing env knob, got: " + result.getMessage());
        assertEquals(0, this.repository.createCollectionCalls);
    }

    // TESTS — the cap is a size gate only: null/empty payloads still
    // delegate so the repository keeps owning that validation, and a
    // denied caller gets SECURITY before any cap evaluation leaks
    @Test
    public void nullListStillDelegatesToTheRepository(
    ) {
        assertTrue(service.fetchManyById(SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null).getSuccess());
        assertEquals(1, this.repository.fetchManyCalls,
            "A null ids list must reach the repository — it owns the null/empty validation.");
    }

    @Test
    public void oversizedRequestFromDeniedCallerReturnsSecurity(
    ) {
        ProcessingResult<List<Document>> result = service.fetchManyById(
            SERVICE_ID, "wrong-hash", DATA_BASE, COLLECTION, ids("a", "b", "c", "d"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "A denied caller must get SECURITY, never the size-cap WARNING.");
        assertEquals(0, this.repository.fetchManyCalls);
    }

    // TOOLS
    private static List<String> ids(
        String... values
    ) {
        return new ArrayList<>(Arrays.asList(values));
    }

    private static List<Document> documents(
        String... ids
    ) {
        List<Document> documents = new ArrayList<>();
        for (String id : ids)
            documents.add(new Document("_id", id));
        return documents;
    }

    private static List<Document> indexSpecs(
        int count
    ) {
        List<Document> specs = new ArrayList<>();
        for (int i = 0; i < count; i++)
            specs.add(new Document("keys", new Document("f" + i, 1)).append("name", "f" + i + "_1"));
        return specs;
    }

    private static Service_Model serviceModel(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        Collection_Model granted = new Collection_Model(COLLECTION,
            new ArrayList<>(Arrays.asList(
                Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE)));
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE,
            new ArrayList<>(Arrays.asList(granted)));
        service.setDataBases(new ArrayList<>(Arrays.asList(dataBase)));

        return service;
    }

    // repository double that counts invocations per endpoint and
    // returns canned successes — proves the cap rejects BEFORE the
    // repository boundary without any MongoDB
    private static final class CountingRepository extends Universal_RepositoryImpl {

        private int existManyCalls;
        private int fetchManyCalls;
        private int placeManyCalls;
        private int replaceManyCalls;
        private int removeManyCalls;
        private int createCollectionCalls;

        private CountingRepository(
        ) {
            super(new RepositoryTestFakes.RecordingCollectionFactory());
        }

        @Override
        public ProcessingResult<HashMap<String, Boolean>> checkExistanceManyById(
            String dataBaseName,
            String collectionName,
            List<String> ids
        ) {
            this.existManyCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", new HashMap<>());
        }

        @Override
        public ProcessingResult<List<Document>> fetchManyById(
            String dataBaseName,
            String collectionName,
            List<String> ids
        ) {
            this.fetchManyCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", new ArrayList<>());
        }

        @Override
        public ProcessingResult<String> placeMany(
            String dataBaseName,
            String collectionName,
            List<Document> bodies
        ) {
            this.placeManyCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", "placed");
        }

        @Override
        public ProcessingResult<String> replaceManyById(
            String dataBaseName,
            String collectionName,
            List<Document> bodies
        ) {
            this.replaceManyCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", "replaced");
        }

        @Override
        public ProcessingResult<String> removeManyById(
            String dataBaseName,
            String collectionName,
            List<String> ids
        ) {
            this.removeManyCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", "removed");
        }

        @Override
        public ProcessingResult<String> createCollection(
            String dataBaseName,
            String collectionName,
            List<Document> indexSpecs
        ) {
            this.createCollectionCalls++;
            return ProcessingResult.success(LogStatus.INFO, "ok", "created");
        }
    }
}
