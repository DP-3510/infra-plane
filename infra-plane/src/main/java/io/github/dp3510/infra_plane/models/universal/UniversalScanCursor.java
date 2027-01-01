package io.github.dp3510.infra_plane.models.universal;
// java
import java.nio.charset.StandardCharsets;
import java.util.Base64;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own

// opaque cursor codec of the universal time-range scan; the wire format is
// Base64-url("<lastTimeUs>:<lastId>") UTF-8, the ':' separator is split on
// FIRST occurrence only because the contract _id string may itself contain
// ':'; consumers never parse the token, the repository decodes it and applies
// the strictly-after resume predicate (timeField > lastTimeUs OR
// timeField == lastTimeUs AND _id > lastId). The class is public so the
// repository layer can use it, but it is an internal codec, NOT part of the
// JSON contract — its encoding may change without notice
public class UniversalScanCursor {

    // VARIABLES
    private final long lastTimeUs;
    private final String lastId;

    // CONSTRUCTORS
    private UniversalScanCursor(
        long lastTimeUs,
        String lastId
    ) {
        this.lastTimeUs = lastTimeUs;
        this.lastId = lastId;
    }

    // GETTERS & SETTERS
    public long getLastTimeUs() { return this.lastTimeUs; }
    public String getLastId() { return this.lastId; }

    // CODEC
    // encodes the position of the LAST RETURNED document into the opaque
    // nextCursor token; a null or empty lastId can never produce a valid
    // cursor and fails the build
    public static ProcessingResult<String> encode(
        long lastTimeUs,
        String lastId
    ) {
        try {
            if (lastId == null || lastId.isEmpty()) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [lastId] is null or empty.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot encode the universal scan cursor because variable [lastId] is null or empty.");
            }

            String payload = lastTimeUs + ":" + lastId;
            return ProcessingResult.success(LogStatus.INFO, "The universal scan cursor was encoded.", Base64.getUrlEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8)));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while encoding the universal scan cursor.", e);
        }
    }

    // decodes an opaque cursor back into its (lastTimeUs, lastId) position;
    // any malformed input — bad Base64-url, missing ':', non-numeric time,
    // empty id — is a clean ERROR result, never an exception. Callers treat
    // null/blank cursor as "first page" BEFORE calling this method
    public static ProcessingResult<UniversalScanCursor> decode(
        String cursor
    ) {
        try {
            if (cursor == null || cursor.isEmpty()) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [cursor] is null or empty.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot decode the universal scan cursor because variable [cursor] is null or empty.");
            }

            byte[] decodedBytes;
            try {
                decodedBytes = Base64.getUrlDecoder().decode(cursor);
            }
            catch (IllegalArgumentException e) {
                ProcessingResult.error(LogStatus.ERROR, "The universal scan cursor [" + cursor + "] is not valid Base64-url.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot decode the universal scan cursor because it is not valid Base64-url.");
            }

            String payload = new String(decodedBytes, StandardCharsets.UTF_8);
            int separatorIndex = payload.indexOf(':');
            if (separatorIndex <= 0 || separatorIndex == payload.length() - 1) {
                ProcessingResult.error(LogStatus.ERROR, "The universal scan cursor payload [" + payload + "] has no valid '<lastTimeUs>:<lastId>' shape.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot decode the universal scan cursor because its payload has no valid '<lastTimeUs>:<lastId>' shape.");
            }

            long lastTimeUs;
            try {
                lastTimeUs = Long.parseLong(payload.substring(0, separatorIndex));
            }
            catch (NumberFormatException e) {
                ProcessingResult.error(LogStatus.ERROR, "The universal scan cursor time part [" + payload.substring(0, separatorIndex) + "] is not a valid long.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot decode the universal scan cursor because its time part is not a valid long.");
            }

            // everything after the FIRST ':' is the _id verbatim — ids may
            // contain ':' themselves
            String lastId = payload.substring(separatorIndex + 1);
            return ProcessingResult.success(LogStatus.INFO, "The universal scan cursor was decoded.", new UniversalScanCursor(lastTimeUs, lastId));
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while decoding the universal scan cursor.", e);
        }
    }

    // RESUME HELPERS
    // strictly-after predicate of the (timeField, _id) total order: a
    // candidate document resumes the scan only when its time is greater
    // than the cursor time, or equal time with a strictly greater _id;
    // null ids can never satisfy the predicate
    public boolean isStrictlyAfter(
        long timeUs,
        String id
    ) {
        try {
            if (id == null) {
                return false;
            }

            if (timeUs > this.lastTimeUs) {
                return true;
            }

            if (timeUs == this.lastTimeUs && id.compareTo(this.lastId) > 0) {
                return true;
            }

            return false;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while evaluating the universal scan cursor resume predicate.", e);
            return false;
        }
    }
}
