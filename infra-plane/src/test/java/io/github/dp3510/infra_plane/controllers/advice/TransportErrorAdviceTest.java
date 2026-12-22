package io.github.dp3510.infra_plane.controllers.advice;
// java
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
// core
import io.github.dp3510.core.interfaces.logging.LxLogInterceptorInt;
import io.github.dp3510.core.tools.debugging.LogEvent;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers st-21: TransportErrorAdvice normalizes Spring MVC transport
// failures into the TransportErrorEnvelope — the same JSON property set
// as ProcessingResult (success/logStatus/createdAt/message/log/
// stackTrace/data) — instead of Spring's Whitelabel error body. The
// advice is stateless so the tests invoke the handler methods directly;
// envelope serialization is verified with the real Jackson 3 mapper.
public class TransportErrorAdviceTest {

    private final TransportErrorAdvice advice = new TransportErrorAdvice();

    // handled transport exceptions must still leave a server-side record:
    // the advice emits through the core log pipeline (ProcessingResult
    // construction is the logging call). Events are captured by a test
    // interceptor registered on LogOutputModule and unregistered in
    // tearDown — same pattern as ValidateActionTest.
    private final List<LogEvent<?>> capturedEvents = new ArrayList<>();
    private final LxLogInterceptorInt captureInterceptor = new LxLogInterceptorInt() {
        @Override
        public String getInterceptorId() {
            return "transport-error-advice-test-capture";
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
    public void setUp() {
        LogOutputModule.getInstance().registerLogInterceptor(captureInterceptor);
    }

    @AfterEach
    public void tearDown() {
        LogOutputModule.getInstance().unregisterLogInterceptor(captureInterceptor);
        synchronized (capturedEvents) {
            capturedEvents.clear();
        }
    }

    // --- 400 client-input errors -------------------------------------

    @Test
    public void missingRequestParameterReturns400Envelope() {
        MissingServletRequestParameterException ex =
            new MissingServletRequestParameterException("dataBaseName", "String");

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
        assertTrue(response.getBody().getMessage().contains("dataBaseName"));
    }

    @Test
    public void missingRequestHeaderReturns400Envelope() throws Exception {
        Method method = TransportErrorAdviceTest.class.getDeclaredMethod("dummyEndpoint", String.class);
        MissingRequestHeaderException ex =
            new MissingRequestHeaderException("Auth-Clear-Key", new MethodParameter(method, 0));

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    @Test
    public void malformedJsonBodyReturns400Envelope() {
        HttpMessageNotReadableException ex =
            new HttpMessageNotReadableException("JSON parse error", (Throwable) null, null);

        ResponseEntity<TransportErrorEnvelope> response = advice.handleMalformedRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    @Test
    public void argumentTypeMismatchReturns400Envelope() throws Exception {
        Method method = TransportErrorAdviceTest.class.getDeclaredMethod("dummyEndpoint", String.class);
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
            "not-a-number", Integer.class, "id", new MethodParameter(method, 0), null
        );

        ResponseEntity<TransportErrorEnvelope> response = advice.handleMalformedRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    // --- ErrorResponse family keeps its transport status ---------------

    @Test
    public void unsupportedMediaTypeKeeps415() {
        HttpMediaTypeNotSupportedException ex =
            new HttpMediaTypeNotSupportedException("Content type not supported");

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    @Test
    public void methodNotSupportedKeeps405() {
        HttpRequestMethodNotSupportedException ex =
            new HttpRequestMethodNotSupportedException("PATCH");

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    @Test
    public void resourceNotFoundKeeps404() {
        NoResourceFoundException ex =
            new NoResourceFoundException(HttpMethod.GET, "/infra-plane/nope", "No static resource");

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    @Test
    public void genericErrorResponseExceptionKeepsDeclaredStatus() {
        ErrorResponseException ex = new ErrorResponseException(HttpStatus.UNPROCESSABLE_CONTENT);

        ResponseEntity<TransportErrorEnvelope> response = advice.handleSpringErrorResponse(ex);

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, response.getStatusCode());
        assertEnvelope(response.getBody(), LogStatus.ERROR);
    }

    // --- unexpected -> 500 ---------------------------------------------

    @Test
    public void unexpectedExceptionReturns500EnvelopeWithStackTrace() {
        RuntimeException ex = new RuntimeException("boom");

        ResponseEntity<TransportErrorEnvelope> response = advice.handleUnexpected(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        TransportErrorEnvelope envelope = response.getBody();
        assertEnvelope(envelope, LogStatus.EXCEPTION);
        assertNotNull(envelope.getStackTrace());
        assertTrue(envelope.getStackTrace().contains("boom"));
        assertNull(envelope.getData());
    }

    // --- server-side log emission (fix-r1) -------------------------------

    @Test
    public void unexpectedExceptionEmitsExceptionLogEvent() {
        advice.handleUnexpected(new RuntimeException("boom"));

        LogEvent<?> event = lastCapturedEvent();
        assertEquals(LogStatus.EXCEPTION, event.getLogStatus());
        assertFalse(event.getSuccess());
        assertEquals("boom", event.getMessage());
        assertNotNull(event.getStackTrace());
    }

    @Test
    public void malformedRequestEmitsErrorLogEvent() {
        advice.handleMalformedRequest(
            new HttpMessageNotReadableException("bad json", (Throwable) null, null)
        );

        LogEvent<?> event = lastCapturedEvent();
        assertEquals(LogStatus.ERROR, event.getLogStatus());
        assertFalse(event.getSuccess());
        assertNull(event.getStackTrace());
    }

    @Test
    public void springErrorResponseEmitsErrorLogEvent() {
        advice.handleSpringErrorResponse(
            new MissingServletRequestParameterException("dataBaseName", "String")
        );

        LogEvent<?> event = lastCapturedEvent();
        assertEquals(LogStatus.ERROR, event.getLogStatus());
        assertFalse(event.getSuccess());
    }

    // --- envelope shape -------------------------------------------------

    @Test
    public void everyResponseIsJsonContentType() {
        ResponseEntity<TransportErrorEnvelope> response =
            advice.handleUnexpected(new IllegalStateException("x"));

        assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
    }

    @Test
    public void envelopeSerializesWithProcessingResultPropertySet() throws Exception {
        TransportErrorEnvelope envelope = TransportErrorEnvelope.error("missing param");

        JsonNode node = JsonMapper.builder().build().readTree(
            JsonMapper.builder().build().writeValueAsString(envelope)
        );

        Set<String> expected = Set.of(
            "success", "logStatus", "createdAt", "message", "log", "stackTrace", "data"
        );
        Set<String> actual = new TreeSet<>();
        node.properties().forEach(entry -> actual.add(entry.getKey()));

        assertEquals(expected, actual);
        assertEquals(false, node.get("success").asBoolean());
        assertEquals("ERROR", node.get("logStatus").asString());
        assertEquals("missing param", node.get("message").asString());
        assertTrue(node.get("createdAt").isString());
        assertTrue(node.get("log").asString().contains("[ERROR]"));
    }

    @Test
    public void exceptionEnvelopeSerializesStackTraceAndExceptionStatus() throws Exception {
        TransportErrorEnvelope envelope =
            TransportErrorEnvelope.exception("boom", new IllegalArgumentException("bad"));

        JsonNode node = JsonMapper.builder().build().readTree(
            JsonMapper.builder().build().writeValueAsString(envelope)
        );

        assertEquals("EXCEPTION", node.get("logStatus").asString());
        assertTrue(node.get("stackTrace").asString().contains("bad"));
        assertTrue(node.get("log").asString().contains("[EXCEPTION]"));
    }

    // --- helpers ---------------------------------------------------------

    private LogEvent<?> lastCapturedEvent() {
        synchronized (capturedEvents) {
            assertFalse(capturedEvents.isEmpty(), "expected a log event to be emitted");
            return capturedEvents.get(capturedEvents.size() - 1);
        }
    }

    private void assertEnvelope(TransportErrorEnvelope envelope, LogStatus expectedStatus) {
        assertNotNull(envelope);
        assertFalse(envelope.getSuccess());
        assertEquals(expectedStatus, envelope.getLogStatus());
        assertNotNull(envelope.getCreatedAt());
        assertNotNull(envelope.getMessage());
        assertNotNull(envelope.getLog());
    }

    @SuppressWarnings("unused")
    private static void dummyEndpoint(String id) {
        // reflection anchor for MethodParameter construction in tests
    }

}
