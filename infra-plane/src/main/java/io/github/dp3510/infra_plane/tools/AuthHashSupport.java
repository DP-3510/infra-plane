package io.github.dp3510.infra_plane.tools;
// java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.tools.Parse;
// own

public final class AuthHashSupport {
    // CONSTRUCTORS
    private AuthHashSupport() {
    }

    // OTHER
    public static ProcessingResult<String> hashAuthClearKey(
        String authClearKey
    ) {
        try {
            if (authClearKey == null || authClearKey.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [authClearKey] is null or empty.");

            ProcessingResult<String> hashResult = Parse.toSha256(authClearKey);
            if (!hashResult.getSuccess())
                return ProcessingResult.error(hashResult.getLog());

            return ProcessingResult.success(LogStatus.INFO, "Auth clear key hashed successfully.", hashResult.getData());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while hashing auth clear key.", e);
        }
    }

    public static ProcessingResult<String> hashHeaderValue(
        String value,
        String variableName
    ) {
        try {
            if (value == null || value.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [" + variableName + "] is null or empty.");

            ProcessingResult<String> hashResult = Parse.toSha256(value);
            if (!hashResult.getSuccess())
                return ProcessingResult.error(hashResult.getLog());

            return ProcessingResult.success(LogStatus.INFO, "Value [" + variableName + "] hashed successfully.", hashResult.getData());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while hashing value [" + variableName + "].", e);
        }
    }

    public static ProcessingResult<Boolean> compareAuthHashes(
        String storedHash,
        String requestHash
    ) {
        try {
            if (storedHash == null || storedHash.isEmpty())
                return ProcessingResult.error(LogStatus.SECURITY, "Variable [storedHash] is null or empty.");

            if (requestHash == null || requestHash.isEmpty())
                return ProcessingResult.error(LogStatus.SECURITY, "Variable [requestHash] is null or empty.");

            // Both hashes are canonical lowercase SHA-256 hex strings, so constant-time comparison of the UTF-8 bytes is encoding-consistent.
            return ProcessingResult.success(
                LogStatus.INFO,
                "Auth hashes compared.",
                MessageDigest.isEqual(
                    storedHash.getBytes(StandardCharsets.UTF_8),
                    requestHash.getBytes(StandardCharsets.UTF_8)
                )
            );
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while comparing auth hashes.", e);
        }
    }
}
