package io.github.dp3510.infra_plane.commands.status;
// java
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import com.mongodb.client.ListCollectionNamesIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxDataLoadControllerInt;
import io.github.dp3510.core.interfaces.environment.LxEnvironmentInt;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.SpringApplicationRunnerInt;
import io.github.dp3510.infra_plane.modules.SpringRuntimeModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// command-level tests for [$ mongo-status]: the UNKNOWN/SKIPPED/EXISTS/
// MISSING gating (a down client must never read as MISSING), the
// degraded no-context/no-factory paths and the no-secret-material
// guarantee. The MongoClient/MongoDatabase/MongoIterable seams are
// hand-rolled JDK proxies — the repo has no Mockito and no live mongo
public class MongoStatusCommandTest {

    private static final String TEST_DATA_BASE = "infra_db";

    // VARIABLES
    private Object savedMongoDbUse;
    private boolean savedWereLoaded;
    private Object savedMongoDbHost;
    private Object savedMongoDbPort;
    private Object savedMongoDbAuth;
    private Object savedDataBaseName;
    private Object savedServicesCollection;
    private Object savedConfigsCollection;
    private Object savedServiceReportsCollection;
    private Object savedTokensCollection;

    private BeanRegisteringRunner runner;
    private SpringRuntimeModule springRuntimeModule;

    // CONSTRUCTORS
    public MongoStatusCommandTest(

    ) {
    }

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp() {
        ModuleManager.resetForTests();

        // MongoDBModule statics are process-global; snapshot and restore
        // them so the command tests cannot leak state into each other or
        // into the parallel test classes
        this.savedMongoDbUse = MongoDBModule.MONGO_DB_USE;
        this.savedWereLoaded = MongoDBModule.WERE_LOADED;
        this.savedMongoDbHost = MongoDBModule.MONGO_DB_HOST;
        this.savedMongoDbPort = MongoDBModule.MONGO_DB_PORT;
        this.savedMongoDbAuth = MongoDBModule.MONGO_DB_AUTH;
        this.savedDataBaseName = MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME;
        this.savedServicesCollection = MongoDBModule.SERVICES_COLLECTION_NAME;
        this.savedConfigsCollection = MongoDBModule.CONFIGS_COLLECTION_NAME;
        this.savedServiceReportsCollection = MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME;
        this.savedTokensCollection = MongoDBModule.TOKENS_COLLECTION_NAME;

        // see SpringRestartCommandTest: the seeded system environment
        // would make the holder's env-identity refresh replace the
        // injected fakes, so the environment module is removed for the
        // "no env registered -> fakes preserved" path
        ModuleManager.removeModule(LxEnvironmentInt.class);

        this.runner = new BeanRegisteringRunner();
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

        MongoDBModule.MONGO_DB_USE = (Boolean) this.savedMongoDbUse;
        MongoDBModule.WERE_LOADED = this.savedWereLoaded;
        MongoDBModule.MONGO_DB_HOST = (String) this.savedMongoDbHost;
        MongoDBModule.MONGO_DB_PORT = (Integer) this.savedMongoDbPort;
        MongoDBModule.MONGO_DB_AUTH = (Boolean) this.savedMongoDbAuth;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = (String) this.savedDataBaseName;
        MongoDBModule.SERVICES_COLLECTION_NAME = (String) this.savedServicesCollection;
        MongoDBModule.CONFIGS_COLLECTION_NAME = (String) this.savedConfigsCollection;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = (String) this.savedServiceReportsCollection;
        MongoDBModule.TOKENS_COLLECTION_NAME = (String) this.savedTokensCollection;

        ModuleManager.resetForTests();
    }

    // DISABLED / UNLOADED MONGO
    @Test
    public void mongoStatusCommandWithDisabledMongoPrintsSkippedRows() {
        enableMongoStatics();
        MongoDBModule.MONGO_DB_USE = Boolean.FALSE;

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertTrue(output.contains("Mongo status"));
        assertEquals("SKIPPED", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("SKIPPED", rowValue(output, "CONNECTION"));
        assertEquals("SKIPPED", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("SKIPPED", rowValue(output, "CONFIGS COLLECTION"));
        assertEquals("SKIPPED", rowValue(output, "SERVICES REPORTS COLLECTION"));
        assertEquals("SKIPPED", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("EXISTS"));
        assertFalse(output.contains("MISSING"));
        assertFalse(output.contains("<redacted>"));
    }

    @Test
    public void mongoStatusCommandWithNullStaticsDoesNotThrow() {
        // fresh module state: every static is null/false, mongoEnabled
        // evaluates to false and the whole probe section degrades to
        // SKIPPED without a NullPointerException
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.WERE_LOADED = false;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertTrue(output.contains("Mongo status"));
        assertEquals("SKIPPED", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("SKIPPED", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("<redacted>"));
    }

    // ENABLED BUT NOT PROBEABLE
    @Test
    public void mongoStatusCommandWithoutSpringContextReportsUnknown() {
        enableMongoStatics();

        // no spring-runtime holder registered: the factory cannot be
        // resolved, so every probe row is UNKNOWN — never MISSING
        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertEquals("UNKNOWN", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("UNKNOWN", rowValue(output, "CONNECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "CONFIGS COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES REPORTS COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("MISSING"));
        assertFalse(output.contains("<redacted>"));
    }

    @Test
    public void mongoStatusCommandWithRunningContextButNoFactoryBeanReportsUnknown() {
        enableMongoStatics();

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // the context runs but carries no MongoCollectionFactory bean:
        // getBean fails, the factory resolves to null and the rows stay
        // UNKNOWN
        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertEquals("UNKNOWN", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("UNKNOWN", rowValue(output, "CONNECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "TOKENS COLLECTION"));
    }

    @Test
    public void mongoStatusCommandWithClientlessFactoryReportsUnknown() {
        enableMongoStatics();

        // the factory bean exists but wraps a null client (mongo-db
        // disabled at bean creation): isClientAvailable is false so the
        // probe never runs and every collection row is UNKNOWN
        this.runner.registerSingleton("mongoCollectionFactory",
            new MongoDBSetter.MongoCollectionFactory(null));

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertEquals("UNKNOWN", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("UNKNOWN", rowValue(output, "CONNECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("MISSING"));
        assertFalse(output.contains("<redacted>"));
    }

    @Test
    public void mongoStatusCommandWithFailingClientReportsFailedConnectionAndUnknownCollections() {
        enableMongoStatics();

        // client object exists but every probe throws: CLIENT_AVAILABLE
        // is true, CONNECTION is FAILED and the collection rows degrade
        // to UNKNOWN — a down client must never read as MISSING
        MongoClient failingClient = proxyMongoClient(
            Arrays.asList(TEST_DATA_BASE),
            new HashMap<String, List<String>>(),
            true
        );

        this.runner.registerSingleton("mongoCollectionFactory",
            new MongoDBSetter.MongoCollectionFactory(failingClient));

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertEquals("true", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("FAILED", rowValue(output, "CONNECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "CONFIGS COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "SERVICES REPORTS COLLECTION"));
        assertEquals("UNKNOWN", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("MISSING"));
        assertFalse(output.contains("<redacted>"));
    }

    // FULLY HEALTHY PROBE
    @Test
    public void mongoStatusCommandWithHealthyClientReportsExistsAndMissing() {
        enableMongoStatics();

        Map<String, List<String>> collectionsByDataBase = new HashMap<>();
        collectionsByDataBase.put(TEST_DATA_BASE, Arrays.asList("services", "configs"));

        MongoClient healthyClient = proxyMongoClient(
            Arrays.asList(TEST_DATA_BASE),
            collectionsByDataBase,
            false
        );

        this.runner.registerSingleton("mongoCollectionFactory",
            new MongoDBSetter.MongoCollectionFactory(healthyClient));

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        String output = runWithCapturedOutput(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertEquals("true", rowValue(output, "CLIENT_AVAILABLE"));
        assertEquals("OK", rowValue(output, "CONNECTION"));
        assertEquals("EXISTS", rowValue(output, "SERVICES COLLECTION"));
        assertEquals("EXISTS", rowValue(output, "CONFIGS COLLECTION"));
        assertEquals("MISSING", rowValue(output, "SERVICES REPORTS COLLECTION"));
        assertEquals("MISSING", rowValue(output, "TOKENS COLLECTION"));
        assertFalse(output.contains("<redacted>"));
    }

    // NO SECRET MATERIAL
    @Test
    public void mongoStatusCommandNeverPrintsSecretMaterial() {
        enableMongoStatics();
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        Map<String, List<String>> collectionsByDataBase = new HashMap<>();
        collectionsByDataBase.put(TEST_DATA_BASE, Arrays.asList("services", "configs", "reports", "tokens"));

        MongoClient healthyClient = proxyMongoClient(
            Arrays.asList(TEST_DATA_BASE),
            collectionsByDataBase,
            false
        );

        this.runner.registerSingleton("mongoCollectionFactory",
            new MongoDBSetter.MongoCollectionFactory(healthyClient));

        ProcessingResult<Boolean> launchResult = this.springRuntimeModule.launchInitial(new String[0]);
        assertTrue(launchResult.getSuccess());
        assertTrue(ModuleManager.addAdditionalModule(SpringRuntimeModule.ADDITIONAL_MODULE_KEY, this.springRuntimeModule));

        // seed recognisable secret values; the command prints only
        // flags and names, so neither stream may contain them
        ModuleManager.getSecretManager().put("MONGO_DB_AUTH_PWD", "s3cr3t-pwd-value".toCharArray());
        ModuleManager.getSecretManager().put("MONGO_DB_AUTH_USER", "s3cr3t-user-value".toCharArray());

        CapturedStreams captured = runCapturing(new Runnable() {
            @Override
            public void run() {
                new MongoStatusCommand().processing();
            }
        });

        assertFalse(captured.out.contains("s3cr3t-pwd-value"));
        assertFalse(captured.out.contains("s3cr3t-user-value"));
        assertFalse(captured.err.contains("s3cr3t-pwd-value"));
        assertFalse(captured.err.contains("s3cr3t-user-value"));
        assertTrue(captured.out.contains("Mongo status"));
    }

    // TOOLS
    private static void enableMongoStatics() {
        MongoDBModule.MONGO_DB_USE = Boolean.TRUE;
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_HOST = "localhost";
        MongoDBModule.MONGO_DB_PORT = Integer.valueOf(27017);
        MongoDBModule.MONGO_DB_AUTH = Boolean.FALSE;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = TEST_DATA_BASE;
        MongoDBModule.SERVICES_COLLECTION_NAME = "services";
        MongoDBModule.CONFIGS_COLLECTION_NAME = "configs";
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = "reports";
        MongoDBModule.TOKENS_COLLECTION_NAME = "tokens";
    }

    // extracts the rendered value of one "=== Mongo status ===" row;
    // Output.formatSection renders map entries as "<key padded>: <value>"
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
        return runCapturing(commandRun).out;
    }

    private static CapturedStreams runCapturing(
        Runnable commandRun
    ) {
        PrintStream realOut = System.out;
        PrintStream realErr = System.err;
        ByteArrayOutputStream outCapture = new ByteArrayOutputStream();
        ByteArrayOutputStream errCapture = new ByteArrayOutputStream();

        try {
            System.setOut(new PrintStream(outCapture));
            System.setErr(new PrintStream(errCapture));
            commandRun.run();
        }
        finally {
            System.setOut(realOut);
            System.setErr(realErr);
        }

        CapturedStreams captured = new CapturedStreams();
        captured.out = outCapture.toString(StandardCharsets.UTF_8);
        captured.err = errCapture.toString(StandardCharsets.UTF_8);
        return captured;
    }

    private static class CapturedStreams {
        private String out;
        private String err;
    }

    // proxies for the mongodb-driver-sync seams the factory touches:
    // MongoClient.listDatabaseNames()/getDatabase(),
    // MongoDatabase.listCollectionNames() and MongoIterable.into();
    // failOnList makes every database listing throw, simulating a
    // reachable-but-dead client
    private static MongoClient proxyMongoClient(
        final List<String> dataBaseNames,
        final Map<String, List<String>> collectionsByDataBase,
        final boolean failOnList
    ) {
        return (MongoClient) Proxy.newProxyInstance(
            MongoStatusCommandTest.class.getClassLoader(),
            new Class<?>[] {MongoClient.class},
            new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String methodName = method.getName();

                    if ("listDatabaseNames".equals(methodName)) {
                        if (failOnList)
                            throw new IllegalStateException("fake mongo client is down.");

                        return mongoIterable(dataBaseNames);
                    }

                    if ("getDatabase".equals(methodName))
                        return proxyMongoDatabase((String) args[0], collectionsByDataBase);

                    if ("close".equals(methodName))
                        return null;

                    if ("toString".equals(methodName))
                        return "fake-mongo-client";

                    if ("hashCode".equals(methodName))
                        return System.identityHashCode(proxy);

                    if ("equals".equals(methodName))
                        return proxy == args[0];

                    return defaultValue(method.getReturnType());
                }
            }
        );
    }

    private static MongoDatabase proxyMongoDatabase(
        final String dataBaseName,
        final Map<String, List<String>> collectionsByDataBase
    ) {
        return (MongoDatabase) Proxy.newProxyInstance(
            MongoStatusCommandTest.class.getClassLoader(),
            new Class<?>[] {MongoDatabase.class},
            new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String methodName = method.getName();

                    if ("listCollectionNames".equals(methodName)) {
                        List<String> collections = collectionsByDataBase.get(dataBaseName);

                        if (collections == null)
                            collections = new ArrayList<String>();

                        // the driver signature returns
                        // ListCollectionNamesIterable (a MongoIterable
                        // subinterface); a plain MongoIterable proxy
                        // would fail the callsite cast
                        return mongoIterable(collections, ListCollectionNamesIterable.class);
                    }

                    if ("getName".equals(methodName))
                        return dataBaseName;

                    if ("toString".equals(methodName))
                        return "fake-mongo-database";

                    if ("hashCode".equals(methodName))
                        return System.identityHashCode(proxy);

                    if ("equals".equals(methodName))
                        return proxy == args[0];

                    return defaultValue(method.getReturnType());
                }
            }
        );
    }

    private static <T> MongoIterable<T> mongoIterable(
        final List<T> items
    ) {
        return mongoIterable(items, MongoIterable.class);
    }

    private static <T> MongoIterable<T> mongoIterable(
        final List<T> items,
        final Class<?> iterableInterface
    ) {
        @SuppressWarnings("unchecked")
        MongoIterable<T> iterable = (MongoIterable<T>) Proxy.newProxyInstance(
            MongoStatusCommandTest.class.getClassLoader(),
            new Class<?>[] {iterableInterface},
            new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String methodName = method.getName();

                    // MongoIterable.into(Collection) is the only terminal
                    // the factory probes use: fill the caller's
                    // collection and hand it back
                    if ("into".equals(methodName)) {
                        @SuppressWarnings("unchecked")
                        Collection<? super T> target = (Collection<? super T>) args[0];
                        target.addAll(items);
                        return target;
                    }

                    if ("first".equals(methodName))
                        return items.isEmpty() ? null : items.get(0);

                    if ("batchSize".equals(methodName) || "map".equals(methodName))
                        return proxy;

                    if ("iterator".equals(methodName) || "cursor".equals(methodName))
                        return items.iterator();

                    if ("toString".equals(methodName))
                        return "fake-mongo-iterable";

                    if ("hashCode".equals(methodName))
                        return System.identityHashCode(proxy);

                    if ("equals".equals(methodName))
                        return proxy == args[0];

                    return defaultValue(method.getReturnType());
                }
            }
        );

        return iterable;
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

    // TOOLS — fakes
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

    // runner that registers plain singletons into every created context
    // before refresh, so getBean(MongoCollectionFactory.class) resolves
    // the test fixture
    private static class BeanRegisteringRunner implements SpringApplicationRunnerInt {

        private final Object countersLock = new Object();
        private final Map<String, Object> singletons = new LinkedHashMap<>();
        private final List<ConfigurableApplicationContext> createdContexts = new ArrayList<>();
        private int runCount;

        @Override
        public ConfigurableApplicationContext run(
            String[] args
        ) {
            GenericApplicationContext context = new GenericApplicationContext();

            synchronized (this.countersLock) {
                this.runCount++;

                for (Map.Entry<String, Object> entry : this.singletons.entrySet())
                    context.getBeanFactory().registerSingleton(entry.getKey(), entry.getValue());
            }

            context.refresh();

            synchronized (this.countersLock) {
                this.createdContexts.add(context);
            }

            return context;
        }

        public void registerSingleton(
            String name,
            Object bean
        ) {
            synchronized (this.countersLock) {
                this.singletons.put(name, bean);
            }
        }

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
