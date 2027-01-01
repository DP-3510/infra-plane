package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicReference;
// mvn
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.ServiceReports_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Services_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.implementations.Tokens_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-14 evict-before-write cache ordering of the four entity
// repositories (concurrency-audit F3 / remediation C3): replaceById and
// removeById drop the Saved* entry BEFORE the Mongo op so no post-commit
// window exists where SecurityController authz checks still see the
// pre-write model; a failed or 0-match write leaves the cache empty and
// the next read-through fetch repopulates from the DB (self-healing,
// never divergent); place keeps write-then-cache with the documented
// Saved*.update no-op asymmetry for uncached ids. Ordering is proven
// through WriteTestFakes' writeHook — it observes Saved*.contains(id)
// at the exact moment the Mongo write executes — and write failures are
// simulated through failNextWrite, all on the in-memory collection, no
// live MongoDB required
public class EntityRepositoryCacheOrderingTest {

    private static final String DATA_BASE = "infra-plane-cache-ordering-db";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private WriteTestFakes.InMemoryCollection state;
    private MongoDBModuleState mongoState;

    private Configs_RepositoryImpl configsRepository;
    private Services_RepositoryImpl servicesRepository;
    private Tokens_RepositoryImpl tokensRepository;
    private ServiceReports_RepositoryImpl serviceReportsRepository;

    // SETUP
    @BeforeEach
    public void setUp(
    ) {
        this.mongoState = RepositoryTestFakes.captureMongoDBModuleState();

        RepositoryTestFakes.publishMongoDBModuleState(
            null, null, null, null,
            DATA_BASE, "services", "configs", "service-reports", "tokens",
            true);

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = WriteTestFakes.inMemoryCollection();
        this.factory.setScriptedResult(WriteTestFakes.collectionResult(this.state));

        this.configsRepository = new Configs_RepositoryImpl(this.factory);
        this.servicesRepository = new Services_RepositoryImpl(this.factory);
        this.tokensRepository = new Tokens_RepositoryImpl(this.factory);
        this.serviceReportsRepository = new ServiceReports_RepositoryImpl(this.factory);
    }

    // TEARDOWN — the published MongoDBModule state is process-global,
    // so every test restores the captured snapshot; the Saved* caches
    // and the fake write hook are cleared so no entity or observer
    // leaks into a sibling test class
    @AfterEach
    public void tearDown(
    ) {
        RepositoryTestFakes.restoreMongoDBModuleState(this.mongoState);
        this.state.setWriteHook(null);
        SavedConfigs.deleteAll();
        SavedServices.deleteAll();
        SavedTokens.deleteAll();
        SavedServiceReports.deleteAll();
    }

    // TESTS — configs
    @Test
    public void configRemoveEvictsCacheBeforeDeleteOne(
    ) {
        this.configsRepository.place(configModel("cfg-del"));
        SavedConfigs.add("cfg-del", configModel("cfg-del"));
        assertTrue(SavedConfigs.contains("cfg-del"));

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("deleteOne".equals(name))
                cachedAtWrite.set(SavedConfigs.contains("cfg-del"));
        });

        ProcessingResult<String> removed = this.configsRepository.removeById("cfg-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertFalse(SavedConfigs.contains("cfg-del"),
            "The cache entry must stay evicted after the delete commits.");
        assertNotNull(cachedAtWrite.get(), "The write hook must observe the deleteOne call.");
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when deleteOne executes.");
    }

    @Test
    public void configRemoveWriteFailureSelfHealsFromDb(
    ) {
        this.configsRepository.place(configModel("cfg-fail"));
        SavedConfigs.add("cfg-fail", configModel("cfg-fail"));

        this.state.failNextWrite("deleteOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> removed = this.configsRepository.removeById("cfg-fail");

        assertFalse(removed.getSuccess(), "A failed delete must not report success.");
        assertFalse(SavedConfigs.contains("cfg-fail"),
            "The cache entry must be evicted even though the delete failed.");

        // self-heal: the DB document survived, so the next read-through
        // fetch repopulates the cache with authoritative state
        ProcessingResult<Config_Model> fetched = this.configsRepository.fetchById("cfg-fail");
        assertTrue(fetched.getSuccess(), "The DB document must survive the failed delete.");
        assertFalse(fetched.getData().getIsActive(), "The fetched model must be the pre-write state.");

        SavedConfigs.add("cfg-fail", fetched.getData());
        assertTrue(SavedConfigs.contains("cfg-fail"),
            "The read-through repopulation must restore the cache entry.");
    }

    @Test
    public void configReplaceEvictsBeforeWriteAndDoesNotRewarm(
    ) {
        this.configsRepository.place(configModel("cfg-rep"));
        SavedConfigs.add("cfg-rep", configModel("cfg-rep"));

        Config_Model replacement = configModel("cfg-rep");
        replacement.setIsActive(true);

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("replaceOne".equals(name))
                cachedAtWrite.set(SavedConfigs.contains("cfg-rep"));
        });

        ProcessingResult<String> replaced = this.configsRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertFalse(SavedConfigs.contains("cfg-rep"),
            "The cache must NOT be re-warmed after a successful replace.");
        assertNotNull(cachedAtWrite.get(), "The write hook must observe the replaceOne call.");
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when replaceOne executes.");

        ProcessingResult<Config_Model> fetched = this.configsRepository.fetchById("cfg-rep");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive(),
            "The read-through fetch must return the post-write document.");
    }

    @Test
    public void configReplaceWriteFailureLeavesCacheEmpty(
    ) {
        this.configsRepository.place(configModel("cfg-rep-fail"));
        SavedConfigs.add("cfg-rep-fail", configModel("cfg-rep-fail"));

        this.state.failNextWrite("replaceOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> replaced = this.configsRepository.replaceById(configModel("cfg-rep-fail"));

        assertFalse(replaced.getSuccess(), "A failed replace must not report success.");
        assertFalse(SavedConfigs.contains("cfg-rep-fail"),
            "The cache entry must be evicted even though the replace failed.");

        ProcessingResult<Config_Model> fetched = this.configsRepository.fetchById("cfg-rep-fail");
        assertTrue(fetched.getSuccess(), "The pre-write document must still be fetchable.");
    }

    @Test
    public void configPlaceCacheAsymmetryIsDocumentedBehavior(
    ) {
        // uncached id: Saved*.update no-ops — the entity stays uncached
        // until the next read-through fetch (documented C3 asymmetry)
        Config_Model placed = configModel("cfg-new");
        assertTrue(this.configsRepository.place(placed).getSuccess());
        assertFalse(SavedConfigs.contains("cfg-new"),
            "place must not populate the cache for an uncached id.");

        // cached stale entry for an id absent from the DB: a successful
        // place DOES update the cached entry (update replaces, never adds)
        SavedConfigs.add("cfg-stale", configModel("cfg-stale"));
        Config_Model fresh = configModel("cfg-stale");
        assertTrue(this.configsRepository.place(fresh).getSuccess());
        assertSame(fresh, SavedConfigs.get("cfg-stale"),
            "place must replace an already-cached entry with the placed model.");
    }

    // TESTS — services
    @Test
    public void serviceRemoveEvictsCacheBeforeDeleteOne(
    ) {
        this.servicesRepository.place(serviceModel("svc-del"));
        SavedServices.add("svc-del", serviceModel("svc-del"));

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("deleteOne".equals(name))
                cachedAtWrite.set(SavedServices.contains("svc-del"));
        });

        ProcessingResult<String> removed = this.servicesRepository.removeById("svc-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertFalse(SavedServices.contains("svc-del"));
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when deleteOne executes.");
    }

    @Test
    public void serviceRemoveWriteFailureSelfHealsFromDb(
    ) {
        this.servicesRepository.place(serviceModel("svc-fail"));
        SavedServices.add("svc-fail", serviceModel("svc-fail"));

        this.state.failNextWrite("deleteOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> removed = this.servicesRepository.removeById("svc-fail");

        assertFalse(removed.getSuccess());
        assertFalse(SavedServices.contains("svc-fail"));

        ProcessingResult<Service_Model> fetched = this.servicesRepository.fetchById("svc-fail");
        assertTrue(fetched.getSuccess(), "The DB document must survive the failed delete.");

        SavedServices.add("svc-fail", fetched.getData());
        assertTrue(SavedServices.contains("svc-fail"));
    }

    @Test
    public void serviceReplaceEvictsBeforeWriteAndDoesNotRewarm(
    ) {
        this.servicesRepository.place(serviceModel("svc-rep"));
        SavedServices.add("svc-rep", serviceModel("svc-rep"));

        Service_Model replacement = serviceModel("svc-rep");
        replacement.setIsActive(true);

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("replaceOne".equals(name))
                cachedAtWrite.set(SavedServices.contains("svc-rep"));
        });

        ProcessingResult<String> replaced = this.servicesRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertFalse(SavedServices.contains("svc-rep"),
            "The cache must NOT be re-warmed after a successful replace.");
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when replaceOne executes.");

        ProcessingResult<Service_Model> fetched = this.servicesRepository.fetchById("svc-rep");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void servicePlaceCacheAsymmetryIsDocumentedBehavior(
    ) {
        Service_Model placed = serviceModel("svc-new");
        assertTrue(this.servicesRepository.place(placed).getSuccess());
        assertFalse(SavedServices.contains("svc-new"),
            "place must not populate the cache for an uncached id.");

        SavedServices.add("svc-stale", serviceModel("svc-stale"));
        Service_Model fresh = serviceModel("svc-stale");
        assertTrue(this.servicesRepository.place(fresh).getSuccess());
        assertSame(fresh, SavedServices.get("svc-stale"),
            "place must replace an already-cached entry with the placed model.");
    }

    // TESTS — tokens
    @Test
    public void tokenRemoveEvictsCacheBeforeDeleteOne(
    ) {
        this.tokensRepository.place(tokenModel("tok-del"));
        SavedTokens.add("tok-del", tokenModel("tok-del"));

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("deleteOne".equals(name))
                cachedAtWrite.set(SavedTokens.contains("tok-del"));
        });

        ProcessingResult<String> removed = this.tokensRepository.removeById("tok-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertFalse(SavedTokens.contains("tok-del"));
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when deleteOne executes.");
    }

    @Test
    public void tokenRemoveWriteFailureSelfHealsFromDb(
    ) {
        this.tokensRepository.place(tokenModel("tok-fail"));
        SavedTokens.add("tok-fail", tokenModel("tok-fail"));

        this.state.failNextWrite("deleteOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> removed = this.tokensRepository.removeById("tok-fail");

        assertFalse(removed.getSuccess());
        assertFalse(SavedTokens.contains("tok-fail"));

        ProcessingResult<Token_Model> fetched = this.tokensRepository.fetchById("tok-fail");
        assertTrue(fetched.getSuccess(), "The DB document must survive the failed delete.");

        SavedTokens.add("tok-fail", fetched.getData());
        assertTrue(SavedTokens.contains("tok-fail"));
    }

    @Test
    public void tokenReplaceEvictsBeforeWriteAndDoesNotRewarm(
    ) {
        this.tokensRepository.place(tokenModel("tok-rep"));
        SavedTokens.add("tok-rep", tokenModel("tok-rep"));

        Token_Model replacement = tokenModel("tok-rep");
        replacement.setIsActive(true);

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("replaceOne".equals(name))
                cachedAtWrite.set(SavedTokens.contains("tok-rep"));
        });

        ProcessingResult<String> replaced = this.tokensRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertFalse(SavedTokens.contains("tok-rep"),
            "The cache must NOT be re-warmed after a successful replace.");
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when replaceOne executes.");

        ProcessingResult<Token_Model> fetched = this.tokensRepository.fetchById("tok-rep");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void tokenPlaceCacheAsymmetryIsDocumentedBehavior(
    ) {
        Token_Model placed = tokenModel("tok-new");
        assertTrue(this.tokensRepository.place(placed).getSuccess());
        assertFalse(SavedTokens.contains("tok-new"),
            "place must not populate the cache for an uncached id.");

        SavedTokens.add("tok-stale", tokenModel("tok-stale"));
        Token_Model fresh = tokenModel("tok-stale");
        assertTrue(this.tokensRepository.place(fresh).getSuccess());
        assertSame(fresh, SavedTokens.get("tok-stale"),
            "place must replace an already-cached entry with the placed model.");
    }

    // TESTS — service reports
    @Test
    public void serviceReportRemoveEvictsCacheBeforeDeleteOne(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-del"));
        SavedServiceReports.add("rep-del", serviceReportModel("rep-del"));

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("deleteOne".equals(name))
                cachedAtWrite.set(SavedServiceReports.contains("rep-del"));
        });

        ProcessingResult<String> removed = this.serviceReportsRepository.removeById("rep-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertFalse(SavedServiceReports.contains("rep-del"));
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when deleteOne executes.");
    }

    @Test
    public void serviceReportRemoveWriteFailureSelfHealsFromDb(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-fail"));
        SavedServiceReports.add("rep-fail", serviceReportModel("rep-fail"));

        this.state.failNextWrite("deleteOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> removed = this.serviceReportsRepository.removeById("rep-fail");

        assertFalse(removed.getSuccess());
        assertFalse(SavedServiceReports.contains("rep-fail"));

        ProcessingResult<ServiceReport_Model> fetched = this.serviceReportsRepository.fetchById("rep-fail");
        assertTrue(fetched.getSuccess(), "The DB document must survive the failed delete.");

        SavedServiceReports.add("rep-fail", fetched.getData());
        assertTrue(SavedServiceReports.contains("rep-fail"));
    }

    @Test
    public void serviceReportReplaceEvictsBeforeWriteAndDoesNotRewarm(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-rep"));
        SavedServiceReports.add("rep-rep", serviceReportModel("rep-rep"));

        ServiceReport_Model replacement = serviceReportModel("rep-rep");
        replacement.setIsActive(true);

        AtomicReference<Boolean> cachedAtWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if ("replaceOne".equals(name))
                cachedAtWrite.set(SavedServiceReports.contains("rep-rep"));
        });

        ProcessingResult<String> replaced = this.serviceReportsRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertFalse(SavedServiceReports.contains("rep-rep"),
            "The cache must NOT be re-warmed after a successful replace.");
        assertNotNull(cachedAtWrite.get());
        assertFalse(cachedAtWrite.get(),
            "The Saved* entry must already be evicted when replaceOne executes.");

        ProcessingResult<ServiceReport_Model> fetched = this.serviceReportsRepository.fetchById("rep-rep");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void serviceReportPlaceCacheAsymmetryIsDocumentedBehavior(
    ) {
        ServiceReport_Model placed = serviceReportModel("rep-new");
        assertTrue(this.serviceReportsRepository.place(placed).getSuccess());
        assertFalse(SavedServiceReports.contains("rep-new"),
            "place must not populate the cache for an uncached id.");

        SavedServiceReports.add("rep-stale", serviceReportModel("rep-stale"));
        ServiceReport_Model fresh = serviceReportModel("rep-stale");
        assertTrue(this.serviceReportsRepository.place(fresh).getSuccess());
        assertSame(fresh, SavedServiceReports.get("rep-stale"),
            "place must replace an already-cached entry with the placed model.");
    }

    // TESTS — in-window read-through re-warm (st-14 fix-r1, review F1)
    // the writeHook fires after the pre-write evict but BEFORE the store
    // mutation, i.e. exactly inside the evict→commit window: the hook
    // simulates a concurrent QuickEntitiesAccess.fetch* — cache miss →
    // fetchById reads the PRE-write document → Saved*.add re-caches it.
    // The post-commit Saved*.delete must then evict that re-warmed entry
    // so only committed state can ever be served; without it the stale
    // model would survive until idle-TTL (and lastActivity refreshes on
    // every hit, so a hot entity could stay stale indefinitely)
    @Test
    public void configReplaceInWindowFetchIsEvictedPostCommit(
    ) {
        this.configsRepository.place(configModel("cfg-rewarm"));
        SavedConfigs.add("cfg-rewarm", configModel("cfg-rewarm"));

        Config_Model replacement = configModel("cfg-rewarm");
        replacement.setIsActive(true);

        AtomicReference<Boolean> inWindowWasPreWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"replaceOne".equals(name)) return;

            ProcessingResult<Config_Model> inWindow = this.configsRepository.fetchById("cfg-rewarm");
            if (inWindow.getSuccess()) {
                inWindowWasPreWrite.set(!inWindow.getData().getIsActive());
                SavedConfigs.add("cfg-rewarm", inWindow.getData());
            }
        });

        ProcessingResult<String> replaced = this.configsRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertTrue(inWindowWasPreWrite.get() != null && inWindowWasPreWrite.get(),
            "The in-window fetch must have re-cached the PRE-write document.");
        assertFalse(SavedConfigs.contains("cfg-rewarm"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Config_Model> fetched = this.configsRepository.fetchById("cfg-rewarm");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive(),
            "The next fetch must serve the committed post-write document.");
    }

    @Test
    public void configRemoveInWindowFetchIsEvictedPostCommit(
    ) {
        this.configsRepository.place(configModel("cfg-rewarm-del"));
        SavedConfigs.add("cfg-rewarm-del", configModel("cfg-rewarm-del"));

        AtomicReference<Boolean> inWindowFetched = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"deleteOne".equals(name)) return;

            ProcessingResult<Config_Model> inWindow = this.configsRepository.fetchById("cfg-rewarm-del");
            inWindowFetched.set(inWindow.getSuccess());
            if (inWindow.getSuccess())
                SavedConfigs.add("cfg-rewarm-del", inWindow.getData());
        });

        ProcessingResult<String> removed = this.configsRepository.removeById("cfg-rewarm-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertTrue(inWindowFetched.get() != null && inWindowFetched.get(),
            "The in-window fetch must have re-cached the PRE-delete document.");
        assertFalse(SavedConfigs.contains("cfg-rewarm-del"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Config_Model> fetched = this.configsRepository.fetchById("cfg-rewarm-del");
        assertFalse(fetched.getSuccess(),
            "The deleted entity must not be fetchable after the committed delete.");
    }

    @Test
    public void serviceReplaceInWindowFetchIsEvictedPostCommit(
    ) {
        this.servicesRepository.place(serviceModel("svc-rewarm"));
        SavedServices.add("svc-rewarm", serviceModel("svc-rewarm"));

        Service_Model replacement = serviceModel("svc-rewarm");
        replacement.setIsActive(true);

        AtomicReference<Boolean> inWindowWasPreWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"replaceOne".equals(name)) return;

            ProcessingResult<Service_Model> inWindow = this.servicesRepository.fetchById("svc-rewarm");
            if (inWindow.getSuccess()) {
                inWindowWasPreWrite.set(!inWindow.getData().getIsActive());
                SavedServices.add("svc-rewarm", inWindow.getData());
            }
        });

        ProcessingResult<String> replaced = this.servicesRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertTrue(inWindowWasPreWrite.get() != null && inWindowWasPreWrite.get(),
            "The in-window fetch must have re-cached the PRE-write document.");
        assertFalse(SavedServices.contains("svc-rewarm"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Service_Model> fetched = this.servicesRepository.fetchById("svc-rewarm");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void serviceRemoveInWindowFetchIsEvictedPostCommit(
    ) {
        this.servicesRepository.place(serviceModel("svc-rewarm-del"));
        SavedServices.add("svc-rewarm-del", serviceModel("svc-rewarm-del"));

        AtomicReference<Boolean> inWindowFetched = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"deleteOne".equals(name)) return;

            ProcessingResult<Service_Model> inWindow = this.servicesRepository.fetchById("svc-rewarm-del");
            inWindowFetched.set(inWindow.getSuccess());
            if (inWindow.getSuccess())
                SavedServices.add("svc-rewarm-del", inWindow.getData());
        });

        ProcessingResult<String> removed = this.servicesRepository.removeById("svc-rewarm-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertTrue(inWindowFetched.get() != null && inWindowFetched.get());
        assertFalse(SavedServices.contains("svc-rewarm-del"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Service_Model> fetched = this.servicesRepository.fetchById("svc-rewarm-del");
        assertFalse(fetched.getSuccess());
    }

    @Test
    public void tokenReplaceInWindowFetchIsEvictedPostCommit(
    ) {
        this.tokensRepository.place(tokenModel("tok-rewarm"));
        SavedTokens.add("tok-rewarm", tokenModel("tok-rewarm"));

        Token_Model replacement = tokenModel("tok-rewarm");
        replacement.setIsActive(true);

        AtomicReference<Boolean> inWindowWasPreWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"replaceOne".equals(name)) return;

            ProcessingResult<Token_Model> inWindow = this.tokensRepository.fetchById("tok-rewarm");
            if (inWindow.getSuccess()) {
                inWindowWasPreWrite.set(!inWindow.getData().getIsActive());
                SavedTokens.add("tok-rewarm", inWindow.getData());
            }
        });

        ProcessingResult<String> replaced = this.tokensRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertTrue(inWindowWasPreWrite.get() != null && inWindowWasPreWrite.get(),
            "The in-window fetch must have re-cached the PRE-write document.");
        assertFalse(SavedTokens.contains("tok-rewarm"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Token_Model> fetched = this.tokensRepository.fetchById("tok-rewarm");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void tokenRemoveInWindowFetchIsEvictedPostCommit(
    ) {
        this.tokensRepository.place(tokenModel("tok-rewarm-del"));
        SavedTokens.add("tok-rewarm-del", tokenModel("tok-rewarm-del"));

        AtomicReference<Boolean> inWindowFetched = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"deleteOne".equals(name)) return;

            ProcessingResult<Token_Model> inWindow = this.tokensRepository.fetchById("tok-rewarm-del");
            inWindowFetched.set(inWindow.getSuccess());
            if (inWindow.getSuccess())
                SavedTokens.add("tok-rewarm-del", inWindow.getData());
        });

        ProcessingResult<String> removed = this.tokensRepository.removeById("tok-rewarm-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertTrue(inWindowFetched.get() != null && inWindowFetched.get());
        assertFalse(SavedTokens.contains("tok-rewarm-del"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<Token_Model> fetched = this.tokensRepository.fetchById("tok-rewarm-del");
        assertFalse(fetched.getSuccess());
    }

    @Test
    public void serviceReportReplaceInWindowFetchIsEvictedPostCommit(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-rewarm"));
        SavedServiceReports.add("rep-rewarm", serviceReportModel("rep-rewarm"));

        ServiceReport_Model replacement = serviceReportModel("rep-rewarm");
        replacement.setIsActive(true);

        AtomicReference<Boolean> inWindowWasPreWrite = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"replaceOne".equals(name)) return;

            ProcessingResult<ServiceReport_Model> inWindow = this.serviceReportsRepository.fetchById("rep-rewarm");
            if (inWindow.getSuccess()) {
                inWindowWasPreWrite.set(!inWindow.getData().getIsActive());
                SavedServiceReports.add("rep-rewarm", inWindow.getData());
            }
        });

        ProcessingResult<String> replaced = this.serviceReportsRepository.replaceById(replacement);

        assertTrue(replaced.getSuccess(), "Replace must succeed: " + replaced.getMessage());
        assertTrue(inWindowWasPreWrite.get() != null && inWindowWasPreWrite.get(),
            "The in-window fetch must have re-cached the PRE-write document.");
        assertFalse(SavedServiceReports.contains("rep-rewarm"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<ServiceReport_Model> fetched = this.serviceReportsRepository.fetchById("rep-rewarm");
        assertTrue(fetched.getSuccess());
        assertTrue(fetched.getData().getIsActive());
    }

    @Test
    public void serviceReportRemoveInWindowFetchIsEvictedPostCommit(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-rewarm-del"));
        SavedServiceReports.add("rep-rewarm-del", serviceReportModel("rep-rewarm-del"));

        AtomicReference<Boolean> inWindowFetched = new AtomicReference<>(null);
        this.state.setWriteHook(name -> {
            if (!"deleteOne".equals(name)) return;

            ProcessingResult<ServiceReport_Model> inWindow = this.serviceReportsRepository.fetchById("rep-rewarm-del");
            inWindowFetched.set(inWindow.getSuccess());
            if (inWindow.getSuccess())
                SavedServiceReports.add("rep-rewarm-del", inWindow.getData());
        });

        ProcessingResult<String> removed = this.serviceReportsRepository.removeById("rep-rewarm-del");

        assertTrue(removed.getSuccess(), "Remove must succeed: " + removed.getMessage());
        assertTrue(inWindowFetched.get() != null && inWindowFetched.get());
        assertFalse(SavedServiceReports.contains("rep-rewarm-del"),
            "The post-commit evict must remove the re-warmed stale entry.");

        ProcessingResult<ServiceReport_Model> fetched = this.serviceReportsRepository.fetchById("rep-rewarm-del");
        assertFalse(fetched.getSuccess());
    }

    // TESTS — replace write-failure coverage symmetry (review non-blocking F2)
    @Test
    public void serviceReplaceWriteFailureLeavesCacheEmpty(
    ) {
        this.servicesRepository.place(serviceModel("svc-rep-fail"));
        SavedServices.add("svc-rep-fail", serviceModel("svc-rep-fail"));

        this.state.failNextWrite("replaceOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> replaced = this.servicesRepository.replaceById(serviceModel("svc-rep-fail"));

        assertFalse(replaced.getSuccess(), "A failed replace must not report success.");
        assertFalse(SavedServices.contains("svc-rep-fail"),
            "The cache entry must be evicted even though the replace failed.");

        ProcessingResult<Service_Model> fetched = this.servicesRepository.fetchById("svc-rep-fail");
        assertTrue(fetched.getSuccess(), "The pre-write document must still be fetchable.");
    }

    @Test
    public void tokenReplaceWriteFailureLeavesCacheEmpty(
    ) {
        this.tokensRepository.place(tokenModel("tok-rep-fail"));
        SavedTokens.add("tok-rep-fail", tokenModel("tok-rep-fail"));

        this.state.failNextWrite("replaceOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> replaced = this.tokensRepository.replaceById(tokenModel("tok-rep-fail"));

        assertFalse(replaced.getSuccess(), "A failed replace must not report success.");
        assertFalse(SavedTokens.contains("tok-rep-fail"),
            "The cache entry must be evicted even though the replace failed.");

        ProcessingResult<Token_Model> fetched = this.tokensRepository.fetchById("tok-rep-fail");
        assertTrue(fetched.getSuccess(), "The pre-write document must still be fetchable.");
    }

    @Test
    public void serviceReportReplaceWriteFailureLeavesCacheEmpty(
    ) {
        this.serviceReportsRepository.place(serviceReportModel("rep-rep-fail"));
        SavedServiceReports.add("rep-rep-fail", serviceReportModel("rep-rep-fail"));

        this.state.failNextWrite("replaceOne", new RuntimeException("simulated mongo failure"));

        ProcessingResult<String> replaced = this.serviceReportsRepository.replaceById(serviceReportModel("rep-rep-fail"));

        assertFalse(replaced.getSuccess(), "A failed replace must not report success.");
        assertFalse(SavedServiceReports.contains("rep-rep-fail"),
            "The cache entry must be evicted even though the replace failed.");

        ProcessingResult<ServiceReport_Model> fetched = this.serviceReportsRepository.fetchById("rep-rep-fail");
        assertTrue(fetched.getSuccess(), "The pre-write document must still be fetchable.");
    }

    // OTHER — valid model builders (every field validate() requires is
    // non-null; the lists may stay empty)
    private static Config_Model configModel(
        String id
    ) {
        // content is a Document (a Map) so the in-memory fake round-trips
        // it exactly like the driver-decoded BSON document fetchById
        // expects via get("content", Document.class)
        return new Config_Model(id, false,
            new ArrayList<>(), new Document());
    }

    private static ServiceReport_Model serviceReportModel(
        String id
    ) {
        ServiceReport_Model model = new ServiceReport_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setOwners(new ArrayList<>());
        model.setContent(new Document());
        return model;
    }

    private static Token_Model tokenModel(
        String id
    ) {
        Token_Model model = new Token_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setOwners(new ArrayList<>());
        model.setAllowedServices(new HashMap<>());
        return model;
    }

    private static Service_Model serviceModel(
        String id
    ) {
        Service_Model model = new Service_Model();
        model.setId(id);
        model.setIsActive(false);
        model.setAuthHashKey("test-auth-hash-key");
        model.setOwnedConfigs(new ArrayList<>());
        model.setOwnedServiceReports(new ArrayList<>());
        model.setOwnedTokens(new ArrayList<>());
        model.setDataBases(new ArrayList<>());
        return model;
    }
}
