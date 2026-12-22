package io.github.dp3510.infra_plane.setters;
// java
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
// mvn
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCommandException;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSBuckets;
import com.mongodb.client.model.IndexModel;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.IndexOptions;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.modules.NetworkModule;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;

@Configuration
public class MongoDBSetter {

    @Bean
    public MongoClient mongoClient(

    ) {
        try {
            // ONE volatile state read per bean creation: the wereLoaded
            // flag and every config field come from the same published
            // snapshot, so a [$ rb-modules] republish can never hand this
            // method a torn host/port/auth mix
            MongoDBModuleState mongoState = MongoDBModule.state();
            MongoDBConfig mongoConfig = mongoState.getConfig();

            if (!mongoState.getWereLoaded() || !Boolean.TRUE.equals(mongoConfig.getMongoDbUse())) {
                ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db configurations weren`t loaded yet or mongo-db usage is disabled.");
                return null;
            }

            if (mongoConfig.getMongoDbHost() == null || mongoConfig.getMongoDbPort() == null) {
                ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db host or port is null.");
                return null;
            }

            NetworkModule networkModule = ModuleManager.getNetworkModule();
            boolean sslEnabled = networkModule != null && networkModule.SSL_ENABLED;

            final SSLContext mongoSslContext;
            if (sslEnabled) {
                mongoSslContext = buildMongoSSLContext();
                if (mongoSslContext == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db SSL context wasn`t built.");
                    return null;
                }
            }
            else {
                mongoSslContext = null;
            }

            MongoClientSettings.Builder builder = MongoClientSettings.builder()
                .applyToClusterSettings(b -> b.hosts(Collections.singletonList(
                    new ServerAddress(mongoConfig.getMongoDbHost(), mongoConfig.getMongoDbPort()))))
                .applyToSslSettings(b -> {
                    b.enabled(sslEnabled);
                    if (sslEnabled) {
                        b.context(mongoSslContext);
                    }
                });

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();

            if (Boolean.TRUE.equals(mongoConfig.getMongoDbAuth())) {
                if (secretManager == null || !secretManager.exist("MONGO_DB_AUTH_DATA_BASE") ||
                !secretManager.exist("MONGO_DB_AUTH_USER") || !secretManager.exist("MONGO_DB_AUTH_PWD")) {
                    ProcessingResult.error(LogStatus.SECURITY, "Can`t start connection with mongo-db cause the mongo-db authentication is enabled but the required secrets are missing.");
                    return null;
                }

                MongoCredential mongoCredential = buildMongoCredential(secretManager);
                if (mongoCredential == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db credential wasn`t built.");
                    return null;
                }
                builder.credential(mongoCredential);
            }

            return MongoClients.create(builder.build());
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while creating mongo-db client.", e);
            return null;
        }
    }

    private MongoCredential buildMongoCredential(
        LxSecretStoreInt secretManager
    ) {
        try {
            final MongoCredential[] credentialHolder = new MongoCredential[1];

            secretManager.use("MONGO_DB_AUTH_USER", new LxSecretStoreInt.SecretAction() {
                @Override
                public void execute(char[] mongoDBAuthUser) {
                    secretManager.use("MONGO_DB_AUTH_DATA_BASE", new LxSecretStoreInt.SecretAction() {
                        @Override
                        public void execute(char[] mongoDBAuthDataBase) {
                            secretManager.use("MONGO_DB_AUTH_PWD", new LxSecretStoreInt.SecretAction() {
                                @Override
                                public void execute(char[] mongoDBAuthPwd) {
                                    try {
                                        credentialHolder[0] = MongoCredential.createCredential(
                                            new String(mongoDBAuthUser),
                                            new String(mongoDBAuthDataBase),
                                            mongoDBAuthPwd
                                        );
                                    }
                                    finally {
                                        // the two new String(...) above are
                                        // DRIVER-FORCED: MongoCredential.
                                        // createCredential(String userName,
                                        // String source, char[] password)
                                        // accepts only String for userName
                                        // and source and String is
                                        // immutable, so those copies cannot
                                        // be wiped — they persist inside the
                                        // credential object for the client's
                                        // lifetime. The driver clones the
                                        // char[] password (verified against
                                        // mongodb-driver-core 5.13.0:
                                        // MongoCredential stores
                                        // password.clone()), so every
                                        // callback array is caller-owned and
                                        // is zeroed here eagerly;
                                        // LxSecretStoreInt.use zeroes its
                                        // private copies again after each
                                        // execute returns
                                        Arrays.fill(mongoDBAuthUser, '\0');
                                        Arrays.fill(mongoDBAuthDataBase, '\0');
                                        Arrays.fill(mongoDBAuthPwd, '\0');
                                    }
                                }
                            });
                        }
                    });
                }
            });

            return credentialHolder[0];
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building mongo-db credential.", e);
            return null;
        }
    }

    private SSLContext buildMongoSSLContext() {

        try {
            KeyStore trustStore = KeyStore.getInstance(ModuleManager.getNetworkModule().TRUST_STORE_TYPE);
            char[] trustStorePwd = null;
            try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkModule().TRUST_STORE_PATH)) {
                ProcessingResult<char[]> trustStorePwdResult = ModuleManager.getSecretManager().get("TRUST_STORE_PWD");
                if (trustStorePwdResult == null || !trustStorePwdResult.getSuccess() || trustStorePwdResult.getData() == null) {
                    ProcessingResult.error(LogStatus.ERROR, "Can`t build mongo-db SSL context cause the [TRUST_STORE_PWD] secret is missing.");
                    return null;
                }
                trustStorePwd = trustStorePwdResult.getData();
                trustStore.load(fis, trustStorePwd);
            }
            finally {
                if (trustStorePwd != null)
                    Arrays.fill(trustStorePwd, '\0');
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);

            KeyManager[] keyManagers = null;
            if (ModuleManager.getNetworkModule().mTLS_ENABLED) {
                KeyStore keyStore = KeyStore.getInstance(ModuleManager.getNetworkModule().KEY_STORE_TYPE);
                char[] keyStorePwd = null;
                try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkModule().KEY_STORE_PATH)) {
                    ProcessingResult<char[]> keyStorePwdResult = ModuleManager.getSecretManager().get("KEY_STORE_PWD");
                    if (keyStorePwdResult == null || !keyStorePwdResult.getSuccess() || keyStorePwdResult.getData() == null) {
                        ProcessingResult.error(LogStatus.ERROR, "Can`t build mongo-db SSL context cause the [KEY_STORE_PWD] secret is missing.");
                        return null;
                    }
                    keyStorePwd = keyStorePwdResult.getData();
                    keyStore.load(fis, keyStorePwd);

                    KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                    kmf.init(keyStore, keyStorePwd);
                    keyManagers = kmf.getKeyManagers();
                }
                finally {
                    if (keyStorePwd != null)
                        Arrays.fill(keyStorePwd, '\0');
                }
            }

            SSLContext sslContext = SSLContext.getInstance(ModuleManager.getNetworkModule().SSL_CONTEXT_NAME);
            sslContext.init(keyManagers, tmf.getTrustManagers(), null);

            ProcessingResult.success(LogStatus.INFO, "MONGO_DB_SSL_CONTEXT was build successfully.");
            return sslContext;
        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building MONGO_DB_SSL_CONTEXT", e);
            return null;
        }
    }

    @Bean
    public MongoCollectionFactory mongoCollectionFactory(
        ObjectProvider<MongoClient> mongoClientProvider
    ) {
        try {
            return new MongoCollectionFactory(mongoClientProvider.getIfAvailable());
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while creating mongo collection factory.", e);
            return new MongoCollectionFactory(null);
        }
    }

    public static class MongoCollectionFactory {

        // GridFS bucket name suffix: the binary artifact namespace of a
        // logical collection [collectionName] lives in the bucket
        // [collectionName]_fs (its files/chunks collections are
        // [collectionName]_fs.files / [collectionName]_fs.chunks)
        public static final String GRIDFS_BUCKET_SUFFIX = "_fs";

        // Mongo server error code NamespaceExists — the idempotent
        // re-create path of createCollection below
        private static final int MONGO_ERROR_NAMESPACE_EXISTS = 48;

        private final MongoClient client;
        // keys "dataBaseName.bucketName" of the metadata.artifactId index
        // already ensured on the server; only SUCCESSFUL ensures are
        // cached — a failed createIndex is never recorded so the next
        // request retries it (same semantic as the universal scan index
        // cache in Universal_RepositoryImpl)
        private final ConcurrentHashMap<String, Boolean> ensuredGridFSIndexes = new ConcurrentHashMap<>();

        // positive-existence namespace cache of collectionExistenceCheck:
        // keys "dataBaseName.collectionName" -> expiry epoch millis. Only
        // VERIFIED-existing namespaces are recorded — a missing collection
        // is never cached, so a create-then-check sequence and a
        // deleted-then-recreated collection are never masked beyond the
        // TTL (no drop endpoint exists; TTL is the deletion bound).
        // Bounded by COLLECTION_CACHE_TTL_MS / COLLECTION_CACHE_MAX_SIZE
        // of the lazily resolved InfraPlanePerformanceModule (-1 =
        // unlimited size); on overflow the OLDEST entry is evicted —
        // knownNamespaceOrder mirrors knownNamespaces 1:1 under
        // NAMESPACE_CACHE_LOCK so the residency bound is
        // O(COLLECTION_CACHE_MAX_SIZE)
        private final ConcurrentHashMap<String, Long> knownNamespaces = new ConcurrentHashMap<>();
        private final ConcurrentLinkedDeque<String> knownNamespaceOrder = new ConcurrentLinkedDeque<>();
        private final Object NAMESPACE_CACHE_LOCK = new Object();
        private volatile InfraPlanePerformanceModule performanceConfig;

        public MongoCollectionFactory(MongoClient client) {
            this.client = client;
        }

        // lazy InfraPlanePerformanceModule resolution, same pattern as
        // SavedServices: the module is re-resolved on the next access
        // after resetPerformanceConfig() drops the reference (the
        // [$ rb-modules] rebuild republishes it)
        private InfraPlanePerformanceModule performanceConfig() {
            InfraPlanePerformanceModule resolved = this.performanceConfig;
            if (resolved == null) {
                resolved = InfraPlanePerformanceModule.resolve();
                this.performanceConfig = resolved;
            }
            return resolved;
        }

        // drops the cached InfraPlanePerformanceModule AND the namespace
        // cache: the rebuilt module's knobs take effect immediately and
        // no positive entry survives a configuration rebuild; wired
        // into InfraPlaneBuildModulesCommand.invalidatePerformanceCaches
        public void resetPerformanceConfig() {
            this.performanceConfig = null;
            synchronized (this.NAMESPACE_CACHE_LOCK) {
                this.knownNamespaces.clear();
                this.knownNamespaceOrder.clear();
            }
        }

        public boolean isClientAvailable() {
            return this.client != null;
        }

        public ProcessingResult<Boolean> checkConnection() {
            try {
                if (this.client == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Mongo client is not available.");

                this.client.listDatabaseNames().into(new ArrayList<String>());
                return ProcessingResult.success(LogStatus.INFO, "Mongo connection check passed.", true);
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking mongo connection.", e);
            }
        }

        public boolean collectionExistenceCheck(String dataBaseName, String collectionName) {
            try {
                if (this.client == null) return false;
                if (dataBaseName == null || collectionName == null) return false;

                String namespaceKey = dataBaseName + "." + collectionName;
                Long expiry = this.knownNamespaces.get(namespaceKey);
                if (expiry != null && expiry > System.currentTimeMillis())
                    return true;

                List<String> dataBases = this.client.listDatabaseNames().into(new ArrayList<String>());
                if (!dataBases.contains(dataBaseName)) return false;

                List<String> collections = this.client.getDatabase(dataBaseName).listCollectionNames().into(new ArrayList<String>());
                if (!collections.contains(collectionName)) return false;

                recordKnownNamespace(namespaceKey);
                return true;
            }
            catch (Exception e) {
                ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking mongo collection existence.", e);
                return false;
            }
        }

        // records a VERIFIED-existing namespace with expiry
        // now + COLLECTION_CACHE_TTL_MS; when the size bound is reached
        // the oldest entry is evicted first. Runs under
        // NAMESPACE_CACHE_LOCK so the size bound and the
        // order-deque/map mirror stay exact; called only on the catalog-
        // scan path (or createCollection), never on a cache hit, so the
        // lock is uncontended in practice
        private void recordKnownNamespace(
            String namespaceKey
        ) {
            synchronized (this.NAMESPACE_CACHE_LOCK) {
                InfraPlanePerformanceModule config = performanceConfig();
                int maxSize = config.getCollectionCacheMaxSize();

                // 0 disables the cache entirely; -1 is the unlimited
                // escape hatch (the env builder rejects other negatives)
                if (maxSize == 0)
                    return;

                if (maxSize > 0 && !this.knownNamespaces.containsKey(namespaceKey) &&
                    this.knownNamespaces.size() >= maxSize)
                    evictOldestNamespaceLocked();

                Long previous = this.knownNamespaces.put(namespaceKey,
                    System.currentTimeMillis() + config.getCollectionCacheTtlMs());
                if (previous == null)
                    this.knownNamespaceOrder.addLast(namespaceKey);
            }
        }

        // evicts the oldest recorded namespace; the deque mirrors the map
        // 1:1 under the lock, the poll-loop only guards against a
        // theoretically inconsistent state and falls back to an
        // arbitrary key so the bound always holds
        private void evictOldestNamespaceLocked(
        ) {
            String oldest = this.knownNamespaceOrder.pollFirst();
            while (oldest != null) {
                if (this.knownNamespaces.remove(oldest) != null)
                    return;
                oldest = this.knownNamespaceOrder.pollFirst();
            }

            if (!this.knownNamespaces.isEmpty()) {
                String arbitrary = this.knownNamespaces.keySet().iterator().next();
                this.knownNamespaces.remove(arbitrary);
                this.knownNamespaceOrder.remove(arbitrary);
            }
        }

        public ProcessingResult<MongoCollection<Document>> getCollection(String dataBaseName, String collectionName) {
            try {
                if (this.client == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Mongo client is not available.");

                if (dataBaseName == null || collectionName == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Variable [dataBaseName] or [collectionName] is null.");

                if (collectionExistenceCheck(dataBaseName, collectionName)) {
                    return ProcessingResult.successWithoutOutput(LogStatus.INFO, "Collection [" + collectionName + "] " +
                        "in data base [" + dataBaseName + "] was retrieved successfully.",
                        this.client.getDatabase(dataBaseName).getCollection(collectionName));
                }
                else {
                    return ProcessingResult.error(LogStatus.WARNING, "Collection [" + collectionName + "] " +
                        "in data base [" + dataBaseName + "] doesn`t exist.");
                }
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while getting mongo collection [" + collectionName + "].", e);
            }
        }

        // creates the physical collection [collectionName] inside
        // [dataBaseName] for the universal create-collection endpoint and
        // applies the caller-supplied index models; idempotent — an
        // already-existing namespace (Mongo error 48 NamespaceExists, or a
        // create/index race lost to a concurrent creator) is treated as
        // success and the index pass still runs because createIndexes is
        // itself idempotent for same-spec indexes. A null client
        // (MONGO_DB_USE=false degraded mode) surfaces as a clean error
        // result
        public ProcessingResult<Boolean> createCollection(
            String dataBaseName,
            String collectionName,
            List<IndexModel> indexModels
        ) {
            try {
                if (this.client == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Mongo client is not available.");

                if (dataBaseName == null || dataBaseName.isEmpty() ||
                    collectionName == null || collectionName.isEmpty())
                    return ProcessingResult.error(LogStatus.ERROR, "Variable [dataBaseName] or [collectionName] is null or empty.");

                MongoDatabase dataBase = this.client.getDatabase(dataBaseName);

                try {
                    dataBase.createCollection(collectionName);
                }
                catch (MongoCommandException e) {
                    // NamespaceExists means the collection is already
                    // provisioned — the pinned idempotent re-create
                    // semantic; every other command error propagates
                    if (e.getErrorCode() != MONGO_ERROR_NAMESPACE_EXISTS)
                        throw e;
                }

                if (indexModels != null && !indexModels.isEmpty())
                    dataBase.getCollection(collectionName).createIndexes(indexModels);

                // the namespace is now known to exist: refresh its
                // positive cache entry so the next existence check does
                // not pay a catalog scan for a collection this call
                // just provisioned
                recordKnownNamespace(dataBaseName + "." + collectionName);

                return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                    "Collection [" + collectionName + "] in data base [" + dataBaseName + "] was ensured successfully.", true);
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION,
                    "Exception while creating collection [" + collectionName + "] in data base [" + dataBaseName + "].", e);
            }
        }

        // resolves the GridFS bucket of a logical collection for the
        // universal binary endpoints: bucket [collectionName]_fs inside
        // [dataBaseName], gated on the same collection-existence check as
        // getCollection, and lazily ensures the REQUIRED unique index on
        // files.metadata.artifactId (the caller-facing artifact id lives
        // in file metadata; the GridFS ObjectId stays the internal
        // locator). A null client (MONGO_DB_USE=false degraded mode)
        // surfaces as a clean error result
        public ProcessingResult<GridFSBucket> getGridFSBucket(String dataBaseName, String collectionName) {
            try {
                if (this.client == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Mongo client is not available.");

                if (dataBaseName == null || collectionName == null)
                    return ProcessingResult.error(LogStatus.ERROR, "Variable [dataBaseName] or [collectionName] is null.");

                if (!collectionExistenceCheck(dataBaseName, collectionName))
                    return ProcessingResult.error(LogStatus.WARNING, "Collection [" + collectionName + "] " +
                        "in data base [" + dataBaseName + "] doesn`t exist.");

                String bucketName = collectionName + GRIDFS_BUCKET_SUFFIX;

                ProcessingResult<Boolean> indexResult = ensureArtifactIdIndex(dataBaseName, bucketName);
                if (!indexResult.getSuccess())
                    return ProcessingResult.error(indexResult.getLog());

                return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                    "GridFS bucket [" + bucketName + "] in data base [" + dataBaseName + "] was retrieved successfully.",
                    GridFSBuckets.create(this.client.getDatabase(dataBaseName), bucketName));
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION,
                    "Exception while getting GridFS bucket for collection [" + collectionName + "] in database [" + dataBaseName + "].", e);
            }
        }

        // ensures the unique index on files.metadata.artifactId of the
        // bucket's files collection exactly once per (database, bucket);
        // uniqueness makes concurrent duplicate place-binary calls fail
        // atomically at file-insert time instead of racing the
        // find-then-upload check
        private ProcessingResult<Boolean> ensureArtifactIdIndex(String dataBaseName, String bucketName) {
            try {
                String key = dataBaseName + "." + bucketName;
                if (this.ensuredGridFSIndexes.containsKey(key))
                    return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                        "GridFS artifactId index for bucket [" + bucketName + "] was already ensured.", true);

                this.client.getDatabase(dataBaseName)
                    .getCollection(bucketName + ".files")
                    .createIndex(
                        Indexes.ascending("metadata.artifactId"),
                        new IndexOptions().unique(true).name("metadata_artifactId_unique"));

                this.ensuredGridFSIndexes.put(key, Boolean.TRUE);
                return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                    "GridFS artifactId index for bucket [" + bucketName + "] was ensured successfully.", true);
            }
            catch (Exception e) {
                return ProcessingResult.error(LogStatus.EXCEPTION,
                    "Exception while ensuring the metadata.artifactId index of GridFS bucket [" + bucketName + "] in database [" + dataBaseName + "].", e);
            }
        }
    }
}
