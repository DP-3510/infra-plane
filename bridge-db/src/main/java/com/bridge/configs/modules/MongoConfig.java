package com.bridge.configs.modules;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.Secrets;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;

import org.bson.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Configuration
public class MongoConfig {

    @Bean
    public MongoClient mongoClient() {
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
                builder.enabled(AppConfig.SSL_ENABLED);
                if (AppConfig.SSL_ENABLED) {
                    builder.context(AppConfig.SSL_CONTEXT);
                }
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

        public boolean collectionExistenceCheck(String dataBaseName, String collectionName) {
            if (dataBaseName == null || collectionName == null) return false;
            
            List<String> dataBases = client.listDatabaseNames().into(new ArrayList<String>());
            if (!dataBases.contains(dataBaseName)) return false;

            List<String> collections = client.getDatabase(dataBaseName).listCollectionNames().into(new ArrayList<String>());
            if (!collections.contains(collectionName)) return false;
            
            return true;
        }

        public Universal_DTO<MongoCollection<Document>> getCollection(String dataBaseName, String collectionName) {
            if (collectionExistenceCheck(dataBaseName, collectionName)) {
                return Universal_DTO.success(LogStatus.INFO,"Collection retrived successfully.",
                client.getDatabase(dataBaseName).getCollection(collectionName));
            }
            else return Universal_DTO.error(LogStatus.INFO, "Collection [" + collectionName + "] " + 
            "in data base [" + dataBaseName + "] doesn`t exist.");
        }
    }
}