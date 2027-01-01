package io.github.dp3510.infra_plane.security;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.interfaces.logging.LxLogInterceptorInt;
import io.github.dp3510.core.tools.debugging.LogEvent;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers every branch of ValidateAction.serviceToServiceReport — the
// denied paths must emit a LogStatus.SECURITY event through the log
// pipeline (symmetric with serviceToCollection) while the return-value
// contract stays boolean-only. Events are captured by a test interceptor
// registered on LogOutputModule and unregistered in tearDown.
public class ValidateActionTest {

    private static final String SERVICE_ID = "svc-report-test";
    private static final String REPORT_ID = "report-1";

    private final List<LogEvent<?>> capturedEvents = new ArrayList<>();
    private final LxLogInterceptorInt captureInterceptor = new LxLogInterceptorInt() {
        @Override
        public String getInterceptorId() {
            return "validate-action-test-capture";
        }

        @Override
        public ProcessingResult<LogEvent<?>> intercept(
            LogEvent<?> event
        ) {
            synchronized (capturedEvents) {
                capturedEvents.add(event);
            }
            // quiet fabric — never generates a new log event (interceptor
            // contract) and returns the event unchanged so it still routes
            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "captured", event);
        }
    };

    @BeforeEach
    public void setUp(
    ) {
        LogOutputModule.getInstance().registerLogInterceptor(captureInterceptor);
    }

    @AfterEach
    public void tearDown(
    ) {
        LogOutputModule.getInstance().unregisterLogInterceptor(captureInterceptor);
        synchronized (capturedEvents) {
            capturedEvents.clear();
        }
    }

    // TESTS — argument guards (ERROR, no SECURITY denial)
    @Test
    public void serviceToServiceReportRejectsNullService() {
        boolean result = ValidateAction.serviceToServiceReport(null, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToServiceReportRejectsNullReportId() {
        Service_Model service = newServiceWithReports(report(REPORT_ID, Permissions_Model.READ));

        boolean result = ValidateAction.serviceToServiceReport(service, null, Permissions_Model.READ);

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToServiceReportRejectsNullPermission() {
        Service_Model service = newServiceWithReports(report(REPORT_ID, Permissions_Model.READ));

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, null);

        assertFalse(result);
        assertNoSecurityDenial();
    }

    // TESTS — ownedServiceReports null-guard (was NPE before st-32)
    @Test
    public void serviceToServiceReportRejectsNullOwnedServiceReports() {
        Service_Model service = newServiceWithReports((Report_Model[]) null);

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertNoSecurityDenial();
    }

    // TESTS — report lookup
    @Test
    public void serviceToServiceReportGrantsWhenPermissionPresent() {
        Service_Model service = newServiceWithReports(
            report("other-report", Permissions_Model.WRITE),
            report(REPORT_ID, Permissions_Model.READ, Permissions_Model.WRITE)
        );

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertTrue(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToServiceReportDeniesWhenReportIdAbsent() {
        Service_Model service = newServiceWithReports(report("other-report", Permissions_Model.READ));

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertSecurityDenialLogged();
    }

    @Test
    public void serviceToServiceReportDeniesWhenReportListEmpty() {
        Service_Model service = newServiceWithReports();

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertSecurityDenialLogged();
    }

    @Test
    public void serviceToServiceReportDeniesWhenPermissionMissing() {
        Service_Model service = newServiceWithReports(report(REPORT_ID, Permissions_Model.WRITE));

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertSecurityDenialLogged();
    }

    @Test
    public void serviceToServiceReportDeniesWhenReportPermissionsNull() {
        Service_Model service = newServiceWithReports(new Report_Model(REPORT_ID, null));

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertSecurityDenialLogged();
    }

    @Test
    public void serviceToServiceReportDeniesWhenReportIdIsNull() {
        Service_Model service = newServiceWithReports(new Report_Model(null, List.of(Permissions_Model.READ)));

        boolean result = ValidateAction.serviceToServiceReport(service, REPORT_ID, Permissions_Model.READ);

        assertFalse(result);
        assertSecurityDenialLogged();
    }

    // TESTS — serviceToCollection argument guards (ERROR, no SECURITY denial)
    @Test
    public void serviceToCollectionRejectsNullService() {
        boolean result = ValidateAction.serviceToCollection(null, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToCollectionRejectsNullPermission() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, null, "db", "coll");

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToCollectionRejectsNullDataBase() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, null, "coll");

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToCollectionRejectsNullCollection() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", null);

        assertFalse(result);
        assertNoSecurityDenial();
    }

    // TESTS — serviceToCollection grant-shape guards
    @Test
    public void serviceToCollectionRejectsNullDataBases() {
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), null);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertNoSecurityDenial();
    }

    @Test
    public void serviceToCollectionRejectsNullCollectionsOnMatchingDataBase() {
        DataBase_Model dataBase = new DataBase_Model("db", null);
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(List.of(dataBase)));

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertNoSecurityDenial();
    }

    // TESTS — serviceToCollection malformed cached-model guards (st-24b):
    // null names/elements/permissions must deny cleanly, never NPE
    @Test
    public void serviceToCollectionRejectsNullDataBaseName() {
        DataBase_Model nameless = new DataBase_Model(null,
            new ArrayList<>(List.of(collection("coll", Permissions_Model.READ))));
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(List.of(nameless)));

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("db");
    }

    @Test
    public void serviceToCollectionRejectsNullCollectionName() {
        Collection_Model nameless = new Collection_Model(null,
            new ArrayList<>(List.of(Permissions_Model.READ)));
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(List.of(dataBase("db", nameless))));

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("coll");
    }

    @Test
    public void serviceToCollectionRejectsNullPermissionsOnMatchingCollection() {
        Collection_Model permissionless = new Collection_Model("coll", null);
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(List.of(dataBase("db", permissionless))));

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("coll");
    }

    @Test
    public void serviceToCollectionRejectsNullListElements() {
        List<DataBase_Model> dataBases = new ArrayList<>();
        dataBases.add(null);
        List<Collection_Model> collections = new ArrayList<>();
        collections.add(null);
        dataBases.add(new DataBase_Model("db", collections));
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), dataBases);

        // the null database element and the null collection element must
        // be skipped without NPE — no grant matches, so denial
        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("coll");
    }

    // TESTS — serviceToCollection grant evaluation
    @Test
    public void serviceToCollectionGrantsWhenDatabaseCollectionPermissionMatch() {
        Service_Model service = serviceWithGrant("db", "coll",
            Permissions_Model.READ, Permissions_Model.WRITE);

        assertTrue(ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll"));
        assertTrue(ValidateAction.serviceToCollection(service, Permissions_Model.WRITE, "db", "coll"));
        assertFalse(ValidateAction.serviceToCollection(service, Permissions_Model.DELETE, "db", "coll"));
    }

    @Test
    public void serviceToCollectionDeniesWhenDataBaseAbsent() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "other-db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("other-db");
    }

    @Test
    public void serviceToCollectionDeniesWhenCollectionAbsent() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "other-coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("other-coll");
    }

    @Test
    public void serviceToCollectionDeniesWhenPermissionMissing() {
        Service_Model service = serviceWithGrant("db", "coll", Permissions_Model.READ);

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.WRITE, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("WRITE");
    }

    @Test
    public void serviceToCollectionDeniesWhenOnlyOtherDataBaseMatches() {
        // the matching database name must win the grant — a same-named
        // collection under a different database must not leak permission
        Service_Model service = new Service_Model(
            SERVICE_ID, "hash-key", true,
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(List.of(
                dataBase("other-db", collection("coll", Permissions_Model.READ)),
                dataBase("db", collection("other-coll", Permissions_Model.READ)))));

        boolean result = ValidateAction.serviceToCollection(service, Permissions_Model.READ, "db", "coll");

        assertFalse(result);
        assertSecurityDenialLoggedContaining("coll");
    }

    // ASSERTIONS
    private void assertSecurityDenialLogged() {
        synchronized (capturedEvents) {
            boolean found = capturedEvents.stream().anyMatch(event ->
                event.getLogStatus() == LogStatus.SECURITY
                    && event.getMessage() != null
                    && event.getMessage().contains(REPORT_ID));
            assertTrue(found, "Expected a SECURITY denial event for report [" + REPORT_ID + "]");
        }
    }

    private void assertSecurityDenialLoggedContaining(
        String expectedFragment
    ) {
        synchronized (capturedEvents) {
            boolean found = capturedEvents.stream().anyMatch(event ->
                event.getLogStatus() == LogStatus.SECURITY
                    && event.getMessage() != null
                    && event.getMessage().contains(expectedFragment));
            assertTrue(found, "Expected a SECURITY denial event containing [" + expectedFragment + "]");
        }
    }

    private void assertNoSecurityDenial() {
        synchronized (capturedEvents) {
            boolean found = capturedEvents.stream().anyMatch(event ->
                event.getLogStatus() == LogStatus.SECURITY);
            assertFalse(found, "Expected no SECURITY event on this path");
        }
    }

    // TOOLS
    private static Report_Model report(
        String id,
        Permissions_Model... permissions
    ) {
        return new Report_Model(id, List.of(permissions));
    }

    private static Collection_Model collection(
        String name,
        Permissions_Model... permissions
    ) {
        return new Collection_Model(name, new ArrayList<>(List.of(permissions)));
    }

    private static DataBase_Model dataBase(
        String name,
        Collection_Model... collections
    ) {
        return new DataBase_Model(name, new ArrayList<>(List.of(collections)));
    }

    private static Service_Model serviceWithGrant(
        String dataBaseName,
        String collectionName,
        Permissions_Model... permissions
    ) {
        return new Service_Model(
            SERVICE_ID,
            "hash-key",
            true,
            new ArrayList<>(),
            new ArrayList<>(),
            new ArrayList<>(),
            new ArrayList<>(List.of(dataBase(dataBaseName, collection(collectionName, permissions))))
        );
    }

    private static Service_Model newServiceWithReports(
        Report_Model... reports
    ) {
        List<Report_Model> owned = reports == null ? null : new ArrayList<>(List.of(reports));
        return new Service_Model(
            SERVICE_ID,
            "hash-key",
            true,
            new ArrayList<>(),
            owned,
            new ArrayList<>(),
            new ArrayList<>()
        );
    }
}
