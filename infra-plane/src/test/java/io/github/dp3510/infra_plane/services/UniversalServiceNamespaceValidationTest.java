package io.github.dp3510.infra_plane.services;
// java
import java.io.ByteArrayInputStream;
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
import io.github.dp3510.infra_plane.models.universal.IncrementFieldRequest;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-13 (S6) namespace input guard on EVERY universal
// endpoint: dataBaseName/collectionName are client input that reaches
// client.getDatabase(db).getCollection(name) — clearly-illegal names
// (over 120 chars, containing control characters) must surface a
// WARNING ProcessingResult BEFORE the repository boundary, proven by
// the RecordingCollectionFactory call log staying empty. The guard
// runs INSIDE the permission gate (same precedence contract as the
// st-12 caps): the test service model deliberately GRANTS the illegal
// namespaces so the permission check passes and the guard itself is
// what fires; names matching no grant still fail closed with SECURITY
// upstream, and a denied caller gets SECURITY before any validation
// leaks. create-collection keeps its env-allowlist gate — "*" admits
// every non-empty namespace so the guard fires there too. The real
// Universal_RepositoryImpl sits behind a RecordingCollectionFactory —
// no live MongoDB
public class UniversalServiceNamespaceValidationTest {

    private static final String SERVICE_ID = "svc-ns-validation";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA_BASE = "ns-db";
    private static final String COLLECTION = "ns_collection";
    private static final int MAX_NAMESPACE_NAME_LENGTH = 120;
    // illegal-but-granted namespaces: the permission gate matches on
    // exact name equality, so the guard is only reachable for names the
    // service model actually grants — these fixtures pin that contract
    private static final String LONG_DATA_BASE = "d".repeat(MAX_NAMESPACE_NAME_LENGTH + 1);
    private static final String MAX_DATA_BASE = "d".repeat(MAX_NAMESPACE_NAME_LENGTH);
    private static final String CTRL_DATA_BASE = "ns\u0007db";
    private static final String LONG_COLLECTION = "c".repeat(MAX_NAMESPACE_NAME_LENGTH + 1);
    private static final String CTRL_COLLECTION = "ns\u007Fcol";
    private static final TimeRangeScanRequest SCAN_REQUEST =
        new TimeRangeScanRequest("time", 0L, 100L, 10, null);

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000, 536870912L,
                300000L, 4096, 1000L, 10000, 1000, 64, 1024, null));

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(SERVICE_ID, serviceModel());

        // create-collection is gated by the env allowlist, not by a
        // collection grant — "*" authorizes every non-empty namespace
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

    // TESTS — over-length database name: every endpoint rejects with
    // WARNING and zero repository/factory calls
    @Test
    public void overLengthDatabaseNameRejectedOnEveryEndpoint(
    ) {
        List<ProcessingResult<?>> results = invokeAllEndpoints(LONG_DATA_BASE, COLLECTION);

        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus(),
                "An over-length namespace must be a WARNING, got: " + result.getLogStatus());
            assertTrue(result.getMessage() != null
                && result.getMessage().contains("dataBaseName"),
                "The rejection must name the offending variable, got: " + result.getMessage());
        }

        assertEquals(0, this.factory.getCalls().size(),
            "No endpoint may reach the collection factory with an illegal name.");
    }

    // TESTS — over-length collection name: same contract, the guard
    // reports [collectionName]
    @Test
    public void overLengthCollectionNameRejectedOnEveryEndpoint(
    ) {
        List<ProcessingResult<?>> results = invokeAllEndpoints(DATA_BASE, LONG_COLLECTION);

        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus());
            assertTrue(result.getMessage() != null
                && result.getMessage().contains("collectionName"),
                "The rejection must name the offending variable, got: " + result.getMessage());
        }

        assertEquals(0, this.factory.getCalls().size());
    }

    // TESTS — boundary: a name of exactly MAX_NAMESPACE_NAME_LENGTH is
    // legal, matches its grant, and delegates to the repository on all
    // 20 endpoints (one recorded factory call each)
    @Test
    public void maxLengthNameStillDelegates(
    ) {
        List<ProcessingResult<?>> results = invokeAllEndpoints(MAX_DATA_BASE, COLLECTION);

        assertEquals(20, this.factory.getCalls().size(),
            "Every endpoint must reach the collection factory with a legal name.");
        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getMessage() != null
                && result.getMessage().contains("namespace name length"),
                "A legal name must not hit the namespace guard: " + result.getMessage());
        }
    }

    // TESTS — blank names: an empty database name and a blank
    // collection name match no collection grant, so the 19 ACL-gated
    // endpoints fail closed with SECURITY before the guard runs;
    // create-collection's "*" allowlist admits a blank-but-nonempty
    // collection name, so its guard WARNING fires instead. Either way
    // every result is a rejection and zero factory calls are recorded
    @Test
    public void blankNamesRejectedBeforeTheRepository(
    ) {
        List<ProcessingResult<?>> results = invokeAllEndpoints("", COLLECTION);
        List<ProcessingResult<?>> results2 = invokeAllEndpoints(DATA_BASE, "  ");

        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.SECURITY, result.getLogStatus(),
                "A blank name matches no grant — the gate must fail closed, got: " + result.getLogStatus());
        }
        for (int i = 0; i < results2.size(); i++) {
            ProcessingResult<?> result = results2.get(i);
            assertNotNull(result);
            assertFalse(result.getSuccess());
            if (i == results2.size() - 1) {
                // create-collection: "  " is non-empty so the "*"
                // allowlist admits it and the guard's isBlank WARNING
                // is what fires
                assertEquals(LogStatus.WARNING, result.getLogStatus(),
                    "The last result is create-collection — the allowlist admits a blank-but-nonempty name, so the guard WARNING must fire, got: " + result.getLogStatus());
            }
            else {
                assertEquals(LogStatus.SECURITY, result.getLogStatus(),
                    "A blank collection name matches no grant — the gate must fail closed, got: " + result.getLogStatus());
            }
        }

        assertEquals(0, this.factory.getCalls().size(),
            "Blank names must never reach the collection factory.");
    }

    // TESTS — control characters (BEL in the database name, DEL in the
    // collection name): both are granted so the guard itself fires —
    // WARNING on a representative spread of read/write/delete/binary/
    // create endpoints
    @Test
    public void controlCharacterNamesRejected(
    ) {
        List<ProcessingResult<?>> dbResults = List.of(
            this.service.fetchById(SERVICE_ID, AUTH_HASH, CTRL_DATA_BASE, COLLECTION, "id1"),
            this.service.place(SERVICE_ID, AUTH_HASH, CTRL_DATA_BASE, COLLECTION, new Document("_id", "d1")),
            this.service.removeById(SERVICE_ID, AUTH_HASH, CTRL_DATA_BASE, COLLECTION, "id1"),
            this.service.fetchBinaryArtifact(SERVICE_ID, AUTH_HASH, CTRL_DATA_BASE, COLLECTION, "art1"),
            this.service.createCollection(SERVICE_ID, AUTH_HASH, CTRL_DATA_BASE, COLLECTION, List.of())
        );
        for (ProcessingResult<?> result : dbResults) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus(),
                "A control-character database name must be a WARNING, got: " + result.getLogStatus());
        }

        List<ProcessingResult<?>> colResults = List.of(
            this.service.fetchById(SERVICE_ID, AUTH_HASH, DATA_BASE, CTRL_COLLECTION, "id1"),
            this.service.placeMany(SERVICE_ID, AUTH_HASH, DATA_BASE, CTRL_COLLECTION, List.of(new Document("_id", "d1"))),
            this.service.incrementField(SERVICE_ID, AUTH_HASH, DATA_BASE, CTRL_COLLECTION,
                new IncrementFieldRequest("d1", "counter", 1)),
            this.service.removeBinaryArtifact(SERVICE_ID, AUTH_HASH, DATA_BASE, CTRL_COLLECTION, "art1")
        );
        for (ProcessingResult<?> result : colResults) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.WARNING, result.getLogStatus(),
                "A control-character collection name must be a WARNING, got: " + result.getLogStatus());
        }

        assertEquals(0, this.factory.getCalls().size());
    }

    // TESTS — null names: serviceToCollection / the create-collection
    // allowlist both fail closed on null, so every endpoint rejects with
    // SECURITY before the guard is reached — still zero factory calls;
    // the repository's own null-check stays as defense in depth
    @Test
    public void nullNamesRejectedBeforeTheRepository(
    ) {
        List<ProcessingResult<?>> results = invokeAllEndpoints(null, COLLECTION);

        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.SECURITY, result.getLogStatus(),
                "A null name matches no grant — the gate must fail closed with SECURITY, got: " + result.getLogStatus());
        }
        assertEquals(0, this.factory.getCalls().size());
    }

    // TESTS — precedence: a denied caller gets SECURITY before the
    // namespace guard leaks, exactly like the st-12 caps
    @Test
    public void deniedCallerGetsSecurityBeforeNamespaceValidation(
    ) {
        ProcessingResult<Document> result = this.service.fetchById(
            SERVICE_ID, "wrong-hash", LONG_DATA_BASE, COLLECTION, "id1");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus(),
            "A denied caller must get SECURITY, never the namespace WARNING.");
        assertEquals(0, this.factory.getCalls().size());
    }

    // TOOLS — invokes all 20 universal endpoints against the given
    // namespace and returns their results in call order; with a legal
    // granted namespace each call records exactly one factory entry
    // (getCollection / getGridFSBucket / createCollection)
    private List<ProcessingResult<?>> invokeAllEndpoints(
        String dataBaseName,
        String collectionName
    ) {
        List<ProcessingResult<?>> results = new ArrayList<>();
        ByteArrayInputStream content = new ByteArrayInputStream(new byte[] {1, 2, 3});

        results.add(this.service.chekExistanceById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "id1"));
        results.add(this.service.checkExistanceManyById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of("id1")));
        results.add(this.service.fetchById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "id1"));
        results.add(this.service.fetchManyById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of("id1")));
        results.add(this.service.fetchIdsByTimeRange(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, SCAN_REQUEST));
        results.add(this.service.fetchDocsByTimeRange(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, SCAN_REQUEST));
        results.add(this.service.place(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, new Document("_id", "d1")));
        results.add(this.service.placeMany(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of(new Document("_id", "d1"))));
        results.add(this.service.replaceById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, new Document("_id", "d1")));
        results.add(this.service.replaceManyById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of(new Document("_id", "d1"))));
        results.add(this.service.upsertById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, new Document("_id", "d1")));
        results.add(this.service.incrementField(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName,
            new IncrementFieldRequest("d1", "counter", 1)));
        results.add(this.service.removeById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "id1"));
        results.add(this.service.removeManyById(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of("id1")));
        results.add(this.service.placeBinaryArtifact(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName,
            "art1", "text/plain", null, null, false, 3L, content));
        results.add(this.service.fetchBinaryArtifact(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "art1"));
        results.add(this.service.fetchBinaryArtifactMetadata(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "art1"));
        results.add(this.service.checkBinaryArtifactExistence(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "art1"));
        results.add(this.service.removeBinaryArtifact(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, "art1"));
        results.add(this.service.createCollection(SERVICE_ID, AUTH_HASH, dataBaseName, collectionName, List.of()));

        return results;
    }

    private static Service_Model serviceModel(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        service.setDataBases(new ArrayList<>(Arrays.asList(
            // the legal baseline namespace
            dataBaseWith(DATA_BASE, COLLECTION),
            // illegal-but-granted namespaces so the st-13 guard — not
            // the permission gate — is what rejects them
            dataBaseWith(LONG_DATA_BASE, COLLECTION),
            dataBaseWith(MAX_DATA_BASE, COLLECTION),
            dataBaseWith(CTRL_DATA_BASE, COLLECTION),
            // the illegal collection names live under the legal db
            new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(
                collectionWith(LONG_COLLECTION),
                collectionWith(CTRL_COLLECTION)))))));

        return service;
    }

    private static DataBase_Model dataBaseWith(
        String dataBaseName,
        String collectionName
    ) {
        return new DataBase_Model(dataBaseName,
            new ArrayList<>(Arrays.asList(collectionWith(collectionName))));
    }

    private static Collection_Model collectionWith(
        String collectionName
    ) {
        return new Collection_Model(collectionName,
            new ArrayList<>(Arrays.asList(
                Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE)));
    }
}
