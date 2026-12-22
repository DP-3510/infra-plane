package io.github.dp3510.infra_plane.controllers;
// java
// mvn
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.token.Token_Model;
import io.github.dp3510.infra_plane.services.Tokens_Service;
import io.github.dp3510.infra_plane.tools.AuthHashSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// controller-level tests for Tokens_Controller (st-36): complements
// TokensControllerTransportTest (st-19 wire contract) with the generic
// controller contract — the Auth-Clear-Key -> SHA-256 hash gate, ERROR
// short-circuit on a missing clear key, parameter pass-through, and the
// approve endpoint's RAW token-id transport (the Id header value reaches
// the service unchanged — no server-side hashing, decision D5) plus its
// null/empty id guard. The service is a capturing subclass so no
// repository or security stack is needed
public class TokensControllerTest {

    private static final String MAKER_ID = "svc-tokens-controller";
    private static final String CLEAR_KEY = "tokens-controller-clear-key";
    private static final String TOKEN_OWNER = "token-owner-1";
    private static final String TOKEN_ID = "tok-clear-raw-id";
    private static final String END_POINT = "/infra-plane/services/fetch-by-id";

    private CapturingTokensService service;
    private Tokens_Controller controller;
    private String expectedAuthHash;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        this.service = new CapturingTokensService();
        this.controller = new Tokens_Controller(this.service);

        ProcessingResult<String> hashResult = AuthHashSupport.hashAuthClearKey(CLEAR_KEY);
        assertTrue(hashResult.getSuccess());
        this.expectedAuthHash = hashResult.getData();
    }

    // AUTH GATE
    @Test
    public void missingClearKeyShortCircuitsBeforeService(
    ) {
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, null, TOKEN_ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.checkExistanceById(MAKER_ID, "", TOKEN_ID), "checkExistanceById");
        assertErrorShortCircuit(this.controller.fetchById(MAKER_ID, null, TOKEN_ID), "fetchById");
        assertErrorShortCircuit(this.controller.place(MAKER_ID, "", new Token_Model()), "place");
        assertErrorShortCircuit(this.controller.replaceById(MAKER_ID, null, new Token_Model()), "replaceById");
        assertErrorShortCircuit(this.controller.removeById(MAKER_ID, "", TOKEN_ID), "removeById");
        assertErrorShortCircuit(this.controller.approveAccessToEndPoint(MAKER_ID, "", TOKEN_OWNER, TOKEN_ID, END_POINT), "approveAccessToEndPoint");

        assertNull(this.service.lastMakerId, "no service method may run on a failed hash gate");
    }

    // DELEGATION
    @Test
    public void checkExistanceByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Boolean> result = this.controller.checkExistanceById(MAKER_ID, CLEAR_KEY, TOKEN_ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(TOKEN_ID, this.service.lastId);
    }

    @Test
    public void fetchByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<Token_Model> result = this.controller.fetchById(MAKER_ID, CLEAR_KEY, TOKEN_ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(TOKEN_ID, this.service.lastId);
    }

    @Test
    public void placeDelegatesBodyAndHashedKey(
    ) {
        Token_Model body = new Token_Model();

        ProcessingResult<String> result = this.controller.place(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastTokenBody);
    }

    @Test
    public void replaceByIdDelegatesBodyAndHashedKey(
    ) {
        Token_Model body = new Token_Model();

        ProcessingResult<String> result = this.controller.replaceById(MAKER_ID, CLEAR_KEY, body);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertSame(body, this.service.lastTokenBody);
    }

    @Test
    public void removeByIdDelegatesHashedKeyAndId(
    ) {
        ProcessingResult<String> result = this.controller.removeById(MAKER_ID, CLEAR_KEY, TOKEN_ID);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(TOKEN_ID, this.service.lastId);
    }

    // APPROVE — raw id transport + presence guard (st-19 / D5)
    @Test
    public void approveAccessToEndPointPassesRawIdUnhashed(
    ) {
        ProcessingResult<Boolean> result = this.controller.approveAccessToEndPoint(
            MAKER_ID, CLEAR_KEY, TOKEN_OWNER, TOKEN_ID, END_POINT);

        assertTrue(result.getSuccess());
        assertEquals(MAKER_ID, this.service.lastMakerId);
        assertEquals(this.expectedAuthHash, this.service.lastAuthHash);
        assertEquals(END_POINT, this.service.lastEndPoint);
        assertEquals(TOKEN_OWNER, this.service.lastTokenOwner);
        // the RAW id must reach the service unchanged — a server-side
        // hash here would break the raw-_id lookup contract
        assertEquals(TOKEN_ID, this.service.lastTokenId);
        assertNotNull(this.service.lastTokenId);
    }

    @Test
    public void approveAccessToEndPointRejectsNullOrEmptyIdBeforeService(
    ) {
        ProcessingResult<Boolean> nullResult = this.controller.approveAccessToEndPoint(
            MAKER_ID, CLEAR_KEY, TOKEN_OWNER, null, END_POINT);
        assertFalse(nullResult.getSuccess());
        assertEquals(LogStatus.ERROR, nullResult.getLogStatus());

        ProcessingResult<Boolean> emptyResult = this.controller.approveAccessToEndPoint(
            MAKER_ID, CLEAR_KEY, TOKEN_OWNER, "", END_POINT);
        assertFalse(emptyResult.getSuccess());
        assertEquals(LogStatus.ERROR, emptyResult.getLogStatus());

        assertNull(this.service.lastTokenId, "the service must not run on a rejected id");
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
    private static class CapturingTokensService extends Tokens_Service {

        private String lastMakerId;
        private String lastAuthHash;
        private String lastId;
        private Token_Model lastTokenBody;
        private String lastEndPoint;
        private String lastTokenOwner;
        private String lastTokenId;

        CapturingTokensService() {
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
        public ProcessingResult<Token_Model> fetchById(
            String requestMakerId,
            String authHashKey,
            String id
        ) {
            capture(requestMakerId, authHashKey, id);
            return ProcessingResult.success(LogStatus.INFO, "fetched", new Token_Model());
        }

        @Override
        public ProcessingResult<String> place(
            String requestMakerId,
            String authHashKey,
            Token_Model newToken
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastTokenBody = newToken;
            return ProcessingResult.success(LogStatus.INFO, "placed", "ok");
        }

        @Override
        public ProcessingResult<String> replaceById(
            String requestMakerId,
            String authHashKey,
            Token_Model tokenToUpdate
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastTokenBody = tokenToUpdate;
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
        public ProcessingResult<Boolean> approveAccessToEndPoint(
            String requestMakerId,
            String authHashKey,
            String requestedEndPoint,
            String tokenOwnerId,
            String tokenId
        ) {
            this.lastMakerId = requestMakerId;
            this.lastAuthHash = authHashKey;
            this.lastEndPoint = requestedEndPoint;
            this.lastTokenOwner = tokenOwnerId;
            this.lastTokenId = tokenId;
            return ProcessingResult.success(LogStatus.INFO, "approved", Boolean.TRUE);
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
