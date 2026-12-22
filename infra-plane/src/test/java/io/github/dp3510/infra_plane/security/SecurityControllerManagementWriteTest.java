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
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-17 (S1 / decision D1+D2): the
// INFRA_PLANE_MANAGEMENT_WRITERS allowlist gate —
// SecurityController.hasPermittionForManagementWrite must deny every
// management write/remove when the env key is unset, empty, or does not
// list the caller, while leaving the collection-grant requirement and
// all READ paths untouched. The env value is read per call through
// ModuleManager.getEnvironment() so a [$ env-edit]/[$ rb-modules]
// refresh is honored without restart. Services live in the SavedServices
// RAM cache so QuickEntitiesAccess resolves them without a repository;
// SavedServices.deleteAll() + ModuleManager.resetForTests() in tearDown
// keep the static state clean for the rest of the suite
public class SecurityControllerManagementWriteTest {

    private static final String WRITER_ID = "svc-management-writer";
    private static final String OTHER_ID = "svc-other-writer";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String WRONG_HASH = "3f79bb7b435b05321651daefd374cdc681dc06faa65e374e38337b88ca046dea";
    private static final String DATA_BASE = "infra-db";
    private static final String COLLECTION = "mgmt_collection";

    @AfterEach
    public void tearDown(
    ) {
        SavedServices.deleteAll();
        ModuleManager.resetForTests();
    }

    // TESTS — fail-closed default (D1): unset/empty/unmatched all deny
    @Test
    public void managementWriteDeniedWhenAllowlistEnvIsUnset(
    ) {
        seedService(WRITER_ID, allPermissions());
        // no environment published at all -> ModuleManager.getEnvironment()
        // may be null or empty; either way the gate must fail closed

        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
        assertFalse(SecurityController.isServiceInManagementWriters(WRITER_ID));
    }

    @Test
    public void managementWriteDeniedWhenAllowlistEnvIsEmptyOrBlank(
    ) {
        seedService(WRITER_ID, allPermissions());

        setManagementWriters("");
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));

        setManagementWriters("   ");
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));

        // commas and whitespace-only entries carry no ids
        setManagementWriters(" , ,  ");
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
    }

    @Test
    public void managementWriteDeniedWhenServiceNotListed(
    ) {
        seedService(WRITER_ID, allPermissions());
        setManagementWriters(OTHER_ID);

        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    // TESTS — allowlisted happy path + unchanged grant requirement
    @Test
    public void managementWriteAllowedForListedServiceWithGrant(
    ) {
        seedService(WRITER_ID, allPermissions());
        setManagementWriters(OTHER_ID + ", " + WRITER_ID);

        assertTrue(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertTrue(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    @Test
    public void collectionGrantIsStillRequiredForListedService(
    ) {
        // listed in the allowlist but holding only READ on the
        // collection — the pre-existing grant check must still deny
        seedService(WRITER_ID, List.of(Permissions_Model.READ));
        setManagementWriters(WRITER_ID);

        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    @Test
    public void deleteGrantAloneDoesNotSatisfyWriteRequirement(
    ) {
        seedService(WRITER_ID, List.of(Permissions_Model.DELETE));
        setManagementWriters(WRITER_ID);

        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertTrue(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.DELETE));
    }

    // TESTS — auth + read-path interplay
    @Test
    public void allowlistedServiceWithWrongAuthHashIsStillDenied(
    ) {
        seedService(WRITER_ID, allPermissions());
        setManagementWriters(WRITER_ID);

        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, WRONG_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, null, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
    }

    @Test
    public void readPathsAreUnaffectedByTheAllowlist(
    ) {
        seedService(WRITER_ID, allPermissions());
        // env deliberately unset: READ collection checks and plain
        // service authorization must keep working

        assertTrue(SecurityController.hasPermittionForActionInCollection(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.READ));
        assertTrue(SecurityController.isServiceAuthorized(WRITER_ID, AUTH_HASH));
    }

    @Test
    public void allowlistValueIsReReadOnEveryCall(
    ) {
        seedService(WRITER_ID, allPermissions());

        setManagementWriters(OTHER_ID);
        assertFalse(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));

        // a [$ env-edit]/[$ rb-modules] refresh swaps the env module —
        // the next call must see the new effective value without restart
        setManagementWriters(WRITER_ID);
        assertTrue(SecurityController.hasPermittionForManagementWrite(
            WRITER_ID, AUTH_HASH, DATA_BASE, COLLECTION, Permissions_Model.WRITE));
    }

    // TESTS — isServiceInManagementWriters matching rules
    @Test
    public void allowlistMatchingIsExactTrimmedAndCaseSensitive(
    ) {
        seedService(WRITER_ID, allPermissions());
        setManagementWriters("  " + OTHER_ID + " ," + WRITER_ID + "  ");

        assertTrue(SecurityController.isServiceInManagementWriters(WRITER_ID));
        assertTrue(SecurityController.isServiceInManagementWriters(OTHER_ID));
        assertFalse(SecurityController.isServiceInManagementWriters(WRITER_ID.toUpperCase()));
        assertFalse(SecurityController.isServiceInManagementWriters(null));
        assertFalse(SecurityController.isServiceInManagementWriters(""));
        // a listed id must match the WHOLE entry — prefix/suffix do not
        assertFalse(SecurityController.isServiceInManagementWriters(WRITER_ID + "-suffix"));
    }

    // TESTS — D2 self-modify guard
    @Test
    public void selfModifyGuardBlocksSelfTargetForNonListedService(
    ) {
        setManagementWriters(OTHER_ID);

        assertFalse(SecurityController.hasPermittionForServiceSelfModify(WRITER_ID, WRITER_ID));
    }

    @Test
    public void selfModifyGuardAllowsSelfTargetForListedServiceAndAnyOtherTarget(
    ) {
        setManagementWriters(WRITER_ID);

        assertTrue(SecurityController.hasPermittionForServiceSelfModify(WRITER_ID, WRITER_ID));
        // non-self targets are always permitted — the guard only
        // constrains writes to the caller's own service document
        assertTrue(SecurityController.hasPermittionForServiceSelfModify(WRITER_ID, OTHER_ID));
        assertTrue(SecurityController.hasPermittionForServiceSelfModify(OTHER_ID, WRITER_ID));
        // a null target carries no self-modify risk (the repository
        // validates the model downstream)
        assertTrue(SecurityController.hasPermittionForServiceSelfModify(WRITER_ID, null));
    }

    // TOOLS
    private static List<Permissions_Model> allPermissions(
    ) {
        return new ArrayList<>(Arrays.asList(
            Permissions_Model.READ, Permissions_Model.WRITE, Permissions_Model.DELETE));
    }

    private static void seedService(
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

    private static void setManagementWriters(
        String csv
    ) {
        Map<String, String> variables = new HashMap<>();
        variables.put(SecurityController.MANAGEMENT_WRITERS_ENV_KEY, csv);
        ModuleManager.setEnvironment(EnvironmentModule.of(variables));
    }
}
