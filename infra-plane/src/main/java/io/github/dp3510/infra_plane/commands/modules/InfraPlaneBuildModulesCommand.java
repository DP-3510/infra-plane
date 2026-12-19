package io.github.dp3510.infra_plane.commands.modules;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.terminal.available_commands.modules_secrets_management.BuildModulesCommand;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedConfigs;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServiceReports;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedServices;
import io.github.dp3510.infra_plane.tools.saved_entities.SavedTokens;

// overlay of the core [$ rb-modules] command: the core rebuild is
// delegated verbatim first, then the infra-plane configuration modules
// are rebuilt through the spring-runtime holder (env data reload plus
// the clear -> reseed -> clear secret cycle), and finally every cached
// InfraPlanePerformanceModule consumer is invalidated so the rebuilt
// instance is picked up
public class InfraPlaneBuildModulesCommand implements LxNonInteractiveCommandInt {

    @Override
    public void processing() {
        try {
            // step 1: core rebuild delegated verbatim; the core command
            // returns void and reports through its own printed section,
            // so its outcome is observed there and no typed channel
            // exists to gate the app rebuild on it
            new BuildModulesCommand().processing();

            // step 2: app configuration rebuild through the spring-runtime
            // holder — env data reload + secret clear/reseed/clear; a
            // missing holder means the boot path never registered it
            SpringRuntimeModule springRuntime = SpringRuntimeModule.get();

            if (springRuntime == null) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, spring runtime module [spring-runtime] is not registered.");
                return;
            }

            ProcessingResult<Boolean> rebuildResult = springRuntime.rebuildConfigurationModules();

            // step 3: performance-config cache invalidation runs on every
            // rebuild attempt — a reseed failure can still leave a fresh
            // InfraPlanePerformanceModule registered, so the caches must
            // not keep the previous instance either way
            invalidatePerformanceCaches(springRuntime);

            if (rebuildResult == null || !rebuildResult.getSuccess()) {
                ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to rebuild the infra-plane configuration modules.");
                return;
            }

            // step 4: summary section; the core rebuild outcome is not
            // repeated here because the core command already printed it
            LinkedHashMap<String, Object> outputRows = new LinkedHashMap<>();
            outputRows.put("ENV_DATA", Output.OutputStatus.LOADED);
            outputRows.put("SECRETS", "CLEARED-RESEEDED-CLEARED");
            outputRows.put("PERFORMANCE_CACHES", "INVALIDATED");
            Output.printSection("Infra-plane modules rebuild", outputRows);

            // the MongoClient of a running context is bound at bean
            // creation, so changed mongo coordinates only reach it after
            // a context restart
            if (springRuntime.isRunning())
                ProcessingResult.success(LogStatus.INFO, "Infra-plane configuration modules were rebuilt; run [$ spring-restart] so the running spring context picks up changed mongo-db coordinates.", true);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [InfraPlaneBuildModulesCommand].", e);
        }
    }

    // the four Saved* caches are process-static and survive
    // [$ spring-stop]/[$ spring-start], so they are reset on every
    // rebuild; each resolves InfraPlanePerformanceModule lazily on the
    // next access. The Universal_RepositoryImpl bean caches the resolved
    // module per instance and only exists while the context runs — it
    // dies with the context, so its reset is best-effort
    private void invalidatePerformanceCaches(
        SpringRuntimeModule springRuntime
    ) {
        try {
            SavedConfigs.resetPerformanceConfig();
            SavedServices.resetPerformanceConfig();
            SavedServiceReports.resetPerformanceConfig();
            SavedTokens.resetPerformanceConfig();

            if (!springRuntime.isRunning())
                return;

            ProcessingResult<Universal_RepositoryImpl> repositoryResult =
                springRuntime.getBean(Universal_RepositoryImpl.class);

            if (repositoryResult == null || !repositoryResult.getSuccess() || repositoryResult.getData() == null) {
                ProcessingResult.error(LogStatus.WARNING, "Universal repository bean is not available, its performance config cache was not reset.");
                return;
            }

            repositoryResult.getData().resetPerformanceConfig();
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while invalidating the performance config caches.", e);
        }
    }
}
