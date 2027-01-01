package io.github.dp3510.infra_plane.controllers.advice;
// java
// mvn
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingMatrixVariableException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;

/**
 * Normalizes Spring MVC transport failures into the repo's
 * {@link TransportErrorEnvelope} so a malformed request never surfaces
 * Spring's default Whitelabel/error JSON — every rejection carries the
 * same envelope shape as a {@code ProcessingResult} body.
 *
 * <p>Scope (remediation design A4, decision D7 — envelope only):
 * <ul>
 *   <li>client-input errors (missing header/parameter/part/path variable,
 *       matrix variable, unsupported media type, method not allowed,
 *       resource not found, malformed JSON body, argument type mismatch)
 *       &rarr; HTTP 4xx with {@code success=false},
 *       {@code logStatus=ERROR};</li>
 *   <li>anything unexpected &rarr; HTTP 500 with
 *       {@code logStatus=EXCEPTION} and a captured stack trace.</li>
 * </ul>
 * No LogStatus&rarr;HTTP-status mapping is performed (deferred decision
 * D7); the status codes used are Spring's own transport semantics —
 * binding/conversion failures are 400, the {@link ErrorResponse} family
 * keeps its declared status (415/405/404/...). The
 * {@code ProcessingResult}-in-HTTP-200 contract of the controllers is
 * unchanged.
 *
 * <p>Constructor injection is not needed — the advice is stateless.
 */
@RestControllerAdvice
public class TransportErrorAdvice {

    /**
     * Malformed request bodies and argument binding failures that do NOT
     * implement Spring's {@link ErrorResponse} contract — pinned to 400
     * per the A4 spec.
     */
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<TransportErrorEnvelope> handleMalformedRequest(Exception ex) {
        emitClientRejection(ex.getMessage());

        return respond(HttpStatus.BAD_REQUEST, TransportErrorEnvelope.error(ex.getMessage()));
    }

    /**
     * Spring's {@link ErrorResponse} family — missing headers, request
     * parameters, path/matrix variables and request parts, unsupported or
     * unacceptable media types, unsupported HTTP methods, missing
     * resources and generic {@link ErrorResponseException}s. Each keeps
     * its declared transport status (400/404/405/415/...) while the body
     * is normalized to the shared envelope.
     */
    @ExceptionHandler({
        MissingServletRequestParameterException.class,
        MissingRequestHeaderException.class,
        MissingServletRequestPartException.class,
        MissingPathVariableException.class,
        MissingMatrixVariableException.class,
        HttpMediaTypeNotSupportedException.class,
        HttpMediaTypeNotAcceptableException.class,
        HttpRequestMethodNotSupportedException.class,
        NoResourceFoundException.class,
        ErrorResponseException.class
    })
    public ResponseEntity<TransportErrorEnvelope> handleSpringErrorResponse(Exception ex) {
        // every exception type listed above implements ErrorResponse;
        // the declared parameter stays Exception so getMessage() is
        // available for the envelope
        HttpStatus status = HttpStatus.resolve(((ErrorResponse) ex).getStatusCode().value());

        emitClientRejection(ex.getMessage());

        return respond(
            status != null ? status : HttpStatus.BAD_REQUEST,
            TransportErrorEnvelope.error(ex.getMessage())
        );
    }

    /**
     * Unexpected failure — the envelope-only equivalent of
     * {@code LogStatus.EXCEPTION}: HTTP 500 plus stack trace.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<TransportErrorEnvelope> handleUnexpected(Exception ex) {
        // ProcessingResult construction IS the logging call in this
        // codebase — the constructor emits a LogStatus.EXCEPTION event
        // (with the captured stack trace) through LogOutputModule; the
        // returned result is intentionally unused. Without this the
        // handled exception would leave zero server-side record.
        ProcessingResult.error(LogStatus.EXCEPTION, ex.getMessage(), ex);

        return respond(
            HttpStatus.INTERNAL_SERVER_ERROR,
            TransportErrorEnvelope.exception(ex.getMessage(), ex)
        );
    }

    // client-input rejections are logged at ERROR — the same severity the
    // envelope reports — so a rejected request is never silent; no
    // throwable is attached because a 4xx is a client fault, not a
    // server defect worth a stack trace in the log
    private void emitClientRejection(String message) {
        ProcessingResult.error(LogStatus.ERROR, message);
    }

    private ResponseEntity<TransportErrorEnvelope> respond(
        HttpStatus status,
        TransportErrorEnvelope envelope
    ) {
        return ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_JSON)
            .body(envelope);
    }

}
