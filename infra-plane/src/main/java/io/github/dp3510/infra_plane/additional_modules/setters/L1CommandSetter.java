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
        terminal.placeCommand("$ list-services", savedServicesListCommand);
        terminal.placeCommand("$ saved-services", savedServicesListCommand);

        SavedConfigsListCommand savedConfigsListCommand = new SavedConfigsListCommand();
        terminal.placeCommand("$ list-configs", savedConfigsListCommand);
        terminal.placeCommand("$ saved-configs", savedConfigsListCommand);

        SavedReportsListCommand savedReportsListCommand = new SavedReportsListCommand();
        terminal.placeCommand("$ list-reports", savedReportsListCommand);
        terminal.placeCommand("$ saved-reports", savedReportsListCommand);

        SavedTokensListCommand savedTokensListCommand = new SavedTokensListCommand();
        terminal.placeCommand("$ list-tokens", savedTokensListCommand);
        terminal.placeCommand("$ saved-tokens", savedTokensListCommand);

        SavedEntitiesListCommand savedEntitiesListCommand = new SavedEntitiesListCommand();
        terminal.placeCommand("$ list-entities", savedEntitiesListCommand);
        terminal.placeCommand("$ saved-entities", savedEntitiesListCommand);
        // entities reload commands
        terminal.placeCommand("$ reload-services", new ReloadSavedServicesCommand());
        terminal.placeCommand("$ reload-configs", new ReloadSavedConfigsCommand());
        terminal.placeCommand("$ reload-reports", new ReloadSavedReportsCommand());
        terminal.placeCommand("$ reload-tokens", new ReloadSavedTokensCommand());
        terminal.placeCommand("$ reload-entities", new ReloadSavedEntitiesCommand());
        // entities purge commands
        terminal.placeCommand("$ purge-services", new PurgeSavedServicesCommand());
        terminal.placeCommand("$ purge-configs", new PurgeSavedConfigsCommand());
        terminal.placeCommand("$ purge-reports", new PurgeSavedReportsCommand());
        terminal.placeCommand("$ purge-tokens", new PurgeSavedTokensCommand());
        terminal.placeCommand("$ purge-entities", new PurgeSavedEntitiesCommand());
    }

}
