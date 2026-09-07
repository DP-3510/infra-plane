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
        terminal.replaceCommand("$ saved-services", new SavedServicesListCommand());
        terminal.replaceCommand("$ saved-cofngis", new SavedConfigsListCommand());
        terminal.replaceCommand("$ saved-reports", new SavedReportsListCommand());
        terminal.replaceCommand("$ saved-tokens", new SavedTokensListCommand());
        terminal.replaceCommand("$ saved-entities", new SavedEntitiesListCommand());
        // entities reload commands
        terminal.replaceCommand("$ reload-services", new ReloadSavedServicesCommand());
        terminal.replaceCommand("$ reload-configs", new ReloadSavedConfigsCommand());
        terminal.replaceCommand("$ reload-reports", new ReloadSavedReportsCommand());
        terminal.replaceCommand("$ reload-tokens", new ReloadSavedTokensCommand());
        terminal.replaceCommand("$ reload-entities", new ReloadSavedEntitiesCommand());
        // entities purge commands
        terminal.replaceCommand("$ purge-services", new PurgeSavedServicesCommand());
        terminal.replaceCommand("$ purge-configs", new PurgeSavedConfigsCommand());
        terminal.replaceCommand("$ purge-reports", new PurgeSavedReportsCommand());
        terminal.replaceCommand("$ purge-tokens", new PurgeSavedTokensCommand());
        terminal.replaceCommand("$ purge-entities", new PurgeSavedEntitiesCommand());
    }

}
