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
import io.github.dp3510.infra_plane.modules.MongoDBModule;

@Configuration
public class MongoDBSetter {

    @Bean
    public MongoClient mongoClient(

    ) {
        try {
            if (!MongoDBModule.WERE_LOADED || !Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE)) {
                ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db configurations weren`t loaded yet or mongo-db usage is disabled.");
                return null;
            }

            if (MongoDBModule.MONGO_DB_HOST == null || MongoDBModule.MONGO_DB_PORT == null) {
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
                    new ServerAddress(MongoDBModule.MONGO_DB_HOST, MongoDBModule.MONGO_DB_PORT))))
                .applyToSslSettings(b -> {
                    b.enabled(sslEnabled);
                    if (sslEnabled) {
                        b.context(mongoSslContext);
                    }
                });

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();

            if (Boolean.TRUE.equals(MongoDBModule.MONGO_DB_AUTH)) {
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
                                    credentialHolder[0] = MongoCredential.createCredential(
                                        new String(mongoDBAuthUser),
                                        new String(mongoDBAuthDataBase),
                                        mongoDBAuthPwd
                                    );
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

        public MongoCollectionFactory(MongoClient client) {
            this.client = client;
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

                List<String> dataBases = this.client.listDatabaseNames().into(new ArrayList<String>());
                if (!dataBases.contains(dataBaseName)) return false;

                List<String> collections = this.client.getDatabase(dataBaseName).listCollectionNames().into(new ArrayList<String>());
                if (!collections.contains(collectionName)) return false;

                return true;
            }
            catch (Exception e) {
                ProcessingResult.error(LogStatus.EXCEPTION, "Exception while checking mongo collection existence.", e);
                return false;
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
