package io.github.dp3510.infra_plane.commands.entities.list;
// java
import java.util.Map;
import java.util.Set;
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
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-wrapper tests for commands/entities/list/* (st-36): the six
// list commands are thin shells over SavedEntitiesListCommandBase —
// each per-type command must bind to ITS OWN Saved* store (ids +
// last-activity), the composite SavedEntitiesListCommand must delegate
// to all four per-type commands, and processing() must never let an
// exception escape (empty and populated stores both covered). Output
// goes to Output.printSection -> System.out, so the assertions pin the
// store binding through exposed fetcher overrides plus the
// no-throw/processing contract
public class SavedEntitiesListCommandsTest {

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    @AfterEach
    public void tearDown(
    ) {
        clearAllSavedStores();
        ModuleManager.resetForTests();
    }

    // STORE BINDING — each command reads its own Saved* cache
    @Test
    public void eachListCommandBindsToItsOwnStore(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        ExposedServicesList services = new ExposedServicesList();
        assertEquals(Set.of("svc-1"), services.ids());
        assertTrue(services.activity().containsKey("svc-1"));

        ExposedConfigsList configs = new ExposedConfigsList();
        assertEquals(Set.of("cfg-1"), configs.ids());
        assertTrue(configs.activity().containsKey("cfg-1"));

        ExposedReportsList reports = new ExposedReportsList();
        assertEquals(Set.of("rep-1"), reports.ids());
        assertTrue(reports.activity().containsKey("rep-1"));

        ExposedTokensList tokens = new ExposedTokensList();
        assertEquals(Set.of("tok-1"), tokens.ids());
        assertTrue(tokens.activity().containsKey("tok-1"));
    }

    @Test
    public void listCommandsDoNotLeakForeignStoreEntries(
    ) {
        // a services entry must not appear in the configs command's view
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());

        assertFalse(new ExposedConfigsList().ids().contains("svc-1"));
        assertFalse(new ExposedServicesList().ids().contains("cfg-1"));
    }

    // PROCESSING — empty and populated stores, no exception may escape
    @Test
    public void perTypeCommandsProcessEmptyStoresWithoutThrowing(
    ) {
        new SavedServicesListCommand().processing();
        new SavedConfigsListCommand().processing();
        new SavedReportsListCommand().processing();
        new SavedTokensListCommand().processing();
    }

    @Test
    public void perTypeCommandsProcessPopulatedStoresWithoutThrowing(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        new SavedServicesListCommand().processing();
        new SavedConfigsListCommand().processing();
        new SavedReportsListCommand().processing();
        new SavedTokensListCommand().processing();
    }

    @Test
    public void compositeCommandDelegatesToAllFourStores(
    ) {
        SavedServices.add("svc-1", new Service_Model());
        SavedConfigs.add("cfg-1", new Config_Model());
        SavedServiceReports.add("rep-1", new ServiceReport_Model());
        SavedTokens.add("tok-1", new Token_Model());

        // the composite runs all four sub-commands; the contract is that
        // processing() completes without an exception escaping — each
        // sub-command reads its own store (proven above)
        new SavedEntitiesListCommand().processing();
    }

    // HELPERS
    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();
        SavedServiceReports.resetPerformanceConfig();
        SavedTokens.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
        SavedTokens.deleteAll();
    }

    // exposed fetcher doubles — the protected hooks become public so the
    // test can pin which Saved* store each command binds to
    private static class ExposedServicesList extends SavedServicesListCommand {
        Set<String> ids() { return fetchSavedEntityIds(); }
        Map<String, Long> activity() { return fetchLastActivity(); }
    }

    private static class ExposedConfigsList extends SavedConfigsListCommand {
        Set<String> ids() { return fetchSavedEntityIds(); }
        Map<String, Long> activity() { return fetchLastActivity(); }
    }

    private static class ExposedReportsList extends SavedReportsListCommand {
        Set<String> ids() { return fetchSavedEntityIds(); }
        Map<String, Long> activity() { return fetchLastActivity(); }
    }

    private static class ExposedTokensList extends SavedTokensListCommand {
        Set<String> ids() { return fetchSavedEntityIds(); }
        Map<String, Long> activity() { return fetchLastActivity(); }
    }
}
