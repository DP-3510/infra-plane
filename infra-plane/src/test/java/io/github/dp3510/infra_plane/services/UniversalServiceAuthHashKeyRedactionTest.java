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
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.universal.TimeRangeDocumentsPage;
import io.github.dp3510.infra_plane.models.universal.TimeRangeScanRequest;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-18b (S1/D12 extension of st-18): the universal
// Document-returning endpoints bypassed Service_Model.sanitizedCopy —
// a caller holding READ on the infra services collection received
// authHashKey verbatim through fetch-by-id / fetch-many-by-id /
// fetch-docs-by-time-range (and the binary-metadata Document). The
// service must now strip authHashKey copy-on-write IFF the resolved
// (dataBaseName, collectionName) equals the configured services
// namespace; every other namespace passes through untouched and the
// stored/fetched Document is never mutated. The authorized caller
// lives in the SavedServices RAM cache; the repository is a real
// Universal_RepositoryImpl over the recording fake — no live MongoDB
public class UniversalServiceAuthHashKeyRedactionTest {

    private static final String SERVICE_ID = "svc-redact";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OTHER_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String SECRET_HASH = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08";

    private static final String DATA_BASE = "infra-db";
    private static final String SERVICES_COLLECTION = "services";
    private static final String OTHER_COLLECTION = "trades";
    private static final String OTHER_DATA_BASE = "other-db";
    private static final String TIME_FIELD = "ts";

    private MongoDBModuleState mongoState;
    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        publishMongoConfig();

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.service = new Universal_Service(new Universal_RepositoryImpl(this.factory));

        SavedServices.add(SERVICE_ID, authorizedService());
    }

    @AfterEach
    public void tearDown(
    ) {
        restoreMongoDBModuleState(this.mongoState);
        SavedServices.deleteAll();
        SavedServices.resetPerformanceConfig();
        ModuleManager.resetForTests();
    }

    // TESTS — services-namespace hit: authHashKey is stripped at every
    // depth while every other field survives, and the scripted source
    // Document is never mutated (copy-on-write proof)
    @Test
    public void fetchByIdOnServicesCollectionStripsAuthHashKeyEverywhere(
    ) {
        Document scripted = serviceDocument("svc-1", SECRET_HASH);
        this.factory.setFindResult(scripted);

        ProcessingResult<Document> result = service.fetchById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, SERVICES_COLLECTION, "svc-1");

        assertTrue(result.getSuccess(), "Authorized fetch must succeed: " + result.getLogStatus());
        assertEquals(LogStatus.INFO, result.getLogStatus());
        assertEquals("Data fetched successfully.", result.getMessage(),
            "The sanitized result must preserve the repository's status and message");

        Document response = result.getData();
        assertNotNull(response);
        assertNull(response.get("authHashKey"),
            "fetch-by-id on the services collection must never emit authHashKey");

        // every other top-level field is intact
        assertEquals("svc-1", response.getString("_id"));
        assertEquals(Boolean.TRUE, response.getBoolean("isActive"));
        assertEquals(List.of("cfg-1"), response.getList("ownedConfigs", String.class));

        // nested sub-document redaction
        Document nested = response.get("dataBaseList", Document.class);
        assertNotNull(nested);
        Document inner = nested.get("inner", Document.class);
        assertNotNull(inner);
        assertNull(inner.get("authHashKey"),
            "authHashKey nested inside a sub-document must be stripped too");
        assertEquals("keep-me", inner.getString("note"));

        // array-element redaction
        List<Document> history = response.getList("history", Document.class);
        assertNotNull(history);
        assertEquals(2, history.size());
        assertNull(history.get(0).get("authHashKey"),
            "authHashKey inside an array element must be stripped too");
        assertEquals("evt-1", history.get(0).getString("event"));
        assertNull(history.get(1).get("authHashKey"));
        assertEquals("evt-2", history.get(1).getString("event"));

        // copy-on-write: the scripted (stored-equivalent) document still
        // carries the key at every depth — nothing was mutated in place
        assertEquals(SECRET_HASH, scripted.getString("authHashKey"));
        assertEquals(SECRET_HASH,
            scripted.get("dataBaseList", Document.class).get("inner", Document.class).getString("authHashKey"));
        assertEquals(SECRET_HASH,
            scripted.getList("history", Document.class).get(0).getString("authHashKey"));
        // and the response is a different top-level instance
        assertFalse(response == scripted, "The response must be a sanitized copy, not the source document.");
    }

    // TESTS — services-namespace miss: other collections (and the same
    // collection name under a different database) pass through verbatim,
    // including authHashKey — redaction is scoped to the configured
    // services namespace only
    @Test
    public void fetchByIdOnOtherCollectionLeavesTheDocumentUntouched(
    ) {
        Document scripted = serviceDocument("doc-1", SECRET_HASH);
        this.factory.setFindResult(scripted);

        ProcessingResult<Document> result = service.fetchById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, OTHER_COLLECTION, "doc-1");

        assertTrue(result.getSuccess(), "Authorized fetch must succeed: " + result.getLogStatus());
        assertSame(scripted, result.getData(),
            "A non-services namespace must pass the repository document through unchanged");
        assertEquals(SECRET_HASH, result.getData().getString("authHashKey"));
    }

    @Test
    public void fetchByIdOnServicesCollectionNameUnderOtherDatabaseIsUntouched(
    ) {
        // the caller holds READ on (other-db, services) too, so the
        // request is authorized — but the resolved namespace is not the
        // configured (infra-db, services) pair and must not be redacted
        Document scripted = serviceDocument("svc-9", SECRET_HASH);
        this.factory.setFindResult(scripted);

        ProcessingResult<Document> result = service.fetchById(
            SERVICE_ID, AUTH_HASH, OTHER_DATA_BASE, SERVICES_COLLECTION, "svc-9");

        assertTrue(result.getSuccess(), "Authorized fetch must succeed: " + result.getLogStatus());
        assertSame(scripted, result.getData(),
            "Only the exact configured (dataBaseName, collectionName) pair may be redacted");
        assertEquals(SECRET_HASH, result.getData().getString("authHashKey"));
    }

    // TESTS — fetch-many-by-id applies the same per-document redaction
    @Test
    public void fetchManyByIdOnServicesCollectionStripsAuthHashKeyFromEveryDocument(
    ) {
        Document first = serviceDocument("svc-1", SECRET_HASH);
        Document second = new Document("_id", "svc-2")
            .append("isActive", false)
            .append("authHashKey", SECRET_HASH)
            .append("note", "no-nesting");
        this.factory.setFindResults(Arrays.asList(first, second));

        ProcessingResult<List<Document>> result = service.fetchManyById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, SERVICES_COLLECTION, Arrays.asList("svc-1", "svc-2"));

        assertTrue(result.getSuccess(), "Authorized fetch-many must succeed: " + result.getLogStatus());
        List<Document> documents = result.getData();
        assertNotNull(documents);
        assertEquals(2, documents.size());

        for (Document document : documents) {
            assertNull(document.get("authHashKey"),
                "Every fetched services document must lose authHashKey");
        }
        assertEquals("svc-1", documents.get(0).getString("_id"));
        assertEquals("svc-2", documents.get(1).getString("_id"));
        assertEquals("no-nesting", documents.get(1).getString("note"));

        // sources untouched
        assertEquals(SECRET_HASH, first.getString("authHashKey"));
        assertEquals(SECRET_HASH, second.getString("authHashKey"));
    }

    @Test
    public void fetchManyByIdOnOtherCollectionLeavesDocumentsUntouched(
    ) {
        Document scripted = serviceDocument("doc-1", SECRET_HASH);
        this.factory.setFindResults(Arrays.asList(scripted));

        ProcessingResult<List<Document>> result = service.fetchManyById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, OTHER_COLLECTION, Arrays.asList("doc-1"));

        assertTrue(result.getSuccess());
        assertEquals(1, result.getData().size());
        assertSame(scripted, result.getData().get(0),
            "Non-services documents must pass through without copying");
        assertEquals(SECRET_HASH, result.getData().get(0).getString("authHashKey"));
    }

    // TESTS — fetch-docs-by-time-range redacts the page's documents and
    // preserves the page envelope (cursor / hasMore) verbatim
    @Test
    public void fetchDocsByTimeRangeOnServicesCollectionStripsAuthHashKey(
    ) {
        Document first = new Document("_id", "svc-a")
            .append(TIME_FIELD, 100L)
            .append("isActive", true)
            .append("authHashKey", SECRET_HASH);
        Document second = new Document("_id", "svc-b")
            .append(TIME_FIELD, 200L)
            .append("authHashKey", SECRET_HASH)
            .append("payload", new Document("authHashKey", SECRET_HASH).append("v", 1));
        this.factory.setFindResults(Arrays.asList(first, second));

        ProcessingResult<TimeRangeDocumentsPage> result = service.fetchDocsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, SERVICES_COLLECTION, scanRequest());

        assertTrue(result.getSuccess(), "Authorized docs scan must succeed: " + result.getMessage());
        TimeRangeDocumentsPage page = result.getData();
        assertNotNull(page);
        assertEquals(2, page.getDocuments().size());
        assertFalse(page.getHasMore());
        assertNull(page.getNextCursor());

        for (Document document : page.getDocuments()) {
            assertNull(document.get("authHashKey"),
                "Every scanned services document must lose authHashKey");
        }
        assertEquals("svc-a", page.getDocuments().get(0).getString("_id"));
        assertEquals(100L, page.getDocuments().get(0).get(TIME_FIELD));
        // nested payload inside a scanned document is redacted too
        assertNull(page.getDocuments().get(1).get("payload", Document.class).get("authHashKey"));
        assertEquals(1, page.getDocuments().get(1).get("payload", Document.class).getInteger("v"));

        // sources untouched
        assertEquals(SECRET_HASH, first.getString("authHashKey"));
        assertEquals(SECRET_HASH, second.get("payload", Document.class).getString("authHashKey"));
    }

    @Test
    public void fetchDocsByTimeRangeOnOtherCollectionLeavesDocumentsUntouched(
    ) {
        Document scripted = new Document("_id", "doc-a")
            .append(TIME_FIELD, 100L)
            .append("authHashKey", SECRET_HASH);
        this.factory.setFindResults(Arrays.asList(scripted));

        ProcessingResult<TimeRangeDocumentsPage> result = service.fetchDocsByTimeRange(
            SERVICE_ID, AUTH_HASH, DATA_BASE, OTHER_COLLECTION, scanRequest());

        assertTrue(result.getSuccess());
        assertSame(scripted, result.getData().getDocuments().get(0),
            "Non-services scan documents must pass through without copying");
        assertEquals(SECRET_HASH, result.getData().getDocuments().get(0).getString("authHashKey"));
    }

    // TESTS — auth/permission ordering is unchanged: a denied caller
    // still gets SECURITY before any repository or redaction work
    @Test
    public void deniedCallerStillGetsSecurityAndNeverReachesTheRepository(
    ) {
        ProcessingResult<Document> result = service.fetchById(
            SERVICE_ID, OTHER_HASH, DATA_BASE, SERVICES_COLLECTION, "svc-1");

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.SECURITY, result.getLogStatus());
        assertNull(result.getData());
        assertTrue(this.factory.getFindCalls().isEmpty(),
            "A denied call must never reach the repository");
    }

    // TESTS — a services-collection document WITHOUT the key passes
    // through as the identical instance (zero-copy miss path)
    @Test
    public void fetchByIdOnServicesCollectionWithoutTheKeyReturnsTheSameInstance(
    ) {
        Document scripted = new Document("_id", "svc-clean")
            .append("isActive", true)
            .append("note", "nothing to strip");
        this.factory.setFindResult(scripted);

        ProcessingResult<Document> result = service.fetchById(
            SERVICE_ID, AUTH_HASH, DATA_BASE, SERVICES_COLLECTION, "svc-clean");

        assertTrue(result.getSuccess());
        assertSame(scripted, result.getData(),
            "A document with no authHashKey must not be copied at all");
    }

    // TOOLS
    private static TimeRangeScanRequest scanRequest(
    ) {
        return new TimeRangeScanRequest(TIME_FIELD, 0L, 10000L, null, null);
    }

    // the Document shape a stored service carries plus deliberately
    // hostile nesting: authHashKey at top level, inside a sub-document
    // and inside array elements — the redactor must reach all of them
    private static Document serviceDocument(
        String id,
        String authHashKey
    ) {
        return new Document()
            .append("_id", id)
            .append("isActive", true)
            .append("authHashKey", authHashKey)
            .append("ownedConfigs", List.of("cfg-1"))
            .append("dataBaseList", new Document("inner",
                new Document("authHashKey", authHashKey).append("note", "keep-me")))
            .append("history", new ArrayList<>(Arrays.asList(
                new Document("event", "evt-1").append("authHashKey", authHashKey),
                new Document("event", "evt-2").append("authHashKey", authHashKey))));
    }

    // the caller is authorized on the configured services namespace, on
    // a non-services collection of the same database, AND on the same
    // collection name under a different database — the last grant keeps
    // the namespace-pair test authorized so only the redaction scope is
    // exercised
    private static Service_Model authorizedService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);

        List<Permissions_Model> readOnly = new ArrayList<>(List.of(Permissions_Model.READ));

        List<DataBase_Model> dataBases = new ArrayList<>();
        dataBases.add(new DataBase_Model(DATA_BASE, new ArrayList<>(Arrays.asList(
            new Collection_Model(SERVICES_COLLECTION, readOnly),
            new Collection_Model(OTHER_COLLECTION, readOnly)))));
        dataBases.add(new DataBase_Model(OTHER_DATA_BASE, new ArrayList<>(List.of(
            new Collection_Model(SERVICES_COLLECTION, readOnly)))));
        service.setDataBases(dataBases);

        return service;
    }

    private static void publishMongoConfig(
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, null,
                DATA_BASE, SERVICES_COLLECTION, "configs", "serviceReports", "tokens"),
            true));
    }
}
