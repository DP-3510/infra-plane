package io.github.dp3510.infra_plane.commands.lifecycle;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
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

// command-level tests for [$ spring-restart]: the null-holder error path
// (no exception escapes processing()), the happy-path delegation to
// SpringRuntimeModule.restart() (old context closed, relaunch with the
// snapshotted args), the stopped-holder degrade-to-start semantics and
// the honest failure escalation when the relaunch fails. Module-internal
// concerns (secret reseed order, lock serialization) are covered by
// SpringRuntimeModuleTest/tests-runtime-hardening, not here
public class SpringRestartCommandTest {

    // VARIABLES
    private FakeSpringApplicationRunner runner;
    private SpringRuntimeModule springRuntimeModule;

    // CONSTRUCTORS
    public SpringRestartCommandTest(

    ) {
    }

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();

        // resetForTests seeds a system LxEnvironmentInt, which would make
        // the holder's env-identity refresh rebuild the real data load
        // controllers and drop the injected fakes; removing the
        // environment module keeps the documented "no env registered ->
        // injected fakes preserved" path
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
    public void springRestartCommandWithoutRegisteredHolderDoesNotThrow() {
        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));

        // the missing holder is logged as ERROR inside processing(); the
        // contract is that no exception escapes the command thread
        new SpringRestartCommand().processing();

        assertNull(ModuleManager.getAdditionalModules(SpringRuntimeModule.ADDITIONAL_MODULE_KEY));
        assertEquals(0, this.runner.getRunCount());
    }

    // HAPPY PATH
    @Test
    public void springRestartCommandOnRunningHolderClosesOldContextAndRelaunchesWithSameArgs() {
        String[] launchArgs = new String[] {"--spring.main.web-application-type=none", "--flag=test"};

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(launchArgs);
        assertTrue(launchResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        new SpringRestartCommand().processing();

        // the holder ran stop+start under its lock: two runner
        // invocations, the first context closed, the second active
        assertEquals(2, this.runner.getRunCount());
        assertEquals(2, this.runner.getCreatedContexts().size());
        assertFalse(this.runner.getCreatedContexts().get(0).isActive());
        assertTrue(this.runner.getCreatedContexts().get(1).isActive());
        assertTrue(this.springRuntimeModule.isRunning());

        // the launch-args snapshot survives performStop nulling
        // launchArgs: the relaunch received the same arguments
        List<String[]> runArgs = this.runner.getRunArgs();
        assertEquals(launchArgs.length, runArgs.get(1).length);

        for (int i = 0; i < launchArgs.length; i++)
            assertEquals(launchArgs[i], runArgs.get(1)[i]);
    }

    @Test
    public void springRestartCommandOnStoppedHolderDegradesToStart() {
        // never launched: the holder's WARNING-not-running stop result is
        // a success payload, so the restart degrades to a plain start
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        new SpringRestartCommand().processing();

        assertEquals(1, this.runner.getRunCount());
        assertTrue(this.springRuntimeModule.isRunning());
        assertTrue(this.runner.getCreatedContexts().get(0).isActive());
    }

    // FAILURE PROPAGATION
    @Test
    public void springRestartCommandOnRelaunchFailureLeavesHonestStoppedState() {
        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // the relaunch runner returns no context: the holder reports an
        // honest ERROR, the command escalates it as an error log and
        // returns without throwing; the holder stays stopped
        this.runner.setReturnNullOnRun(true);

        new SpringRestartCommand().processing();

        assertEquals(2, this.runner.getRunCount());
        assertEquals(1, this.runner.getCreatedContexts().size());
        assertFalse(this.runner.getCreatedContexts().get(0).isActive());
        assertFalse(this.springRuntimeModule.isRunning());
    }

    @Test
    public void springRestartCommandOnStopFailureKeepsContextAndAborts() {
        this.runner.setReturnFailingCloseContext(true);

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());

        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // context.close() throws: performStop keeps the context field so
        // a retry can inspect it, restart aborts before any relaunch and
        // the command only logs the failure
        new SpringRestartCommand().processing();

        assertEquals(1, this.runner.getRunCount());
        assertTrue(this.springRuntimeModule.isRunning());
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
        private final List<String[]> runArgs = new ArrayList<>();
        private int runCount;
        private boolean returnNullOnRun;
        private boolean returnFailingCloseContext;

        @Override
        public ConfigurableApplicationContext run(
            String[] args
        ) {
            synchronized (this.countersLock) {
                this.runCount++;
                this.runArgs.add(args == null ? new String[0] : Arrays.copyOf(args, args.length));
            }

            if (this.returnNullOnRun)
                return null;

            if (this.returnFailingCloseContext)
                return failingCloseContext();

            GenericApplicationContext context = new GenericApplicationContext();
            context.refresh();

            synchronized (this.countersLock) {
                this.createdContexts.add(context);
            }

            return context;
        }

        // GETTERS & SETTERS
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

        public List<String[]> getRunArgs() {
            synchronized (this.countersLock) {
                List<String[]> copy = new ArrayList<>();

                for (int i = 0; i < this.runArgs.size(); i++)
                    copy.add(Arrays.copyOf(this.runArgs.get(i), this.runArgs.get(i).length));

                return copy;
            }
        }

        public void setReturnNullOnRun(
            boolean returnNullOnRun
        ) {
            this.returnNullOnRun = returnNullOnRun;
        }

        public void setReturnFailingCloseContext(
            boolean returnFailingCloseContext
        ) {
            this.returnFailingCloseContext = returnFailingCloseContext;
        }
    }

    // a context whose close() always throws: exercises the performStop
    // exception path where the holder keeps the context field for a
    // later retry
    private static ConfigurableApplicationContext failingCloseContext() {
        return (ConfigurableApplicationContext) Proxy.newProxyInstance(
            SpringRestartCommandTest.class.getClassLoader(),
            new Class<?>[] {ConfigurableApplicationContext.class},
            new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String methodName = method.getName();

                    if ("isActive".equals(methodName))
                        return Boolean.TRUE;

                    if ("close".equals(methodName))
                        throw new IllegalStateException("fake spring context close failure.");

                    if ("toString".equals(methodName))
                        return "failing-close-context";

                    if ("hashCode".equals(methodName))
                        return System.identityHashCode(proxy);

                    if ("equals".equals(methodName))
                        return proxy == args[0];

                    return defaultValue(method.getReturnType());
                }
            }
        );
    }

    private static Object defaultValue(
        Class<?> returnType
    ) {
        if (returnType == boolean.class)
            return Boolean.FALSE;

        if (returnType == int.class)
            return Integer.valueOf(0);

        if (returnType == long.class)
            return Long.valueOf(0L);

        return null;
    }
}
