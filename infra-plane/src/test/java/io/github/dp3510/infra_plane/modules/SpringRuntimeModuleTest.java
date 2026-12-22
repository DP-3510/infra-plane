package io.github.dp3510.infra_plane.modules;
// java
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.loaders.DataLoadControllerModule;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.execution.FakeConfigsRepository;
import io.github.dp3510.infra_plane.execution.FakeServiceReportsRepository;
import io.github.dp3510.infra_plane.execution.FakeServicesRepository;
import io.github.dp3510.infra_plane.execution.FakeTokensRepository;
import io.github.dp3510.infra_plane.loaders.L2DataLoadController;
import io.github.dp3510.infra_plane.repositories.interfaces.Configs_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.ServiceReports_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Services_RepositoryInt;
import io.github.dp3510.infra_plane.repositories.interfaces.Tokens_RepositoryInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// unit tests for the spring runtime lifecycle holder: stop/start
// transitions, restart/rebuild under the lifecycle lock, env-identity
// refresh of the data load controllers, rebuildConfigurationModules
// ordering (envData -> clear -> reseed -> clear) and its failure exits,
// BOTH-layer secret reseed order, stale repository module cleanup,
// launch-failure retryability, DEFAULT_PROPERTIES pin and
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

        // resetForTests seeds a system LxEnvironmentInt; the holder's
        // env-identity refresh would then rebuild the real data load
        // controllers and drop the injected fakes. Removing the
        // environment module keeps the documented "no env registered ->
        // injected fakes preserved" path these tests rely on
        ModuleManager.removeModule(LxEnvironmentInt.class);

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

    // TRANSPORT TLS REPORT
    // launch() reports the effective transport TLS state read from the
    // core NetworkModule (the same flag SslSetterModule wires into the
    // embedded Tomcat connector): WARNING when disabled, INFO when
    // enabled, WARNING-unknown when the module is absent
    @Test
    public void launchInitialWarnsWhenTransportTlsIsDisabled() {
        // the no-arg NetworkModule ctor carries SSL_ENABLED=false
        assertTrue(ModuleManager.addModule(NetworkModule.class, new NetworkModule()));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                ProcessingResult<Boolean> result = springRuntimeModule.launchInitial(new String[0]);
                assertTrue(result.getSuccess());
                assertTrue(springRuntimeModule.isRunning());
            }
        });

        assertTrue(output.contains("Transport TLS is disabled"), "Expected a TLS-disabled warning, got: " + output);
    }

    @Test
    public void launchInitialReportsTlsEnabledWithoutWarning() {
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
                ProcessingResult<Boolean> result = springRuntimeModule.launchInitial(new String[0]);
                assertTrue(result.getSuccess());
            }
        });

        assertTrue(output.contains("Transport TLS is enabled"), "Expected a TLS-enabled info line, got: " + output);
        assertFalse(output.contains("Transport TLS is disabled"), "TLS-enabled launch must not warn, got: " + output);
    }

    @Test
    public void launchInitialWarnsWhenNetworkModuleIsAbsent() {
        // resetForTests does not seed a NetworkModule: the report must
        // stay honest about the unknown state instead of guessing false
        assertNull(ModuleManager.getNetworkModule());

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                ProcessingResult<Boolean> result = springRuntimeModule.launchInitial(new String[0]);
                assertTrue(result.getSuccess());
            }
        });

        assertTrue(output.contains("Transport TLS state cannot be determined"), "Expected an undetermined-TLS warning, got: " + output);
    }

    // DEFAULT PROPERTIES
    @Test
    public void defaultPropertiesPinGracefulShutdown() {
        assertEquals("graceful", SpringBootApplicationRunner.DEFAULT_PROPERTIES.get("server.shutdown"));
        assertEquals("30s", SpringBootApplicationRunner.DEFAULT_PROPERTIES.get("spring.lifecycle.timeout-per-shutdown-phase"));
    }

    @Test
    public void defaultPropertiesPinServerLimits() {
        // property names verified against Boot 4.2.0 configuration metadata
        // (spring-boot-tomcat / spring-boot-web-server
        // META-INF/spring-configuration-metadata.json); DataSize values
        // bind through relaxed binding as strings
        Map<String, Object> props = SpringBootApplicationRunner.DEFAULT_PROPERTIES;
        assertEquals(200, props.get("server.tomcat.threads.max"));
        assertEquals("2MB", props.get("server.tomcat.max-swallow-size"));
        assertEquals("8KB", props.get("server.max-http-request-header-size"));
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

    @Test
    public void concurrentRestartStartStopAndRebuildAreSerialized() throws Exception {
        this.runner.setRunDelayMillis(5L);

        ProcessingResult<Boolean> initialResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(initialResult.getSuccess());

        // restart() composes performStop+performStart under the same
        // lifecycleLock as start/stop/rebuildConfigurationModules, so a
        // mixed-actor race must never overlap two runner.run invocations;
        // the runner's maxConcurrentRuns counter is the serialization
        // witness (it is only ever called while the lock is held)
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        List<Thread> threads = new ArrayList<>();
        final int threadCount = 8;

        for (int t = 0; t < threadCount; t++) {
            final int actor = t;

            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        for (int i = 0; i < 3; i++) {
                            if (actor % 4 == 0)
                                springRuntimeModule.restart();
                            else if (actor % 4 == 1)
                                springRuntimeModule.start();
                            else if (actor % 4 == 2)
                                springRuntimeModule.stop();
                            else
                                springRuntimeModule.rebuildConfigurationModules();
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

    // ENV-IDENTITY REFRESH
    @Test
    public void envRefreshRebuildsDataLoadControllersOnEnvironmentSwap() throws Exception {
        RecordingEnvironment envA = new RecordingEnvironment("env-a");
        RecordingEnvironment envB = new RecordingEnvironment("env-b");

        ModuleManager.setEnvironment(envA);

        // the refresh runs at the top of rebuildConfigurationModules;
        // the rebuild outcome itself is irrelevant — the controller
        // swap is the assertion target
        this.springRuntimeModule.rebuildConfigurationModules();

        Object l2AfterA = dataLoadController(this.springRuntimeModule, "l2DataLoadController");
        Object coreAfterA = dataLoadController(this.springRuntimeModule, "coreDataLoadController");

        // the injected fakes were replaced by real controllers bound to
        // env-a: the shared call log stayed empty because neither fake
        // was invoked anymore
        assertNotSame(this.l2DataLoadController, l2AfterA);
        assertNotSame(this.coreDataLoadController, coreAfterA);
        assertTrue(l2AfterA instanceof L2DataLoadController);
        assertTrue(coreAfterA instanceof DataLoadControllerModule);
        assertTrue(this.loadCalls.isEmpty(), "Injected fakes were still invoked after the env refresh: " + this.loadCalls);
        assertTrue(envA.getInvocationCount() > 0, "env-a was never consulted by the rebuilt controllers.");

        // same-identity: a second rebuild with the unchanged environment
        // must skip the refresh and keep the same controller instances
        this.springRuntimeModule.rebuildConfigurationModules();

        assertSame(l2AfterA, dataLoadController(this.springRuntimeModule, "l2DataLoadController"));
        assertSame(coreAfterA, dataLoadController(this.springRuntimeModule, "coreDataLoadController"));

        // different instance: swapping the registered environment
        // rebuilds both controllers again, now bound to env-b
        ModuleManager.setEnvironment(envB);
        this.springRuntimeModule.rebuildConfigurationModules();

        Object l2AfterB = dataLoadController(this.springRuntimeModule, "l2DataLoadController");
        Object coreAfterB = dataLoadController(this.springRuntimeModule, "coreDataLoadController");

        assertNotSame(l2AfterA, l2AfterB);
        assertNotSame(coreAfterA, coreAfterB);
        assertTrue(envB.getInvocationCount() > 0, "env-b was never consulted by the rebuilt controllers.");
    }

    // CONFIGURATION REBUILD — ORDERING & FAILURE EXITS
    @Test
    public void rebuildConfigurationModulesOrdersEnvDataClearReseedAndTrailingClear() {
        installRecordingSecretStore();
        seedSecrets();
        this.loadCalls.clear();

        // the fake L2 loader drops a real spring secret key during the
        // reseed so the trailing clearSecrets is observable in the store:
        // clearSecrets only removes the five fixed keys, so the marker
        // must be one of them; without the trailing clear it would
        // survive in the store at steady state
        this.l2DataLoadController.secretKeyToPutOnEnvSecrets = "MONGO_DB_AUTH_USER";

        ProcessingResult<Boolean> result = this.springRuntimeModule.rebuildConfigurationModules();

        assertTrue(result.getSuccess());

        List<String> expectedCalls = new ArrayList<>();
        expectedCalls.add("l2:envData");

        for (int i = 0; i < SECRET_KEYS.length; i++)
            expectedCalls.add("secret:remove:" + SECRET_KEYS[i]);

        expectedCalls.add("core:envSecrets");
        expectedCalls.add("core:remoteSecrets");
        expectedCalls.add("l2:envSecrets");
        expectedCalls.add("secret:put:MONGO_DB_AUTH_USER");
        expectedCalls.add("l2:remoteSecrets");

        for (int i = 0; i < SECRET_KEYS.length; i++)
            expectedCalls.add("secret:remove:" + SECRET_KEYS[i]);

        assertEquals(expectedCalls, this.loadCalls);

        // the TRAILING clearSecrets wiped the secret put during the
        // reseed; the five spring secrets are absent at steady state
        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertFalse(ModuleManager.getSecretManager().exist(SECRET_KEYS[i]), "Secret [" + SECRET_KEYS[i] + "] survived the rebuild.");
    }

    @Test
    public void rebuildConfigurationModulesOnReseedFailureReturnsHonestErrorWithRecoveryAdvice() {
        installRecordingSecretStore();
        seedSecrets();
        this.loadCalls.clear();

        // the LAST reseed step fails: the maximum honest prefix is
        // observed and the trailing clear never runs
        this.l2DataLoadController.failRemoteSecrets = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.rebuildConfigurationModules();

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertTrue(result.getMessage().contains("partially empty"), "Missing honest-state wording: " + result.getMessage());
        assertTrue(result.getMessage().contains("rb-modules"), "Missing recovery command: " + result.getMessage());
        assertTrue(result.getMessage().contains("spring-start"), "Missing recovery command: " + result.getMessage());

        List<String> expectedCalls = new ArrayList<>();
        expectedCalls.add("l2:envData");

        for (int i = 0; i < SECRET_KEYS.length; i++)
            expectedCalls.add("secret:remove:" + SECRET_KEYS[i]);

        expectedCalls.add("core:envSecrets");
        expectedCalls.add("core:remoteSecrets");
        expectedCalls.add("l2:envSecrets");
        expectedCalls.add("l2:remoteSecrets");

        // no second round of removes: the trailing clearSecrets is
        // unreachable after a reseed failure
        assertEquals(expectedCalls, this.loadCalls);

        // the pre-reseed clear already emptied the store — the honest
        // "partially empty" state the error message describes
        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertFalse(ModuleManager.getSecretManager().exist(SECRET_KEYS[i]));
    }

    @Test
    public void rebuildConfigurationModulesOnEnvDataFailureAbortsBeforeAnySecretOperation() {
        RecordingSecretStore secretStore = installRecordingSecretStore();
        seedSecrets();
        this.loadCalls.clear();

        this.l2DataLoadController.failEnvData = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.rebuildConfigurationModules();

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());

        // envData is the first step: its failure aborts before the first
        // clearSecrets, so the store is untouched and no secret op ran
        assertEquals(1, this.loadCalls.size());
        assertEquals("l2:envData", this.loadCalls.get(0));

        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertTrue(secretStore.exist(SECRET_KEYS[i]), "Secret [" + SECRET_KEYS[i] + "] was cleared despite the envData failure.");
    }

    @Test
    public void rebuildConfigurationModulesOnPreReseedClearFailureAbortsBeforeReseed() {
        RecordingSecretStore secretStore = installRecordingSecretStore();
        seedSecrets();
        this.loadCalls.clear();

        // the first remove inside clearSecrets throws: the clear result
        // is an error and the reseed is never reached
        secretStore.throwOnRemove = true;

        ProcessingResult<Boolean> result = this.springRuntimeModule.rebuildConfigurationModules();

        assertFalse(result.getSuccess());

        assertEquals(2, this.loadCalls.size());
        assertEquals("l2:envData", this.loadCalls.get(0));
        assertEquals("secret:remove:" + SECRET_KEYS[0], this.loadCalls.get(1));

        // the store still holds every seeded secret: the failed clear
        // removed nothing
        for (int i = 0; i < SECRET_KEYS.length; i++)
            assertTrue(secretStore.exist(SECRET_KEYS[i]));
    }

    // TOOLS
    private static String runWithCapturedOutput(
        Runnable runnable
    ) {
        PrintStream realOut = System.out;
        PrintStream realErr = System.err;
        ByteArrayOutputStream outputCapture = new ByteArrayOutputStream();
        PrintStream captureStream = new PrintStream(outputCapture);

        try {
            // WARNING routes to stdout while ERROR/EXCEPTION route to
            // stderr; capturing both keeps the TLS report assertions
            // independent of the status-to-stream routing
            System.setOut(captureStream);
            System.setErr(captureStream);
            runnable.run();
        }
        finally {
            System.setOut(realOut);
            System.setErr(realErr);
        }

        return outputCapture.toString(StandardCharsets.UTF_8);
    }

    private RecordingSecretStore installRecordingSecretStore() {
        RecordingSecretStore secretStore = new RecordingSecretStore(this.loadCalls);
        assertTrue(ModuleManager.replaceModule(LxSecretStoreInt.class, secretStore));
        return secretStore;
    }

    private static Object dataLoadController(
        SpringRuntimeModule module,
        String fieldName
    ) throws Exception {
        Field field = SpringRuntimeModule.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(module);
    }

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
        private boolean failEnvData;
        private boolean failEnvSecrets;
        private boolean failRemoteSecrets;
        private String secretKeyToPutOnEnvSecrets;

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

            if (this.failEnvData)
                return ProcessingResult.error(LogStatus.ERROR, "Environment data failed to load.");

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

            // optional marker put: simulates a real env secret loader
            // writing into the store during the reseed so the trailing
            // clearSecrets is observable in the shared call log
            if (this.secretKeyToPutOnEnvSecrets != null)
                ModuleManager.getSecretManager().put(this.secretKeyToPutOnEnvSecrets, "reseeded-secret".toCharArray());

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

    // records every mutating call into the shared ordered log so the
    // clear -> reseed -> clear sequence of rebuildConfigurationModules is
    // assertable end to end; throwOnRemove simulates a failing
    // clearSecrets step
    private static class RecordingSecretStore implements LxSecretStoreInt {

        private final List<String> calls;
        private final Map<String, char[]> secrets = new HashMap<>();
        private boolean throwOnRemove;

        public RecordingSecretStore(
            List<String> calls
        ) {
            this.calls = calls;
        }

        @Override
        public ProcessingResult<Boolean> put(
            String key,
            char[] secret
        ) {
            this.calls.add("secret:put:" + key);
            this.secrets.put(key, secret == null ? null : secret.clone());
            return ProcessingResult.success(LogStatus.INFO, "Secret was stored.", true);
        }

        @Override
        public boolean exist(
            String key
        ) {
            return this.secrets.containsKey(key);
        }

        @Override
        public ProcessingResult<char[]> get(
            String key
        ) {
            char[] stored = this.secrets.get(key);

            if (stored == null)
                return ProcessingResult.error(LogStatus.ERROR, "Secret [" + key + "] is absent.");

            return ProcessingResult.success(LogStatus.INFO, "Secret was retrieved.", stored.clone());
        }

        @Override
        public ProcessingResult<Boolean> remove(
            String key
        ) {
            this.calls.add("secret:remove:" + key);

            if (this.throwOnRemove)
                throw new IllegalStateException("fake secret store remove failure.");

            char[] removed = this.secrets.remove(key);

            if (removed != null)
                Arrays.fill(removed, '\0');

            return ProcessingResult.success(LogStatus.INFO, "Secret was removed.", removed != null);
        }

        @Override
        public Set<String> keySet() {
            return new HashSet<>(this.secrets.keySet());
        }

        @Override
        public void clear() {
            this.secrets.clear();
        }

        @Override
        public void use(
            String key,
            SecretAction action
        ) {
            char[] stored = this.secrets.get(key);

            if (stored == null || action == null)
                return;

            action.execute(stored.clone());
        }

        @Override
        public void useAndClear(
            String key,
            SecretAction action
        ) {
            use(key, action);
            this.secrets.remove(key);
        }
    }

    // minimal LxEnvironmentInt fake for the env-identity refresh tests:
    // every lookup is recorded so a rebuilt controller's binding to the
    // new environment instance is observable; all parses return benign
    // defaults so the real loaders keep running
    private static class RecordingEnvironment implements LxEnvironmentInt {

        private final String tag;
        private final List<String> invocations = new CopyOnWriteArrayList<>();

        public RecordingEnvironment(
            String tag
        ) {
            this.tag = tag;
        }

        public int getInvocationCount() {
            return this.invocations.size();
        }

        private void record(
            String methodName,
            String key
        ) {
            this.invocations.add(this.tag + ":" + methodName + ":" + key);
        }

        @Override
        public String get(
            String key
        ) {
            record("get", key);
            return null;
        }

        @Override
        public boolean isSet(
            String key
        ) {
            record("isSet", key);
            return false;
        }

        @Override
        public ProcessingResult<String> parseString(
            String key
        ) {
            record("parseString", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", "fake-value");
        }

        @Override
        public ProcessingResult<String> parseString(
            String key,
            String defaultValue
        ) {
            record("parseString", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", defaultValue);
        }

        @Override
        public ProcessingResult<char[]> parseCharArray(
            String key
        ) {
            record("parseCharArray", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", "fake-secret".toCharArray());
        }

        @Override
        public ProcessingResult<Integer> parseInt(
            String key
        ) {
            record("parseInt", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Integer.valueOf(0));
        }

        @Override
        public ProcessingResult<Integer> parseInt(
            String key,
            int defaultValue
        ) {
            record("parseInt", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Integer.valueOf(defaultValue));
        }

        @Override
        public ProcessingResult<Integer> parsePort(
            String key
        ) {
            record("parsePort", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Integer.valueOf(0));
        }

        @Override
        public ProcessingResult<Integer> parsePort(
            String key,
            int defaultValue
        ) {
            record("parsePort", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Integer.valueOf(defaultValue));
        }

        @Override
        public ProcessingResult<Long> parseLong(
            String key
        ) {
            record("parseLong", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Long.valueOf(0L));
        }

        @Override
        public ProcessingResult<Long> parseLong(
            String key,
            long defaultValue
        ) {
            record("parseLong", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Long.valueOf(defaultValue));
        }

        @Override
        public ProcessingResult<Long> parseBytes(
            String key
        ) {
            record("parseBytes", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Long.valueOf(0L));
        }

        @Override
        public ProcessingResult<Long> parseBytes(
            String key,
            long defaultValue
        ) {
            record("parseBytes", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Long.valueOf(defaultValue));
        }

        @Override
        public ProcessingResult<Boolean> parseBoolean(
            String key
        ) {
            record("parseBoolean", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Boolean.FALSE);
        }

        @Override
        public ProcessingResult<Boolean> parseBoolean(
            String key,
            boolean defaultValue
        ) {
            record("parseBoolean", key);
            return ProcessingResult.success(LogStatus.INFO, "Parsed.", Boolean.valueOf(defaultValue));
        }

        @Override
        public LxEnvironmentInt with(
            String key,
            String value
        ) {
            return this;
        }

        @Override
        public LxEnvironmentInt withAll(
            Map<String, String> overrides
        ) {
            return this;
        }

        @Override
        public Map<String, String> asMap() {
            return Collections.emptyMap();
        }

        @Override
        public boolean isOverridden(
            String key
        ) {
            return false;
        }

        @Override
        public Set<String> fetchOverriddenKeys() {
            return Collections.emptySet();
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
