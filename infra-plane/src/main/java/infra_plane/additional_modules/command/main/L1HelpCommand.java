package infra_plane.additional_modules.command.main;
// java
// mvn
// core
import core.interfaces.LxCommandInt;
import core.terminal.available_commands.main.HelpCommand;
// own

public class L1HelpCommand implements LxCommandInt {
    
    private String commandText;

    public L1HelpCommand() {
        HelpCommand helpCommand = new HelpCommand();

        String rowTemplate = "Command: %-30s %s\n";
        StringBuilder sb = new StringBuilder();
        
        sb.append("INFRA_PLANE commands:\n");
        
        sb.append("Entities commands:\n");
        sb.append("\tSaved commands:\n");
        sb.append(String.format(rowTemplate, "[$ saved-services]", "output saved services in ram."));
        sb.append(String.format(rowTemplate, "[$ saved-configs]", "output saved configs in ram."));
        sb.append(String.format(rowTemplate, "[$ saved-reports]", "output saved reports in ram."));
        sb.append(String.format(rowTemplate, "[$ saved-tokens]", "output saved tokens in ram."));
        sb.append(String.format(rowTemplate, "[$ saved-entities]", "output all saved entities in ram."));
        sb.append("\n");
        
        sb.append("\tReload commands:\n");
        sb.append(String.format(rowTemplate, "[$ reload-services]", "reloads already loaded services in ram from db."));
        sb.append(String.format(rowTemplate, "[$ reload-configs]", "reload already loaded configs in ram from db."));
        sb.append(String.format(rowTemplate, "[$ reload-reports]", "reload already loaded reports in ram from db."));
        sb.append(String.format(rowTemplate, "[$ reload-tokens]", "reload already loaded tokens in ram from db."));
        sb.append(String.format(rowTemplate, "[$ reload-entities]", "reload all saved entities in ram from db."));
        sb.append("\n");
        
        sb.append("\tPurge commands:\n");
        sb.append(String.format(rowTemplate, "[$ purge-services]", "purge saved services from ram."));
        sb.append(String.format(rowTemplate, "[$ purge-configs]", "purge saved configs from ram."));
        sb.append(String.format(rowTemplate, "[$ purge-reports]", "purge saved reports from ram."));
        sb.append(String.format(rowTemplate, "[$ purge-tokens]", "purge saved tokens from ram."));
        sb.append(String.format(rowTemplate, "[$ purge-entities]", "purge all saved entities from ram."));
        sb.append("\n");
            
        sb.append("\n");

        commandText = helpCommand.fetchCommandText() + "\n" + sb.toString();
    }

    @Override
    public void processing() {
        System.out.println(commandText);
    }

    public String fetchCommandText() {
        return commandText;
    }

}
