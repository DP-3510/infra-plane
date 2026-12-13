package io.github.dp3510.infra_plane.tools;
// java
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
}
