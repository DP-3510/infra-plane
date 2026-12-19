package io.github.dp3510.infra_plane.commands.lifecycle;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;

public class SpringStopCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            SpringRuntimeModule springRuntime = SpringRuntimeModule.get();

            if (springRuntime == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, spring runtime module [spring-runtime] is not registered.");
                return;
            }

            // the holder owns the graceful close, the stale repository
            // module cleanup and the state-aware logging; this command is
            // a thin adapter. A WARNING success result means the context
            // was not running — its payload and log line carry the state,
            // so the command only escalates a real transport failure
            ProcessingResult<Boolean> stopResult = springRuntime.stop();

            if (stopResult == null || !stopResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to stop the spring application context.");
                return;
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [SpringStopCommand].", e);
        }
    }
}
