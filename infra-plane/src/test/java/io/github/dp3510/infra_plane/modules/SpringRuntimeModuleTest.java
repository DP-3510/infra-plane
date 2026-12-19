package io.github.dp3510.infra_plane.modules;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.execution.FakeConfigsRepository;
import io.github.dp3510.infra_plane.execution.FakeServiceReportsRepository;
import io.github.dp3510.infra_plane.execution.FakeServicesRepository;
import io.github.dp3510.infra_plane.execution.FakeTokensRepository;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// unit tests for the spring runtime lifecycle holder: stop/start
// transitions, BOTH-layer secret reseed order, stale repository module
// cleanup, launch-failure retryability, DEFAULT_PROPERTIES pin and
// lifecycle-lock serialization. Hand-rolled fakes only — the repo has no
// Mockito; contexts are plain GenericApplicationContexts (no web server)
public class SpringRuntimeModuleTest {

    private static final String[] SECRET_KEYS = {
        "MONGO_DB_AUTH_DATA_BASE",
        "MONGO_DB_AUTH_USER",
        "MONGO_DB_AUTH_PWD",
        "KEY_STORE_PWD",
        "TRUST_STORE_PWD"
    };

    // VARIABLES
    private List<String> loadCalls;
    private RecordingDataLoadController coreDataLoadController;
    private RecordingDataLoadController l2DataLoadController;
    private FakeSpringApplicationRunner runner;
    private SpringRuntimeModule springRuntimeModule;

    // CONSTRUCTORS
    public SpringRuntimeModuleTest(

    ) {
    }

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();

        this.loadCalls = new CopyOnWriteArrayList<>();
        this.coreDataLoadController = new RecordingDataLoadController("core", this.loadCalls);
        this.l2DataLoadController = new RecordingDataLoadController("l2", this.loadCalls);
        this.runner = new FakeSpringApplicationRunner(this.loadCalls);
        this.springRuntimeModule = new SpringRuntimeModule(
            this.coreDataLoadController,
            this.l2DataLoadController,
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

    // STOP
    @Test
    public void stopOnNeverStartedHolderReturnsWarningAndStillRunsCleanup() {
        registerStaleRepositoryModules();

        ProcessingResult<Boolean> result = this.springRuntimeModule.stop();

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
        assertEquals(Boolean.FALSE, result.getData());
        assertFalse(this.springRuntimeModule.isRunning());
        assertStaleRepositoryModulesRemoved();
    }

    @Test
    public void stopOnActiveContextClosesItAndRemovesRepositoryModules() {
        registerStaleRepositoryModules();

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[] {"--flag"});
        assertTrue(launchResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());

        ConfigurableApplicationContext context = this.runner.getCreatedContexts().get(0);
        assertTrue(context.isActive());

        ProcessingResult<Boolean> result = this.springRuntimeModule.stop();

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.MESSAGE, result.getLogStatus());
        assertEquals(Boolean.TRUE, result.getData());
        assertFalse(context.isActive());
        assertFalse(this.springRuntimeModule.isRunning());
        assertStaleRepositoryModulesRemoved();
    }

    @Test
    public void stopTwiceIsBenign() {
        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());

        ProcessingResult<Boolean> firstStopResult = this.springRuntimeModule.stop();
        assertTrue(firstStopResult.getSuccess());
        assertEquals(LogStatus.MESSAGE, firstStopResult.getLogStatus());

        ProcessingResult<Boolean> secondStopResult = this.springRuntimeModule.stop();
        assertTrue(secondStopResult.getSuccess());
        assertEquals(LogStatus.WARNING, secondStopResult.getLogStatus());
        assertEquals(Boolean.FALSE, secondStopResult.getData());
        assertFalse(this.springRuntimeModule.isRunning());
    }

    // START
    @Test
    public void startWhenAlreadyRunningIsRejectedWithoutReseedOrRelaunch() {
        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());

        int runCountBefore = this.runner.getRunCount();
        int loadCallsBefore = this.loadCalls.size();

        ProcessingResult<Boolean> result = this.springRuntimeModule.start();

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus());
        assertEquals(runCountBefore, this.runner.getRunCount());
        assertEquals(loadCallsBefore, this.loadCalls.size());
        assertTrue(this.springRuntimeModule.isRunning());
    }

    @Test
    public void startReloadsBothSecretLayersInBootOrderBeforeLaunchAndClearsSecrets() {
        seedSecrets();
        assertTrue(ModuleManager.getSecretManager().exist("KEY_STORE_PWD"));

        ProcessingResult<Boolean> result = this.springRuntimeModule.start();

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.MESSAGE, result.getLogStatus());
        assertTrue(this.springRuntimeModule.isRunning());

        // BOTH layers reseeded in boot order before runner.run: core env
        // secrets, core remote secrets, L2 env secrets, L2 remote secrets
        assertEquals(5, this.loadCalls.size());
        assertEquals("core:envSecrets", this.loadCalls.get(0));
        assertEquals("core:remoteSecrets", this.loadCalls.get(1));
        assertEquals("l2:envSecrets", this.loadCalls.get(2));
        assertEquals("l2:remoteSecrets", this.loadCalls.get(3));
        assertEquals("runner:run", this.loadCalls.get(4));

        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertFalse(ModuleManager.getSecretManager().exist(SECRET_KEYS[i]), "Secret [" + SECRET_KEYS[i] + "] was not cleared.");
    }

    @Test
    public void startAbortsBeforeLaunchWhenAnyReseedStepFails() {
        // phase 1: core environment secrets fail — nothing after is invoked
        this.coreDataLoadController.failEnvSecrets = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.start();
        assertFalse(result.getSuccess());
        assertEquals(1, this.loadCalls.size());
        assertEquals("core:envSecrets", this.loadCalls.get(0));
        assertEquals(0, this.runner.getRunCount());
        assertFalse(this.springRuntimeModule.isRunning());

        // phase 2: core remote secrets fail — L2 layer never invoked
        this.coreDataLoadController.failEnvSecrets = false;
        this.coreDataLoadController.failRemoteSecrets = true;
        this.loadCalls.clear();

        result = this.springRuntimeModule.start();
        assertFalse(result.getSuccess());
        assertEquals(2, this.loadCalls.size());
        assertEquals("core:envSecrets", this.loadCalls.get(0));
        assertEquals("core:remoteSecrets", this.loadCalls.get(1));
        assertEquals(0, this.runner.getRunCount());
        assertFalse(this.springRuntimeModule.isRunning());

        // phase 3: L2 environment secrets fail — L2 remote never invoked
        this.coreDataLoadController.failRemoteSecrets = false;
        this.l2DataLoadController.failEnvSecrets = true;
        this.loadCalls.clear();

        result = this.springRuntimeModule.start();
        assertFalse(result.getSuccess());
        assertEquals(3, this.loadCalls.size());
        assertEquals("l2:envSecrets", this.loadCalls.get(2));
        assertEquals(0, this.runner.getRunCount());
        assertFalse(this.springRuntimeModule.isRunning());

        // phase 4: L2 remote secrets fail — runner still never invoked
        this.l2DataLoadController.failEnvSecrets = false;
        this.l2DataLoadController.failRemoteSecrets = true;
        this.loadCalls.clear();

        result = this.springRuntimeModule.start();
        assertFalse(result.getSuccess());
        assertEquals(4, this.loadCalls.size());
        assertEquals("l2:remoteSecrets", this.loadCalls.get(3));
        assertEquals(0, this.runner.getRunCount());
        assertFalse(this.springRuntimeModule.isRunning());
    }

    @Test
    public void launchInitialPerformsNoSecretReloadAndStoresArgs() {
        String[] args = new String[] {"--spring.main.web-application-type=none"};

        ProcessingResult<Boolean> result = this.springRuntimeModule.launchInitial(args);

        assertTrue(result.getSuccess());
        assertEquals(LogStatus.MESSAGE, result.getLogStatus());
        assertTrue(this.springRuntimeModule.isRunning());

        // boot path performs NO secret reseed: only the runner invocation
        // is recorded
        assertEquals(1, this.loadCalls.size());
        assertEquals("runner:run", this.loadCalls.get(0));

        String[] launchedArgs = this.runner.getLastArgs();
        assertEquals(args.length, launchedArgs.length);
        assertEquals(args[0], launchedArgs[0]);
    }

    @Test
    public void launchInitialWithNullArgsLaunchesWithEmptyArgs() {
        ProcessingResult<Boolean> result = this.springRuntimeModule.launchInitial(null);

        assertTrue(result.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());
        assertEquals(0, this.runner.getLastArgs().length);
    }

    // LAUNCH FAILURE
    @Test
    public void throwingRunnerRunsStaleModuleCleanupAndStaysRetryable() {
        registerStaleRepositoryModules();
        this.runner.throwOnRun = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.launchInitial(new String[0]);

        assertFalse(result.getSuccess());
        assertFalse(this.springRuntimeModule.isRunning());
        assertStaleRepositoryModulesRemoved();

        // a failed launch must not leave putIfAbsent residue: a fresh
        // repository registration is accepted again
        assertTrue(ModuleManager.addModule(Configs_RepositoryInt.class, new FakeConfigsRepository()));

        // the holder stays retryable: a healthy runner launches cleanly
        this.runner.throwOnRun = false;
        this.loadCalls.clear();

        ProcessingResult<Boolean> retryResult = this.springRuntimeModule.start();
        assertTrue(retryResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());
        assertEquals("core:envSecrets", this.loadCalls.get(0));
        assertEquals("runner:run", this.loadCalls.get(4));
    }

    @Test
    public void nullContextRunnerRunsStaleModuleCleanupAndStaysRetryable() {
        registerStaleRepositoryModules();
        this.runner.returnNullOnRun = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.launchInitial(new String[0]);

        assertFalse(result.getSuccess());
        assertFalse(this.springRuntimeModule.isRunning());
        assertStaleRepositoryModulesRemoved();

        this.runner.returnNullOnRun = false;

        ProcessingResult<Boolean> retryResult = this.springRuntimeModule.start();
        assertTrue(retryResult.getSuccess());
        assertTrue(this.springRuntimeModule.isRunning());
    }

    // SECRETS
    @Test
    public void clearSecretsRemovesAllFiveKeysAndToleratesEmptyStore() {
        // empty store: every remove reports absent, the result still
        // succeeds — absent entries are tolerated
        ProcessingResult<Boolean> emptyResult = this.springRuntimeModule.clearSecrets();
        assertTrue(emptyResult.getSuccess());

        seedSecrets();

        ProcessingResult<Boolean> result = this.springRuntimeModule.clearSecrets();

        assertTrue(result.getSuccess());

        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertFalse(ModuleManager.getSecretManager().exist(SECRET_KEYS[i]), "Secret [" + SECRET_KEYS[i] + "] was not cleared.");
    }

    // DEFAULT PROPERTIES
    @Test
    public void defaultPropertiesPinGracefulShutdown() {
        assertEquals("graceful", SpringBootApplicationRunner.DEFAULT_PROPERTIES.get("server.shutdown"));
        assertEquals("30s", SpringBootApplicationRunner.DEFAULT_PROPERTIES.get("spring.lifecycle.timeout-per-shutdown-phase"));
    }

    // CONCURRENCY
    @Test
    public void concurrentStartAndStopTransitionsAreSerialized() throws Exception {
        this.runner.setRunDelayMillis(5L);

        ProcessingResult<Boolean> initialResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(initialResult.getSuccess());

        List<Throwable> errors = new CopyOnWriteArrayList<>();
        List<Thread> threads = new ArrayList<>();
        final int threadCount = 6;

        for (int t = 0; t < threadCount; t++) {
            final boolean doStart = (t % 2) == 0;

            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        for (int i = 0; i < 3; i++) {
                            if (doStart)
                                springRuntimeModule.start();
                            else
                                springRuntimeModule.stop();
                        }
                    }
                    catch (Throwable throwable) {
                        errors.add(throwable);
                    }
                }
            });

            threads.add(thread);
            thread.start();
        }

        for (int i = 0; i < threads.size(); i++)
            threads.get(i).join();

        assertTrue(errors.isEmpty(), "Lifecycle actors threw: " + errors);
        assertTrue(this.runner.getRunCount() >= 1, "No launch happened during the race.");
        assertEquals(1, this.runner.getMaxConcurrentRuns(), "Runner invocations were not serialized on the lifecycle lock.");

        // the lifecycle drains to a consistent stopped state
        ProcessingResult<Boolean> finalStopResult = this.springRuntimeModule.stop();
        assertTrue(finalStopResult.getSuccess());
        assertFalse(this.springRuntimeModule.isRunning());
    }

    // TOOLS
    private static void registerStaleRepositoryModules() {
        ModuleManager.addModule(Configs_RepositoryInt.class, new FakeConfigsRepository());
        ModuleManager.addModule(Services_RepositoryInt.class, new FakeServicesRepository());
        ModuleManager.addModule(ServiceReports_RepositoryInt.class, new FakeServiceReportsRepository());
        ModuleManager.addModule(Tokens_RepositoryInt.class, new FakeTokensRepository());
    }

    private static void assertStaleRepositoryModulesRemoved() {
        assertNull(ModuleManager.getModule(Configs_RepositoryInt.class));
        assertNull(ModuleManager.getModule(Services_RepositoryInt.class));
        assertNull(ModuleManager.getModule(ServiceReports_RepositoryInt.class));
        assertNull(ModuleManager.getModule(Tokens_RepositoryInt.class));
    }

    private static void seedSecrets() {
        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();

        for (int i = 0; i < SECRET_KEYS.length; i++)
            secretManager.put(SECRET_KEYS[i], ("secret-" + i).toCharArray());
    }

    // nested fakes
    private static class RecordingDataLoadController implements LxDataLoadControllerInt {

        private final String layer;
        private final List<String> calls;
        private boolean failEnvSecrets;
        private boolean failRemoteSecrets;

        public RecordingDataLoadController(
            String layer,
            List<String> calls
        ) {
            this.layer = layer;
            this.calls = calls;
        }

        @Override
        public ProcessingResult<Boolean> loadEnvData() {
            this.calls.add(this.layer + ":envData");
            return ProcessingResult.success(LogStatus.INFO, "Environment data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteData() {
            this.calls.add(this.layer + ":remoteData");
            return ProcessingResult.success(LogStatus.INFO, "Remote data loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadEnvSecrets() {
            this.calls.add(this.layer + ":envSecrets");

            if (this.failEnvSecrets)
                return ProcessingResult.error(LogStatus.ERROR, "Environment secrets failed to load.");

            return ProcessingResult.success(LogStatus.INFO, "Environment secrets loaded.", true);
        }

        @Override
        public ProcessingResult<Boolean> loadRemoteSecrets() {
            this.calls.add(this.layer + ":remoteSecrets");

            if (this.failRemoteSecrets)
                return ProcessingResult.error(LogStatus.ERROR, "Remote secrets failed to load.");

            return ProcessingResult.success(LogStatus.INFO, "Remote secrets loaded.", true);
        }
    }

    private static class FakeSpringApplicationRunner implements SpringApplicationRunnerInt {

        private final Object countersLock = new Object();
        private final List<String> calls;
        private final List<ConfigurableApplicationContext> createdContexts = new ArrayList<>();
        private int runCount;
        private int activeRuns;
        private int maxConcurrentRuns;
        private String[] lastArgs;
        private boolean throwOnRun;
        private boolean returnNullOnRun;
        private long runDelayMillis;

        public FakeSpringApplicationRunner(
            List<String> calls
        ) {
            this.calls = calls;
        }

        @Override
        public ConfigurableApplicationContext run(
            String[] args
        ) {
            this.calls.add("runner:run");

            synchronized (this.countersLock) {
                this.activeRuns++;

                if (this.activeRuns > this.maxConcurrentRuns)
                    this.maxConcurrentRuns = this.activeRuns;
            }

            try {
                if (this.runDelayMillis > 0L) {
                    try {
                        Thread.sleep(this.runDelayMillis);
                    }
                    catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }

                if (this.throwOnRun)
                    throw new IllegalStateException("fake spring launch failure.");

                if (this.returnNullOnRun)
                    return null;

                GenericApplicationContext context = new GenericApplicationContext();
                context.refresh();

                synchronized (this.countersLock) {
                    this.runCount++;
                    this.lastArgs = args;
                    this.createdContexts.add(context);
                }

                return context;
            }
            finally {
                synchronized (this.countersLock) {
                    this.activeRuns--;
                }
            }
        }

        // GETTERS & SETTERS
        public int getRunCount() {
            synchronized (this.countersLock) {
                return this.runCount;
            }
        }

        public int getMaxConcurrentRuns() {
            synchronized (this.countersLock) {
                return this.maxConcurrentRuns;
            }
        }

        public String[] getLastArgs() {
            synchronized (this.countersLock) {
                return this.lastArgs;
            }
        }

        public List<ConfigurableApplicationContext> getCreatedContexts() {
            synchronized (this.countersLock) {
                return new ArrayList<>(this.createdContexts);
            }
        }

        public void setThrowOnRun(
            boolean throwOnRun
        ) {
            this.throwOnRun = throwOnRun;
        }

        public void setReturnNullOnRun(
            boolean returnNullOnRun
        ) {
            this.returnNullOnRun = returnNullOnRun;
        }

        public void setRunDelayMillis(
            long runDelayMillis
        ) {
            this.runDelayMillis = runDelayMillis;
        }
    }
}
