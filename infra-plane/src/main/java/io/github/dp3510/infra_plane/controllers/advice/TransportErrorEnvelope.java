package io.github.dp3510.infra_plane.controllers.advice;
// java
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ExceptionDiagnostics;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;

/**
 * Transport-layer error envelope emitted by {@link TransportErrorAdvice}
 * when Spring MVC rejects a request before it reaches a controller
 * (missing header/parameter, type mismatch, malformed JSON body, ...).
 *
 * <p>The JSON shape intentionally mirrors the {@code ProcessingResult}
 * envelope returned by the controllers themselves (and by the
 * {@code binaryErrorResponse} precedent in
 * {@code Universal_Controller}): the same getter names produce the same
 * property names — {@code success}, {@code logStatus}, {@code createdAt},
 * {@code message}, {@code log}, {@code stackTrace}, {@code data}.
 * Transport failures therefore look identical to application-level
 * failures for API consumers.
 *
 * <p>Plain final class — records are banned in production code. No
 * LogStatus&rarr;HTTP-status mapping lives here: HTTP status selection is
 * the advice's job (decision D7); this class only carries the payload.
 *
 * @since 2.0.0-beta-01
 */
public final class TransportErrorEnvelope {

    private static final String RESET       = "\u001B[0m";
    private static final String RED         = "\u001B[31m";            // ERROR
    private static final String BOLD_RED    = "\u001B[1;31m";          // EXCEPTION

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final Boolean success;
    private final LogStatus logStatus;
    private final ZonedDateTime createdAt;
    private final String message;
    private final String log;
    private final String stackTrace;
    private final Object data;

    private TransportErrorEnvelope(
        LogStatus logStatus,
        String message,
        String stackTrace
    ) {
        this.success = false;
        this.logStatus = logStatus;
        this.createdAt = ZonedDateTime.now();
        this.message = message != null ? message : "-";
        this.stackTrace = stackTrace;
        this.data = null;
        this.log = logBuilder();
    }

    /**
     * Client-input rejection (HTTP 4xx): mirrors
     * {@code ProcessingResult.error(LogStatus.ERROR, message)}.
     */
    public static TransportErrorEnvelope error(String message) {
        return new TransportErrorEnvelope(LogStatus.ERROR, message, null);
    }

    /**
     * Unexpected server failure (HTTP 500): mirrors
     * {@code ProcessingResult.error(LogStatus.EXCEPTION, message, throwable)}
     * including the captured stack trace.
     */
    public static TransportErrorEnvelope exception(String message, Throwable throwable) {
        return new TransportErrorEnvelope(
            LogStatus.EXCEPTION,
            message,
            ExceptionDiagnostics.build(throwable)
        );
    }

    // GETTERS — names deliberately identical to ProcessingResult's so the
    // serialized JSON property set matches the application envelope
    public Boolean getSuccess() { return this.success; }
    public LogStatus getLogStatus() { return this.logStatus; }
    public ZonedDateTime getCreatedAt() { return this.createdAt; }
    public String getMessage() { return this.message; }
    public String getLog() { return this.log; }
    public String getStackTrace() { return this.stackTrace; }
    public Object getData() { return this.data; }

    // same line shape as ProcessingResult.logBuilder, minus the
    // DebuggingModule time-shift (a transport envelope has no module
    // dependency and must not touch ModuleManager on the error path)
    private String logBuilder() {
        String date = createdAt.format(DATE_FORMATTER);
        String time = createdAt.format(TIME_FORMATTER);

        return String.format("[%s] [%s]\t%s\t%s", date, time, getColoredPrefix(logStatus), message);
    }

    private String getColoredPrefix(LogStatus status) {
        return switch (status) {
            case EXCEPTION -> BOLD_RED + "[EXCEPTION]" + RESET;
            default        -> RED      + "[ERROR]    " + RESET;
        };
    }

}
