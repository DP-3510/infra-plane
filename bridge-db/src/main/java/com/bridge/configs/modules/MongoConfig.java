package com.bridge.configs.modules;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.Secrets;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.util.Collections;

@Configuration
public class MongoConfig {

    @Bean
    public MongoClient mongoClient() throws Exception {
        KeyStore trustStore = KeyStore.getInstance(AppConfig.TRUST_STORE_TYPE);
        try (FileInputStream fis = new FileInputStream(AppConfig.TRUST_STORE_PATH)) {
            trustStore.load(fis, Secrets.getTRUST_STORE_PWD());
        }

        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trustStore);

        SSLContext sslContext = SSLContext.getInstance(AppConfig.SSL_CONTEXT);
        sslContext.init(null, tmf.getTrustManagers(), null);

        MongoCredential credential = MongoCredential.createCredential(
                AppConfig.MONGO_AUTH_USER,
                AppConfig.MONGO_AUTH_DATA_BASE,
                Secrets.getMONGO_AUTH_PWD()
        );

        MongoClientSettings settings = MongoClientSettings.builder()
                .applyToClusterSettings(builder ->
                        builder.hosts(Collections.singletonList(new ServerAddress(AppConfig.MONGO_HOST, AppConfig.MONGO_PORT))))
                .credential(credential)
                .applyToSslSettings(builder -> {
                    builder.enabled(true);
                    builder.context(sslContext);
                })
                .build();

        return MongoClients.create(settings);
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

        public MongoCollection<Document> getCollection(String dataBase, String collectionName) {
            return client.getDatabase(dataBase).getCollection(collectionName);
        }
    }
}