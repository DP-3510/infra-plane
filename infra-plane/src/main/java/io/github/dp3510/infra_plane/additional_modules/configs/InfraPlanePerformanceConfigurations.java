package io.github.dp3510.infra_plane.additional_modules.configs;
// java
// mvn
// core
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own

// env-tunable performance knobs of infra-plane; defaults preserve the previously
// hardcoded values except SAVED_ENTITIES_MAX_SIZE which is bounded by default
// (10000, -1 is the explicit unlimited escape hatch), ARE_SET marks
// builder-produced instances and the module is registered under the kebab-case
// key "infra-plane-performance-config"
public class InfraPlanePerformanceConfigurations {

    // VARIABLES
    public final long SAVED_ENTITIES_IDLE_TTL_MS;
    public final int SAVED_ENTITIES_MAX_SIZE;
    public final int UNIVERSAL_BATCH_SIZE;

    public final boolean ARE_SET;

    // CONSTRUCTORS
    public InfraPlanePerformanceConfigurations(

    ) {
        this.SAVED_ENTITIES_IDLE_TTL_MS = 600000L;
        this.SAVED_ENTITIES_MAX_SIZE = 10000;
        this.UNIVERSAL_BATCH_SIZE = 1000;

        this.ARE_SET = false;
    }

    public InfraPlanePerformanceConfigurations(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize
    ) {
        this.SAVED_ENTITIES_IDLE_TTL_MS = savedEntitiesIdleTtlMs;
        this.SAVED_ENTITIES_MAX_SIZE = savedEntitiesMaxSize;
        this.UNIVERSAL_BATCH_SIZE = universalBatchSize;

        this.ARE_SET = true;
    }

    // GETTERS & SETTERS
    // SAVED_ENTITIES_IDLE_TTL_MS
    public long getSavedEntitiesIdleTtlMs() { return this.SAVED_ENTITIES_IDLE_TTL_MS; }

    // SAVED_ENTITIES_MAX_SIZE
    public int getSavedEntitiesMaxSize() { return this.SAVED_ENTITIES_MAX_SIZE; }

    // UNIVERSAL_BATCH_SIZE
    public int getUniversalBatchSize() { return this.UNIVERSAL_BATCH_SIZE; }

    // ARE_SET
    public boolean getAreSet() { return this.ARE_SET; }

    // OTHER
    // resolves the registered infra-plane-performance-config module; consumers
    // call this lazily and cache the result because ModuleManager.getAdditionalModules
    // logs on every call, and a missing module falls back to defaults so dev
    // tests and standalone use keep working
    public static InfraPlanePerformanceConfigurations resolve(
    ) {
        try {
            InfraPlanePerformanceConfigurations configurations =
                (InfraPlanePerformanceConfigurations) ModuleManager.getAdditionalModules("infra-plane-performance-config");
            if (configurations == null) {
                ProcessingResult.error(LogStatus.WARNING, "Infra-plane performance config module is not registered, using defaults.");
                return new InfraPlanePerformanceConfigurations();
            }

            return configurations;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving infra-plane performance config.", e);
            return new InfraPlanePerformanceConfigurations();
        }
    }
}
