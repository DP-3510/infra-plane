package io.github.dp3510.infra_plane.commands.status;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;

public class InfraPlanePerformanceStatsCommand implements LxNonInteractiveCommandInt {

    // per-call-read env keys that have no builder knob: their effective
    // values are resolved through ModuleManager.getEnvironment() at command
    // runtime so a [$ env-edit]/[$ rb-modules] refresh is reflected without
    // a restart; "<unset>" marks an absent or blank value
    private static final String[] PER_CALL_ENV_KEYS = {
        "INFRA_PLANE_ADMIN_DATABASES",
        "INFRA_PLANE_MANAGEMENT_WRITERS",
        "INFRA_PLANE_SCAN_INDEX_POLICY",
        "INFRA_PLANE_SCAN_INDEX_FIELDS"
    };

    @Override
    public void processing() {
        try {
            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();

            InfraPlanePerformanceModule module = ModuleManager.getModule(InfraPlanePerformanceModule.class);

            if (module == null) {
                outputRows.put("REGISTRATION", "NOT_REGISTERED");
            }
            else {
                outputRows.put("REGISTRATION", "REGISTERED");
                outputRows.put("ARE_SET", module.getAreSet());
                outputRows.put("SAVED_ENTITIES_IDLE_TTL_MS", module.getSavedEntitiesIdleTtlMs());
                outputRows.put("SAVED_ENTITIES_MAX_SIZE", module.getSavedEntitiesMaxSize());
                outputRows.put("UNIVERSAL_BATCH_SIZE", module.getUniversalBatchSize());
                outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize());
                outputRows.put("BINARY_MAX_BYTES", module.getBinaryMaxBytes());
                outputRows.put("COLLECTION_CACHE_TTL_MS", module.getCollectionCacheTtlMs());
                outputRows.put("COLLECTION_CACHE_MAX_SIZE", module.getCollectionCacheMaxSize());
                outputRows.put("SAVED_ENTITIES_SWEEP_INTERVAL_MS", module.getSavedEntitiesSweepIntervalMs());
                outputRows.put("UNIVERSAL_MAX_IDS_PER_REQUEST", module.getUniversalMaxIdsPerRequest());
                outputRows.put("UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST", module.getUniversalMaxDocumentsPerRequest());
                outputRows.put("CREATE_COLLECTION_MAX_INDEXES", module.getCreateCollectionMaxIndexes());
                outputRows.put("SCAN_INDEX_CACHE_MAX_SIZE", module.getScanIndexCacheMaxSize());
            }

            // informational transport-TLS row: the core SslSetterModule
            // wires Tomcat SSL directly from NetworkModule.SSL_ENABLED,
            // so this flag is the effective TLS state; "UNKNOWN" marks an
            // absent core network module rather than guessing
            outputRows.put("TLS_ENABLED", effectiveTlsState());

            for (int i = 0; i < PER_CALL_ENV_KEYS.length; i++) {
                outputRows.put(PER_CALL_ENV_KEYS[i], effectiveEnvValue(PER_CALL_ENV_KEYS[i]));
            }

            Output.printSection("Infra-plane performance stats", outputRows);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [InfraPlanePerformanceStatsCommand].", e);
        }
    }

    // TOOLS
    // resolves the effective transport TLS flag from the registered core
    // NetworkModule; "UNKNOWN" when the module is absent so the row stays
    // honest instead of reporting a guessed false
    private static String effectiveTlsState() {
        try {
            NetworkModule networkModule = ModuleManager.getNetworkModule();

            if (networkModule == null)
                return "UNKNOWN";

            return String.valueOf(networkModule.SSL_ENABLED);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reading the transport TLS state for stats.", e);
            return "UNKNOWN";
        }
    }

    // resolves the effective value of a per-call env key through the
    // registered environment; an absent environment, a missing key, or a
    // blank value all report "<unset>" — the same fail-closed reading the
    // consumers apply (ADMIN_DATABASES denies on unset/empty)
    private static String effectiveEnvValue(
        String key
    ) {
        try {
            LxEnvironmentInt environment = ModuleManager.getEnvironment();
            if (environment == null)
                return "<unset>";

            String value = environment.get(key);
            if (value == null || value.isBlank())
                return "<unset>";

            return value;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reading environment variable [" + key + "] for stats.", e);
            return "<unset>";
        }
    }
}
