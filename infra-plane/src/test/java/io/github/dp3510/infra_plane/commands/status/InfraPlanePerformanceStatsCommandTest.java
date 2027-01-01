package io.github.dp3510.infra_plane.commands.status;
// java
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
// mvn
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.tools.EnvironmentModule;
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
    // resetForTests does not unregister the process-global ENVIRONMENT
    // module, so a leaked EnvironmentModule from another test class would
    // make the "<unset>" per-call env assertions order-dependent; drop it
    // explicitly on both sides of every test
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();
        ModuleManager.removeModule(LxEnvironmentInt.class);
    }

    @AfterEach
    public void tearDown() {
        ModuleManager.resetForTests();
        ModuleManager.removeModule(LxEnvironmentInt.class);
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
        // the six-arg ctor predates the audit-hardening knobs: they carry
        // their built-in defaults
        assertEquals("300000", rowValue(output, "COLLECTION_CACHE_TTL_MS"));
        assertEquals("4096", rowValue(output, "COLLECTION_CACHE_MAX_SIZE"));
        assertEquals("1000", rowValue(output, "SAVED_ENTITIES_SWEEP_INTERVAL_MS"));
        assertEquals("10000", rowValue(output, "UNIVERSAL_MAX_IDS_PER_REQUEST"));
        assertEquals("1000", rowValue(output, "UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST"));
        assertEquals("64", rowValue(output, "CREATE_COLLECTION_MAX_INDEXES"));
        assertEquals("1024", rowValue(output, "SCAN_INDEX_CACHE_MAX_SIZE"));
    }

    @Test
    public void iperfStatsCommandWithExtendedModulePrintsEveryAuditKnob() {
        InfraPlanePerformanceModule module = new InfraPlanePerformanceModule(
            123456L,
            77,
            555,
            42,
            4096L,
            60000L,
            128,
            250L,
            500,
            50,
            8,
            256,
            null
        );

        assertTrue(ModuleManager.addModule(InfraPlanePerformanceModule.class, module));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("60000", rowValue(output, "COLLECTION_CACHE_TTL_MS"));
        assertEquals("128", rowValue(output, "COLLECTION_CACHE_MAX_SIZE"));
        assertEquals("250", rowValue(output, "SAVED_ENTITIES_SWEEP_INTERVAL_MS"));
        assertEquals("500", rowValue(output, "UNIVERSAL_MAX_IDS_PER_REQUEST"));
        assertEquals("50", rowValue(output, "UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST"));
        assertEquals("8", rowValue(output, "CREATE_COLLECTION_MAX_INDEXES"));
        assertEquals("256", rowValue(output, "SCAN_INDEX_CACHE_MAX_SIZE"));
    }

    @Test
    public void iperfStatsCommandPrintsPerCallEnvKeysAsUnsetWithoutEnvironment() {
        assertNull(ModuleManager.getEnvironment());

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("<unset>", rowValue(output, "INFRA_PLANE_ADMIN_DATABASES"));
        assertEquals("<unset>", rowValue(output, "INFRA_PLANE_MANAGEMENT_WRITERS"));
        assertEquals("<unset>", rowValue(output, "INFRA_PLANE_SCAN_INDEX_POLICY"));
        assertEquals("<unset>", rowValue(output, "INFRA_PLANE_SCAN_INDEX_FIELDS"));
    }

    @Test
    public void iperfStatsCommandPrintsEffectivePerCallEnvValues() {
        Map<String, String> variables = new HashMap<>();
        variables.put("INFRA_PLANE_ADMIN_DATABASES", "infra,shared.*");
        variables.put("INFRA_PLANE_MANAGEMENT_WRITERS", "svc-a,svc-b");
        variables.put("INFRA_PLANE_SCAN_INDEX_POLICY", "allowlist");
        variables.put("INFRA_PLANE_SCAN_INDEX_FIELDS", "createdAt,updatedAt");

        ModuleManager.setEnvironment(EnvironmentModule.of(variables));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("infra,shared.*", rowValue(output, "INFRA_PLANE_ADMIN_DATABASES"));
        assertEquals("svc-a,svc-b", rowValue(output, "INFRA_PLANE_MANAGEMENT_WRITERS"));
        assertEquals("allowlist", rowValue(output, "INFRA_PLANE_SCAN_INDEX_POLICY"));
        assertEquals("createdAt,updatedAt", rowValue(output, "INFRA_PLANE_SCAN_INDEX_FIELDS"));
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
        assertEquals("300000", rowValue(output, "COLLECTION_CACHE_TTL_MS"));
        assertEquals("4096", rowValue(output, "COLLECTION_CACHE_MAX_SIZE"));
        assertEquals("1000", rowValue(output, "SAVED_ENTITIES_SWEEP_INTERVAL_MS"));
        assertEquals("10000", rowValue(output, "UNIVERSAL_MAX_IDS_PER_REQUEST"));
        assertEquals("1000", rowValue(output, "UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST"));
        assertEquals("64", rowValue(output, "CREATE_COLLECTION_MAX_INDEXES"));
        assertEquals("1024", rowValue(output, "SCAN_INDEX_CACHE_MAX_SIZE"));
    }

    @Test
    public void iperfStatsCommandReportsTlsUnknownWithoutNetworkModule() {
        assertNull(ModuleManager.getNetworkModule());

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("UNKNOWN", rowValue(output, "TLS_ENABLED"));
    }

    @Test
    public void iperfStatsCommandReportsTlsDisabled() {
        // the no-arg NetworkModule ctor carries SSL_ENABLED=false and
        // ARE_SET=false — the honest "TLS off" reading
        assertTrue(ModuleManager.addModule(NetworkModule.class, new NetworkModule()));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("false", rowValue(output, "TLS_ENABLED"));
    }

    @Test
    public void iperfStatsCommandReportsTlsEnabled() {
        assertTrue(ModuleManager.addModule(NetworkModule.class, new NetworkModule(
            8080,
            true,
            "ssl",
            "TLSv1.3",
            false,
            "/ks.jks",
            "JKS",
            "/ts.jks",
            "JKS",
            "alias"
        )));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new InfraPlanePerformanceStatsCommand().processing();
            }
        });

        assertEquals("true", rowValue(output, "TLS_ENABLED"));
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
