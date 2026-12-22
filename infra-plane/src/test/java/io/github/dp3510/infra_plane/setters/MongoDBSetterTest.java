package io.github.dp3510.infra_plane.setters;
// java
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
// mvn
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.ListCollectionNamesIterable;
import com.mongodb.client.MongoIterable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.repositories.RepositoryTestFakes;
import io.github.dp3510.infra_plane.setters.MongoDBSetter.MongoCollectionFactory;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBModuleState;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBModuleState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the mongo-setter-hardening step: mongoClient() must degrade
// to null with a loud log on every missing precondition (configurations
// not loaded, MONGO_DB_USE=false — the case MongoDBModule_EnvLoader's
// early-true validate() leaves wereLoaded=true with null config —
// missing host/port, auth enabled with absent secrets, SSL context
// build failure) and only build a real client when everything required
// is present; mongoCollectionFactory must tolerate a null or throwing
// MongoClient provider; MongoCollectionFactory's null-client probes
// (isClientAvailable/checkConnection/collectionExistenceCheck/
// getCollection) must return safe values, never throw. A real
// MongoClient is created only on the happy paths — MongoClients.create
// does not connect — and is closed in tearDown; the live-client probe
// tests use a 500 ms server-selection timeout so the connection check
// fails fast instead of hanging
public class MongoDBSetterTest {

    private static final String DATA_BASE = "infra-db";

    @TempDir
    Path tempDir;

    private MongoDBModuleState mongoState;
    private final List<MongoClient> clientsToClose = new ArrayList<>();

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoState = captureMongoDBModuleState();
        clearMongoState();
    }

    @AfterEach
    public void tearDown(
    ) {
        for (int i = 0; i < this.clientsToClose.size(); i++)
            this.clientsToClose.get(i).close();

        this.clientsToClose.clear();
        restoreMongoDBModuleState(this.mongoState);
        ModuleManager.resetForTests();
    }

    // TESTS — mongoClient() degradation paths
    @Test
    public void mongoClientReturnsNullWhenConfigurationsNotLoaded(
    ) {
        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenMongoDbUseIsDisabled(
    ) {
        // the rl-* guard case: MongoDBModule_EnvLoader.validate()
        // returns true early on MONGO_DB_USE=false, leaving
        // wereLoaded=true with every other config field null — the
        // client builder must still refuse
        RepositoryTestFakes.publishMongoDBModuleState(
            false, null, null, null, null, null, null, null, null, true);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenMongoDbUseIsNull(
    ) {
        RepositoryTestFakes.publishMongoDBModuleState(
            null, "localhost", 27017, null, null, null, null, null, null, true);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenHostIsMissing(
    ) {
        publishLoadedMongo(null, 27017, null);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenPortIsMissing(
    ) {
        publishLoadedMongo("localhost", null, null);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenAuthIsEnabledButSecretsAreMissing(
    ) {
        publishLoadedMongo("localhost", 27017, true);

        // never falls back to an unauthenticated client
        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenAuthIsEnabledAndSecretManagerIsAbsent(
    ) {
        publishLoadedMongo("localhost", 27017, true);
        ModuleManager.removeModule(LxSecretStoreInt.class);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientBuildsAClientWhenAuthSecretsArePresent(
    ) {
        publishLoadedMongo("localhost", 27017, true);

        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
        secretManager.put("MONGO_DB_AUTH_DATA_BASE", DATA_BASE.toCharArray());
        secretManager.put("MONGO_DB_AUTH_USER", "mongo-user".toCharArray());
        secretManager.put("MONGO_DB_AUTH_PWD", "mongo-pwd".toCharArray());

        MongoClient client = new MongoDBSetter().mongoClient();

        assertNotNull(client);
        this.clientsToClose.add(client);
    }

    @Test
    public void mongoCredentialSecretArraysAreWipedAfterUse(
    ) {
        publishLoadedMongo("localhost", 27017, true);

        LxSecretStoreInt realStore = ModuleManager.getSecretManager();
        CredentialSpySecretStore spyStore = new CredentialSpySecretStore(realStore);
        ModuleManager.removeModule(LxSecretStoreInt.class);
        ModuleManager.addModule(LxSecretStoreInt.class, spyStore);

        realStore.put("MONGO_DB_AUTH_DATA_BASE", DATA_BASE.toCharArray());
        realStore.put("MONGO_DB_AUTH_USER", "mongo-user".toCharArray());
        realStore.put("MONGO_DB_AUTH_PWD", "mongo-pwd".toCharArray());

        MongoClient client = new MongoDBSetter().mongoClient();

        assertNotNull(client);
        this.clientsToClose.add(client);

        // the spy deliberately does NOT zero the arrays it hands to
        // SecretAction.execute, so the all-NUL state below can only come
        // from the production credential build wiping its intermediates;
        // the two driver-forced new String(...) conversions inside
        // MongoCredential.createCredential cannot be wiped (immutable
        // String) and are the documented exception
        assertEquals(3, spyStore.getUsedSecrets().size());
        for (char[] used : spyStore.getUsedSecrets()) {
            assertNotNull(used);
            for (char c : used)
                assertEquals('\0', c);
        }

        // the stored secrets are untouched: get() returns defensive
        // copies of the real values, proving the wipes hit only the
        // callback intermediates
        assertEquals(DATA_BASE, new String(ModuleManager.getSecretManager()
            .get("MONGO_DB_AUTH_DATA_BASE").getData()));
        assertEquals("mongo-user", new String(ModuleManager.getSecretManager()
            .get("MONGO_DB_AUTH_USER").getData()));
        assertEquals("mongo-pwd", new String(ModuleManager.getSecretManager()
            .get("MONGO_DB_AUTH_PWD").getData()));
    }

    @Test
    public void mongoClientBuildsAClientWhenAuthIsDisabled(
    ) {
        publishLoadedMongo("localhost", 27017, false);

        MongoClient client = new MongoDBSetter().mongoClient();

        assertNotNull(client);
        this.clientsToClose.add(client);
    }

    // TESTS — SSL degradation paths; the trust store file is a real
    // PKCS12 keystore generated into the temp dir, so the file-open and
    // KeyStore.load steps succeed and the failure under test is the
    // secret guard / the trust-manager init itself. A successful SSL
    // context build needs a certificate-bearing trust store, which is
    // a documented manual-verification item — every reachable branch
    // here must still degrade mongoClient() to null
    @Test
    public void mongoClientReturnsNullWhenTrustStoreFileIsMissing(
    ) throws Exception {
        setLoadedMongoStatics();
        registerSslNetworkModule(false, this.tempDir.resolve("absent.p12"), this.tempDir.resolve("absent-key.p12"));

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenTrustStorePasswordSecretIsMissing(
    ) throws Exception {
        setLoadedMongoStatics();
        registerSslNetworkModule(false, trustStoreFile(), keyStoreFile());

        // TRUST_STORE_PWD absent -> buildMongoSSLContext returns null
        // before trustStore.load, mongoClient reports the SSL failure
        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientBuildsAClientWhenTheSslContextBuilds(
    ) throws Exception {
        setLoadedMongoStatics();
        registerSslNetworkModule(false, trustStoreFile(), keyStoreFile());

        // the generated PKCS12 store loads with its own password and
        // the trust-manager init tolerates the empty anchor set, so
        // the SSL context builds and mongoClient returns a real client
        ModuleManager.getSecretManager().put("TRUST_STORE_PWD", "changeit".toCharArray());

        MongoClient client = new MongoDBSetter().mongoClient();

        assertNotNull(client);
        this.clientsToClose.add(client);
    }

    // TESTS — mongoCollectionFactory bean + MongoCollectionFactory probes
    @Test
    public void mongoCollectionFactoryWrapsANullClientSafely(
    ) {
        MongoDBSetter setter = new MongoDBSetter();
        MongoCollectionFactory factory = setter.mongoCollectionFactory(providerReturning(null));

        assertNotNull(factory);
        assertFalse(factory.isClientAvailable());
        assertFalse(factory.collectionExistenceCheck("db", "collection"));
        assertFalse(factory.checkConnection().getSuccess());
        assertFalse(factory.getCollection("db", "collection").getSuccess());
    }

    @Test
    public void mongoCollectionFactoryBeanToleratesAThrowingProvider(
    ) {
        MongoDBSetter setter = new MongoDBSetter();
        MongoCollectionFactory factory = setter.mongoCollectionFactory(providerThrowing());

        assertNotNull(factory);
        assertFalse(factory.isClientAvailable());
    }

    @Test
    public void mongoCollectionFactoryWithALiveClientReportsProbeResults(
    ) {
        // localhost:27017 with a 500 ms server-selection timeout — the
        // probes must return honest failure results quickly, never
        // throw and never hang on the default 30 s selection window
        MongoClient client = MongoClients.create(new ConnectionString(
            "mongodb://localhost:27017/?serverSelectionTimeoutMS=500"));
        this.clientsToClose.add(client);

        MongoCollectionFactory factory = new MongoCollectionFactory(client);

        assertTrue(factory.isClientAvailable());
        assertFalse(factory.checkConnection().getSuccess());
        assertFalse(factory.collectionExistenceCheck("db", "collection"));
        assertFalse(factory.getCollection("db", "collection").getSuccess());
    }

    // TESTS — positive-existence namespace cache (st-05): the
    // collectionExistenceCheck catalog scans run once per namespace
    // until the TTL expires; negatives are never cached; createCollection
    // refreshes the entry; COLLECTION_CACHE_MAX_SIZE evicts the oldest;
    // resetPerformanceConfig drops module ref AND cache. The counting
    // Proxy-based fake client proves the scan count without a live
    // MongoDB
    @Test
    public void cachedNamespaceSkipsTheCatalogScansOnRepeatChecks(
    ) {
        CountingCatalog catalog = new CountingCatalog("infra-db", "configs", "services");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());
        assertEquals(1, catalog.listDatabaseNamesCalls());
        assertEquals(1, catalog.listCollectionNamesCalls());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());
        assertTrue(factory.collectionExistenceCheck("infra-db", "configs"));
        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());

        assertEquals(1, catalog.listDatabaseNamesCalls(),
            "cache hits must not rescan listDatabaseNames");
        assertEquals(1, catalog.listCollectionNamesCalls(),
            "cache hits must not rescan listCollectionNames");
    }

    @Test
    public void missingNamespaceIsNeverCached(
    ) {
        CountingCatalog catalog = new CountingCatalog("infra-db", "configs");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertFalse(factory.getCollection("infra-db", "missing").getSuccess());
        assertFalse(factory.getCollection("infra-db", "missing").getSuccess());
        assertFalse(factory.collectionExistenceCheck("infra-db", "missing"));

        assertEquals(3, catalog.listDatabaseNamesCalls(),
            "a negative result must re-run the catalog check every call");
        assertEquals(3, catalog.listCollectionNamesCalls());
    }

    @Test
    public void expiredNamespaceEntryRechecksTheCatalog(
    ) {
        // TTL=0 makes every recorded entry expire immediately, so each
        // check must pay the full catalog scan again
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000,
                536870912L, 0L, 4096, 1000L, 10000, 1000, 64, 1024, null));

        CountingCatalog catalog = new CountingCatalog("infra-db", "configs");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());
        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());

        assertEquals(2, catalog.listDatabaseNamesCalls());
        assertEquals(2, catalog.listCollectionNamesCalls());
    }

    @Test
    public void sizeBoundEvictsTheOldestNamespace(
    ) {
        // maxSize=1: the second distinct namespace evicts the first, so
        // the sequence hit/hit/scan/hit/scan produces exactly 3 scans
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000,
                536870912L, 300000L, 1, 1000L, 10000, 1000, 64, 1024, null));

        CountingCatalog catalog = new CountingCatalog("infra-db", "alpha", "beta");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertTrue(factory.getCollection("infra-db", "alpha").getSuccess()); // scan, cache {alpha}
        assertTrue(factory.getCollection("infra-db", "alpha").getSuccess()); // hit
        assertTrue(factory.getCollection("infra-db", "beta").getSuccess());  // scan, evict alpha -> {beta}
        assertTrue(factory.getCollection("infra-db", "beta").getSuccess());  // hit
        assertTrue(factory.getCollection("infra-db", "alpha").getSuccess()); // scan, evict beta -> {alpha}

        assertEquals(3, catalog.listDatabaseNamesCalls());
        assertEquals(3, catalog.listCollectionNamesCalls());
    }

    @Test
    public void createCollectionRefreshesTheNamespaceEntry(
    ) throws Exception {
        // short TTL so the first entry is provably expired before the
        // create; the create must re-record a fresh positive entry so
        // the next check does not pay another catalog scan
        ModuleManager.addModule(InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000, 1000,
                536870912L, 40L, 4096, 1000L, 10000, 1000, 64, 1024, null));

        CountingCatalog catalog = new CountingCatalog("infra-db", "configs");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());
        Thread.sleep(120);
        assertTrue(factory.getCollection("infra-db", "configs").getSuccess()); // expired -> scan 2

        assertTrue(factory.createCollection("infra-db", "configs", null).getSuccess());
        assertEquals(1, catalog.createCollectionCalls());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess()); // refreshed -> hit

        assertEquals(2, catalog.listDatabaseNamesCalls(),
            "createCollection must refresh the positive entry, not leave it expired");
        assertEquals(2, catalog.listCollectionNamesCalls());
    }

    @Test
    public void resetPerformanceConfigDropsTheNamespaceCache(
    ) {
        CountingCatalog catalog = new CountingCatalog("infra-db", "configs");
        MongoCollectionFactory factory = new MongoCollectionFactory(catalog.client());

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess());
        assertTrue(factory.getCollection("infra-db", "configs").getSuccess()); // hit
        assertEquals(1, catalog.listCollectionNamesCalls());

        factory.resetPerformanceConfig();

        assertTrue(factory.getCollection("infra-db", "configs").getSuccess()); // cache was cleared -> scan 2
        assertEquals(2, catalog.listCollectionNamesCalls());
    }

    // LxSecretStoreInt decorator recording the exact char[] instances
    // handed to SecretAction.execute for the MongoDB auth keys; unlike
    // the real store it deliberately does NOT zero them afterwards, so a
    // test can prove the production credential build wiped its own
    // intermediates. All other calls delegate
    private static final class CredentialSpySecretStore implements LxSecretStoreInt {

        private final LxSecretStoreInt delegate;
        private final List<char[]> usedSecrets = new ArrayList<>();

        private CredentialSpySecretStore(
            LxSecretStoreInt delegate
        ) {
            this.delegate = delegate;
        }

        public List<char[]> getUsedSecrets() {
            return this.usedSecrets;
        }

        @Override
        public ProcessingResult<Boolean> put(
            String key,
            char[] secret
        ) {
            return this.delegate.put(key, secret);
        }

        @Override
        public boolean exist(String key) { return this.delegate.exist(key); }

        @Override
        public ProcessingResult<char[]> get(String key) { return this.delegate.get(key); }

        @Override
        public ProcessingResult<Boolean> remove(String key) { return this.delegate.remove(key); }

        @Override
        public Set<String> keySet() { return this.delegate.keySet(); }

        @Override
        public void clear() { this.delegate.clear(); }

        @Override
        public void use(
            String key,
            SecretAction action
        ) {
            if (action == null)
                return;

            if (key != null && key.startsWith("MONGO_DB_AUTH_")) {
                ProcessingResult<char[]> secret = this.delegate.get(key);
                if (secret.getSuccess() && secret.getData() != null) {
                    this.usedSecrets.add(secret.getData());
                    action.execute(secret.getData());
                }
                return;
            }

            this.delegate.use(key, action);
        }

        @Override
        public void useAndClear(String key, SecretAction action) { this.delegate.useAndClear(key, action); }
    }

    // TOOLS
    // publishes the "configurations loaded" state mongoClient() expects:
    // wereLoaded=true, MONGO_DB_USE=true, host/port set, auth flag
    // explicit per scenario (null mirrors the env loader leaving
    // MONGO_DB_AUTH unset — treated as disabled by the TRUE.equals
    // guard)
    private static void setLoadedMongoStatics(
    ) {
        publishLoadedMongo("localhost", 27017, null);
    }

    private static void publishLoadedMongo(
        String mongoDbHost,
        Integer mongoDbPort,
        Boolean mongoDbAuth
    ) {
        RepositoryTestFakes.publishMongoDBModuleState(
            true, mongoDbHost, mongoDbPort, mongoDbAuth,
            DATA_BASE, null, null, null, null, true);
    }

    private static void clearMongoState(
    ) {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    private void registerSslNetworkModule(
        boolean mTLS,
        Path trustStorePath,
        Path keyStorePath
    ) {
        NetworkModule networkModule = new NetworkModule(
            0,
            true,
            "TLS",
            "TLSv1.3",
            mTLS,
            keyStorePath.toString(),
            "PKCS12",
            trustStorePath.toString(),
            "PKCS12",
            "not-set"
        );

        ModuleManager.addModule(NetworkModule.class, networkModule);
    }

    private Path trustStoreFile(
    ) throws Exception {
        return writeEmptyKeyStore("trust-store.p12");
    }

    private Path keyStoreFile(
    ) throws Exception {
        return writeEmptyKeyStore("key-store.p12");
    }

    private Path writeEmptyKeyStore(
        String fileName
    ) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        keyStore.load(null, null);

        Path file = this.tempDir.resolve(fileName);
        try (FileOutputStream output = new FileOutputStream(file.toFile())) {
            keyStore.store(output, "changeit".toCharArray());
        }

        return file;
    }

    private static ObjectProvider<MongoClient> providerReturning(
        final MongoClient client
    ) {
        return new ObjectProvider<MongoClient>() {
            @Override
            public MongoClient getObject(
            ) {
                return client;
            }
        };
    }

    private static ObjectProvider<MongoClient> providerThrowing(
    ) {
        return new ObjectProvider<MongoClient>() {
            @Override
            public MongoClient getObject(
            ) {
                throw new IllegalStateException("fake provider failure.");
            }
        };
    }

    // counting catalog fake: a Proxy-based MongoClient whose
    // listDatabaseNames/listCollectionNames/createCollection calls are
    // counted so the namespace-cache tests can prove catalog scans are
    // skipped; every other interface method degrades to a typed default
    private static final class CountingCatalog {

        private final List<String> dataBaseNames;
        private final Map<String, Set<String>> collectionsByDataBase = new HashMap<>();

        private int listDatabaseNamesCalls;
        private int listCollectionNamesCalls;
        private int createCollectionCalls;

        private CountingCatalog(
            String dataBaseName,
            String... collectionNames
        ) {
            this.dataBaseNames = new ArrayList<>();
            this.dataBaseNames.add(dataBaseName);

            Set<String> collections = new HashSet<>();
            for (int i = 0; i < collectionNames.length; i++)
                collections.add(collectionNames[i]);
            this.collectionsByDataBase.put(dataBaseName, collections);
        }

        private synchronized MongoClient client(
        ) {
            return (MongoClient) Proxy.newProxyInstance(
                MongoDBSetterTest.class.getClassLoader(),
                new Class<?>[] { MongoClient.class },
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "listDatabaseNames":
                            this.listDatabaseNamesCalls++;
                            return stringIterable(new ArrayList<>(this.dataBaseNames));
                        case "getDatabase":
                            if (args != null && args.length == 1 && args[0] instanceof String)
                                return fakeDataBase((String) args[0]);
                            return defaultValue(method.getReturnType());
                        case "close":
                            return null;
                        case "toString":
                            return "counting-fake-mongo-client";
                        default:
                            return defaultValue(method.getReturnType());
                    }
                });
        }

        private MongoDatabase fakeDataBase(
            String dataBaseName
        ) {
            return (MongoDatabase) Proxy.newProxyInstance(
                MongoDBSetterTest.class.getClassLoader(),
                new Class<?>[] { MongoDatabase.class },
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "listCollectionNames":
                            this.listCollectionNamesCalls++;
                            Set<String> collections = this.collectionsByDataBase.get(dataBaseName);
                            return stringIterable(collections == null
                                ? new ArrayList<>()
                                : new ArrayList<>(collections));
                        case "createCollection":
                            this.createCollectionCalls++;
                            return null;
                        case "getCollection":
                            return fakeCollection();
                        default:
                            return defaultValue(method.getReturnType());
                    }
                });
        }

        private MongoCollection<?> fakeCollection(
        ) {
            return (MongoCollection<?>) Proxy.newProxyInstance(
                MongoDBSetterTest.class.getClassLoader(),
                new Class<?>[] { MongoCollection.class },
                (proxy, method, args) -> defaultValue(method.getReturnType()));
        }

        private int listDatabaseNamesCalls(
        ) {
            return this.listDatabaseNamesCalls;
        }

        private int listCollectionNamesCalls(
        ) {
            return this.listCollectionNamesCalls;
        }

        private int createCollectionCalls(
        ) {
            return this.createCollectionCalls;
        }
    }

    // wraps a fixed string list as a MongoIterable whose into(target)
    // fills the caller's collection — the only MongoIterable method
    // collectionExistenceCheck uses. The proxy implements
    // ListCollectionNamesIterable too because MongoDatabase
    // .listCollectionNames() is declared to return that subinterface
    // and a plain MongoIterable proxy fails the cast
    @SuppressWarnings("unchecked")
    private static MongoIterable<String> stringIterable(
        List<String> items
    ) {
        return (MongoIterable<String>) Proxy.newProxyInstance(
            MongoDBSetterTest.class.getClassLoader(),
            new Class<?>[] { MongoIterable.class, ListCollectionNamesIterable.class },
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "into":
                        if (args != null && args.length >= 1 && args[0] instanceof Collection) {
                            Collection<?> target = (Collection<?>) args[0];
                            for (int i = 0; i < items.size(); i++)
                                ((Collection<Object>) target).add(items.get(i));
                            return target;
                        }
                        return defaultValue(method.getReturnType());
                    case "first":
                        return items.isEmpty() ? null : items.get(0);
                    case "iterator":
                        return items.iterator();
                    case "toString":
                        return "fake-string-iterable";
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    // typed default for unimplemented proxy methods so the fake client
    // never NPEs on an incidental call
    private static Object defaultValue(
        Class<?> returnType
    ) {
        if (returnType == boolean.class) return false;
        if (returnType == byte.class) return (byte) 0;
        if (returnType == short.class) return (short) 0;
        if (returnType == int.class) return 0;
        if (returnType == long.class) return 0L;
        if (returnType == float.class) return 0f;
        if (returnType == double.class) return 0d;
        if (returnType == char.class) return '\0';
        if (List.class.isAssignableFrom(returnType) || Collection.class.isAssignableFrom(returnType))
            return new ArrayList<>();
        if (Map.class.isAssignableFrom(returnType))
            return new HashMap<>();
        return null;
    }
}
