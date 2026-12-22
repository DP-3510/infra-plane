package io.github.dp3510.infra_plane.services;
// java
import java.util.ArrayList;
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
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.repositories.WriteTestFakes;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.QuickEntitiesAccess;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers ServiceReports_Service.replaceContentOfOwnedById (st-02 /
// concurrency-audit F1): the service must mutate a repository-fresh
// ServiceReport_Model copy — never the live instance held by
// SavedServiceReports — so a failed replaceById cannot poison the
// shared cache and no thread ever observes a half-mutated model.
// The authorized path is exercised end-to-end through
// SecurityController/QuickEntitiesAccess against the static Saved*
// caches; the repository runs on the WriteTestFakes in-memory
// collection for the success path and on the recording proxy
// collection (replaceOne -> driver-level failure) for the failure path
public class ServiceReportReplaceContentTest {

    private static final String DATA_BASE = "infra-plane-replace-content-db";
    private static final String SERVICE_ID = "svc-replace-content";
    private static final String REPORT_ID = "rep-replace-content";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;
    private ServiceReports_RepositoryImpl repository;
    private ServiceReports_Service service;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();
        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            DATA_BASE, "services", "configs", "service-reports", "tokens",
            true);
        clearAllSavedStores();

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));

        this.repository = new ServiceReports_RepositoryImpl(this.factory);
        this.service = new ServiceReports_Service(this.repository);
    }

    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — the F1 regression: a failed repository write must leave
    // the live cached model byte-identical
    @Test
    public void failedRepositoryWriteLeavesTheCachedModelUntouched(
    ) {
        Map<String, Object> cachedContent = cachedContent();
        ServiceReport_Model cachedReport = seedAuthorizedReport(cachedContent);

        // switch the factory to the recording proxy collection: find()
        // still yields the stored document so fetchById succeeds, but
        // replaceOne returns null and the repository surfaces an
        // EXCEPTION — a genuine mid-write failure
        this.factory.setScriptedResult(null);
        this.factory.setFindResult(storedReportDocument());

        Map<String, Object> newContent = newContent();
        ProcessingResult<String> result = this.service.replaceContentOfOwnedById(
            SERVICE_ID, AUTH_HASH, REPORT_ID, newContent);

        assertFalse(result.getSuccess(), "A failed repository write must not report success.");
        assertEquals("original", cachedReport.getContent().get("marker"),
            "The cached model content must be unchanged after a failed write.");
        assertSame(cachedContent, cachedReport.getContent(),
            "The cached model must still reference its original content map.");

        // whatever the cache now serves must come from the persisted
        // state — never the un-persisted "new" content (the repository
        // may evict-before-write per st-14, so a refetch is legitimate;
        // what is forbidden is the cache holding content the DB rejected)
        ServiceReport_Model served = QuickEntitiesAccess.fetchServiceReport(REPORT_ID);
        if (served != null)
            assertFalse("new".equals(served.getContent().get("marker")),
                "The cache must never serve content whose write failed.");
    }

    @Test
    public void repositoryFetchMissSurfacesWarningAndKeepsTheCacheUntouched(
    ) {
        Map<String, Object> cachedContent = cachedContent();
        ServiceReport_Model cachedReport = seedAuthorizedReport(cachedContent);

        // the store holds no document for the id: fetchById misses and
        // the service must surface the WARNING without touching the
        // cached model
        this.factory.setScriptedResult(null);
        this.factory.setFindResult(null);

        ProcessingResult<String> result = this.service.replaceContentOfOwnedById(
            SERVICE_ID, AUTH_HASH, REPORT_ID, newContent());

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A repository fetch miss must surface WARNING, got: " + result.getMessage());
        assertEquals("original", cachedReport.getContent().get("marker"));
        // no repository write ran, so the shared cached instance must
        // still be the one the cache serves, unmutated
        ServiceReport_Model served = QuickEntitiesAccess.fetchServiceReport(REPORT_ID);
        assertNotNull(served);
        assertSame(cachedReport, served);
        assertEquals("original", served.getContent().get("marker"));
    }

    // TESTS — the success path: the fresh copy is persisted AND the
    // cache is updated by the repository write-through, while the
    // previously shared instance remains unmodified
    @Test
    public void successfulWritePersistsTheFreshCopyAndUpdatesTheCache(
    ) {
        seedStoreWithReport();

        Map<String, Object> cachedContent = cachedContent();
        ServiceReport_Model cachedReport = seedAuthorizedReport(cachedContent);

        Map<String, Object> newContent = newContent();
        ProcessingResult<String> result = this.service.replaceContentOfOwnedById(
            SERVICE_ID, AUTH_HASH, REPORT_ID, newContent);

        assertTrue(result.getSuccess(), "The authorized replace must succeed: " + result.getMessage());

        Document stored = this.state.get(REPORT_ID);
        assertNotNull(stored, "The document must be stored.");
        assertEquals("new", ((Map<?, ?>) stored.get("content")).get("marker"),
            "The persisted document must carry the new content.");

        ServiceReport_Model served = QuickEntitiesAccess.fetchServiceReport(REPORT_ID);
        assertNotNull(served);
        assertNotSame(cachedReport, served,
            "The cache must serve a repository-built instance, never the pre-write shared one.");
        assertEquals("new", served.getContent().get("marker"),
            "The cache must reflect the persisted content after the write.");

        assertEquals("original", cachedReport.getContent().get("marker"),
            "The previously shared cached instance must never have been mutated.");
    }

    // TOOLS — seed an authorized service + a cached report whose
    // instance is the shared object under test; returns the cached
    // model so tests can assert on it directly
    private static ServiceReport_Model seedAuthorizedReport(
        Map<String, Object> content
    ) {
        SavedServices.add(SERVICE_ID, ownerService());

        ServiceReport_Model cachedReport = new ServiceReport_Model(
            REPORT_ID, true, new ArrayList<>(List.of(SERVICE_ID)), content);
        SavedServiceReports.add(REPORT_ID, cachedReport);
        return cachedReport;
    }

    // seeds the in-memory store through the real repository place()
    // path — content must be a Document because fetchById decodes it
    // via Document.get("content", Document.class)
    private void seedStoreWithReport(
    ) {
        ServiceReport_Model persisted = new ServiceReport_Model();
        persisted.setId(REPORT_ID);
        persisted.setIsActive(true);
        persisted.setOwners(new ArrayList<>(List.of(SERVICE_ID)));
        persisted.setContent(new Document("marker", "persisted"));

        ProcessingResult<String> placed = this.repository.place(persisted);
        assertTrue(placed.getSuccess(), "Seeding the store must succeed: " + placed.getMessage());
    }

    private static Service_Model ownerService(
    ) {
        Service_Model service = new Service_Model();
        service.setId(SERVICE_ID);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>(List.of(
            new Report_Model(REPORT_ID,
                new ArrayList<>(List.of(
                    Permissions_Model.READ,
                    Permissions_Model.WRITE,
                    Permissions_Model.DELETE))))));
        return service;
    }

    private static Map<String, Object> cachedContent(
    ) {
        Map<String, Object> content = new HashMap<>();
        content.put("marker", "original");
        return content;
    }

    // the replacement content is a Document (not a HashMap) because it
    // round-trips through the fake store and fetchById decodes it via
    // Document.get("content", Document.class) — a HashMap would
    // ClassCastException on the read-through repopulation
    private static Map<String, Object> newContent(
    ) {
        return new Document("marker", "new");
    }

    private static Document storedReportDocument(
    ) {
        return new Document("_id", REPORT_ID)
            .append("isActive", true)
            .append("owners", new ArrayList<>(List.of(SERVICE_ID)))
            .append("content", new Document("marker", "persisted"));
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
