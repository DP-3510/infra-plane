package infra_plane.additional_modules.setters;
// java
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.util.ArrayList;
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
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.main.ModuleManager;
import core.secrets.SecretManager;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;

@Configuration
public class MongoDBSetter {

    @Bean
    public MongoClient mongoClient() {
        System.out.println("Setting mongo client.");

        if (!MongoDBConfgurations.WERE_LOADED) {
            ProcessingResult.error(LogStatus.ERROR, "Can`t start connection with mongo-db cause the mongo-db configurations weren`t loaded yet.");
            return null;
        }
        
        MongoClientSettings.Builder builder = MongoClientSettings.builder()
            .applyToClusterSettings(b -> b.hosts(Collections.singletonList(
                new ServerAddress(MongoDBConfgurations.MONGO_DB_HOST, MongoDBConfgurations.MONGO_DB_PORT))))
            .applyToSslSettings(b -> {
                b.enabled(ModuleManager.getNetworkConfigurations().SSL_ENABLED);
                if (ModuleManager.getNetworkConfigurations().SSL_ENABLED) {
                    SSLContext mongoSslContext = buildMongoSSLContext();
                    if (mongoSslContext != null) {
                        b.context(mongoSslContext);
                    }
                }
            });

            SecretManager secretManager = ModuleManager.getSecreManager();

        if (MongoDBConfgurations.MONGO_DB_AUTH && secretManager.exist("MONGO_DB_AUTH_DATA_BASE") &&
        secretManager.exist("MONGO_DB_AUTH_USER") && secretManager.exist("MONGO_DB_AUTH_PWD")) {
            builder.credential(MongoCredential.createCredential(
                new String(secretManager.get("MONGO_DB_AUTH_USER")),
                new String(secretManager.get("MONGO_DB_AUTH_DATA_BASE")),
                secretManager.get("MONGO_DB_AUTH_PWD")
            ));
        }

        System.out.println("Mongo client was set.");
        return MongoClients.create(builder.build());
    }

    private SSLContext buildMongoSSLContext() {
        System.out.println("Builds mongo ssl context");

        try {
            KeyStore trustStore = KeyStore.getInstance(ModuleManager.getNetworkConfigurations().TRUST_STORE_TYPE);
            try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkConfigurations().TRUST_STORE_PATH)) {
                trustStore.load(fis, ModuleManager.getSecreManager().get("TRUST_STORE_PWD"));
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);

            KeyManager[] keyManagers = null;
            if (ModuleManager.getNetworkConfigurations().mTLS_ENABLED) {
                KeyStore keyStore = KeyStore.getInstance(ModuleManager.getNetworkConfigurations().KEY_STORE_TYPE);
                try (FileInputStream fis = new FileInputStream(ModuleManager.getNetworkConfigurations().KEY_STORE_PATH)) {
                    keyStore.load(fis, ModuleManager.getSecreManager().get("KEY_STORE_PWD"));
                }
                KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(keyStore, ModuleManager.getSecreManager().get("KEY_STORE_PWD"));
                keyManagers = kmf.getKeyManagers();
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