package io.github.dp3510.infra_plane.builders.env.modules;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.modules.LxBuildableInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;

// builds InfraPlanePerformanceModule from environment variables; every
// knob falls back to its default when the variable is not set, so a fully
// unset environment still produces a valid configuration. UNIVERSAL_BATCH_SIZE
// and UNIVERSAL_SCAN_PAGE_SIZE are range-checked after parsing (>= 1). The
// build is all-or-nothing: any parse failure or out-of-range value fails the
// whole build, never a per-knob mix
public class InfraPlanePerformanceModuleBuilder implements LxBuildableInt<InfraPlanePerformanceModule> {

    // VARIABLES
    private final LxEnvironmentInt environment;

    // CONSTRUCTORS
    public InfraPlanePerformanceModuleBuilder() {
        this(ModuleManager.getEnvironment());
    }

    public InfraPlanePerformanceModuleBuilder(
        LxEnvironmentInt environment
    ) {
        this.environment = environment == null ? ModuleManager.getEnvironment() : environment;
    }

    // IMPL
    private InfraPlanePerformanceModule tryToBuild() {

        // saved entities cache bounds
        ProcessingResult<Long> savedEntitiesIdleTtlMsResult = environment.parseLong("INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS", 600000L);
        ProcessingResult<Integer> savedEntitiesMaxSizeResult = environment.parseInt("INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE", 10000);

        // universal repository chunking and time-range scan paging
        ProcessingResult<Integer> universalBatchSizeResult = environment.parseInt("INFRA_PLANE_UNIVERSAL_BATCH_SIZE", 1000);
        ProcessingResult<Integer> universalScanPageSizeResult = environment.parseInt("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", 1000);

        // universal GridFS binary upload cap in bytes (512 MiB default)
        ProcessingResult<Long> binaryMaxBytesResult = environment.parseLong("INFRA_PLANE_BINARY_MAX_BYTES", 536870912L);

        if (savedEntitiesIdleTtlMsResult.getSuccess() &&
            savedEntitiesMaxSizeResult.getSuccess() &&
            universalBatchSizeResult.getSuccess() &&
            universalScanPageSizeResult.getSuccess() &&
            binaryMaxBytesResult.getSuccess()
        ) {
            long savedEntitiesIdleTtlMs = savedEntitiesIdleTtlMsResult.getData();
            int savedEntitiesMaxSize = savedEntitiesMaxSizeResult.getData();
            int universalBatchSize = universalBatchSizeResult.getData();
            int universalScanPageSize = universalScanPageSizeResult.getData();
            long binaryMaxBytes = binaryMaxBytesResult.getData();

            // range post-check, any out-of-range knob fails the whole build
            if (universalBatchSize <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_UNIVERSAL_BATCH_SIZE] value [" + universalBatchSize + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (universalScanPageSize <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE] value [" + universalScanPageSize + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (binaryMaxBytes <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_BINARY_MAX_BYTES] value [" + binaryMaxBytes + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            return new InfraPlanePerformanceModule(
                savedEntitiesIdleTtlMs,
                savedEntitiesMaxSize,
                universalBatchSize,
                universalScanPageSize,
                binaryMaxBytes,
                null);
        }
        return null;
    }

    // OTHER
    @Override
    public ProcessingResult<InfraPlanePerformanceModule> build() {
        try {
            InfraPlanePerformanceModule INFRA_PLANE_PERFORMANCE_MODULE = tryToBuild();
            if (INFRA_PLANE_PERFORMANCE_MODULE == null)
                return ProcessingResult.error(LogStatus.ERROR, "Failed to build the INFRA_PLANE_PERFORMANCE_MODULE module.");

            return ProcessingResult.success(LogStatus.INFO, "The INFRA_PLANE_PERFORMANCE_MODULE module was built successfully.", INFRA_PLANE_PERFORMANCE_MODULE);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building the INFRA_PLANE_PERFORMANCE_MODULE module.", e);
        }
    }
}
