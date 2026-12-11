package io.github.dp3510.infra_plane.additional_modules.command.main;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.LxNonInteractiveCommandInt;
import io.github.dp3510.core.terminal.available_commands.main.HelpCommand;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.LogOutput;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class L1HelpCommand implements LxNonInteractiveCommandInt {

    private String commandText = "";

    public L1HelpCommand() {
        try {
            HelpCommand helpCommand = new HelpCommand();

            LinkedHashMap<String, Object> savedCommands = new LinkedHashMap<>();
            savedCommands.put("[$ saved-services]", "outputs saved services stored in RAM.");
            savedCommands.put("[$ saved-configs]", "outputs saved configs stored in RAM.");
            savedCommands.put("[$ saved-reports]", "outputs saved reports stored in RAM.");
            savedCommands.put("[$ saved-tokens]", "outputs saved tokens stored in RAM.");
            savedCommands.put("[$ saved-entities]", "outputs all saved entities stored in RAM.");

            LinkedHashMap<String, Object> reloadCommands = new LinkedHashMap<>();
            reloadCommands.put("[$ reload-services]", "reloads saved services from the database into RAM.");
            reloadCommands.put("[$ reload-configs]", "reloads saved configs from the database into RAM.");
            reloadCommands.put("[$ reload-reports]", "reloads saved reports from the database into RAM.");
            reloadCommands.put("[$ reload-tokens]", "reloads saved tokens from the database into RAM.");
            reloadCommands.put("[$ reload-entities]", "reloads all saved entities from the database into RAM.");

            LinkedHashMap<String, Object> purgeCommands = new LinkedHashMap<>();
            purgeCommands.put("[$ purge-services]", "purges saved services from RAM.");
            purgeCommands.put("[$ purge-configs]", "purges saved configs from RAM.");
            purgeCommands.put("[$ purge-reports]", "purges saved reports from RAM.");
            purgeCommands.put("[$ purge-tokens]", "purges saved tokens from RAM.");
            purgeCommands.put("[$ purge-entities]", "purges all saved entities from RAM.");

            LinkedHashMap<String, Object> commandGroups = new LinkedHashMap<>();
            commandGroups.put("Saved entities", savedCommands);
            commandGroups.put("Reload entities", reloadCommands);
            commandGroups.put("Purge entities", purgeCommands);

            commandText = helpCommand.fetchCommandText() + Output.formatSection("INFRA-PLANE commands", commandGroups);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building [L1HelpCommand].", e);
        }
    }

    @Override
    public void processing() {
        try {
            LogOutput.printCommandOutput(commandText);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [L1HelpCommand].", e);
        }
    }

    public String fetchCommandText() {
        return commandText;
    }
}
