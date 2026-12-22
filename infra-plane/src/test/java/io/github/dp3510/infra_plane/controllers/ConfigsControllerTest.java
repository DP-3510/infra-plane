package io.github.dp3510.infra_plane.controllers;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.services.Configs_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// controller-level tests for Configs_Controller (st-36): the controller's
// only logic is the Auth-Clear-Key -> SHA-256 hash gate plus parameter
// pass-through and the BC pagination dispatch on fetchOwnedList. The
// service is a capturing subclass (no repository needed — every method
// is overridden) so the tests pin: the service receives the HASHED key
// (never the clear key), the maker id / id / body pass through
// unchanged, a null/empty clear key short-circuits with ERROR before
// the service is touched, and limit/cursor presence selects
// fetchOwnedListPage vs the legacy bare-list fetchOwnedList
public class ConfigsControllerTest {

    private static final String MAKER_ID = "svc-configs-controller";
    private static final String CLEAR_KEY = "configs-controller-clear-key";
    private static final String ID = "cfg-1";

    private CapturingConfigsService service;
    private Configs_Controller controller;
    private String expectedAuthHash;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        this.service = new CapturingConfigsService();
        this.controller = new Configs_Controller(this.service);

        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(CLEAR_KEY);
        assertTrue(hashResult.getSuccess());
        this.expectedAuthHash = hashResult.getData();
    }

    // AUTH GATE — every endpoint rejects a missing clear key before the service
    @Test
    public void missingClearKeyShortCircuitsBeforeService(
    ) {
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, null, ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, "", ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.fetchById(MAKER_ID, null, ID), "fetchById");
        assertErrorShortCircuit(this.controller.place(MAKER_ID, "", new Config_Model()), "place");
        assertErrorShortCircuit(this.controller.replaceById(MAKER_ID, null, new Config_Model()), "replaceById");
        assertErrorShortCircuit(this.controller.removeById(MAKER_ID, "", ID), "removeById");
        assertErrorShortCircuit(this.controller.fetchOwnedById(MAKER_ID, null, ID), "fetchOwnedById");
        assertErrorShortCircuit(this.controller.fetchOwnedList(MAKER_ID, "", null, null), "fetchOwnedList");
        assertErrorShortCircuit(this.controller.fetchOwnedList(MAKER_ID, null, 10, "cur"), "fetchOwnedList-paged");

        assertNull(this.service.lastMakerId, "no service method may run on a failed hash gate");
    }

    // DELEGATION — hashed key + pass-through on every endpoint
    @Test
    public void checkExistanceByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Boolean> result = this.controller.checkExistanceById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
        assertNotNull(this.service.lastId);
    }

    @Test
    public void fetchByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Config_Model> result = this.controller.fetchById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    @Test
    public void placeDelegatesBodyAndHashedKey(
    ) {
        Config_Model body = new Config_Model(ID, new ArrayList<>());

        ProcessingResult<String> result = this.controller.place(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastConfigBody);
    }

    @Test
    public void replaceByIdDelegatesBodyAndHashedKey(
    ) {
        Config_Model body = new Config_Model(ID, new ArrayList<>());

        ProcessingResult<String> result = this.controller.replaceById(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastConfigBody);
    }

    @Test
    public void removeByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<String> result = this.controller.removeById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    @Test
    public void fetchOwnedByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Config_Model> result = this.controller.fetchOwnedById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    // PAGINATION DISPATCH — BC contract: bare list vs OwnedListPage envelope
    @Test
    public void fetchOwnedListWithoutPaginationUsesLegacyListPath(
    ) {
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, null, null);

        assertTrue(result.getSuccess());
        assertTrue(this.service.listCalled, "no limit/cursor must call fetchOwnedList");
        assertFalse(this.service.pageCalled, "no limit/cursor must NOT call fetchOwnedListPage");
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
    }

    @Test
    public void fetchOwnedListWithBlankCursorStillUsesLegacyListPath(
    ) {
        // a blank cursor with no limit is treated as absent — the BC
        // bare-list contract holds
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, null, "   ");

        assertTrue(result.getSuccess());
        assertTrue(this.service.listCalled);
        assertFalse(this.service.pageCalled);
    }

    @Test
    public void fetchOwnedListWithLimitUsesPagePath(
    ) {
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, 25, null);

        assertTrue(result.getSuccess());
        assertTrue(this.service.pageCalled, "a limit must call fetchOwnedListPage");
        assertFalse(this.service.listCalled);
        assertEquals(Integer.valueOf(25), this.service.lastLimit);
        assertNull(this.service.lastCursor);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
    }

    @Test
    public void fetchOwnedListWithCursorUsesPagePath(
    ) {
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, null, "cursor-abc");

        assertTrue(result.getSuccess());
        assertTrue(this.service.pageCalled, "a cursor must call fetchOwnedListPage");
        assertFalse(this.service.listCalled);
        assertNull(this.service.lastLimit);
        assertEquals("cursor-abc", this.service.lastCursor);
    }

    // HELPERS
    private void assertErrorShortCircuit(
        ProcessingResult<?> result,
        String endpoint
    ) {
        assertNotNull(result, endpoint + " must return a ProcessingResult");
        assertFalse(result.getSuccess(), endpoint + " must fail on a missing clear key");
        assertEquals(LogStatus.ERROR, result.getLogStatus(), endpoint + " must fail with ERROR");
    }

    // capturing service double — every public method is overridden so
    // the null repository is never touched
    private static class CapturingConfigsService extends Configs_Service {

        private String lastMakerId;
        private String lastAuthHash;
        private String lastId;
        private Config_Model lastConfigBody;
        private Integer lastLimit;
        private String lastCursor;
        private boolean listCalled;
        private boolean pageCalled;

        CapturingConfigsService() {
            super(null);
        }

        @Override
        public ProcessingResult<Boolean> checkExistanceById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "exists", Boolean.TRUE);
        }

        @Override
        public ProcessingResult<Config_Model> fetchById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "fetched", new Config_Model(id, new ArrayList<>()));
        }

        @Override
        public ProcessingResult<String> place(
            String requestMakerId,
            String authHashKey,
            Config_Model configToPlace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastConfigBody = configToPlace;
            return ProcessingResult.success(LogStatus.INFO, "placed", "ok");
        }

        @Override
        public ProcessingResult<String> replaceById(
            String requestMakerId,
            String authHashKey,
            Config_Model configToReplace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastConfigBody = configToReplace;
            return ProcessingResult.success(LogStatus.INFO, "replaced", "ok");
        }

        @Override
        public ProcessingResult<String> removeById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "removed", "ok");
        }

        @Override
        public ProcessingResult<Config_Model> fetchOwnedById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "owned fetched", new Config_Model(id, new ArrayList<>()));
        }

        @Override
        public ProcessingResult<List<Config_Model>> fetchOwnedList(
            String requestMakerId,
            String authHashKey
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.listCalled = true;
            return ProcessingResult.success(LogStatus.INFO, "listed", new ArrayList<>());
        }

        @Override
        public ProcessingResult<Configs_Service.OwnedListPage> fetchOwnedListPage(
            String requestMakerId,
            String authHashKey,
            Integer limit,
            String cursor
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastLimit = limit;
            this.lastCursor = cursor;
            this.pageCalled = true;
            return ProcessingResult.success(LogStatus.INFO, "paged", new Configs_Service.OwnedListPage(new ArrayList<>(), null, false));
        }

        private void capture(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastId = id;
        }
    }
}
