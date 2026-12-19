package io.github.dp3510.infra_plane.commands.main;
// java
import java.util.LinkedHashMap;
// mvn
// core
import io.github.dp3510.core.interfaces.commands.LxNonInteractiveCommandInt;
import io.github.dp3510.core.terminal.available_commands.main.HelpCommand;
import io.github.dp3510.core.tools.Output;
import io.github.dp3510.core.tools.debugging.LogOutputModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

public class L1HelpCommand implements LxNonInteractiveCommandInt {

    private String commandText = "";

    public L1HelpCommand() {
        try {
            HelpCommand helpCommand = new HelpCommand();

            LinkedHashMap<String, Object> listCommands = new LinkedHashMap<>();
            listCommands.put("[$ ls-services]", "outputs saved services stored in RAM.");
            listCommands.put("[$ ls-configs]", "outputs saved configs stored in RAM.");
            listCommands.put("[$ ls-reports]", "outputs saved reports stored in RAM.");
            listCommands.put("[$ ls-tokens]", "outputs saved tokens stored in RAM.");
            listCommands.put("[$ ls-entities]", "outputs all saved entities stored in RAM.");

            LinkedHashMap<String, Object> reloadCommands = new LinkedHashMap<>();
            reloadCommands.put("[$ rl-services]", "reloads saved services from the database into RAM.");
            reloadCommands.put("[$ rl-configs]", "reloads saved configs from the database into RAM.");
            reloadCommands.put("[$ rl-reports]", "reloads saved reports from the database into RAM.");
            reloadCommands.put("[$ rl-tokens]", "reloads saved tokens from the database into RAM.");
            reloadCommands.put("[$ rl-entities]", "reloads all saved entities from the database into RAM.");

            LinkedHashMap<String, Object> purgeCommands = new LinkedHashMap<>();
            purgeCommands.put("[$ pg-services]", "purges saved services from RAM.");
            purgeCommands.put("[$ pg-configs]", "purges saved configs from RAM.");
            purgeCommands.put("[$ pg-reports]", "purges saved reports from RAM.");
            purgeCommands.put("[$ pg-tokens]", "purges saved tokens from RAM.");
            purgeCommands.put("[$ pg-entities]", "purges all saved entities from RAM.");

            LinkedHashMap<String, Object> springCommands = new LinkedHashMap<>();
            springCommands.put("[$ spring-stop]", "gracefully stops the embedded spring application context.");
            springCommands.put("[$ spring-start]", "relaunches the embedded spring application context.");

            LinkedHashMap<String, Object> commandGroups = new LinkedHashMap<>();
            commandGroups.put("List entities", listCommands);
            commandGroups.put("Reload entities", reloadCommands);
            commandGroups.put("Purge entities", purgeCommands);
            commandGroups.put("Spring lifecycle", springCommands);

            commandText = helpCommand.fetchCommandText() + Output.formatSection("INFRA-PLANE commands", commandGroups);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building [L1HelpCommand].", e);
        }
    }

    @Override
    public void processing() {
        try {
            LogOutputModule.getInstance().printCommandOutput(commandText);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing [L1HelpCommand].", e);
        }
    }

    public String fetchCommandText() {
        return commandText;
    }
}
