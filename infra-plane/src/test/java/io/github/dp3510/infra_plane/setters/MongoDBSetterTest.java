package io.github.dp3510.infra_plane.setters;
// java
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
// mvn
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.modules.NetworkModule;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter.MongoCollectionFactory;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.MongoStaticsSnapshot;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.captureMongoDBStatics;
import static io.github.dp3510.infra_plane.repositories.RepositoryTestFakes.restoreMongoDBStatics;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the mongo-setter-hardening step: mongoClient() must degrade
// to null with a loud log on every missing precondition (configurations
// not loaded, MONGO_DB_USE=false — the case MongoDBModule_EnvLoader's
// early-true validate() leaves WERE_LOADED=true with null statics —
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

    private MongoStaticsSnapshot mongoStatics;
    private final List<MongoClient> clientsToClose = new ArrayList<>();

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        this.mongoStatics = captureMongoDBStatics();
        clearMongoStatics();
    }

    @AfterEach
    public void tearDown(
    ) {
        for (int i = 0; i < this.clientsToClose.size(); i++)
            this.clientsToClose.get(i).close();

        this.clientsToClose.clear();
        restoreMongoDBStatics(this.mongoStatics);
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
        // WERE_LOADED=true with every other static null — the client
        // builder must still refuse
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_USE = false;

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenMongoDbUseIsNull(
    ) {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = "localhost";
        MongoDBModule.MONGO_DB_PORT = 27017;

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenHostIsMissing(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_HOST = null;

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenPortIsMissing(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_PORT = null;

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenAuthIsEnabledButSecretsAreMissing(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_AUTH = true;

        // never falls back to an unauthenticated client
        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientReturnsNullWhenAuthIsEnabledAndSecretManagerIsAbsent(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_AUTH = true;
        ModuleManager.removeModule(LxSecretStoreInt.class);

        assertNull(new MongoDBSetter().mongoClient());
    }

    @Test
    public void mongoClientBuildsAClientWhenAuthSecretsArePresent(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_AUTH = true;

        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
        secretManager.put("MONGO_DB_AUTH_DATA_BASE", DATA_BASE.toCharArray());
        secretManager.put("MONGO_DB_AUTH_USER", "mongo-user".toCharArray());
        secretManager.put("MONGO_DB_AUTH_PWD", "mongo-pwd".toCharArray());

        MongoClient client = new MongoDBSetter().mongoClient();

        assertNotNull(client);
        this.clientsToClose.add(client);
    }

    @Test
    public void mongoClientBuildsAClientWhenAuthIsDisabled(
    ) {
        setLoadedMongoStatics();
        MongoDBModule.MONGO_DB_AUTH = false;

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

    // TOOLS
    private static void setLoadedMongoStatics(
    ) {
        MongoDBModule.WERE_LOADED = true;
        MongoDBModule.MONGO_DB_USE = true;
        MongoDBModule.MONGO_DB_HOST = "localhost";
        MongoDBModule.MONGO_DB_PORT = 27017;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = DATA_BASE;
    }

    private static void clearMongoStatics(
    ) {
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
        MongoDBModule.WERE_LOADED = false;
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
}
