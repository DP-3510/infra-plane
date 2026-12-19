package io.github.dp3510.infra_plane.execution;
// java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
// core
import io.github.dp3510.core.interfaces.configuration.LxWorkloadConfigurationInt;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationCheckpointInt;
import io.github.dp3510.core.interfaces.execution.LxCancellationTokenInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionCheckpointInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionContextInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionCycleInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionMetricsInt;
import io.github.dp3510.core.interfaces.execution.LxExecutionProfileInt;
import io.github.dp3510.core.interfaces.progress.LxProgressSessionInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.SpringApplicationRunnerInt;

// shared fakes for the saved-entities execution tests — a
// cancellation token whose checkpoint() can be armed to cancel after N
// calls, a metrics handle recording counters/durations, and a minimal
// LxExecutionContextInt with NULLABLE progress/checkpoint members
public final class ExecutionTestFakes {

    // CONSTRUCTORS
    private ExecutionTestFakes(

    ) {
    }

    // nested fakes
    public static class FakeCancellationToken implements LxCancellationTokenInt {

        private boolean cancelled;
        private int checkpoints;
        public int cancelAfterCheckpoints = Integer.MAX_VALUE;

        @Override
        public boolean isCancellationRequested() {
            return this.cancelled;
        }

        @Override
        public String getCancellationReason() {
            return this.cancelled ? "test-cancel" : null;
        }

        @Override
        public boolean checkpoint(
            String location
        ) {
            this.checkpoints++;
            if (this.checkpoints >= this.cancelAfterCheckpoints)
                this.cancelled = true;
            return !this.cancelled;
        }

        @Override
        public ProcessingResult<Boolean> requestCancellation(
            String reason
        ) {
            return requestCancellation(reason, false);
        }

        @Override
        public ProcessingResult<Boolean> requestCancellation(
            String reason,
            boolean interruptThreads
        ) {
            this.cancelled = true;
            return ProcessingResult.success(LogStatus.INFO, "Cancellation requested.", true);
        }

        @Override
        public void registerCheckpoint(
            LxCancellationCheckpointInt checkpoint
        ) {
        }

        @Override
        public ProcessingResult<Boolean> awaitCheckpoint(
            long timeoutMillis
        ) {
            return ProcessingResult.success(LogStatus.INFO, "Wait elapsed.", false);
        }

        @Override
        public LxCancellationTokenInt getParentToken() {
            return null;
        }
    }

    public static class FakeMetricsHandle implements LxExecutionMetricsInt {

        private final Map<String, Long> counters = new HashMap<>();
        private final Map<String, Integer> durations = new HashMap<>();

        @Override
        public ProcessingResult<Boolean> incrementCounter(
            String metricName,
            long delta
        ) {
            Long current = this.counters.get(metricName);
            this.counters.put(metricName, current == null ? delta : current + delta);
            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Counter updated.", true);
        }

        @Override
        public ProcessingResult<Boolean> recordDurationNanos(
            String metricName,
            long durationNanos
        ) {
            Integer current = this.durations.get(metricName);
            this.durations.put(metricName, current == null ? 1 : current + 1);
            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Duration recorded.", true);
        }

        @Override
        public ProcessingResult<Boolean> setGauge(
            String metricName,
            long value
        ) {
            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Gauge set.", true);
        }

        public long counterValue(
            String metricName
        ) {
            Long value = this.counters.get(metricName);
            return value == null ? 0L : value;
        }

        public int durationCount(
            String metricName
        ) {
            Integer value = this.durations.get(metricName);
            return value == null ? 0 : value;
        }
    }

    public static class FakeExecutionContext implements LxExecutionContextInt {

        private final FakeCancellationToken cancellationToken;
        private final FakeMetricsHandle metrics = new FakeMetricsHandle();

        public FakeExecutionContext(
            FakeCancellationToken cancellationToken
        ) {
            this.cancellationToken = cancellationToken;
        }

        public FakeMetricsHandle getMetricsHandle() {
            return this.metrics;
        }

        @Override
        public String getWorkloadId() {
            return "test-workload";
        }

        @Override
        public LxCancellationTokenInt getCancellationToken() {
            return this.cancellationToken;
        }

        @Override
        public LxCancellationTokenInt getWorkloadCancellationToken() {
            return this.cancellationToken;
        }

        @Override
        public LxExecutionMetricsInt getMetrics() {
            return this.metrics;
        }

        @Override
        public LxProgressSessionInt getWorkloadProgress() {
            return null;
        }

        @Override
        public LxWorkloadConfigurationInt getConfiguration() {
            return null;
        }

        @Override
        public ProcessingResult<Boolean> requestWorkloadTermination(
            String reason
        ) {
            return ProcessingResult.success(LogStatus.INFO, "Termination requested.", true);
        }

        @Override
        public String getTaskId() {
            return "test-task";
        }

        @Override
        public LxExecutionProfileInt getProfile() {
            return null;
        }

        @Override
        public LxProgressSessionInt getTaskProgress() {
            return null;
        }

        @Override
        public LxExecutionCycleInt getCurrentCycle() {
            return null;
        }

        @Override
        public ProcessingResult<LxExecutionCheckpointInt> fetchCheckpoint() {
            return ProcessingResult.error(LogStatus.WARNING, "No checkpoint stored.");
        }

        @Override
        public ProcessingResult<Boolean> saveCheckpoint(
            LxExecutionCheckpointInt checkpoint
        ) {
            return ProcessingResult.success(LogStatus.INFO, "Checkpoint saved.", true);
        }

        @Override
        public LxCancellationTokenInt getTaskCancellationToken() {
            return this.cancellationToken;
        }
    }

    // nested fakes for the spring-runtime preconditions — the reload
    // guard requires a RUNNING SpringRuntimeModule, which the tests
    // satisfy with the 3-arg test constructor plus these fakes:
    // launchInitial() performs no secret reseed and no env refresh, so
    // the injected controllers/runner are used verbatim and the fake
    // runner hands back a plain refreshed GenericApplicationContext
    public static class FakeDataLoadController implements LxDataLoadControllerInt {

        @Override
        public ProcessingResult<Boolean> loadEnvData() {
            return ProcessingResult.success(LogStatus.INFO, "Environment data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteData() {
            return ProcessingResult.success(LogStatus.INFO, "Remote data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadEnvSecrets() {
            return ProcessingResult.success(LogStatus.INFO, "Environment secrets loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteSecrets() {
            return ProcessingResult.success(LogStatus.INFO, "Remote secrets loaded.", true);
        }
    }

    public static class FakeSpringApplicationRunner implements SpringApplicationRunnerInt {

        private final List<ConfigurableApplicationContext> createdContexts = new ArrayList<>();

        @Override
        public ConfigurableApplicationContext run(
            String[] args
        ) {
            GenericApplicationContext context = new GenericApplicationContext();
            context.refresh();
            this.createdContexts.add(context);
            return context;
        }

        public List<ConfigurableApplicationContext> getCreatedContexts() {
            return new ArrayList<>(this.createdContexts);
        }
    }
}
