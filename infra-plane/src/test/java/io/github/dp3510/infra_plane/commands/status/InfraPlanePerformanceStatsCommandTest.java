package io.github.dp3510.infra_plane.commands.status;
// java
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-level tests for [$ iperf-stats]: the NOT_REGISTERED degraded
// row when no InfraPlanePerformanceModule is in the typed registry and
// the REGISTERED row carrying the module's ARE_SET flag and tuning
// knobs. Output is captured from System.out because the command renders
// through Output.printSection -> LogOutputModule.printCommandOutput
public class InfraPlanePerformanceStatsCommandTest {

    // CONSTRUCTORS
    public InfraPlanePerformanceStatsCommandTest(

    ) {
    }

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
    public void iperfStatsCommandWithoutRegisteredModulePrintsNotRegistered() {
        assertNull(ModuleManager.getModule(InfraPlanePerformanceModule.class));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertTrue(output.contains("Infra-plane performance stats"));
        assertEquals("NOT_REGISTERED", rowValue(output, "REGISTRATION"));
        assertNull(rowValue(output, "ARE_SET"));
        assertNull(rowValue(output, "SAVED_ENTITIES_IDLE_TTL_MS"));
        assertNull(rowValue(output, "UNIVERSAL_SCAN_PAGE_SIZE"));
    }

    @Test
    public void iperfStatsCommandWithRegisteredModulePrintsKnobs() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(
            123456L,
            77,
            555,
            42,
            4096L,
            null
        );

        assertTrue(ModuleManager.addModule(InfraPlanePerformanceModule.class, module));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("REGISTERED", rowValue(output, "REGISTRATION"));
        assertEquals("true", rowValue(output, "ARE_SET"));
        assertEquals("123456", rowValue(output, "SAVED_ENTITIES_IDLE_TTL_MS"));
        assertEquals("77", rowValue(output, "SAVED_ENTITIES_MAX_SIZE"));
        assertEquals("555", rowValue(output, "UNIVERSAL_BATCH_SIZE"));
        assertEquals("42", rowValue(output, "UNIVERSAL_SCAN_PAGE_SIZE"));
        assertEquals("4096", rowValue(output, "BINARY_MAX_BYTES"));
    }

    @Test
    public void iperfStatsCommandWithDefaultModuleReportsAreSetFalse() {
        // the no-arg constructor is the dev fallback shape: ARE_SET is
        // false and the knobs carry their built-in defaults
        assertTrue(ModuleManager.addModule(InfraPlanePerformanceModule.class, new InfraPlanePerformanceModule()));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("REGISTERED", rowValue(output, "REGISTRATION"));
        assertEquals("false", rowValue(output, "ARE_SET"));
        assertEquals("600000", rowValue(output, "SAVED_ENTITIES_IDLE_TTL_MS"));
        assertEquals("10000", rowValue(output, "SAVED_ENTITIES_MAX_SIZE"));
        assertEquals("1000", rowValue(output, "UNIVERSAL_BATCH_SIZE"));
        assertEquals("1000", rowValue(output, "UNIVERSAL_SCAN_PAGE_SIZE"));
        assertEquals("536870912", rowValue(output, "BINARY_MAX_BYTES"));
    }

    // TOOLS
    private static String rowValue(
        String output,
        String key
    ) {
        String[] lines = output.split("\n");

        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();

            if (!trimmed.startsWith(key))
                continue;

            int colonIndex = trimmed.indexOf(':');

            if (colonIndex < 0)
                return null;

            return trimmed.substring(colonIndex + 1).trim();
        }

        return null;
    }

    private static String runWithCapturedOutput(
        Runnable commandRun
    ) {
        PrintStream realOut = System.out;
        ByteArrayOutputStream outputCapture = new ByteArrayOutputStream();

        try {
            System.setOut(new PrintStream(outputCapture));
            commandRun.run();
        }
        finally {
            System.setOut(realOut);
        }

        return outputCapture.toString(StandardCharsets.UTF_8);
    }
}
