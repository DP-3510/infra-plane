package io.github.dp3510.infra_plane.commands.lifecycle;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;

public class SpringStartCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            SpringRuntimeModule springRuntime = SpringRuntimeModule.get();

            if (springRuntime == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, spring runtime module [spring-runtime] is not registered.");
                return;
            }

            // the holder owns the secret reseed in boot order, the
            // lifecycle lock, the launch and the state-aware logging;
            // this command is a thin adapter. A WARNING success result
            // means the context is already running — its payload and log
            // line carry the state, so the command only escalates a real
            // transport failure
            ProcessingResult<Boolean> startResult = springRuntime.start();

            if (startResult == null || !startResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to start the spring application context.");
                return;
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [SpringStartCommand].", e);
        }
    }
}
