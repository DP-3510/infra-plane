package io.github.dp3510.infra_plane.setters;
// java
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.terminal.TerminalModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.commands.main.*;
import io.github.dp3510.infra_plane.commands.entities.list.*;
import io.github.dp3510.infra_plane.commands.entities.reload.*;
import io.github.dp3510.infra_plane.commands.entities.purge.*;
import io.github.dp3510.infra_plane.commands.lifecycle.*;

public class L1CommandSetter {

    public void processing() {
        processingWithResult();
    }

    public ProcessingResult<Boolean> processingWithResult() {
        try {
            TerminalModule terminal = ModuleManager.getTerminal();

            if (terminal == null)
                return ProcessingResult.success(LogStatus.WARNING, "Terminal module is null. L1 terminal command registration was skipped.", false);

            // main
            ProcessingResult<Boolean> mainCommandsResult = setMainCommands(terminal);

            if (mainCommandsResult == null || !mainCommandsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 main commands.");

            // entities list commands
            ProcessingResult<Boolean> listCommandsResult = setEntitiesListCommands(terminal);

            if (listCommandsResult == null || !listCommandsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 entities list commands.");

            // entities reload commands
            ProcessingResult<Boolean> reloadCommandsResult = setEntitiesReloadCommands(terminal);

            if (reloadCommandsResult == null || !reloadCommandsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 entities reload commands.");

            // entities purge commands
            ProcessingResult<Boolean> purgeCommandsResult = setEntitiesPurgeCommands(terminal);

            if (purgeCommandsResult == null || !purgeCommandsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 entities purge commands.");

            // spring lifecycle commands
            ProcessingResult<Boolean> springCommandsResult = setSpringCommands(terminal);

            if (springCommandsResult == null || !springCommandsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to register L1 spring lifecycle commands.");

            return ProcessingResult.success(LogStatus.INFO, "L1 terminal commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while setting L1 terminal commands.", e);
        }
    }

    private ProcessingResult<Boolean> setMainCommands(
        TerminalModule terminal
    ) {
        try {
            ProcessingResult<Boolean> helpCommandResult = terminal.replaceCommand("$ help", new L1HelpCommand());

            if (helpCommandResult == null || !helpCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ help] command.");

            return ProcessingResult.success(LogStatus.INFO, "L1 main commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering L1 main commands.", e);
        }
    }

    private ProcessingResult<Boolean> setEntitiesListCommands(
        TerminalModule terminal
    ) {
        try {
            SavedServicesListCommand savedServicesListCommand = new SavedServicesListCommand();
            ProcessingResult<Boolean> savedServicesListCommandResult = terminal.placeCommand("$ ls-services", savedServicesListCommand);

            if (savedServicesListCommandResult == null || !savedServicesListCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ ls-services] command.");

            SavedConfigsListCommand savedConfigsListCommand = new SavedConfigsListCommand();
            ProcessingResult<Boolean> savedConfigsListCommandResult = terminal.placeCommand("$ ls-configs", savedConfigsListCommand);

            if (savedConfigsListCommandResult == null || !savedConfigsListCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ ls-configs] command.");

            SavedReportsListCommand savedReportsListCommand = new SavedReportsListCommand();
            ProcessingResult<Boolean> savedReportsListCommandResult = terminal.placeCommand("$ ls-reports", savedReportsListCommand);

            if (savedReportsListCommandResult == null || !savedReportsListCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ ls-reports] command.");

            SavedTokensListCommand savedTokensListCommand = new SavedTokensListCommand();
            ProcessingResult<Boolean> savedTokensListCommandResult = terminal.placeCommand("$ ls-tokens", savedTokensListCommand);

            if (savedTokensListCommandResult == null || !savedTokensListCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ ls-tokens] command.");

            SavedEntitiesListCommand savedEntitiesListCommand = new SavedEntitiesListCommand();
            ProcessingResult<Boolean> savedEntitiesListCommandResult = terminal.placeCommand("$ ls-entities", savedEntitiesListCommand);

            if (savedEntitiesListCommandResult == null || !savedEntitiesListCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ ls-entities] command.");

            return ProcessingResult.success(LogStatus.INFO, "L1 entities list commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering L1 entities list commands.", e);
        }
    }

    private ProcessingResult<Boolean> setEntitiesReloadCommands(
        TerminalModule terminal
    ) {
        try {
            ProcessingResult<Boolean> reloadSavedServicesCommandResult = terminal.placeCommand("$ rl-services", new ReloadSavedServicesCommand());

            if (reloadSavedServicesCommandResult == null || !reloadSavedServicesCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ rl-services] command.");

            ProcessingResult<Boolean> reloadSavedConfigsCommandResult = terminal.placeCommand("$ rl-configs", new ReloadSavedConfigsCommand());

            if (reloadSavedConfigsCommandResult == null || !reloadSavedConfigsCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ rl-configs] command.");

            ProcessingResult<Boolean> reloadSavedReportsCommandResult = terminal.placeCommand("$ rl-reports", new ReloadSavedReportsCommand());

            if (reloadSavedReportsCommandResult == null || !reloadSavedReportsCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ rl-reports] command.");

            ProcessingResult<Boolean> reloadSavedTokensCommandResult = terminal.placeCommand("$ rl-tokens", new ReloadSavedTokensCommand());

            if (reloadSavedTokensCommandResult == null || !reloadSavedTokensCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ rl-tokens] command.");

            ProcessingResult<Boolean> reloadSavedEntitiesCommandResult = terminal.placeCommand("$ rl-entities", new ReloadSavedEntitiesCommand());

            if (reloadSavedEntitiesCommandResult == null || !reloadSavedEntitiesCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ rl-entities] command.");

            return ProcessingResult.success(LogStatus.INFO, "L1 entities reload commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering L1 entities reload commands.", e);
        }
    }

    private ProcessingResult<Boolean> setEntitiesPurgeCommands(
        TerminalModule terminal
    ) {
        try {
            ProcessingResult<Boolean> purgeSavedServicesCommandResult = terminal.placeCommand("$ pg-services", new PurgeSavedServicesCommand());

            if (purgeSavedServicesCommandResult == null || !purgeSavedServicesCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ pg-services] command.");

            ProcessingResult<Boolean> purgeSavedConfigsCommandResult = terminal.placeCommand("$ pg-configs", new PurgeSavedConfigsCommand());

            if (purgeSavedConfigsCommandResult == null || !purgeSavedConfigsCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ pg-configs] command.");

            ProcessingResult<Boolean> purgeSavedReportsCommandResult = terminal.placeCommand("$ pg-reports", new PurgeSavedReportsCommand());

            if (purgeSavedReportsCommandResult == null || !purgeSavedReportsCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ pg-reports] command.");

            ProcessingResult<Boolean> purgeSavedTokensCommandResult = terminal.placeCommand("$ pg-tokens", new PurgeSavedTokensCommand());

            if (purgeSavedTokensCommandResult == null || !purgeSavedTokensCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ pg-tokens] command.");

            ProcessingResult<Boolean> purgeSavedEntitiesCommandResult = terminal.placeCommand("$ pg-entities", new PurgeSavedEntitiesCommand());

            if (purgeSavedEntitiesCommandResult == null || !purgeSavedEntitiesCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ pg-entities] command.");

            return ProcessingResult.success(LogStatus.INFO, "L1 entities purge commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering L1 entities purge commands.", e);
        }
    }

    private ProcessingResult<Boolean> setSpringCommands(
        TerminalModule terminal
    ) {
        try {
            ProcessingResult<Boolean> springStopCommandResult = terminal.placeCommand("$ spring-stop", new SpringStopCommand());

            if (springStopCommandResult == null || !springStopCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ spring-stop] command.");

            ProcessingResult<Boolean> springStartCommandResult = terminal.placeCommand("$ spring-start", new SpringStartCommand());

            if (springStartCommandResult == null || !springStartCommandResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Failed to register the [$ spring-start] command.");

            return ProcessingResult.success(LogStatus.INFO, "L1 spring lifecycle commands were registered.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while registering L1 spring lifecycle commands.", e);
        }
    }
}
