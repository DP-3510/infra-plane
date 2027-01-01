package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.security.LxModuleSecInt;
import io.github.dp3510.core.interfaces.security.LxSecurityPolicyInt;
import io.github.dp3510.core.interfaces.security.ModuleProtectionState;
import io.github.dp3510.core.interfaces.security.SecurityOperationKind;
import io.github.dp3510.core.security.OpenSecurityPolicyModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// sdk
// own

// env-tunable performance knobs of infra-plane; defaults preserve the previously
// hardcoded values except SAVED_ENTITIES_MAX_SIZE which is bounded by default
// (10000, -1 is the explicit unlimited escape hatch), ARE_SET marks
// builder-produced instances and the module is registered in the typed module
// registry under InfraPlanePerformanceModule.class; UNIVERSAL_SCAN_PAGE_SIZE is
// the page-size knob of the universal time-range scan (default 1000);
// BINARY_MAX_BYTES is the server-side upload cap of the universal GridFS
// binary endpoints in bytes (default 536870912 = 512 MiB);
// COLLECTION_CACHE_TTL_MS / COLLECTION_CACHE_MAX_SIZE bound the collection
// existence cache (defaults 300000 ms / 4096 entries, -1 = unlimited);
// SAVED_ENTITIES_SWEEP_INTERVAL_MS amortizes the Saved* O(n) sweeps
// (default 1000 ms); UNIVERSAL_MAX_IDS_PER_REQUEST /
// UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST / CREATE_COLLECTION_MAX_INDEXES are
// the request-cardinality caps of the universal endpoints (defaults 10000 /
// 1000 / 64); SCAN_INDEX_CACHE_MAX_SIZE bounds the ensured-scan-index marker
// map (default 1024, -1 = unlimited)
//
// feat-03 module security contract (core 2.0 LxModuleSecInt adoption,
// opt-in per D-SEC-3): the module exposes its protection state,
// LOCK/UNLOCK/PROTECT/UNPROTECT transitions and the checkPermission
// pre-execution gate. The default OpenSecurityPolicyModule permits every
// operation, so adopting the contract changes no observable behavior; a
// composition root may inject a stricter LxSecurityPolicyInt
// (TokenAuthorizationPolicyModule or RootRegistrySecurityPolicyModule)
// through the policy constructor overload to require token credentials
// for the transitions. The module is immutable — it exposes no mutating
// operations, so there is no WRITE target to gate; the immutable config
// getters stay ungated, matching the core model where LOCK gates
// mutations while reads remain open
public class InfraPlanePerformanceModule implements LxModuleSecInt {

    // VARIABLES
    public static final String SECURITY_ID = "infra-plane-performance-module";

    public final long SAVED_ENTITIES_IDLE_TTL_MS;
    public final int SAVED_ENTITIES_MAX_SIZE;
    public final int UNIVERSAL_BATCH_SIZE;
    public final int UNIVERSAL_SCAN_PAGE_SIZE;
    public final long BINARY_MAX_BYTES;
    public final long COLLECTION_CACHE_TTL_MS;
    public final int COLLECTION_CACHE_MAX_SIZE;
    public final long SAVED_ENTITIES_SWEEP_INTERVAL_MS;
    public final int UNIVERSAL_MAX_IDS_PER_REQUEST;
    public final int UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST;
    public final int CREATE_COLLECTION_MAX_INDEXES;
    public final int SCAN_INDEX_CACHE_MAX_SIZE;

    public final boolean ARE_SET;

    private final Object SECURITY_LOCK;
    private ModuleProtectionState PROTECTION_STATE;
    private final LxSecurityPolicyInt SECURITY_POLICY;

    // CONSTRUCTORS
    public InfraPlanePerformanceModule(

    ) {
        this.SAVED_ENTITIES_IDLE_TTL_MS = 600000L;
        this.SAVED_ENTITIES_MAX_SIZE = 10000;
        this.UNIVERSAL_BATCH_SIZE = 1000;
        this.UNIVERSAL_SCAN_PAGE_SIZE = 1000;
        this.BINARY_MAX_BYTES = 536870912L;
        this.COLLECTION_CACHE_TTL_MS = 300000L;
        this.COLLECTION_CACHE_MAX_SIZE = 4096;
        this.SAVED_ENTITIES_SWEEP_INTERVAL_MS = 1000L;
        this.UNIVERSAL_MAX_IDS_PER_REQUEST = 10000;
        this.UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST = 1000;
        this.CREATE_COLLECTION_MAX_INDEXES = 64;
        this.SCAN_INDEX_CACHE_MAX_SIZE = 1024;

        this.ARE_SET = false;

        this.SECURITY_LOCK = new Object();
        this.PROTECTION_STATE = ModuleProtectionState.UNPROTECTED;
        this.SECURITY_POLICY = new OpenSecurityPolicyModule();
    }

    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize
    ) {
        this(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, 1000, 536870912L, null);
    }

    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        int universalScanPageSize
    ) {
        this(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, universalScanPageSize, 536870912L, null);
    }

    // policy injection point (feat-03): a null policy falls back to the
    // open default so the existing composition paths are unchanged; a
    // stricter policy (token authorization) is plugged in here by the
    // composition root
    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        LxSecurityPolicyInt securityPolicy
    ) {
        this(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, 1000, 536870912L, securityPolicy);
    }

    // policy injection point with an explicit universal scan page size:
    // the single full ctor every other overload delegates to
    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        int universalScanPageSize,
        LxSecurityPolicyInt securityPolicy
    ) {
        this(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, universalScanPageSize, 536870912L, securityPolicy);
    }

    // full ctor: every performance knob explicit plus the optional
    // security policy; the binary max-bytes knob is the server-side
    // upload cap of the universal GridFS endpoints (bytes). The seven
    // audit-hardening knobs (collection cache, saved-entities sweep
    // interval, request-cardinality caps, scan-index cache bound) fall
    // back to their built-in defaults here — callers that predate them
    // keep compiling and get safe values
    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        int universalScanPageSize,
        long binaryMaxBytes,
        LxSecurityPolicyInt securityPolicy
    ) {
        this(savedEntitiesIdleTtlMs, savedEntitiesMaxSize, universalBatchSize, universalScanPageSize, binaryMaxBytes,
            300000L, 4096, 1000L, 10000, 1000, 64, 1024, securityPolicy);
    }

    // extended full ctor: the audit-hardening knob set — every knob
    // explicit plus the optional security policy; this is the single
    // terminal ctor every other overload delegates to
    public InfraPlanePerformanceModule(
        long savedEntitiesIdleTtlMs,
        int savedEntitiesMaxSize,
        int universalBatchSize,
        int universalScanPageSize,
        long binaryMaxBytes,
        long collectionCacheTtlMs,
        int collectionCacheMaxSize,
        long savedEntitiesSweepIntervalMs,
        int universalMaxIdsPerRequest,
        int universalMaxDocumentsPerRequest,
        int createCollectionMaxIndexes,
        int scanIndexCacheMaxSize,
        LxSecurityPolicyInt securityPolicy
    ) {
        this.SAVED_ENTITIES_IDLE_TTL_MS = savedEntitiesIdleTtlMs;
        this.SAVED_ENTITIES_MAX_SIZE = savedEntitiesMaxSize;
        this.UNIVERSAL_BATCH_SIZE = universalBatchSize;
        this.UNIVERSAL_SCAN_PAGE_SIZE = universalScanPageSize;
        this.BINARY_MAX_BYTES = binaryMaxBytes;
        this.COLLECTION_CACHE_TTL_MS = collectionCacheTtlMs;
        this.COLLECTION_CACHE_MAX_SIZE = collectionCacheMaxSize;
        this.SAVED_ENTITIES_SWEEP_INTERVAL_MS = savedEntitiesSweepIntervalMs;
        this.UNIVERSAL_MAX_IDS_PER_REQUEST = universalMaxIdsPerRequest;
        this.UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST = universalMaxDocumentsPerRequest;
        this.CREATE_COLLECTION_MAX_INDEXES = createCollectionMaxIndexes;
        this.SCAN_INDEX_CACHE_MAX_SIZE = scanIndexCacheMaxSize;

        this.ARE_SET = true;

        this.SECURITY_LOCK = new Object();
        this.PROTECTION_STATE = ModuleProtectionState.UNPROTECTED;
        this.SECURITY_POLICY = securityPolicy != null ? securityPolicy : new OpenSecurityPolicyModule();
    }

    // GETTERS & SETTERS
    // SAVED_ENTITIES_IDLE_TTL_MS
    public long getSavedEntitiesIdleTtlMs() { return this.SAVED_ENTITIES_IDLE_TTL_MS; }

    // SAVED_ENTITIES_MAX_SIZE
    public int getSavedEntitiesMaxSize() { return this.SAVED_ENTITIES_MAX_SIZE; }

    // UNIVERSAL_BATCH_SIZE
    public int getUniversalBatchSize() { return this.UNIVERSAL_BATCH_SIZE; }

    // UNIVERSAL_SCAN_PAGE_SIZE
    public int getUniversalScanPageSize() { return this.UNIVERSAL_SCAN_PAGE_SIZE; }

    // BINARY_MAX_BYTES
    public long getBinaryMaxBytes() { return this.BINARY_MAX_BYTES; }

    // COLLECTION_CACHE_TTL_MS
    public long getCollectionCacheTtlMs() { return this.COLLECTION_CACHE_TTL_MS; }

    // COLLECTION_CACHE_MAX_SIZE
    public int getCollectionCacheMaxSize() { return this.COLLECTION_CACHE_MAX_SIZE; }

    // SAVED_ENTITIES_SWEEP_INTERVAL_MS
    public long getSavedEntitiesSweepIntervalMs() { return this.SAVED_ENTITIES_SWEEP_INTERVAL_MS; }

    // UNIVERSAL_MAX_IDS_PER_REQUEST
    public int getUniversalMaxIdsPerRequest() { return this.UNIVERSAL_MAX_IDS_PER_REQUEST; }

    // UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST
    public int getUniversalMaxDocumentsPerRequest() { return this.UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST; }

    // CREATE_COLLECTION_MAX_INDEXES
    public int getCreateCollectionMaxIndexes() { return this.CREATE_COLLECTION_MAX_INDEXES; }

    // SCAN_INDEX_CACHE_MAX_SIZE
    public int getScanIndexCacheMaxSize() { return this.SCAN_INDEX_CACHE_MAX_SIZE; }

    // ARE_SET
    public boolean getAreSet() { return this.ARE_SET; }

    // SECURITY CONTRACT (LxModuleSecInt)
    @Override
    public String getSecurityId() { return SECURITY_ID; }

    @Override
    public ModuleProtectionState getProtectionState() {
        try {
            synchronized (this.SECURITY_LOCK) {
                return this.PROTECTION_STATE;
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reading the protection state of module [" + SECURITY_ID + "].", e);
            return ModuleProtectionState.UNPROTECTED;
        }
    }

    @Override
    public LxSecurityPolicyInt getSecurityPolicy() { return this.SECURITY_POLICY; }

    // TRANSITIONS
    // every transition funnels through checkPermission first (the contract
    // gate), then applies the state change under the module's own monitor;
    // requesting the already-active state is an idempotent success. PROTECT
    // maps to LOCKED — a protected module's safe state is locked, and
    // UNLOCK stays available through requestUnlock; UNPROTECT returns the
    // module to its default UNPROTECTED state
    @Override
    public ProcessingResult<ModuleProtectionState> requestLock() {
        try {
            ProcessingResult<Boolean> permission = checkPermission(SecurityOperationKind.LOCK, null);
            if (!permission.getSuccess())
                return toTransitionError(permission);

            synchronized (this.SECURITY_LOCK) {
                this.PROTECTION_STATE = ModuleProtectionState.LOCKED;
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "The infra-plane performance module [" + SECURITY_ID + "] was locked.", ModuleProtectionState.LOCKED);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while requesting LOCK on module [" + SECURITY_ID + "].", e);
        }
    }

    @Override
    public ProcessingResult<ModuleProtectionState> requestUnlock(
        Object authorization
    ) {
        try {
            ProcessingResult<Boolean> permission = checkPermission(SecurityOperationKind.UNLOCK, authorization);
            if (!permission.getSuccess())
                return toTransitionError(permission);

            synchronized (this.SECURITY_LOCK) {
                this.PROTECTION_STATE = ModuleProtectionState.UNLOCKED;
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "The infra-plane performance module [" + SECURITY_ID + "] was unlocked.", ModuleProtectionState.UNLOCKED);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while requesting UNLOCK on module [" + SECURITY_ID + "].", e);
        }
    }

    @Override
    public ProcessingResult<ModuleProtectionState> requestProtect(
        Object authorization
    ) {
        try {
            ProcessingResult<Boolean> permission = checkPermission(SecurityOperationKind.PROTECT, authorization);
            if (!permission.getSuccess())
                return toTransitionError(permission);

            synchronized (this.SECURITY_LOCK) {
                this.PROTECTION_STATE = ModuleProtectionState.LOCKED;
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "The infra-plane performance module [" + SECURITY_ID + "] was protected.", ModuleProtectionState.LOCKED);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while requesting PROTECT on module [" + SECURITY_ID + "].", e);
        }
    }

    @Override
    public ProcessingResult<ModuleProtectionState> requestUnprotect(
        Object authorization
    ) {
        try {
            ProcessingResult<Boolean> permission = checkPermission(SecurityOperationKind.UNPROTECT, authorization);
            if (!permission.getSuccess())
                return toTransitionError(permission);

            synchronized (this.SECURITY_LOCK) {
                this.PROTECTION_STATE = ModuleProtectionState.UNPROTECTED;
            }

            return ProcessingResult.successWithoutOutput(LogStatus.INFO, "The infra-plane performance module [" + SECURITY_ID + "] was unprotected.", ModuleProtectionState.UNPROTECTED);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while requesting UNPROTECT on module [" + SECURITY_ID + "].", e);
        }
    }

    // PRE-EXECUTION GATE
    // the single gate of the security contract: delegates the decision to
    // this module's LxSecurityPolicyInt with THIS module as the
    // protected-object argument, so target.getSecurityId() resolves to
    // SECURITY_ID. The default OpenSecurityPolicyModule permits everything
    // quietly; the gated transitions emit their own outcome, so a denied
    // decision is re-wrapped quietly to avoid a double log
    @Override
    public ProcessingResult<Boolean> checkPermission(
        SecurityOperationKind operation,
        Object authorization
    ) {
        try {
            if (operation == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [security operation] is null.");
                return ProcessingResult.error(LogStatus.ERROR, "Cannot check permission on module [" + SECURITY_ID + "] because variable [security operation] is null.");
            }

            return this.SECURITY_POLICY.authorize(operation, this, authorization);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking permission on module [" + SECURITY_ID + "].", e);
        }
    }

    // OTHER
    // resolves the registered infra-plane performance module through the typed
    // module registry; consumers call this lazily and cache the result, and a
    // missing module falls back to defaults so dev tests and standalone use
    // keep working
    public static InfraPlanePerformanceModule resolve(
    ) {
        try {
            InfraPlanePerformanceModule module = ModuleManager.getModule(InfraPlanePerformanceModule.class);
            if (module == null) {
                ProcessingResult.error(LogStatus.WARNING, "Infra-plane performance module is not registered, using defaults.");
                return new InfraPlanePerformanceModule();
            }

            return module;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while resolving infra-plane performance module.", e);
            return new InfraPlanePerformanceModule();
        }
    }

    // TOOLS
    // quiet re-wrap of a denied gate outcome: the policy already emitted
    // its own denial log/audit event, so the transition result must not
    // emit a second one; a null permission result degrades to a generic
    // denial with the policy's log status when available
    private ProcessingResult<ModuleProtectionState> toTransitionError(
        ProcessingResult<Boolean> permission
    ) {
        LogStatus logStatus = permission != null && permission.getLogStatus() != null ? permission.getLogStatus() : LogStatus.ERROR;
        String message = permission != null && permission.getMessage() != null ? permission.getMessage() : "The security transition was denied.";

        return ProcessingResult.errorWithoutOutput(logStatus, message);
    }
}
