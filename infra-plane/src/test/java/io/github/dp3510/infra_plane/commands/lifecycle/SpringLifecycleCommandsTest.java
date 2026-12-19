package io.github.dp3510.infra_plane.commands.lifecycle;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.SpringApplicationRunnerInt;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-level tests for $ spring-stop / $ spring-start: the null-holder
// error path (no exception escapes processing()) and the happy path
// through a registered holder backed by fakes — the commands carry no
// Spring imports so they stay safe while the context is stopped
public class SpringLifecycleCommandsTest {

    // VARIABLES
    private FakeSpringApplicationRunner runner;
    private SpringRuntimeModule springRuntimeModule;

    // CONSTRUCTORS
    public SpringLifecycleCommandsTest(

    ) {
    }

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();

        // resetForTests seeds a system LxEnvironmentInt; the holder's
        // env-identity refresh would then rebuild the real data load
        // controllers and drop the injected fakes. Removing the
        // environment module keeps the documented "no env registered ->
        // injected fakes preserved" path these tests rely on
        ModuleManager.removeModule(LxEnvironmentInt.class);

        this.runner = new FakeSpringApplicationRunner();
        this.springRuntimeModule = new SpringRuntimeModule(
            new AlwaysSuccessDataLoadController(),
            new AlwaysSuccessDataLoadController(),
            this.runner
        );
    }

    @AfterEach
    public void tearDown() {
        List<ConfigurableApplicationContext> contexts = this.runner.getCreatedContexts();

        for (int i = 0; i < contexts.size(); i++)
            contexts.get(i).close();

        ModuleManager.resetForTests();
    }

    // NULL HOLDER
    @Test
    public void springStopCommandWithoutRegisteredHolderDoesNotThrow() {
        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));

        // the missing holder is logged as ERROR inside processing(); the
        // contract is that no exception escapes the command thread
        new SpringStopCommand().processing();

        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));
    }

    @Test
    public void springStartCommandWithoutRegisteredHolderDoesNotThrow() {
        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));

        new SpringStartCommand().processing();

        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));
        assertEquals(0, this.runner.getRunCount());
    }

    // HAPPY PATHS
    @Test
    public void springStopCommandStopsTheRegisteredContext() {
        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        new SpringStopCommand().processing();

        assertFalse(this.springRuntimeModule.isRunning());
        assertFalse(this.runner.getCreatedContexts().get(0).isActive());
    }

    @Test
    public void springStartCommandLaunchesTheRegisteredHolder() {
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        new SpringStartCommand().processing();

        assertEquals(1, this.runner.getRunCount());
        assertTrue(this.springRuntimeModule.isRunning());
    }

    // FAILURE PROPAGATION
    @Test
    public void springStartCommandOnAlreadyRunningHolderDoesNotThrow() {
        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // the holder rejects the duplicate start; the command logs the
        // failure and returns without throwing
        new SpringStartCommand().processing();

        assertEquals(1, this.runner.getRunCount());
        assertTrue(this.springRuntimeModule.isRunning());
    }

    @Test
    public void springStopCommandOnStoppedHolderDoesNotThrow() {
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // never launched: the holder reports the WARNING success and the
        // command passes it through untouched
        new SpringStopCommand().processing();

        assertFalse(this.springRuntimeModule.isRunning());
        assertEquals(0, this.runner.getRunCount());
    }

    // TOOLS
    private static class AlwaysSuccessDataLoadController implements LxDataLoadControllerInt {

        @Override
        public ProcessingResult<Boolean> loadEnvData() {
            return ProcessingResult.success(LogStatus.INFO, "Environment data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteData() {
            return ProcessingResult.success(LogStatus.INFO, "Remote data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadEnvSecrets() {
            return ProcessingResult.success(LogStatus.INFO, "Environment secrets loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteSecrets() {
            return ProcessingResult.success(LogStatus.INFO, "Remote secrets loaded.", true);
        }
    }

    private static class FakeSpringApplicationRunner implements SpringApplicationRunnerInt {

        private final Object countersLock = new Object();
        private final List<ConfigurableApplicationContext> createdContexts = new ArrayList<>();
        private int runCount;

        @Override
        public ConfigurableApplicationContext run(
            String[] args
        ) {
            GenericApplicationContext context = new GenericApplicationContext();
            context.refresh();

            synchronized (this.countersLock) {
                this.runCount++;
                this.createdContexts.add(context);
            }

            return context;
        }

        // GETTERS
        public int getRunCount() {
            synchronized (this.countersLock) {
                return this.runCount;
            }
        }

        public List<ConfigurableApplicationContext> getCreatedContexts() {
            synchronized (this.countersLock) {
                return new ArrayList<>(this.createdContexts);
            }
        }
    }
}
