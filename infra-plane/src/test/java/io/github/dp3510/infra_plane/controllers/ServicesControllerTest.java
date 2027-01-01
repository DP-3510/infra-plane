package io.github.dp3510.infra_plane.controllers;
// java
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.services.Services_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// controller-level tests for Services_Controller (st-36): same contract
// shape as the other entity controllers — the Auth-Clear-Key -> SHA-256
// hash gate, parameter pass-through and ERROR short-circuit on a missing
// clear key. The service is a capturing subclass so no repository or
// security stack is needed
public class ServicesControllerTest {

    private static final String MAKER_ID = "svc-services-controller";
    private static final String CLEAR_KEY = "services-controller-clear-key";
    private static final String ID = "svc-1";

    private CapturingServicesService service;
    private Services_Controller controller;
    private String expectedAuthHash;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        this.service = new CapturingServicesService();
        this.controller = new Services_Controller(this.service);

        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(CLEAR_KEY);
        assertTrue(hashResult.getSuccess());
        this.expectedAuthHash = hashResult.getData();
    }

    // AUTH GATE
    @Test
    public void missingClearKeyShortCircuitsBeforeService(
    ) {
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, null, ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, "", ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.fetchById(MAKER_ID, null, ID), "fetchById");
        assertErrorShortCircuit(this.controller.place(MAKER_ID, "", new Service_Model()), "place");
        assertErrorShortCircuit(this.controller.replaceById(MAKER_ID, null, new Service_Model()), "replaceById");
        assertErrorShortCircuit(this.controller.removeById(MAKER_ID, "", ID), "removeById");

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
        ProcessingResult<Service_Model> result = this.controller.fetchById(MAKER_ID, CLEAR_KEY, ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(ID, this.service.lastId);
    }

    @Test
    public void placeDelegatesBodyAndHashedKey(
    ) {
        Service_Model body = new Service_Model();

        ProcessingResult<String> result = this.controller.place(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastServiceBody);
    }

    @Test
    public void replaceByIdDelegatesBodyAndHashedKey(
    ) {
        Service_Model body = new Service_Model();

        ProcessingResult<String> result = this.controller.replaceById(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastServiceBody);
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
    private static class CapturingServicesService extends Services_Service {

        private String lastMakerId;
        private String lastAuthHash;
        private String lastId;
        private Service_Model lastServiceBody;

        CapturingServicesService() {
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
        public ProcessingResult<Service_Model> fetchById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "fetched", new Service_Model());
        }

        @Override
        public ProcessingResult<String> place(
            String requestMakerId,
            String authHashKey,
            Service_Model serviceToPlace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastServiceBody = serviceToPlace;
            return ProcessingResult.success(LogStatus.INFO, "placed", "ok");
        }

        @Override
        public ProcessingResult<String> replaceById(
            String requestMakerId,
            String authHashKey,
            Service_Model serviceToReplace
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastServiceBody = serviceToReplace;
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
