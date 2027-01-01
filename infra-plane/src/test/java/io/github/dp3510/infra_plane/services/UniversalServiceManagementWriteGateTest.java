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
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.BinaryTestFakes;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.security.SecurityController;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-17b (S1/D1 extension): every universal WRITE endpoint —
// place, place-many, replace-by-id, replace-many-by-id, upsert-by-id,
// increment-field, remove-by-id, remove-many-by-id, binary put/remove
// and create-collection — must additionally require the caller's
// service id in INFRA_PLANE_MANAGEMENT_WRITERS whenever the resolved
// (dataBaseName, collectionName) is one of the four configured
// management collections (services/configs/service_reports/tokens in
// the infrastructure database per MongoDBConfig). A service holding
// only collection grants must get a SECURITY denial with ZERO
// repository/factory calls; an allowlisted writer keeps the unchanged
// grant semantics and the writes land. Non-management namespaces —
// including a same-named collection in a DIFFERENT database — and all
// READ endpoints are unaffected; the allowlist is re-read per call so
// an environment refresh is honored without restart. No live MongoDB:
// the repository sits behind RecordingCollectionFactory scripted with
// the WriteTestFakes in-memory collection + BinaryTestFakes bucket, and
// the caller service lives in the SavedServices RAM cache
public class UniversalServiceManagementWriteGateTest {

    private static final String WRITER_ID = "svc-universal-writer";
    private static final String OTHER_ID = "svc-universal-other";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String INFRA_DB = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String CONFIGS_COLLECTION = "configs";
    private static final String REPORTS_COLLECTION = "service_reports";
    private static final String TOKENS_COLLECTION = "tokens";
    private static final String APP_DB = "app-db";
    private static final String EVENTS_COLLECTION = "events";
    private static final String OTHER_DB = "other-db";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection store;
    private Universal_Service service;
    // per-test env accumulator: setEnv merges into this map and
    // republishes the whole EnvironmentModule so multi-key setups
    // (ADMIN_DATABASES + MANAGEMENT_WRITERS) and mid-test env flips
    // behave exactly like a real env-edit
    private final Map<String, String> envVars = new HashMap<>();

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        MongoDBModule.publish(MongoDBModuleState.empty());
        publishMongoConfig();

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.store = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.store));
        this.factory.setGridFSBucket(BinaryTestFakes.inMemoryBucket());
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(WRITER_ID, writerService());
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — D1 fail-closed: with INFRA_PLANE_MANAGEMENT_WRITERS unset
    // every universal write on ANY of the four management collections is
    // denied SECURITY even though the caller holds full grants; the
    // INFRA_PLANE_ADMIN_DATABASES="*" entry isolates the management
    // gate as the denying leg on create-collection
    @Test
    public void unsetAllowlistDeniesEveryUniversalWriteOnManagementCollections(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");

        assertAllManagementWritesDenied(WRITER_ID);
    }

    @Test
    public void emptyAllowlistDeniesManagementWrites(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, " , ,");

        assertAllManagementWritesDenied(WRITER_ID);
    }

    @Test
    public void nonListedServiceIsDeniedOnManagementWrites(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, OTHER_ID);

        assertAllManagementWritesDenied(WRITER_ID);
    }

    // every universal write endpoint aimed at a DIFFERENT management
    // collection each call — covers all four configured names plus all
    // eleven write/provisioning paths in one sweep
    private void assertAllManagementWritesDenied(
        String callerId
    ) {
        List<ProcessingResult<?>> results = new ArrayList<>();
        results.add(service.place(callerId, AUTH_HASH, INFRA_DB, SERVICES_COLLECTION,
            new Document("_id", "u-svc-1")));
        results.add(service.placeMany(callerId, AUTH_HASH, INFRA_DB, CONFIGS_COLLECTION,
            List.of(new Document("_id", "u-cfg-1"))));
        results.add(service.replaceById(callerId, AUTH_HASH, INFRA_DB, REPORTS_COLLECTION,
            new Document("_id", "u-rep-1")));
        results.add(service.replaceManyById(callerId, AUTH_HASH, INFRA_DB, TOKENS_COLLECTION,
            List.of(new Document("_id", "u-tok-1"))));
        results.add(service.upsertById(callerId, AUTH_HASH, INFRA_DB, SERVICES_COLLECTION,
            new Document("_id", "u-svc-2")));
        results.add(service.incrementField(callerId, AUTH_HASH, INFRA_DB, CONFIGS_COLLECTION,
            new IncrementFieldRequest("u-cfg-1", "counter", 1L)));
        results.add(service.removeById(callerId, AUTH_HASH, INFRA_DB, REPORTS_COLLECTION, "u-rep-1"));
        results.add(service.removeManyById(callerId, AUTH_HASH, INFRA_DB, TOKENS_COLLECTION, List.of("u-tok-1")));
        results.add(service.placeBinaryArtifact(callerId, AUTH_HASH, INFRA_DB, SERVICES_COLLECTION,
            "artifact-1", "application/octet-stream", null, null, false, 1L,
            new ByteArrayInputStream(new byte[] {1})));
        results.add(service.removeBinaryArtifact(callerId, AUTH_HASH, INFRA_DB, CONFIGS_COLLECTION, "artifact-1"));
        results.add(service.createCollection(callerId, AUTH_HASH, INFRA_DB, TOKENS_COLLECTION, null));

        for (ProcessingResult<?> result : results) {
            assertNotNull(result);
            assertFalse(result.getSuccess());
            assertEquals(LogStatus.SECURITY, result.getLogStatus(),
                "A non-allowlisted universal write on a management collection must fail with SECURITY, got: " + result.getLogStatus());
        }

        assertTrue(this.factory.getCalls().isEmpty(),
            "Denied universal writes must never resolve a collection or GridFS bucket.");
        assertEquals(0, this.store.size());
    }

    // TESTS — allowlisted writer keeps full universal write access on
    // the management collections: place/upsert/increment/remove plus
    // binary put/remove and create-collection all land
    @Test
    public void allowlistedWriterWritesManagementCollectionsViaUniversal(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY,
            "prefix-" + OTHER_ID + "," + WRITER_ID);

        ProcessingResult<String> place = service.place(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, new Document("_id", "u-svc-1").append("v", 1));
        assertTrue(place.getSuccess(), "Allowlisted place must succeed: " + place.getMessage());
        assertNotNull(this.store.get("u-svc-1"));

        ProcessingResult<String> upsert = service.upsertById(WRITER_ID, AUTH_HASH,
            INFRA_DB, CONFIGS_COLLECTION, new Document("_id", "u-cfg-1"));
        assertTrue(upsert.getSuccess(), "Allowlisted upsert must succeed: " + upsert.getMessage());

        ProcessingResult<Long> increment = service.incrementField(WRITER_ID, AUTH_HASH,
            INFRA_DB, REPORTS_COLLECTION, new IncrementFieldRequest("u-rep-1", "seq", 3L));
        assertTrue(increment.getSuccess(), "Allowlisted increment must succeed: " + increment.getMessage());
        assertEquals(Long.valueOf(3L), increment.getData());

        ProcessingResult<String> binaryPlace = service.placeBinaryArtifact(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, "artifact-1", "application/octet-stream",
            null, null, false, 1L, new ByteArrayInputStream(new byte[] {7}));
        assertTrue(binaryPlace.getSuccess(), "Allowlisted binary place must succeed: " + binaryPlace.getMessage());

        ProcessingResult<String> tokenPlace = service.place(WRITER_ID, AUTH_HASH,
            INFRA_DB, TOKENS_COLLECTION, new Document("_id", "u-tok-1"));
        assertTrue(tokenPlace.getSuccess(), "Allowlisted token place must succeed: " + tokenPlace.getMessage());

        ProcessingResult<String> remove = service.removeById(WRITER_ID, AUTH_HASH,
            INFRA_DB, TOKENS_COLLECTION, "u-tok-1");
        assertTrue(remove.getSuccess(), "Allowlisted remove must succeed: " + remove.getMessage());

        ProcessingResult<String> create = service.createCollection(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, null);
        assertTrue(create.getSuccess(), "Allowlisted create-collection on a management name must succeed: " + create.getMessage());
    }

    // TESTS — non-management namespaces are completely unaffected by
    // the allowlist: writes land with the env UNSET, including a
    // same-named collection ("services") inside a DIFFERENT database —
    // the management match requires BOTH configured values
    @Test
    public void nonManagementNamespacesAreUnaffectedByUnsetAllowlist(
    ) {
        // no INFRA_PLANE_MANAGEMENT_WRITERS at all; ADMIN_DATABASES="*"
        // keeps create-collection reachable so the management gate is
        // the only variable under test
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");

        ProcessingResult<String> place = service.place(WRITER_ID, AUTH_HASH,
            APP_DB, EVENTS_COLLECTION, new Document("_id", "evt-1"));
        assertTrue(place.getSuccess(), "Non-management place must succeed: " + place.getMessage());
        assertNotNull(this.store.get("evt-1"));

        ProcessingResult<String> remove = service.removeById(WRITER_ID, AUTH_HASH,
            APP_DB, EVENTS_COLLECTION, "evt-1");
        assertTrue(remove.getSuccess(), "Non-management remove must succeed: " + remove.getMessage());

        // same collection NAME as a management collection but a
        // different database — must NOT be gated
        ProcessingResult<String> sameNameOtherDb = service.place(WRITER_ID, AUTH_HASH,
            OTHER_DB, SERVICES_COLLECTION, new Document("_id", "svc-other-db"));
        assertTrue(sameNameOtherDb.getSuccess(),
            "A same-named collection in another database is not a management namespace: " + sameNameOtherDb.getMessage());

        ProcessingResult<String> create = service.createCollection(WRITER_ID, AUTH_HASH,
            APP_DB, "brand_new_collection", null);
        assertTrue(create.getSuccess(), "Non-management create-collection must succeed: " + create.getMessage());
    }

    // TESTS — universal READ endpoints on a management collection stay
    // grant-gated only: with the allowlist unset a READ still reaches
    // the repository (st-18b owns response redaction — out of scope here)
    @Test
    public void universalReadsOnManagementCollectionsAreUnaffected(
    ) {
        // env unset entirely — READ must keep working; the universal
        // repository reports a missing id as a non-success INFO result
        // ("checked, absent"), which is the reached-repository proof
        ProcessingResult<Boolean> exists = service.chekExistanceById(
            WRITER_ID, AUTH_HASH, INFRA_DB, SERVICES_COLLECTION, "missing-id");
        assertEquals(LogStatus.INFO, exists.getLogStatus(),
            "chekExistanceById must pass the READ gate and reach the repository, got: " + exists.getLogStatus());
        assertEquals(Boolean.FALSE, exists.getData());

        ProcessingResult<Document> fetch = service.fetchById(
            WRITER_ID, AUTH_HASH, INFRA_DB, SERVICES_COLLECTION, "missing-id");
        assertEquals(LogStatus.INFO, fetch.getLogStatus(),
            "fetchById must pass the READ gate and reach the repository (INFO 'No data found.'), got: " + fetch.getLogStatus());
    }

    // TESTS — the allowlist is read PER CALL through
    // ModuleManager.getEnvironment(): flipping the env between calls
    // flips the verdict without any restart or module rebuild
    @Test
    public void environmentRefreshIsHonoredPerCall(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, OTHER_ID);

        ProcessingResult<String> denied = service.place(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, new Document("_id", "u-svc-1"));
        assertFalse(denied.getSuccess());
        assertEquals(LogStatus.SECURITY, denied.getLogStatus());

        // env-edit equivalent: republish with the caller now listed —
        // the per-call env read flips the verdict immediately, no
        // restart or module rebuild
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, WRITER_ID);

        ProcessingResult<String> allowed = service.place(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, new Document("_id", "u-svc-1"));
        assertTrue(allowed.getSuccess(), "Re-read env must allow the now-listed writer: " + allowed.getMessage());
        assertNotNull(this.store.get("u-svc-1"));
    }

    // TESTS — grant check still precedes the allowlist: a caller with
    // NO collection grant is denied by the ordinary permission gate and
    // the allowlist leg never rescues it
    @Test
    public void collectionGrantIsStillRequiredOnManagementNamespaces(
    ) {
        putEnv(SecurityController.ADMIN_DATABASES_ENV_KEY, "*");
        putEnv(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, WRITER_ID);

        SavedServices.deleteAll();
        SavedServices.add(WRITER_ID, serviceGrantedOn(
            INFRA_DB, SERVICES_COLLECTION, Permissions_Model.READ));

        ProcessingResult<String> result = service.place(WRITER_ID, AUTH_HASH,
            INFRA_DB, SERVICES_COLLECTION, new Document("_id", "u-svc-1"));

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertTrue(this.factory.getCalls().isEmpty());
    }

    // TOOLS
    private void putEnv(
        String key,
        String value
    ) {
        this.envVars.put(key, value);
        ModuleManager.setEnvironment(EnvironmentModule.of(new HashMap<>(this.envVars)));
    }

    private static void publishMongoConfig(
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, null,
                INFRA_DB, SERVICES_COLLECTION, CONFIGS_COLLECTION,
                REPORTS_COLLECTION, TOKENS_COLLECTION),
            true));
    }

    // the caller: full READ/WRITE/DELETE grants on all four management
    // collections inside the infrastructure database, plus ordinary
    // grants on the non-management namespaces used by the unaffected
    // tests — the allowlist, not the grant, is what gates management
    // writes
    private static Service_Model writerService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(WRITER_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> all = new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));

        List<Collection_Model> infraCollections = new ArrayList<>();
        infraCollections.add(new Collection_Model(SERVICES_COLLECTION, all));
        infraCollections.add(new Collection_Model(CONFIGS_COLLECTION, all));
        infraCollections.add(new Collection_Model(REPORTS_COLLECTION, all));
        infraCollections.add(new Collection_Model(TOKENS_COLLECTION, all));

        List<Collection_Model> appCollections = new ArrayList<>();
        appCollections.add(new Collection_Model(EVENTS_COLLECTION, all));

        List<Collection_Model> otherCollections = new ArrayList<>();
        otherCollections.add(new Collection_Model(SERVICES_COLLECTION, all));

        service.setDataBases(new ArrayList<>(List.of(
            new DataBase_Model(INFRA_DB, infraCollections),
            new DataBase_Model(APP_DB, appCollections),
            new DataBase_Model(OTHER_DB, otherCollections))));

        return service;
    }

    private static Service_Model serviceGrantedOn(
        String dataBase,
        String collectionName,
        Permissions_Model... permissions
    ) {
        Service_Model service = new Service_Model();
        service.setId(WRITER_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> grantedPermissions = new ArrayList<>(Arrays.asList(permissions));
        Collection_Model granted = new Collection_Model(collectionName, grantedPermissions);
        DataBase_Model dataBaseModel = new DataBase_Model(dataBase, new ArrayList<>(List.of(granted)));
        service.setDataBases(new ArrayList<>(List.of(dataBaseModel)));

        return service;
    }
}
