package infra_plane.additional_modules.setters;
// java
// mvn
// core
import core.main.ModuleManager;
import core.terminal.Terminal;
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
// own
import infra_plane.additional_modules.command.main.*;
import infra_plane.additional_modules.command.additional.entities.list.*;
import infra_plane.additional_modules.command.additional.entities.reload.*;
import infra_plane.additional_modules.command.additional.entities.purge.*;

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
        terminal.placeCommand("$ saved-services", new SavedServicesListCommand());

        SavedConfigsListCommand savedConfigsListCommand = new SavedConfigsListCommand();
        terminal.placeCommand("$ saved-configs", savedConfigsListCommand);
        terminal.placeCommand("$ saved-cofngis", savedConfigsListCommand);

        terminal.placeCommand("$ saved-reports", new SavedReportsListCommand());
        terminal.placeCommand("$ saved-tokens", new SavedTokensListCommand());
        terminal.placeCommand("$ saved-entities", new SavedEntitiesListCommand());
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
