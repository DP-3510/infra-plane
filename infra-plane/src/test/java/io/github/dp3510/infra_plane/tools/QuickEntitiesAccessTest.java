package io.github.dp3510.infra_plane.tools;
// java
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
// own
import io.github.dp3510.infra_plane.execution.FakeConfigsRepository;
import io.github.dp3510.infra_plane.execution.FakeServiceReportsRepository;
import io.github.dp3510.infra_plane.execution.FakeServicesRepository;
import io.github.dp3510.infra_plane.execution.FakeTokensRepository;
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

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

// covers every QuickEntitiesAccess fetch path for all four entity
// kinds: cache hit short-circuits before the repository module is even
// resolved, a missing repository module collapses the fetch to null
// (WARNING — distinct from the entity-absent WARNING), a repository
// fetch failure collapses to null, and a repository success populates
// the Saved* cache so a later fetch — even after the module is
// unregistered — resolves from RAM. The in-memory Fake*Repository
// doubles from the execution package are registered as typed modules;
// the four deleteAll() calls + ModuleManager.resetForTests() in tearDown
// keep the static caches and registry clean for the rest of the suite
public class QuickEntitiesAccessTest {

    private static final String SERVICE_ID = "svc-fetch";
    private static final String CONFIG_ID = "config-fetch";
    private static final String REPORT_ID = "report-fetch";
    private static final String TOKEN_ID = "token-fetch";

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
        SavedTokens.deleteAll();
        ModuleManager.resetForTests();
    }

    // TESTS — fetchService
    @Test
    public void fetchServiceReturnsCachedInstanceWithoutRepository(
    ) {
        Service_Model cached = newService(SERVICE_ID);
        SavedServices.add(SERVICE_ID, cached);
        // deliberately no repository module registered — the cache probe
        // must win before fetchRequiredModule is ever consulted

        assertSame(cached, QuickEntitiesAccess.fetchService(SERVICE_ID));
    }

    @Test
    public void fetchServiceReturnsNullWhenRepositoryModuleMissing(
    ) {
        assertNull(QuickEntitiesAccess.fetchService(SERVICE_ID));
    }

    @Test
    public void fetchServiceReturnsNullWhenRepositoryFetchFails(
    ) {
        ModuleManager.addModule(Services_RepositoryInt.class, new FakeServicesRepository());
        // id absent from the fake -> fetchById returns an error result

        assertNull(QuickEntitiesAccess.fetchService(SERVICE_ID));
    }

    @Test
    public void fetchServicePopulatesCacheOnRepositorySuccess(
    ) {
        FakeServicesRepository repository = new FakeServicesRepository();
        Service_Model stored = newService(SERVICE_ID);
        repository.place(stored);
        ModuleManager.addModule(Services_RepositoryInt.class, repository);

        Service_Model fetched = QuickEntitiesAccess.fetchService(SERVICE_ID);

        assertSame(stored, fetched);
        // second fetch resolves from SavedServices — prove it by
        // unregistering the module entirely; the cache must still serve
        ModuleManager.removeModule(Services_RepositoryInt.class);
        assertSame(stored, QuickEntitiesAccess.fetchService(SERVICE_ID));
    }

    // TESTS — fetchConfig
    @Test
    public void fetchConfigReturnsCachedInstanceWithoutRepository(
    ) {
        Config_Model cached = newConfig(CONFIG_ID);
        SavedConfigs.add(CONFIG_ID, cached);

        assertSame(cached, QuickEntitiesAccess.fetchConfig(CONFIG_ID));
    }

    @Test
    public void fetchConfigReturnsNullWhenRepositoryModuleMissing(
    ) {
        assertNull(QuickEntitiesAccess.fetchConfig(CONFIG_ID));
    }

    @Test
    public void fetchConfigReturnsNullWhenRepositoryFetchFails(
    ) {
        ModuleManager.addModule(Configs_RepositoryInt.class, new FakeConfigsRepository());

        assertNull(QuickEntitiesAccess.fetchConfig(CONFIG_ID));
    }

    @Test
    public void fetchConfigPopulatesCacheOnRepositorySuccess(
    ) {
        FakeConfigsRepository repository = new FakeConfigsRepository();
        Config_Model stored = newConfig(CONFIG_ID);
        repository.place(stored);
        ModuleManager.addModule(Configs_RepositoryInt.class, repository);

        Config_Model fetched = QuickEntitiesAccess.fetchConfig(CONFIG_ID);

        assertSame(stored, fetched);
        ModuleManager.removeModule(Configs_RepositoryInt.class);
        assertSame(stored, QuickEntitiesAccess.fetchConfig(CONFIG_ID));
    }

    // TESTS — fetchServiceReport
    @Test
    public void fetchServiceReportReturnsCachedInstanceWithoutRepository(
    ) {
        ServiceReport_Model cached = newServiceReport(REPORT_ID);
        SavedServiceReports.add(REPORT_ID, cached);

        assertSame(cached, QuickEntitiesAccess.fetchServiceReport(REPORT_ID));
    }

    @Test
    public void fetchServiceReportReturnsNullWhenRepositoryModuleMissing(
    ) {
        assertNull(QuickEntitiesAccess.fetchServiceReport(REPORT_ID));
    }

    @Test
    public void fetchServiceReportReturnsNullWhenRepositoryFetchFails(
    ) {
        ModuleManager.addModule(ServiceReports_RepositoryInt.class, new FakeServiceReportsRepository());

        assertNull(QuickEntitiesAccess.fetchServiceReport(REPORT_ID));
    }

    @Test
    public void fetchServiceReportPopulatesCacheOnRepositorySuccess(
    ) {
        FakeServiceReportsRepository repository = new FakeServiceReportsRepository();
        ServiceReport_Model stored = newServiceReport(REPORT_ID);
        repository.place(stored);
        ModuleManager.addModule(ServiceReports_RepositoryInt.class, repository);

        ServiceReport_Model fetched = QuickEntitiesAccess.fetchServiceReport(REPORT_ID);

        assertSame(stored, fetched);
        ModuleManager.removeModule(ServiceReports_RepositoryInt.class);
        assertSame(stored, QuickEntitiesAccess.fetchServiceReport(REPORT_ID));
    }

    // TESTS — fetchToken
    @Test
    public void fetchTokenReturnsCachedInstanceWithoutRepository(
    ) {
        Token_Model cached = newToken(TOKEN_ID);
        SavedTokens.add(TOKEN_ID, cached);

        assertSame(cached, QuickEntitiesAccess.fetchToken(TOKEN_ID));
    }

    @Test
    public void fetchTokenReturnsNullWhenRepositoryModuleMissing(
    ) {
        assertNull(QuickEntitiesAccess.fetchToken(TOKEN_ID));
    }

    @Test
    public void fetchTokenReturnsNullWhenRepositoryFetchFails(
    ) {
        ModuleManager.addModule(Tokens_RepositoryInt.class, new FakeTokensRepository());

        assertNull(QuickEntitiesAccess.fetchToken(TOKEN_ID));
    }

    @Test
    public void fetchTokenPopulatesCacheOnRepositorySuccess(
    ) {
        FakeTokensRepository repository = new FakeTokensRepository();
        Token_Model stored = newToken(TOKEN_ID);
        repository.place(stored);
        ModuleManager.addModule(Tokens_RepositoryInt.class, repository);

        Token_Model fetched = QuickEntitiesAccess.fetchToken(TOKEN_ID);

        assertSame(stored, fetched);
        ModuleManager.removeModule(Tokens_RepositoryInt.class);
        assertSame(stored, QuickEntitiesAccess.fetchToken(TOKEN_ID));
    }

    // TOOLS
    private static Service_Model newService(
        String id
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        return service;
    }

    private static Config_Model newConfig(
        String id
    ) {
        Config_Model config = new Config_Model();
        config.setId(id);
        return config;
    }

    private static ServiceReport_Model newServiceReport(
        String id
    ) {
        ServiceReport_Model report = new ServiceReport_Model();
        report.setId(id);
        return report;
    }

    private static Token_Model newToken(
        String id
    ) {
        Token_Model token = new Token_Model();
        token.setId(id);
        return token;
    }
}
