package io.github.dp3510.infra_plane.additional_modules.configs.builders.env;
// java
// mvn
// core
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.tools.Environment;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own
import io.github.dp3510.infra_plane.additional_modules.configs.InfraPlanePerformanceConfigurations;

// builds InfraPlanePerformanceConfigurations from environment variables; every
// knob falls back to its default when the variable is not set, so a fully
// unset environment still produces a valid configuration. UNIVERSAL_BATCH_SIZE
// is range-checked after parsing (>= 1). The build is all-or-nothing: any
// parse failure or out-of-range value returns null and the caller falls back
// to a fully defaulted configuration, never a per-knob mix
public class InfraPlanePerformanceConfigurationsBuilder {

    // VARIABLES
    private final Environment environment;

    // CONSTRUCTORS
    public InfraPlanePerformanceConfigurationsBuilder() {
        this(ModuleManager.getEnvironment());
    }

    public InfraPlanePerformanceConfigurationsBuilder(
        Environment environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    // IMPL
    private InfraPlanePerformanceConfigurations tryToBuild() {

        // saved entities cache bounds
        ProcessingResult<Long> savedEntitiesIdleTtlMsResult = environment.parseLong("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", 600000L);
        ProcessingResult<Integer> savedEntitiesMaxSizeResult = environment.parseInt("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", 10000);

        // universal repository chunking
        ProcessingResult<Integer> universalBatchSizeResult = environment.parseInt("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", 1000);

        if (savedEntitiesIdleTtlMsResult.getSuccess() &&
            savedEntitiesMaxSizeResult.getSuccess() &&
            universalBatchSizeResult.getSuccess()
        ) {
            long savedEntitiesIdleTtlMs = savedEntitiesIdleTtlMsResult.getData();
            int savedEntitiesMaxSize = savedEntitiesMaxSizeResult.getData();
            int universalBatchSize = universalBatchSizeResult.getData();

            // range post-check, any out-of-range knob fails the whole build
            if (universalBatchSize <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_UNIVERSAL_BATCH_SIZE] value [" + universalBatchSize + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            return new InfraPlanePerformanceConfigurations(
                savedEntitiesIdleTtlMs,
                savedEntitiesMaxSize,
                universalBatchSize);
        }
        return null;
    }

    // OTHER
    public static ProcessingResult<InfraPlanePerformanceConfigurations> processing() {
        return new InfraPlanePerformanceConfigurationsBuilder().processingWithResult();
    }

    public static ProcessingResult<InfraPlanePerformanceConfigurations> processing(
        Environment environment
    ) {
        return new InfraPlanePerformanceConfigurationsBuilder(environment).processingWithResult();
    }

    public ProcessingResult<InfraPlanePerformanceConfigurations> processingWithResult() {
        try {
            InfraPlanePerformanceConfigurations INFRA_PLANE_PERFORMANCE_CONFIGURATIONS = tryToBuild();
            if (INFRA_PLANE_PERFORMANCE_CONFIGURATIONS == null)
                return ProcessingResult.error(LogStatus.ERROR, "Failed to build the INFRA_PLANE_PERFORMANCE_CONFIGURATIONS module.");

            return ProcessingResult.success(LogStatus.INFO, "The INFRA_PLANE_PERFORMANCE_CONFIGURATIONS module was built successfully.", INFRA_PLANE_PERFORMANCE_CONFIGURATIONS);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building the INFRA_PLANE_PERFORMANCE_CONFIGURATIONS module.", e);
        }
    }
}
