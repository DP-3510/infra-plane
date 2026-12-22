package io.github.dp3510.infra_plane.commands.entities;
// java
// mvn
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.terminal.TerminalModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.commands.entities.list.SavedConfigsListCommand;
import io.github.dp3510.infra_plane.commands.entities.list.SavedEntitiesListCommand;
import io.github.dp3510.infra_plane.commands.entities.list.SavedReportsListCommand;
import io.github.dp3510.infra_plane.commands.entities.list.SavedServicesListCommand;
import io.github.dp3510.infra_plane.commands.entities.list.SavedTokensListCommand;
import io.github.dp3510.infra_plane.commands.entities.purge.PurgeSavedConfigsCommand;
import io.github.dp3510.infra_plane.commands.entities.purge.PurgeSavedEntitiesCommand;
import io.github.dp3510.infra_plane.commands.entities.purge.PurgeSavedReportsCommand;
import io.github.dp3510.infra_plane.commands.entities.purge.PurgeSavedServicesCommand;
import io.github.dp3510.infra_plane.commands.entities.purge.PurgeSavedTokensCommand;
import io.github.dp3510.infra_plane.commands.entities.reload.ReloadSavedConfigsCommand;
import io.github.dp3510.infra_plane.commands.entities.reload.ReloadSavedEntitiesCommand;
import io.github.dp3510.infra_plane.commands.entities.reload.ReloadSavedReportsCommand;
import io.github.dp3510.infra_plane.commands.entities.reload.ReloadSavedServicesCommand;
import io.github.dp3510.infra_plane.commands.entities.reload.ReloadSavedTokensCommand;
import io.github.dp3510.infra_plane.setters.L1CommandSetter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// registration-level tests for the L1 entities command surface
// (st-36): L1CommandSetter must place all 15 commands/entities/*
// wrappers under their documented trigger names — 5 list ($ ls-*),
// 5 reload ($ rl-*) and 5 purge ($ pg-*) — each bound to the correct
// command class. Complements L1CommandRegistrationTest which covers
// the non-entities commands
public class EntitiesCommandsRegistrationTest {

    private TerminalModule terminal;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.terminal = new TerminalModule();
        ModuleManager.setTerminal(this.terminal);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    @Test
    public void commandSetterRegistersAllEntitiesCommands(
    ) {
        ProcessingResult<Boolean> result = new L1CommandSetter().processingWithResult();

        assertTrue(result.getSuccess(), "L1CommandSetter must succeed: " + result.getMessage());
        assertEquals(Boolean.TRUE, result.getData());

        // list commands — 4 per-type + 1 composite
        assertTrue(this.terminal.fetchCommand("$ ls-services") instanceof SavedServicesListCommand);
        assertTrue(this.terminal.fetchCommand("$ ls-configs") instanceof SavedConfigsListCommand);
        assertTrue(this.terminal.fetchCommand("$ ls-reports") instanceof SavedReportsListCommand);
        assertTrue(this.terminal.fetchCommand("$ ls-tokens") instanceof SavedTokensListCommand);
        assertTrue(this.terminal.fetchCommand("$ ls-entities") instanceof SavedEntitiesListCommand);

        // reload commands — 4 per-type + 1 composite
        assertTrue(this.terminal.fetchCommand("$ rl-services") instanceof ReloadSavedServicesCommand);
        assertTrue(this.terminal.fetchCommand("$ rl-configs") instanceof ReloadSavedConfigsCommand);
        assertTrue(this.terminal.fetchCommand("$ rl-reports") instanceof ReloadSavedReportsCommand);
        assertTrue(this.terminal.fetchCommand("$ rl-tokens") instanceof ReloadSavedTokensCommand);
        assertTrue(this.terminal.fetchCommand("$ rl-entities") instanceof ReloadSavedEntitiesCommand);

        // purge commands — 4 per-type + 1 composite
        assertTrue(this.terminal.fetchCommand("$ pg-services") instanceof PurgeSavedServicesCommand);
        assertTrue(this.terminal.fetchCommand("$ pg-configs") instanceof PurgeSavedConfigsCommand);
        assertTrue(this.terminal.fetchCommand("$ pg-reports") instanceof PurgeSavedReportsCommand);
        assertTrue(this.terminal.fetchCommand("$ pg-tokens") instanceof PurgeSavedTokensCommand);
        assertTrue(this.terminal.fetchCommand("$ pg-entities") instanceof PurgeSavedEntitiesCommand);
    }
}
