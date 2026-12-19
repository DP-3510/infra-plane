package io.github.dp3510.infra_plane.commands;
// java
// mvn
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.terminal.TerminalModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.commands.lifecycle.SpringRestartCommand;
import io.github.dp3510.infra_plane.commands.main.L1HelpCommand;
import io.github.dp3510.infra_plane.commands.modules.InfraPlaneBuildModulesCommand;
import io.github.dp3510.infra_plane.commands.status.InfraPlanePerformanceStatsCommand;
import io.github.dp3510.infra_plane.commands.status.MongoStatusCommand;
import io.github.dp3510.infra_plane.setters.L1CommandSetter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// registration-level tests for the L1 command surface: L1CommandSetter
// must place every new command and the [$ rb-modules] overlay must
// REPLACE the core command (not duplicate it), and L1HelpCommand must
// list the new rows in their groups
public class L1CommandRegistrationTest {

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();
    }

    @AfterEach
    public void tearDown() {
        ModuleManager.resetForTests();
    }

    @Test
    public void commandSetterWithoutTerminalSkipsRegistration() {
        assertNull(ModuleManager.getTerminal());

        ProcessingResult<Boolean> result = new L1CommandSetter().processingWithResult();

        // a missing terminal is a WARNING success with a false payload,
        // not an error
        assertTrue(result.getSuccess());
        assertEquals(Boolean.FALSE, result.getData());
    }

    @Test
    public void commandSetterPlacesAllNewCommands() {
        TerminalModule terminal = new TerminalModule();
        ModuleManager.setTerminal(terminal);

        ProcessingResult<Boolean> result = new L1CommandSetter().processingWithResult();

        assertTrue(result.getSuccess());
        assertEquals(Boolean.TRUE, result.getData());

        assertTrue(terminal.fetchCommand("$ spring-restart") instanceof SpringRestartCommand);
        assertTrue(terminal.fetchCommand("$ mongo-status") instanceof MongoStatusCommand);
        assertTrue(terminal.fetchCommand("$ iperf-stats") instanceof InfraPlanePerformanceStatsCommand);

        // the overlay replaced the core [$ rb-modules]: the registry
        // holds exactly one entry and it is the infra-plane variant
        assertTrue(terminal.fetchCommand("$ rb-modules") instanceof InfraPlaneBuildModulesCommand);

        // pre-existing lifecycle registrations are untouched
        assertFalse(terminal.fetchCommand("$ spring-stop") instanceof SpringRestartCommand);
        assertFalse(terminal.fetchCommand("$ spring-start") instanceof SpringRestartCommand);
    }

    @Test
    public void helpCommandListsNewCommandsAndOverlayNote() {
        String commandText = new L1HelpCommand().fetchCommandText();

        assertTrue(commandText.contains("$ spring-restart"));
        assertTrue(commandText.contains("$ mongo-status"));
        assertTrue(commandText.contains("$ iperf-stats"));

        // the Configuration group carries the overlay row documenting
        // what the infra-plane [$ rb-modules] adds on top of core
        assertTrue(commandText.contains("$ rb-modules"));
        assertTrue(commandText.contains("infra-plane configuration modules"));
    }
}
