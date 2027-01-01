package io.github.dp3510.infra_plane.controllers;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.services.ServiceReports_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// controller-level tests for ServiceReports_Controller (st-36): the
// Auth-Clear-Key -> SHA-256 hash gate, parameter pass-through, ERROR
// short-circuit on a missing clear key, the BC pagination dispatch on
// fetchOwnedList and the replace-content-by-id endpoint that carries the
// content as a @RequestBody Map. The service is a capturing subclass so
// no repository or security stack is needed
public class ServiceReportsControllerTest {

    private static final String MAKER_ID = "svc-reports-controller";
    private static final String CLEAR_KEY = "reports-controller-clear-key";
    private static final String ID = "report-1";

    private CapturingServiceReportsService service;
    private ServiceReports_Controller controller;
    private String expectedAuthHash;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        this.service = new CapturingServiceReportsService();
        this.controller = new ServiceReports_Controller(this.service);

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
        assertErrorShortCircuit(this.controller.place(MAKER_ID, "", new ServiceReport_Model()), "place");
        assertErrorShortCircuit(this.controller.replaceById(MAKER_ID, null, new ServiceReport_Model()), "replaceById");
        assertErrorShortCircuit(this.controller.removeById(MAKER_ID, "", ID), "removeById");
        assertErrorShortCircuit(this.controller.fetchOwnedById(MAKER_ID, null, ID), "fetchOwnedById");
        assertErrorShortCircuit(this.controller.fetchOwnedList(MAKER_ID, "", null, null), "fetchOwnedList");
        assertErrorShortCircuit(this.controller.fetchOwnedList(MAKER_ID, null, 10, "cur"), "fetchOwnedList-paged");
        assertErrorShortCircuit(this.controller.replaceOwnedContentById(MAKER_ID, "", ID, new HashMap<>()), "replaceOwnedContentById");

        assertNull(this.service.lastMakerId, "no service method may run on a failed hash gate");
    }

    // DELEGATION
    @Test
    public void checkExistanceByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Boolean> result = this.controller.checkExistanceById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    @Test
    public void fetchByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<ServiceReport_Model> result = this.controller.fetchById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    @Test
    public void placeDelegatesBodyAndHashedKey(
    ) {
        ServiceReport_Model body = new ServiceReport_Model(ID, true, new ArrayList<>(), new HashMap<>());

        ProcessingResult<String> result = this.controller.place(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastReportBody);
    }

    @Test
    public void replaceByIdDelegatesBodyAndHashedKey(
    ) {
        ServiceReport_Model body = new ServiceReport_Model(ID, true, new ArrayList<>(), new HashMap<>());

        ProcessingResult<String> result = this.controller.replaceById(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastReportBody);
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
        ProcessingResult<ServiceReport_Model> result = this.controller.fetchOwnedById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    // REPLACE CONTENT — id is a @RequestParam, content is the @RequestBody map
    @Test
    public void replaceOwnedContentByIdDelegatesIdContentAndHashedKey(
    ) {
        Map<String, Object> content = new HashMap<>();
        content.put("key", "value");

        ProcessingResult<String> result = this.controller.replaceOwnedContentById(MAKER_ID, CLEAR_KEY, ID, content);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
        assertSame(content, this.service.lastContentBody);
    }

    // PAGINATION DISPATCH
    @Test
    public void fetchOwnedListWithoutPaginationUsesLegacyListPath(
    ) {
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, null, null);

        assertTrue(result.getSuccess());
        assertTrue(this.service.listCalled, "no limit/cursor must call fetchOwnedList");
        assertFalse(this.service.pageCalled, "no limit/cursor must NOT call fetchOwnedListPage");
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
    }

    @Test
    public void fetchOwnedListWithLimitUsesPagePath(
    ) {
        ProcessingResult<?> result = this.controller.fetchOwnedList(MAKER_ID, CLEAR_KEY, 10, "cursor-1");

        assertTrue(result.getSuccess());
        assertTrue(this.service.pageCalled);
        assertFalse(this.service.listCalled);
        assertEquals(Integer.valueOf(10), this.service.lastLimit);
        assertEquals("cursor-1", this.service.lastCursor);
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

    // capturing service double
    private static class CapturingServiceReportsService extends ServiceReports_Service {

        private String lastMakerId;
        private String lastAuthHash;
        private String lastId;
        private ServiceReport_Model lastReportBody;
        private Map<String, Object> lastContentBody;
        private Integer lastLimit;
        private String lastCursor;
        private boolean listCalled;
        private boolean pageCalled;

        CapturingServiceReportsService() {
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
        public ProcessingResult<ServiceReport_Model> fetchById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "fetched", new ServiceReport_Model());
        }

        @Override
        public ProcessingResult<String> place(
            String requestMakerId,
            String authHashKey,
            ServiceReport_Model serviceReportToPlace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastReportBody = serviceReportToPlace;
            return ProcessingResult.success(LogStatus.INFO, "placed", "ok");
        }

        @Override
        public ProcessingResult<String> replaceById(
            String requestMakerId,
            String authHashKey,
            ServiceReport_Model serviceReportToReplace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastReportBody = serviceReportToReplace;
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
        public ProcessingResult<ServiceReport_Model> fetchOwnedById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "owned fetched", new ServiceReport_Model());
        }

        @Override
        public ProcessingResult<List<ServiceReport_Model>> fetchOwnedList(
            String requestMakerId,
            String authHashKey
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.listCalled = true;
            return ProcessingResult.success(LogStatus.INFO, "listed", new ArrayList<>());
        }

        @Override
        public ProcessingResult<ServiceReports_Service.OwnedListPage> fetchOwnedListPage(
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
            return ProcessingResult.success(LogStatus.INFO, "paged", new ServiceReports_Service.OwnedListPage(new ArrayList<>(), null, false));
        }

        @Override
        public ProcessingResult<String> replaceContentOfOwnedById(
            String requestMakerId,
            String authHashKey,
            String id,
            Map<String, Object> content
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastId = id;
            this.lastContentBody = content;
            return ProcessingResult.success(LogStatus.INFO, "content replaced", "ok");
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
