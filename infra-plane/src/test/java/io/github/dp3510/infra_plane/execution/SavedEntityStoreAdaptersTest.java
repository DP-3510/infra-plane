package io.github.dp3510.infra_plane.execution;
// java
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the four SavedEntityStoreInt adapters end-to-end against the
// real Saved* caches and QuickEntitiesAccess — identity fields,
// detached id snapshots, wipe, repository-backed refetchItem and the
// count-then-wipe purge contract
public class SavedEntityStoreAdaptersTest {

    private FakeTokensRepository tokensRepository;
    private FakeServicesRepository servicesRepository;
    private FakeConfigsRepository configsRepository;
    private FakeServiceReportsRepository serviceReportsRepository;

    @BeforeEach
    public void setUp(
    ) {
        clearAllSavedStores();

        this.tokensRepository = new FakeTokensRepository();
        this.servicesRepository = new FakeServicesRepository();
        this.configsRepository = new FakeConfigsRepository();
        this.serviceReportsRepository = new FakeServiceReportsRepository();

        ModuleManager.addModule(Tokens_RepositoryInt.class, this.tokensRepository);
        ModuleManager.addModule(Services_RepositoryInt.class, this.servicesRepository);
        ModuleManager.addModule(Configs_RepositoryInt.class, this.configsRepository);
        ModuleManager.addModule(ServiceReports_RepositoryInt.class, this.serviceReportsRepository);
    }

    @AfterEach
    public void tearDown(
    ) {
        // one registry reset replaces the four per-type removeModule calls
        ModuleManager.resetForTests();

        clearAllSavedStores();
    }

    // TESTS — identity
    @Test
    public void adaptersExposeStableIdentity(
    ) {
        assertEquals("tokens", SavedTokensStoreAdapter.INSTANCE.getEntityKey());
        assertEquals("Saved tokens", SavedTokensStoreAdapter.INSTANCE.getStoreName());
        assertEquals("services", SavedServicesStoreAdapter.INSTANCE.getEntityKey());
        assertEquals("Saved services", SavedServicesStoreAdapter.INSTANCE.getStoreName());
        assertEquals("configs", SavedConfigsStoreAdapter.INSTANCE.getEntityKey());
        assertEquals("Saved configs", SavedConfigsStoreAdapter.INSTANCE.getStoreName());
        assertEquals("reports", SavedServiceReportsStoreAdapter.INSTANCE.getEntityKey());
        assertEquals("Saved reports", SavedServiceReportsStoreAdapter.INSTANCE.getStoreName());
    }

    // TESTS — tokens adapter
    @Test
    public void tokensAdapterSnapshotsWipesRefetchesAndPurges(
    ) {
        SavedTokens.add("token-a", new Token_Model());
        SavedTokens.add("token-b", new Token_Model());

        this.tokensRepository.putToken("token-a");
        this.tokensRepository.putToken("token-b");

        SavedEntityStoreInt store = SavedTokensStoreAdapter.INSTANCE;

        List<String> snapshot = store.snapshotIds();
        assertEquals(2, snapshot.size());

        // the snapshot is detached — mutating the cache must not leak
        SavedTokens.delete("token-a");
        assertEquals(2, snapshot.size());

        store.wipe();
        assertEquals(0, SavedTokens.keySet().size());

        assertTrue(store.refetchItem("token-a"));
        assertTrue(SavedTokens.contains("token-a"));
        assertFalse(store.refetchItem("token-missing"));

        SavedTokens.add("token-c", new Token_Model());
        // cache now holds token-a (refetched) + token-c = 2 entries
        assertEquals(2, store.purge());
        assertEquals(0, SavedTokens.keySet().size());
    }

    // TESTS — services adapter
    @Test
    public void servicesAdapterSnapshotsWipesRefetchesAndPurges(
    ) {
        SavedServices.add("service-a", new Service_Model());
        this.servicesRepository.putService("service-a");

        SavedEntityStoreInt store = SavedServicesStoreAdapter.INSTANCE;

        assertEquals(1, store.snapshotIds().size());

        store.wipe();
        assertEquals(0, SavedServices.keySet().size());

        assertTrue(store.refetchItem("service-a"));
        assertTrue(SavedServices.contains("service-a"));
        assertFalse(store.refetchItem("service-missing"));

        assertEquals(1, store.purge());
        assertEquals(0, SavedServices.keySet().size());
    }

    // TESTS — configs adapter
    @Test
    public void configsAdapterSnapshotsWipesRefetchesAndPurges(
    ) {
        SavedConfigs.add("config-a", new Config_Model());
        this.configsRepository.putConfig("config-a");

        SavedEntityStoreInt store = SavedConfigsStoreAdapter.INSTANCE;

        assertEquals(1, store.snapshotIds().size());

        store.wipe();
        assertEquals(0, SavedConfigs.keySet().size());

        assertTrue(store.refetchItem("config-a"));
        assertTrue(SavedConfigs.contains("config-a"));
        assertFalse(store.refetchItem("config-missing"));

        assertEquals(1, store.purge());
        assertEquals(0, SavedConfigs.keySet().size());
    }

    // TESTS — reports adapter
    @Test
    public void reportsAdapterSnapshotsWipesRefetchesAndPurges(
    ) {
        SavedServiceReports.add("report-a", new ServiceReport_Model());
        this.serviceReportsRepository.putServiceReport("report-a");

        SavedEntityStoreInt store = SavedServiceReportsStoreAdapter.INSTANCE;

        assertEquals(1, store.snapshotIds().size());

        store.wipe();
        assertEquals(0, SavedServiceReports.keySet().size());

        assertTrue(store.refetchItem("report-a"));
        assertTrue(SavedServiceReports.contains("report-a"));
        assertFalse(store.refetchItem("report-missing"));

        assertEquals(1, store.purge());
        assertEquals(0, SavedServiceReports.keySet().size());
    }

    // TOOLS
    private void clearAllSavedStores() {
        // deleteAll() wipes both maps (entities + lastActivity) under the
        // class monitor — lastActivityList() returns a snapshot since fix-01
        // so it can no longer be cleared through the public accessor
        SavedTokens.deleteAll();
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
    }
}
