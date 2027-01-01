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
// *_MAX_SIZE knobs additionally accept -1 as the explicit unlimited escape
// hatch (any other value < 1 fails the build). The build is all-or-nothing:
// any parse failure or out-of-range value fails the whole build, never a
// per-knob mix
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

        // collection existence cache bounds (st-07 audit-hardening knobs)
        ProcessingResult<Long> collectionCacheTtlMsResult = environment.parseLong("INFRA_PLANE_COLLECTION_CACHE_TTL_MS", 300000L);
        ProcessingResult<Integer> collectionCacheMaxSizeResult = environment.parseInt("INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE", 4096);

        // Saved* sweep amortization interval in milliseconds
        ProcessingResult<Long> savedEntitiesSweepIntervalMsResult = environment.parseLong("INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS", 1000L);

        // universal request-cardinality caps
        ProcessingResult<Integer> universalMaxIdsPerRequestResult = environment.parseInt("INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST", 10000);
        ProcessingResult<Integer> universalMaxDocumentsPerRequestResult = environment.parseInt("INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST", 1000);
        ProcessingResult<Integer> createCollectionMaxIndexesResult = environment.parseInt("INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES", 64);

        // ensured-scan-index marker map bound
        ProcessingResult<Integer> scanIndexCacheMaxSizeResult = environment.parseInt("INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE", 1024);

        if (savedEntitiesIdleTtlMsResult.getSuccess() &&
            savedEntitiesMaxSizeResult.getSuccess() &&
            universalBatchSizeResult.getSuccess() &&
            universalScanPageSizeResult.getSuccess() &&
            binaryMaxBytesResult.getSuccess() &&
            collectionCacheTtlMsResult.getSuccess() &&
            collectionCacheMaxSizeResult.getSuccess() &&
            savedEntitiesSweepIntervalMsResult.getSuccess() &&
            universalMaxIdsPerRequestResult.getSuccess() &&
            universalMaxDocumentsPerRequestResult.getSuccess() &&
            createCollectionMaxIndexesResult.getSuccess() &&
            scanIndexCacheMaxSizeResult.getSuccess()
        ) {
            long savedEntitiesIdleTtlMs = savedEntitiesIdleTtlMsResult.getData();
            int savedEntitiesMaxSize = savedEntitiesMaxSizeResult.getData();
            int universalBatchSize = universalBatchSizeResult.getData();
            int universalScanPageSize = universalScanPageSizeResult.getData();
            long binaryMaxBytes = binaryMaxBytesResult.getData();
            long collectionCacheTtlMs = collectionCacheTtlMsResult.getData();
            int collectionCacheMaxSize = collectionCacheMaxSizeResult.getData();
            long savedEntitiesSweepIntervalMs = savedEntitiesSweepIntervalMsResult.getData();
            int universalMaxIdsPerRequest = universalMaxIdsPerRequestResult.getData();
            int universalMaxDocumentsPerRequest = universalMaxDocumentsPerRequestResult.getData();
            int createCollectionMaxIndexes = createCollectionMaxIndexesResult.getData();
            int scanIndexCacheMaxSize = scanIndexCacheMaxSizeResult.getData();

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

            if (collectionCacheTtlMs <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_COLLECTION_CACHE_TTL_MS] value [" + collectionCacheTtlMs + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (collectionCacheMaxSize < -1 || collectionCacheMaxSize == 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE] value [" + collectionCacheMaxSize + "] is out of range [>= 1 or -1 for unlimited], all defaults are used.");
                return null;
            }

            if (savedEntitiesSweepIntervalMs <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS] value [" + savedEntitiesSweepIntervalMs + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (universalMaxIdsPerRequest <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST] value [" + universalMaxIdsPerRequest + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (universalMaxDocumentsPerRequest <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST] value [" + universalMaxDocumentsPerRequest + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (createCollectionMaxIndexes <= 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES] value [" + createCollectionMaxIndexes + "] is out of range [>= 1], all defaults are used.");
                return null;
            }

            if (scanIndexCacheMaxSize < -1 || scanIndexCacheMaxSize == 0) {
                ProcessingResult.error(LogStatus.WARNING, "Environment variable [INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE] value [" + scanIndexCacheMaxSize + "] is out of range [>= 1 or -1 for unlimited], all defaults are used.");
                return null;
            }

            return new InfraPlanePerformanceModule(
                savedEntitiesIdleTtlMs,
                savedEntitiesMaxSize,
                universalBatchSize,
                universalScanPageSize,
                binaryMaxBytes,
                collectionCacheTtlMs,
                collectionCacheMaxSize,
                savedEntitiesSweepIntervalMs,
                universalMaxIdsPerRequest,
                universalMaxDocumentsPerRequest,
                createCollectionMaxIndexes,
                scanIndexCacheMaxSize,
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
