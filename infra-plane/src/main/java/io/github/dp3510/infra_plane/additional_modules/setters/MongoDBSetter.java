package io.github.dp3510.infra_plane.additional_modules.setters;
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
// mvn
import org.bson.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.configs.NetworkConfigurations;
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.secrets.SecretManager;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;

@Configuration
public class MongoDBSetter {

    @Bean
    public MongoClient mongoClient() {

        if (!MongoDBConfgurations.WERE_LOADED) {
            ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db configurations weren`t loaded yet.");
            return null;
        }

        NetworkConfigurations networkConfigurations = ModuleManager.getNetworkConfigurations();
        boolean sslEnabled = networkConfigurations != null && networkConfigurations.SSL_ENABLED;

        MongoClientSettings.Builder builder = MongoClientSettings.builder()
            .applyToClusterSettings(b -> b.hosts(Collections.singletonList(
                new ServerAddress(MongoDBConfgurations.MONGO_DB_HOST, MongoDBConfgurations.MONGO_DB_PORT))))
            .applyToSslSettings(b -> {
                b.enabled(sslEnabled);
                if (sslEnabled) {
                    SSLContext mongoSslContext = buildMongoSSLContext();
                    if (mongoSslContext != null) {
                        b.context(mongoSslContext);
                    }
                }
            });

            SecretManager secretManager = ModuleManager.getSecretManager();

        if (Boolean.TRUE.equals(MongoDBConfgurations.MONGO_DB_AUTH) && secretManager.exist("MONGO_DB_AUTH_DATA_BASE") &&
        secretManager.exist("MONGO_DB_AUTH_USER") && secretManager.exist("MONGO_DB_AUTH_PWD")) {
            MongoCredential mongoCredential = buildMongoCredential(secretManager);
            if (mongoCredential != null)
                builder.credential(mongoCredential);
        }

        return MongoClients.create(builder.build());
    }

    private MongoCredential buildMongoCredential(
        SecretManager secretManager
    ) {
        final MongoCredential[] credentialHolder = new MongoCredential[1];

        secretManager.use("MONGO_DB_AUTH_USER", new SecretManager.SecretAction() {
            @Override
            public void execute(char[] mongoDBAuthUser) {
                secretManager.use("MONGO_DB_AUTH_DATA_BASE", new SecretManager.SecretAction() {
                    @Override
                    public void execute(char[] mongoDBAuthDataBase) {
                        secretManager.use("MONGO_DB_AUTH_PWD", new SecretManager.SecretAction() {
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

    private SSLContext buildMongoSSLContext() {

        try {
            KeyStore trustStore = KeyStore.getInstance(ModuleManager.getNetworkConfigurations().TRUST_STORE_TYPE);
            char[] trustStorePwd = null;
            try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkConfigurations().TRUST_STORE_PATH)) {
                trustStorePwd = ModuleManager.getSecretManager().get("TRUST_STORE_PWD");
                trustStore.load(fis, trustStorePwd);
            }
            finally {
                if (trustStorePwd != null)
                    Arrays.fill(trustStorePwd, '\0');
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);

            KeyManager[] keyManagers = null;
            if (ModuleManager.getNetworkConfigurations().mTLS_ENABLED) {
                KeyStore keyStore = KeyStore.getInstance(ModuleManager.getNetworkConfigurations().KEY_STORE_TYPE);
                char[] keyStorePwd = null;
                try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkConfigurations().KEY_STORE_PATH)) {
                    keyStorePwd = ModuleManager.getSecretManager().get("KEY_STORE_PWD");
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

            SSLContext sslContext = SSLContext.getInstance(ModuleManager.getNetworkConfigurations().SSL_CONTEXT_NAME);
            sslContext.init(keyManagers, tmf.getTrustManagers(), null);

            ProcessingResult.success(LogStatus.INFO, "MONGO_DB_SSL_CONTEXT was build successfully.");
            return sslContext;
        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while building MONGO_DB_SSL_CONTEXT", e);
            return null;
        }
    }

    @Bean
    public MongoCollectionFactory mongoCollectionFactory(MongoClient client) {
        return new MongoCollectionFactory(client);
    }

    public static class MongoCollectionFactory {

        private final MongoClient client;

        public MongoCollectionFactory(MongoClient client) {
            this.client = client;
        }

        public boolean collectionExistenceCheck(String dataBaseName, String collectionName) {
            if (dataBaseName == null || collectionName == null) return false;

            List<String> dataBases = client.listDatabaseNames().into(new ArrayList<String>());
            if (!dataBases.contains(dataBaseName)) return false;

            List<String> collections = client.getDatabase(dataBaseName).listCollectionNames().into(new ArrayList<String>());
            if (!collections.contains(collectionName)) return false;

            return true;
        }

        public ProcessingResult<MongoCollection<Document>> getCollection(String dataBaseName, String collectionName) {
            if (collectionExistenceCheck(dataBaseName, collectionName)) {
                return ProcessingResult.success(LogStatus.INFO, "Collection retrived successfully.",
                    client.getDatabase(dataBaseName).getCollection(collectionName));
            } else {
                return ProcessingResult.error(LogStatus.INFO, "Collection [" + collectionName + "] " +
                    "in data base [" + dataBaseName + "] doesn`t exist.");
            }
        }
    }
}