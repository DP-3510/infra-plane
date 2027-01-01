package io.github.dp3510.infra_plane.controllers;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.repositories.implementations.Configs_RepositoryImpl;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.services.Configs_Service;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the GET /configs/fetch-owned-list dispatch contract (st-23):
// no pagination params -> legacy bare List data (BC); any pagination
// param -> OwnedListPage envelope; auth hashing runs before dispatch
public class ConfigsControllerOwnedListPaginationTest {

    private static final String SERVICE_ID = "svc-configs-controller";
    // "abc" sha256-hex — AuthHashSupport.hashAuthClearKey turns the clear
    // key into exactly this stored hash
    private static final String AUTH_CLEAR_KEY = "abc";
    private static final String AUTH_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private Configs_Controller controller;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();

        this.controller = new Configs_Controller(
            new Configs_Service(
                new Configs_RepositoryImpl(new RepositoryTestFakes.RecordingCollectionFactory())));

        Service_Model owner = newService(SERVICE_ID, AUTH_HASH, true);
        owner.setOwnedConfigs(new ArrayList<>(List.of("cfg-0", "cfg-1", "cfg-2")));
        SavedServices.add(SERVICE_ID, owner);
        for (int i = 0; i < 3; i++)
            SavedConfigs.add("cfg-" + i, new Config_Model("cfg-" + i, true, List.of(SERVICE_ID), new HashMap<>()));
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
        clearAllSavedStores();
    }

    // TESTS — wire-shape dispatch
    @Test
    public void fetchOwnedListWithoutPaginationParamsKeepsLegacyListShape(
    ) {
        ProcessingResult<?> result = controller.fetchOwnedList(SERVICE_ID, AUTH_CLEAR_KEY, null, null);

        assertTrue(result.getSuccess(), "Unpaginated fetch must succeed, got: " + result.getLogStatus());
        assertTrue(result.getData() instanceof List, "Unpaginated data must stay a bare List, got: " + result.getData().getClass());
        assertEquals(3, ((List<?>) result.getData()).size());
    }

    @Test
    public void fetchOwnedListWithLimitReturnsPageEnvelope(
    ) {
        ProcessingResult<?> result = controller.fetchOwnedList(SERVICE_ID, AUTH_CLEAR_KEY, 2, null);

        assertTrue(result.getSuccess(), "Paginated fetch must succeed, got: " + result.getLogStatus());
        assertTrue(result.getData() instanceof Configs_Service.OwnedListPage, "Paginated data must be an OwnedListPage, got: " + result.getData().getClass());

        Configs_Service.OwnedListPage page = (Configs_Service.OwnedListPage) result.getData();
        assertEquals(2, page.getItems().size());
        assertTrue(page.getHasMore());
        assertNotNull(page.getNextCursor());
    }

    @Test
    public void fetchOwnedListWithCursorOnlyReturnsRemainingPage(
    ) {
        ProcessingResult<?> first = controller.fetchOwnedList(SERVICE_ID, AUTH_CLEAR_KEY, 1, null);
        assertTrue(first.getSuccess());
        Configs_Service.OwnedListPage firstPage = (Configs_Service.OwnedListPage) first.getData();

        ProcessingResult<?> rest = controller.fetchOwnedList(SERVICE_ID, AUTH_CLEAR_KEY, null, firstPage.getNextCursor());

        assertTrue(rest.getSuccess());
        assertTrue(rest.getData() instanceof Configs_Service.OwnedListPage);
        Configs_Service.OwnedListPage restPage = (Configs_Service.OwnedListPage) rest.getData();
        assertEquals(2, restPage.getItems().size());
        assertFalse(restPage.getHasMore());
    }

    // TESTS — auth runs before dispatch on both shapes
    @Test
    public void fetchOwnedListDeniesWrongClearKeyOnBothShapes(
    ) {
        ProcessingResult<?> unpaged = controller.fetchOwnedList(SERVICE_ID, "wrong-clear-key", null, null);
        assertFalse(unpaged.getSuccess());
        assertEquals(LogStatus.SECURITY, unpaged.getLogStatus());

        ProcessingResult<?> paged = controller.fetchOwnedList(SERVICE_ID, "wrong-clear-key", 2, null);
        assertFalse(paged.getSuccess());
        assertEquals(LogStatus.SECURITY, paged.getLogStatus());
    }

    // TOOLS
    private static Service_Model newService(
        String id,
        String authHashKey,
        boolean isActive
    ) {
        Service_Model service = new Service_Model();
        service.setId(id);
        service.setAuthHashKey(authHashKey);
        service.setIsActive(isActive);
        service.setOwnedConfigs(new ArrayList<>());
        service.setOwnedServiceReports(new ArrayList<>());
        service.setOwnedTokens(new ArrayList<>());
        return service;
    }

    private static void clearAllSavedStores(
    ) {
        SavedServices.resetPerformanceConfig();
        SavedConfigs.resetPerformanceConfig();

        SavedServices.deleteAll();
        SavedConfigs.deleteAll();
    }
}
