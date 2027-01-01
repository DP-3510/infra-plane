package io.github.dp3510.infra_plane.security;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.EnvironmentModule;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.AllowedEndPoints_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers every branch of the SecurityController ownership/permission
// surface that SecurityControllerTest (isServiceAuthorized),
// SecurityControllerManagementWriteTest (management-writer allowlist +
// self-modify guard) and ValidateActionTest do not already pin:
// approveConfigOwnerShip, approveServiceReportOwnerShip,
// approveTokenOwnerShip, hasPermittionForActionInCollection,
// hasAccessForConfig, hasAccessForServiceReport and
// isAuthorizedTokenUsage — happy path plus wrong-owner, missing-entity,
// inactive-entity and missing-grant/endpoint denials per branch.
// Entities live in the Saved* RAM caches so QuickEntitiesAccess resolves
// them without a repository; the four deleteAll() calls +
// ModuleManager.resetForTests() in tearDown keep the static state clean
// for the rest of the suite
public class SecurityControllerOwnershipMethodsTest {

    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String WRONG_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String SERVICE_ID = "svc-owner";
    private static final String OTHER_SERVICE_ID = "svc-other";
    private static final String TOKEN_OWNER_ID = "svc-token-owner";
    private static final String CONFIG_ID = "config-1";
    private static final String REPORT_ID = "report-1";
    private static final String TOKEN_ID = "token-1";
    private static final String END_POINT = "/end-point/test";
    private static final String DATA_BASE = "infra-db";
    private static final String COLLECTION = "owned_collection";

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
        SavedServiceReports.deleteAll();
        SavedTokens.deleteAll();
        ModuleManager.resetForTests();
    }

    // TESTS — approveConfigOwnerShip
    @Test
    public void approveConfigOwnerShipGrantsWhenOwnershipIsMutual(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertTrue(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveConfigOwnerShipDeniesWhenServiceMissing(
    ) {
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveConfigOwnerShipDeniesWhenConfigMissing(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveConfigOwnerShipDeniesWhenServiceDoesNotListConfig(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of("config-other")), null, null);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveConfigOwnerShipDeniesWhenConfigDoesNotListService(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(OTHER_SERVICE_ID), null));

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    // TESTS — approveServiceReportOwnerShip
    @Test
    public void approveServiceReportOwnerShipGrantsWhenOwnershipIsMutual(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)))), null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertTrue(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenServiceMissing(
    ) {
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenReportMissing(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)))), null);

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenOwnedServiceReportsIsNull(
    ) {
        // explicit null-guard branch — unlike the config/token variants
        // this method tolerates a null ownedServiceReports list
        seedService(SERVICE_ID, null, null, null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenReportNotInOwnedList(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model("report-other", List.of(Permissions_Model.READ)))), null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenReportDoesNotListService(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)))), null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(OTHER_SERVICE_ID), null));

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    // TESTS — approveTokenOwnerShip
    @Test
    public void approveTokenOwnerShipGrantsWhenOwnershipIsMutual(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), null));

        assertTrue(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenServiceMissing(
    ) {
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), null));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenTokenMissing(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenServiceDoesNotListToken(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of("token-other")));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), null));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenTokenDoesNotListService(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(OTHER_SERVICE_ID), null));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    // TESTS — malformed cached models must deny, never NPE (st-24b)
    @Test
    public void approveConfigOwnerShipDeniesWhenOwnedConfigsIsNull(
    ) {
        // service lists no ownedConfigs (null) while the config claims
        // the service — the malformed model denies cleanly
        seedService(SERVICE_ID, null, null, null);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveConfigOwnerShipDeniesWhenConfigOwnersIsNull(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, null, null));

        assertFalse(SecurityController.approveConfigOwnerShip(SERVICE_ID, CONFIG_ID));
    }

    @Test
    public void approveServiceReportOwnerShipDeniesWhenReportOwnersIsNull(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)))), null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, null, null));

        assertFalse(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveServiceReportOwnerShipSkipsNullReportElements(
    ) {
        // a malformed cached service may carry null entries in
        // ownedServiceReports — the guard must skip them without NPE
        // and still honor the real ownership match (List.of rejects
        // nulls, so the list is hand-built)
        List<Report_Model> ownedReports = new ArrayList<>();
        ownedReports.add(null);
        ownedReports.add(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)));
        seedService(SERVICE_ID, null, ownedReports, null);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertTrue(SecurityController.approveServiceReportOwnerShip(SERVICE_ID, REPORT_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenOwnedTokensIsNull(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, null);
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), null));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void approveTokenOwnerShipDeniesWhenTokenOwnersIsNull(
    ) {
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, null, null));

        assertFalse(SecurityController.approveTokenOwnerShip(TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenAllowedServicesMapIsNull(
    ) {
        // ownership approves, token is active, but the cached token's
        // allowed-services map is null — deny, never NPE
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), null));

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenMakerEntryIsNull(
    ) {
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        Map<String, AllowedEndPoints_Model> allowed = new HashMap<>();
        allowed.put(SERVICE_ID, null);
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), allowed));

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenAllowedEndPointsIsNull(
    ) {
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        Map<String, AllowedEndPoints_Model> allowed = new HashMap<>();
        allowed.put(SERVICE_ID, new AllowedEndPoints_Model(null));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), allowed));

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    // TESTS — hasPermittionForActionInCollection
    @Test
    public void hasPermittionForActionInCollectionGrantsWhenGrantMatches(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        assertTrue(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.READ));
        assertTrue(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertTrue(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    @Test
    public void hasPermittionForActionInCollectionDeniesWhenServiceUnauthorized(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, WRONG_HASH, DATA_BASE, COLLECTION, Permissions_Model.READ));
        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, null, DATA_BASE, COLLECTION, Permissions_Model.READ));
    }

    @Test
    public void hasPermittionForActionInCollectionDeniesOnNullArguments(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        // the ValidateAction null-guards turn these into false, never NPE
        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, null));
        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, null, COLLECTION, Permissions_Model.READ));
        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, null, Permissions_Model.READ));
    }

    @Test
    public void hasPermittionForActionInCollectionDeniesWhenDatabaseNotGranted(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, "other-db", COLLECTION, Permissions_Model.READ));
    }

    @Test
    public void hasPermittionForActionInCollectionDeniesWhenCollectionNotGranted(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, "other_collection", Permissions_Model.READ));
    }

    @Test
    public void hasPermittionForActionInCollectionDeniesWhenPermissionMissing(
    ) {
        // collection grant exists but holds READ only — WRITE/DELETE must deny
        seedAuthorizedService(SERVICE_ID, List.of(Permissions_Model.READ));

        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertFalse(SecurityController.hasPermittionForActionInCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    // TESTS — hasAccessForConfig
    @Test
    public void hasAccessForConfigGrantsForAuthorizedActiveOwner(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        authorizeService(SERVICE_ID);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertTrue(SecurityController.hasAccessForConfig(SERVICE_ID, AUTH_HASH, CONFIG_ID));
    }

    @Test
    public void hasAccessForConfigDeniesWhenServiceUnauthorized(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        authorizeService(SERVICE_ID);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.hasAccessForConfig(SERVICE_ID, WRONG_HASH, CONFIG_ID));
    }

    @Test
    public void hasAccessForConfigDeniesWhenOwnershipFails(
    ) {
        // authorized service that does not co-own the config
        seedAuthorizedService(SERVICE_ID, allPermissions());
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, true, List.of(OTHER_SERVICE_ID), null));

        assertFalse(SecurityController.hasAccessForConfig(SERVICE_ID, AUTH_HASH, CONFIG_ID));
    }

    @Test
    public void hasAccessForConfigDeniesWhenConfigInactive(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        authorizeService(SERVICE_ID);
        SavedConfigs.add(CONFIG_ID, new Config_Model(CONFIG_ID, false, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.hasAccessForConfig(SERVICE_ID, AUTH_HASH, CONFIG_ID));
    }

    @Test
    public void hasAccessForConfigDeniesWhenConfigMissing(
    ) {
        seedService(SERVICE_ID, new ArrayList<>(List.of(CONFIG_ID)), null, null);
        authorizeService(SERVICE_ID);

        assertFalse(SecurityController.hasAccessForConfig(SERVICE_ID, AUTH_HASH, CONFIG_ID));
    }

    // TESTS — hasAccessForServiceReport
    @Test
    public void hasAccessForServiceReportGrantsForAuthorizedActiveOwnerWithPermission(
    ) {
        seedReportAccessFixture(Permissions_Model.READ, true);

        assertTrue(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, AUTH_HASH, REPORT_ID, Permissions_Model.READ));
    }

    @Test
    public void hasAccessForServiceReportDeniesWhenServiceUnauthorized(
    ) {
        seedReportAccessFixture(Permissions_Model.READ, true);

        assertFalse(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, WRONG_HASH, REPORT_ID, Permissions_Model.READ));
    }

    @Test
    public void hasAccessForServiceReportDeniesWhenOwnershipFails(
    ) {
        // service owns a DIFFERENT report id — approveServiceReportOwnerShip denies
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model("report-other", List.of(Permissions_Model.READ)))), null);
        authorizeService(SERVICE_ID);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, true, List.of(SERVICE_ID), null));

        assertFalse(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, AUTH_HASH, REPORT_ID, Permissions_Model.READ));
    }

    @Test
    public void hasAccessForServiceReportDeniesWhenReportInactive(
    ) {
        seedReportAccessFixture(Permissions_Model.READ, false);

        assertFalse(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, AUTH_HASH, REPORT_ID, Permissions_Model.READ));
    }

    @Test
    public void hasAccessForServiceReportDeniesWhenPermissionMissing(
    ) {
        // ownership + active pass, but the report grant lacks WRITE
        seedReportAccessFixture(Permissions_Model.READ, true);

        assertFalse(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, AUTH_HASH, REPORT_ID, Permissions_Model.WRITE));
    }

    @Test
    public void hasAccessForServiceReportDeniesWhenReportMissing(
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(Permissions_Model.READ)))), null);
        authorizeService(SERVICE_ID);

        assertFalse(SecurityController.hasAccessForServiceReport(
            SERVICE_ID, AUTH_HASH, REPORT_ID, Permissions_Model.READ));
    }

    // TESTS — isAuthorizedTokenUsage
    @Test
    public void isAuthorizedTokenUsageGrantsWhenAllChecksPass(
    ) {
        seedTokenUsageFixture(true, true, true);

        assertTrue(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenMakerUnauthorized(
    ) {
        seedTokenUsageFixture(true, true, true);

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, WRONG_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, null, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenTokenOwnershipFails(
    ) {
        // token exists and lists an owner, but the claimed tokenOwnerId
        // service does not list the token in ownedTokens
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>());
        SavedTokens.add(TOKEN_ID,
            new Token_Model(TOKEN_ID, true, List.of(TOKEN_OWNER_ID), allowedServices(true, true)));

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenTokenInactive(
    ) {
        seedTokenUsageFixture(false, true, true);

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenMakerNotInAllowedServices(
    ) {
        seedTokenUsageFixture(true, false, true);

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenEndpointNotAllowed(
    ) {
        seedTokenUsageFixture(true, true, false);

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    @Test
    public void isAuthorizedTokenUsageDeniesWhenTokenMissing(
    ) {
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));

        assertFalse(SecurityController.isAuthorizedTokenUsage(
            SERVICE_ID, AUTH_HASH, END_POINT, TOKEN_OWNER_ID, TOKEN_ID));
    }

    // TESTS — hasPermittionToCreateCollection (INFRA_PLANE_ADMIN_DATABASES
    // allowlist; direct branch coverage complements the indirect
    // UniversalServiceCreateCollectionTest service-level tests)
    @Test
    public void hasPermittionToCreateCollectionDeniesWhenServiceUnauthorized(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());
        setAdminDatabases("*");

        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, WRONG_HASH, DATA_BASE, COLLECTION));
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, null, DATA_BASE, COLLECTION));
    }

    @Test
    public void hasPermittionToCreateCollectionDeniesWhenAllowlistUnsetOrUnmatched(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        // no environment published -> fail closed
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION));

        setAdminDatabases("");
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION));

        setAdminDatabases("other-db");
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION));

        // null/empty namespace parts can never match an entry
        setAdminDatabases("*");
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, null, COLLECTION));
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, null));
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, "", COLLECTION));
    }

    @Test
    public void hasPermittionToCreateCollectionAllowsWildcardDatabaseAndNamespaceEntries(
    ) {
        seedAuthorizedService(SERVICE_ID, allPermissions());

        setAdminDatabases("*");
        assertTrue(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION));

        // bare database entry permits every collection inside it
        setAdminDatabases(" " + DATA_BASE + " , other-db");
        assertTrue(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, "any_collection"));

        // db.collection entry permits exactly that namespace
        setAdminDatabases(DATA_BASE + "." + COLLECTION);
        assertTrue(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, COLLECTION));
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, DATA_BASE, "other_collection"));
        assertFalse(SecurityController.hasPermittionToCreateCollection(
            SERVICE_ID, AUTH_HASH, "other-db", COLLECTION));
    }

    // TOOLS
    private static List<Permissions_Model> allPermissions(
    ) {
        return new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));
    }

    // seeds a service with the given ownership lists; pass null for a
    // list that must stay unset (the report-ownership null-guard branch)
    private static void seedService(
        String id,
        List<String> ownedConfigs,
        List<Report_Model> ownedServiceReports,
        List<String> ownedTokens
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setIsActive(true);
        service.setOwnedConfigs(ownedConfigs);
        service.setOwnedServiceReports(ownedServiceReports);
        service.setOwnedTokens(ownedTokens);
        service.setDataBases(new ArrayList<>());
        SavedServices.add(id, service);
    }

    // stamps the auth hash key + active flag onto an already-seeded
    // service — kept separate so ownership-focused fixtures do not need
    // a valid hash unless the method under test calls
    // isServiceAuthorized first
    private static void authorizeService(
        String id
    ) {
        Service_Model service = SavedServices.get(id);
        service.setAuthHashKey(AUTH_HASH);
    }

    private static void seedAuthorizedService(
        String id,
        List<Permissions_Model> permissions
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setAuthHashKey(AUTH_HASH);
        service.setIsActive(true);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());

        Collection_Model granted = new Collection_Model(COLLECTION, new ArrayList<>(permissions));
        DataBase_Model dataBase = new DataBase_Model(DATA_BASE, new ArrayList<>(List.of(granted)));
        service.setDataBases(new ArrayList<>(List.of(dataBase)));

        SavedServices.add(id, service);
    }

    // shared fixture for hasAccessForServiceReport: the caller owns the
    // report id with the given grant permission and the stored report is
    // active/inactive as scripted
    private static void seedReportAccessFixture(
        Permissions_Model grantPermission,
        boolean reportActive
    ) {
        seedService(SERVICE_ID, null,
            new ArrayList<>(List.of(new Report_Model(REPORT_ID, List.of(grantPermission)))), null);
        authorizeService(SERVICE_ID);
        SavedServiceReports.add(REPORT_ID,
            new ServiceReport_Model(REPORT_ID, reportActive, List.of(SERVICE_ID), null));
    }

    private static void setAdminDatabases(
        String csv
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put(SecurityController.ADMIN_DATABASES_ENV_KEY, csv);
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }

    private static Map<String, AllowedEndPoints_Model> allowedServices(
        boolean includeMaker,
        boolean includeEndPoint
    ) {
        Map<String, AllowedEndPoints_Model> allowed = new HashMap<>();
        if (includeMaker)
            allowed.put(SERVICE_ID, new AllowedEndPoints_Model(
                includeEndPoint ? new ArrayList<>(List.of(END_POINT)) : new ArrayList<>()));
        return allowed;
    }

    // shared fixture for isAuthorizedTokenUsage: an authorized request
    // maker, a token owner that co-owns TOKEN_ID, and a token scripted
    // active/inactive with the maker+endpoint legs toggled independently
    private static void seedTokenUsageFixture(
        boolean tokenActive,
        boolean makerAllowed,
        boolean endPointAllowed
    ) {
        seedService(SERVICE_ID, null, null, null);
        authorizeService(SERVICE_ID);
        seedService(TOKEN_OWNER_ID, null, null, new ArrayList<>(List.of(TOKEN_ID)));
        SavedTokens.add(TOKEN_ID, new Token_Model(TOKEN_ID, tokenActive,
            List.of(TOKEN_OWNER_ID), allowedServices(makerAllowed, endPointAllowed)));
    }
}
