package io.github.dp3510.infra_plane.additional_modules.setters;
// java
// mvn
// core
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.terminal.Terminal;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.additional_modules.command.main.*;
import io.github.dp3510.infra_plane.additional_modules.command.additional.entities.list.*;
import io.github.dp3510.infra_plane.additional_modules.command.additional.entities.reload.*;
import io.github.dp3510.infra_plane.additional_modules.command.additional.entities.purge.*;

public class L1CommandSetter {

    public void processing() {
        Terminal terminal = ModuleManager.getTerminal();

        if (terminal == null) {
            ProcessingResult.error(LogStatus.ERROR, "Terminal module is null.");
            return;
        }

        // help command
        terminal.replaceCommand("$ help", new L1HelpCommand());
        // entities list commands
        SavedServicesListCommand savedServicesListCommand = new SavedServicesListCommand();
        terminal.placeCommand("$ ls-services", savedServicesListCommand);

        SavedConfigsListCommand savedConfigsListCommand = new SavedConfigsListCommand();
        terminal.placeCommand("$ ls-configs", savedConfigsListCommand);

        SavedReportsListCommand savedReportsListCommand = new SavedReportsListCommand();
        terminal.placeCommand("$ ls-reports", savedReportsListCommand);

        SavedTokensListCommand savedTokensListCommand = new SavedTokensListCommand();
        terminal.placeCommand("$ ls-tokens", savedTokensListCommand);

        SavedEntitiesListCommand savedEntitiesListCommand = new SavedEntitiesListCommand();
        terminal.placeCommand("$ ls-entities", savedEntitiesListCommand);
        // entities reload commands
        terminal.placeCommand("$ rl-services", new ReloadSavedServicesCommand());
        terminal.placeCommand("$ rl-configs", new ReloadSavedConfigsCommand());
        terminal.placeCommand("$ rl-reports", new ReloadSavedReportsCommand());
        terminal.placeCommand("$ rl-tokens", new ReloadSavedTokensCommand());
        terminal.placeCommand("$ rl-entities", new ReloadSavedEntitiesCommand());
        // entities purge commands
        terminal.placeCommand("$ pg-services", new PurgeSavedServicesCommand());
        terminal.placeCommand("$ pg-configs", new PurgeSavedConfigsCommand());
        terminal.placeCommand("$ pg-reports", new PurgeSavedReportsCommand());
        terminal.placeCommand("$ pg-tokens", new PurgeSavedTokensCommand());
        terminal.placeCommand("$ pg-entities", new PurgeSavedEntitiesCommand());
    }

}
